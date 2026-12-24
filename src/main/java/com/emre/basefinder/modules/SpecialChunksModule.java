package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Compass;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.special.ChunkEvidence;
import com.emre.basefinder.special.ChunkEvidence.SignalResult;
import com.emre.basefinder.special.ExposureTracker;
import com.emre.basefinder.special.GrowthSignal;
import com.emre.basefinder.special.SpecialChunkScanner;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Özel Chunk Bulucu: uzun süre bir oyuncunun yakınında yüklü kalmış chunk'ları büyüme izlerinden bulur (tam büyümüş
 * kelp, kümelenmiş ametist, Nether sarmaşığı; yaşlanmış şeker kamışı, kaktüs, kale siğili) ve chunk'ı izin rengiyle
 * işaretler. Her iz için örnek sayısı, iz oranı ve tahmini süre HUD'da gösterilir.
 *
 * Oyuncunun kendisi de iz oluşturur: chunk'ı bu oturumda simülasyon mesafesinde tuttuğu süre {@link ExposureTracker}
 * ile sayılır; hızlı izler ancak bu süre kısayken alınır, sonradan bozulan sonuç yerine önceki sonuç kullanılır.
 * Hiçbir şey dosyaya kaydedilmez; boyut değişince hafıza silinir.
 */
public class SpecialChunksModule extends Module implements ChunkTracker.Listener {
	private static final String TITLE = "Özel Chunk Bulucu";
	private static final int RESCAN_INTERVAL_TICKS = 200;
	private static final int REFRESH_INTERVAL_TICKS = 20;
	/** Hızlı izler (kamış, kaktüs, siğil) birkaç dakikada oluşur: oyuncu chunk'ı bundan uzun tuttuysa sonuç onun etkisidir. */
	private static final int FAST_SELF_LIMIT_SECONDS = 20;
	/** Yavaş izler için oyuncunun kendi payı: bundan kısa sürede yarım saatlik iz oluşmaz. */
	private static final int SLOW_SELF_LIMIT_SECONDS = 600;
	private static final int MAX_MEMORY = 8192;
	/** Komşu chunk'ın izi bu kadar blok yakın yükseklikteyse ortak kenar çizilmez, ikisi tek alan gibi görünür. */
	private static final int MERGE_HEIGHT = 2;
	private static final double LINE_LIFT = 0.03;
	private static final float LINE_WIDTH = 1.5F;
	private static final int GLOW_STRIPS = 3;
	private static final double GLOW_HEIGHT = 1.2;
	private static final float GLOW_STRENGTH = 0.35F;
	private static final float BLOCK_WIDTH = 1.5F;
	private static final int BLOCK_FILL_ALPHA = 0x28;
	/** İz blokları yalnızca bu yakınlıktaki chunk'larda kutulanır; uzakta çerçeve yeterli ve kalabalık olmaz. */
	private static final double BLOCK_RANGE = 96.0;
	private static final int MAX_BLOCKS_PER_FRAME = 300;
	private static final int MAX_NEAREST_LINES = 4;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP_OFFSET = 50;

	private final Map<GrowthSignal, BooleanSetting> enabled = new EnumMap<>(GrowthSignal.class);
	private final IntSetting minMinutes;
	/** Krypton'daki "Sensitivity" gibi: chunk ve 8 komşusunda geçen farklı iz türü sayısı en az bu kadar olmalı. */
	private final IntSetting minSignals;
	private final BooleanSetting selfFilter;
	private final BooleanSetting blocks;
	private final BooleanSetting glow;
	private final IntSetting opacity;
	private final IntSetting range;
	private final BooleanSetting notify;
	private final BooleanSetting hud;
	private final Map<GrowthSignal, ColorSetting> colors = new EnumMap<>(GrowthSignal.class);

	private final ChunkScanQueue queue;
	private final ExposureTracker exposure = new ExposureTracker();
	/** Bu oturumda bulunan izler: chunk boşalınca da tutulur ki geri dönünce oyuncunun kendi etkisiyle bozulmuş tarama yerine kullanılsın. */
	private final Long2ObjectMap<ChunkEvidence> memory = new Long2ObjectOpenHashMap<>();
	private final LongSet loaded = new LongOpenHashSet();
	private final LongSet announced = new LongOpenHashSet();
	private boolean changed;
	private int ticksSinceRefresh;
	private int exposureTicks;
	private List<Shown> shown = List.of();
	private final Long2ObjectMap<Shown> shownByKey = new Long2ObjectOpenHashMap<>();
	private List<HudList.Line> hudLines = List.of();

	/** Ekrana çıkan chunk: ayarlara göre görünen izleri ve rengini belirleyen en güçlü iz. */
	public record Shown(ChunkEvidence evidence, GrowthSignal main, List<SignalResult> visible, int areaSignals) {
	}

	public SpecialChunksModule(ChunkTracker tracker) {
		super("specialchunks", "Özel Chunk Bulucu", "Tam büyümüş kelp, ametist ve benzeri izlerle uzun süre yüklü kalmış chunk'ları renkle gösterir",
				Category.FINDER, InputConstants.UNKNOWN.getValue());
		enabled.put(GrowthSignal.KELP, addSetting(new BooleanSetting("kelp", "Kelp izi", true)));
		enabled.put(GrowthSignal.AMETHYST, addSetting(new BooleanSetting("amethyst", "Ametist izi", true)));
		enabled.put(GrowthSignal.VINES, addSetting(new BooleanSetting("vines", "Nether sarmaşığı izi", true)));
		enabled.put(GrowthSignal.SUGAR_CANE, addSetting(new BooleanSetting("cane", "Şeker kamışı izi", true)));
		enabled.put(GrowthSignal.CACTUS, addSetting(new BooleanSetting("cactus", "Kaktüs izi", true)));
		enabled.put(GrowthSignal.NETHER_WART, addSetting(new BooleanSetting("wart", "Nether siğili izi", true)));
		enabled.put(GrowthSignal.CAVE_VINES, addSetting(new BooleanSetting("cavevines", "Mağara sarmaşığı izi", true)));
		enabled.put(GrowthSignal.BEE_NEST, addSetting(new BooleanSetting("beenest", "Arı yuvası balı izi", true)));
		enabled.put(GrowthSignal.SWEET_BERRY, addSetting(new BooleanSetting("berry", "Toplanmış böğürtlen izi", true)));
		enabled.put(GrowthSignal.CROPS, addSetting(new BooleanSetting("crops", "Büyümüş köy ekini izi", true)));
		minSignals = addSetting(new IntSetting("minsignals", "Hassasiyet: chunk ve komşularında en az farklı iz", 1, 1, 6, 1));
		minMinutes = addSetting(new IntSetting("minminutes", "En az süre (dk)", 3, 0, 60, 1));
		selfFilter = addSetting(new BooleanSetting("selffilter", "Kendi etkimi ayıkla", true));
		blocks = addSetting(new BooleanSetting("blocks", "İz bloklarını işaretle", true));
		glow = addSetting(new BooleanSetting("glow", "Işıltı", true));
		opacity = addSetting(new IntSetting("opacity", "Çizgi opaklığı (%)", 80, 10, 100, 10));
		range = addSetting(new IntSetting("range", "Menzil (blok)", 256, 64, 1024, 64));
		notify = addSetting(new BooleanSetting("notify", "Yeni chunk'ta haber ver", true));
		hud = addSetting(new BooleanSetting("hud", "HUD paneli", true));
		colors.put(GrowthSignal.KELP, addSetting(new ColorSetting("kelpcolor", "Kelp rengi", GrowthSignal.KELP.defaultColor())));
		colors.put(GrowthSignal.AMETHYST, addSetting(new ColorSetting("amethystcolor", "Ametist rengi", GrowthSignal.AMETHYST.defaultColor())));
		colors.put(GrowthSignal.VINES, addSetting(new ColorSetting("vinescolor", "Sarmaşık rengi", GrowthSignal.VINES.defaultColor())));
		colors.put(GrowthSignal.SUGAR_CANE, addSetting(new ColorSetting("canecolor", "Kamış rengi", GrowthSignal.SUGAR_CANE.defaultColor())));
		colors.put(GrowthSignal.CACTUS, addSetting(new ColorSetting("cactuscolor", "Kaktüs rengi", GrowthSignal.CACTUS.defaultColor())));
		colors.put(GrowthSignal.NETHER_WART, addSetting(new ColorSetting("wartcolor", "Siğil rengi", GrowthSignal.NETHER_WART.defaultColor())));
		colors.put(GrowthSignal.CAVE_VINES, addSetting(new ColorSetting("cavevinescolor", "Mağara sarmaşığı rengi", GrowthSignal.CAVE_VINES.defaultColor())));
		colors.put(GrowthSignal.BEE_NEST, addSetting(new ColorSetting("beenestcolor", "Arı yuvası rengi", GrowthSignal.BEE_NEST.defaultColor())));
		colors.put(GrowthSignal.SWEET_BERRY, addSetting(new ColorSetting("berrycolor", "Böğürtlen rengi", GrowthSignal.SWEET_BERRY.defaultColor())));
		colors.put(GrowthSignal.CROPS, addSetting(new ColorSetting("cropscolor", "Ekin rengi", GrowthSignal.CROPS.defaultColor())));
		this.queue = new ChunkScanQueue(tracker, RESCAN_INTERVAL_TICKS);
		tracker.addListener(this);
	}

	/** Ekranda gösterilen chunk'lar (testler okur). */
	public List<Shown> shown() {
		return shown;
	}

	public @Nullable ChunkEvidence remembered(long chunkKey) {
		return memory.get(chunkKey);
	}

	public int color(GrowthSignal signal) {
		return colors.get(signal).get();
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled()) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		if (loaded.remove(chunkKey)) {
			changed = true;
		}
	}

	@Override
	public void onLevelChange() {
		exposure.clear();
		memory.clear();
		announced.clear();
		reset();
	}

	@Override
	protected void onEnable() {
		queue.enqueueAll();
	}

	@Override
	protected void onDisable() {
		reset();
	}

	private void reset() {
		queue.clear();
		loaded.clear();
		shown = List.of();
		shownByKey.clear();
		hudLines = List.of();
		changed = false;
	}

	/**
	 * Oyuncunun chunk'lardaki payı modül kapalıyken de sayılır (BaseFinderClient tick'inden): sonradan açılınca
	 * oyuncunun beklediği yerdeki izler başkasınınmış gibi görünmesin.
	 */
	public void trackExposure(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		if (++exposureTicks >= 20) {
			exposureTicks = 0;
			exposure.tick(mc.level, mc.player);
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (level == null || player == null) {
			return;
		}
		queue.tick(this::accept);
		if (++ticksSinceRefresh >= REFRESH_INTERVAL_TICKS) {
			ticksSinceRefresh = 0;
			refresh(player);
		}
	}

	private void accept(long key, LevelChunk chunk) {
		int seconds = selfFilter.get() ? exposure.seconds(key) : 0;
		ChunkEvidence merged = merge(key, SpecialChunkScanner.scan(chunk), memory.get(key), seconds);
		boolean traced = merged != null && merged.signals().stream().anyMatch(SignalResult::trace);
		if (traced) {
			if (memory.size() >= MAX_MEMORY && !memory.containsKey(key)) {
				memory.clear();
			}
			memory.put(key, merged);
			loaded.add(key);
		} else {
			memory.remove(key);
			loaded.remove(key);
		}
		changed = true;
	}

	/**
	 * Yeni taramayı önceki sonuçla birleştirir: oyuncunun kendi payı bir iz için fazlaysa o izin yeni sonucu
	 * güvenilmezdir; önceki sonuç varsa o kalır, yoksa iz bilinmiyor sayılır.
	 */
	public static @Nullable ChunkEvidence merge(long key, @Nullable ChunkEvidence fresh, @Nullable ChunkEvidence old, int selfSeconds) {
		List<SignalResult> results = new ArrayList<>();
		for (GrowthSignal signal : GrowthSignal.values()) {
			boolean trusted = selfSeconds <= (signal.fast() ? FAST_SELF_LIMIT_SECONDS : SLOW_SELF_LIMIT_SECONDS);
			ChunkEvidence source = trusted ? fresh : old;
			SignalResult result = source == null ? null : source.result(signal);
			if (result != null) {
				results.add(result);
			}
		}
		if (results.isEmpty()) {
			return null;
		}
		long sumY = 0;
		int count = 0;
		for (SignalResult result : results) {
			if (!result.trace()) {
				continue;
			}
			LongList positions = result.positions();
			for (int i = 0; i < positions.size(); i++) {
				sumY += BlockPos.getY(positions.getLong(i));
				count++;
			}
		}
		return new ChunkEvidence(key, List.copyOf(results), count == 0 ? 0 : (int) Math.floorDiv(sumY, count));
	}

	private void refresh(LocalPlayer player) {
		// Önce her chunk'ın geçen izleri (hafızadaki tüm chunk'lar: komşu sayımı için), sonra hassasiyet eşiği
		Long2ObjectMap<Shown> candidates = new Long2ObjectOpenHashMap<>();
		for (long key : loaded) {
			ChunkEvidence evidence = memory.get(key);
			Shown entry = evidence == null ? null : toShown(evidence);
			if (entry != null) {
				candidates.put(key, entry);
			}
		}
		List<Shown> next = new ArrayList<>();
		double limit = (double) range.get() * range.get();
		for (Shown entry : candidates.values()) {
			if (horizontalDistanceSqr(entry.evidence(), player) > limit) {
				continue;
			}
			int area = areaSignals(candidates, entry.evidence());
			if (area >= minSignals.get()) {
				next.add(new Shown(entry.evidence(), entry.main(), entry.visible(), area));
			}
		}
		next.sort(Comparator.comparingDouble(entry -> horizontalDistanceSqr(entry.evidence(), player)));
		shown = List.copyOf(next);
		shownByKey.clear();
		for (Shown entry : shown) {
			shownByKey.put(entry.evidence().chunkKey(), entry);
		}
		if (changed) {
			changed = false;
			announceNew(player);
		}
		hudLines = hud.get() ? buildHudLines(player) : List.of();
	}

	private @Nullable Shown toShown(ChunkEvidence evidence) {
		List<SignalResult> visible = new ArrayList<>();
		SignalResult strongest = null;
		for (SignalResult result : evidence.signals()) {
			if (!enabled.get(result.signal()).get() || !result.passes(minMinutes.get())) {
				continue;
			}
			visible.add(result);
			// Rengi en uzun süreyi gösteren iz belirler: ametist (saatler) kamıştan (dakikalar) daha güçlü bir kanıttır
			if (strongest == null || result.minutes() > strongest.minutes()) {
				strongest = result;
			}
		}
		return strongest == null ? null : new Shown(evidence, strongest.signal(), List.copyOf(visible), visible.size());
	}

	/** Chunk ve 8 komşusunda geçen farklı iz türü sayısı: bir base çevresinde birkaç ayrı iz birlikte görülür. */
	private static int areaSignals(Long2ObjectMap<Shown> candidates, ChunkEvidence evidence) {
		java.util.EnumSet<GrowthSignal> kinds = java.util.EnumSet.noneOf(GrowthSignal.class);
		for (int dz = -1; dz <= 1; dz++) {
			for (int dx = -1; dx <= 1; dx++) {
				Shown neighbour = candidates.get(ChunkPos.pack(evidence.chunkX() + dx, evidence.chunkZ() + dz));
				if (neighbour != null) {
					for (SignalResult result : neighbour.visible()) {
						kinds.add(result.signal());
					}
				}
			}
		}
		return kinds.size();
	}

	private void announceNew(LocalPlayer player) {
		Shown first = null;
		int count = 0;
		for (Shown entry : shown) {
			if (announced.add(entry.evidence().chunkKey())) {
				StringBuilder signals = new StringBuilder();
				for (SignalResult result : entry.visible()) {
					signals.append(signals.isEmpty() ? "" : ", ").append(result.signal().name()).append(' ').append(result.hits()).append('/').append(result.samples())
							.append(' ').append(result.minutes()).append(result.saturated() ? "+" : "").append(" dk");
				}
				com.emre.basefinder.BaseFinderClient.LOGGER.info("[Özel Chunk] {} {} {}: {}; çevrede {} farklı iz", entry.evidence().centerX(), entry.evidence().y(),
						entry.evidence().centerZ(), signals, entry.areaSignals());
				if (first == null) {
					first = entry;
				}
				count++;
			}
		}
		if (first == null || !notify.get()) {
			return;
		}
		String others = count > 1 ? " §7(+" + (count - 1) + ")" : "";
		Toasts.show(TITLE, first.main().label() + ": §e" + first.evidence().centerX() + " " + first.evidence().centerZ() + "§r · "
				+ duration(strongest(first)) + others, color(first.main()));
		player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F, 1.2F);
	}

	private static SignalResult strongest(Shown entry) {
		SignalResult best = entry.visible().getFirst();
		for (SignalResult result : entry.visible()) {
			if (result.minutes() > best.minutes()) {
				best = result;
			}
		}
		return best;
	}

	/** Bulunduğun chunk izliyse ayrıntısı, ardından en yakın izli chunk'lar. */
	private List<HudList.Line> buildHudLines(LocalPlayer player) {
		if (shown.isEmpty()) {
			return List.of();
		}
		List<HudList.Line> lines = new ArrayList<>();
		lines.add(new HudList.Line(Lang.f("Özel chunk: %d", shown.size()), 0xFFE5E7EB));
		Shown here = shownByKey.get(ChunkPos.pack(player.blockPosition()));
		if (here != null) {
			lines.add(new HudList.Line(Lang.t("Bu chunk:"), color(here.main())));
			for (SignalResult result : here.visible()) {
				String share = result.signal().fast() ? Lang.f("%d/%d yaşlanmış", result.hits(), result.samples())
						: Lang.f("%d/%d tam büyümüş", result.hits(), result.samples());
				lines.add(new HudList.Line(" " + result.signal().label() + ": " + share + " · " + duration(result), color(result.signal())));
			}
		}
		int listed = 0;
		for (Shown entry : shown) {
			if (entry == here) {
				continue;
			}
			if (++listed > MAX_NEAREST_LINES) {
				break;
			}
			ChunkEvidence evidence = entry.evidence();
			int distance = (int) Math.sqrt(horizontalDistanceSqr(evidence, player));
			String direction = Compass.name(Compass.yawTo(player.getX(), player.getZ(), evidence.centerX(), evidence.centerZ()));
			lines.add(new HudList.Line(entry.main().label() + " · " + duration(strongest(entry)) + " · " + distance + "m " + direction,
					color(entry.main())));
		}
		return lines;
	}

	/** Tahmini süre: "~6 dk", "~1 sa+"; üst sınıra dayandıysa "+" eklenir. */
	static String duration(SignalResult result) {
		int minutes = result.minutes();
		String text = minutes >= 60 ? Lang.f("~%d sa", minutes / 60) : Lang.f("~%d dk", minutes);
		return result.saturated() ? text + "+" : text;
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		if (shown.isEmpty()) {
			return;
		}
		Vec3 cameraPos = context.camera().position();
		int alpha = Math.round(opacity.get() * 2.55F);
		int drawnBlocks = 0;
		for (Shown entry : shown) {
			ChunkEvidence evidence = entry.evidence();
			if (!EspDraw.chunkInRange(evidence.chunkKey(), cameraPos, range.get())) {
				continue;
			}
			int rgb = color(entry.main()) & 0x00FFFFFF;
			drawOutline(evidence, rgb, alpha, cameraPos);
			if (blocks.get() && drawnBlocks < MAX_BLOCKS_PER_FRAME
					&& Math.abs(evidence.centerX() - cameraPos.x) < BLOCK_RANGE && Math.abs(evidence.centerZ() - cameraPos.z) < BLOCK_RANGE) {
				drawnBlocks += drawBlocks(entry, cameraPos, MAX_BLOCKS_PER_FRAME - drawnBlocks);
			}
		}
	}

	/** Chunk'ın sınırı izlerin hizasında düz bir çizgi; yanındaki izli chunk aynı hizadaysa ortak kenar atlanır. */
	private void drawOutline(ChunkEvidence evidence, int rgb, int alpha, Vec3 cameraPos) {
		double y = evidence.y() + LINE_LIFT;
		double x0 = evidence.chunkX() << 4;
		double z0 = evidence.chunkZ() << 4;
		double x1 = x0 + 16;
		double z1 = z0 + 16;
		int line = rgb | alpha << 24;
		if (!merges(evidence, 0, -1)) {
			edge(new Vec3(x0, y, z0), new Vec3(x1, y, z0), line, rgb, alpha, cameraPos);
		}
		if (!merges(evidence, 0, 1)) {
			edge(new Vec3(x0, y, z1), new Vec3(x1, y, z1), line, rgb, alpha, cameraPos);
		}
		if (!merges(evidence, -1, 0)) {
			edge(new Vec3(x0, y, z0), new Vec3(x0, y, z1), line, rgb, alpha, cameraPos);
		}
		if (!merges(evidence, 1, 0)) {
			edge(new Vec3(x1, y, z0), new Vec3(x1, y, z1), line, rgb, alpha, cameraPos);
		}
	}

	private boolean merges(ChunkEvidence evidence, int dx, int dz) {
		Shown neighbour = shownByKey.get(ChunkPos.pack(evidence.chunkX() + dx, evidence.chunkZ() + dz));
		return neighbour != null && Math.abs(neighbour.evidence().y() - evidence.y()) <= MERGE_HEIGHT;
	}

	private void edge(Vec3 start, Vec3 end, int line, int rgb, int alpha, Vec3 cameraPos) {
		EspDraw.highlightLine(start, end, line, LINE_WIDTH, cameraPos);
		if (!glow.get()) {
			return;
		}
		// Kenarın üstünde alttan üste karesel sönen kısa ışıltı (Home İşareti'yle aynı görünüm)
		double strip = GLOW_HEIGHT / GLOW_STRIPS;
		for (int i = 0; i < GLOW_STRIPS; i++) {
			float fade = 1.0F - i / (float) GLOW_STRIPS;
			int stripAlpha = Math.round(alpha * GLOW_STRENGTH * fade * fade);
			if (stripAlpha <= 0) {
				continue;
			}
			double bottom = start.y + i * strip;
			double top = bottom + strip;
			EspDraw.highlightQuad(new Vec3(start.x, bottom, start.z), new Vec3(end.x, bottom, end.z), new Vec3(end.x, top, end.z),
					new Vec3(start.x, top, start.z), rgb | stripAlpha << 24, cameraPos);
		}
	}

	/** İz veren bloklar ince, yumuşak kutularla (göz yorgunluğu ayarlarına uyar). */
	private int drawBlocks(Shown entry, Vec3 cameraPos, int budget) {
		int drawn = 0;
		for (SignalResult result : entry.visible()) {
			int color = color(result.signal());
			LongList positions = result.positions();
			for (int i = 0; i < positions.size(); i++) {
				if (EspDraw.box(new AABB(BlockPos.of(positions.getLong(i))), color, BLOCK_WIDTH, BLOCK_FILL_ALPHA, cameraPos) && ++drawn >= budget) {
					return drawn;
				}
			}
		}
		return drawn;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "specialchunks.list", Lang.t(TITLE), HUD_LEFT,
					graphics.guiHeight() / 2 + HUD_TOP_OFFSET, false);
		}
	}

	private static double horizontalDistanceSqr(ChunkEvidence evidence, LocalPlayer player) {
		double dx = evidence.centerX() - player.getX();
		double dz = evidence.centerZ() - player.getZ();
		return dx * dx + dz * dz;
	}
}
