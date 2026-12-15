package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.scan.NaturalChunkAnalyzer;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Doğal Chunk: client'a gelen her chunk'ı (görüş mesafesi kadar) {@link NaturalChunkAnalyzer} ile inceler ve yüzeyine
 * renkli bir kare çizer. Yeşil = doğal (koyulmuş, kazılmış, yıkılmış iz yok), kırmızı = değişmiş, sarı = zayıf iz,
 * gri = doğal yapı (köy, maden ocağı, zindan...). Elytra ile uçarken altındaki bölgenin el değmemiş mi yoksa
 * oyuncu izli mi olduğunu bir bakışta gösterir.
 *
 * Sınır: sunucu derin katmanı (DonutSMP'de Y 0 altı) maskeliyorsa oradaki kazılar görünmez; o katmandaki izler
 * "doğal" kararını bozamaz.
 */
public class NaturalChunksModule extends Module implements ChunkTracker.Listener {
	private static final String TITLE = "Doğal Chunk";
	private static final int RESCAN_INTERVAL_TICKS = 100;
	/** Köy çanından bu kadar chunk içi "yapı" sayılır (köyler çanın çevresine birkaç chunk yayılır). */
	private static final int VILLAGE_RADIUS = 4;
	private static final int LOG_INTERVAL_TICKS = 1200;
	private static final int MAX_DETAIL_LOGS = 20;
	private static final double INSET = 0.4;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP = 240;

	public enum Verdict {
		NATURAL("doğal", 0x22DD55),
		SUSPECT("zayıf iz", 0xFFD23C),
		TOUCHED("değişmiş", 0xFF3B3B),
		STRUCTURE("yapı", 0x9AA4B1),
		UNKNOWN("doğrulanamadı", 0x5A6270),
		WATER("deniz", 0x3B8BEB);

		final String label;
		final int rgb;

		Verdict(String label, int rgb) {
			this.label = label;
			this.rgb = rgb;
		}
	}

	private final IntSetting threshold = addSetting(new IntSetting("threshold", "Değişmiş saymak için iz puanı", 3, 1, 20, 1));
	private final BooleanSetting dig = addSetting(new BooleanSetting("dig", "Kazı izlerini de ara (oyulmuş boşluk, kuyu)", true));
	private final BooleanSetting showNatural = addSetting(new BooleanSetting("shownatural", "Doğal chunk'ları göster (yeşil)", true));
	private final BooleanSetting showTouched = addSetting(new BooleanSetting("showtouched", "Değişmiş chunk'ları göster (kırmızı)", true));
	private final BooleanSetting showSuspect = addSetting(new BooleanSetting("showsuspect", "Zayıf izli chunk'ları göster (sarı)", false));
	private final BooleanSetting showStructure = addSetting(new BooleanSetting("showstructure", "Doğal yapıları göster (gri)", false));
	private final BooleanSetting showDescents = addSetting(new BooleanSetting("showdescents", "Aşağı kazıları kutuyla işaretle", true));
	private final BooleanSetting strict = addSetting(new BooleanSetting("strict", "Sıkı filtre: yalnız doğrulanan chunk yeşil", true));
	private final BooleanSetting deepCheck = addSetting(new BooleanSetting("deepcheckv2", "Y 0 altı gizliyse yeşil gösterme", false));
	private final BooleanSetting showUnknown = addSetting(new BooleanSetting("showunknown", "Doğrulanamayanları göster (koyu gri)", false));
	private final IntSetting minRevealed = addSetting(new IntSetting("minrevealed", "Yeşil için en az görülen yer altı boşluğu (0 = kapalı)", 150, 0, 5000, 50));
	private final IntSetting opacity = addSetting(new IntSetting("opacity", "Renk yoğunluğu", 70, 10, 255, 5));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD satırı", true));
	private final BooleanSetting log = addSetting(new BooleanSetting("log", "Dakikalık özeti log'a yaz", true));
	private final BooleanSetting showWater = addSetting(new BooleanSetting("showwater", "Deniz / göl chunk'larını göster (mavi)", false));

	private final ChunkTracker tracker;
	private final ChunkScanQueue queue;
	private final Long2ObjectMap<NaturalChunkAnalyzer.Result> results = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectMap<Verdict> verdicts = new Long2ObjectOpenHashMap<>();
	/** Komşu kuralı uygulanmadan önceki karar. */
	private final Long2ObjectMap<Verdict> rawVerdicts = new Long2ObjectOpenHashMap<>();
	private final LongSet bells = new LongOpenHashSet();
	/**
	 * Chunk başına sunucunun blok güncellemesiyle açtığı yer altı hücreleri. DonutSMP yer altını chunk paketinde doldurur ve
	 * yalnızca oyuncunun görüş hattına giren boşlukları sonradan açar; açılmamış yer altı hakkında hiçbir şey bilinemez.
	 * Chunk boşalsa da tutulur (görülen gerçek bilgidir), boyut değişince silinir.
	 */
	private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap revealed = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
	private final LongSet loggedTouched = new LongOpenHashSet();
	private boolean verdictsDirty;
	private int scannedSettings = -1;
	private int ticksSinceLog;
	private int scannedThisMinute;
	private List<HudList.Line> hudLines = List.of();

	public NaturalChunksModule(ChunkTracker tracker) {
		super("naturalchunks", TITLE, "Görüş mesafesindeki chunk'ları inceler: hiç blok koyulmamış, kazılmamış, yıkılmamış doğal chunk'ları yeşil, oyuncu izli olanları kırmızı gösterir",
				Category.FINDER, NO_KEY);
		this.tracker = tracker;
		this.queue = new ChunkScanQueue(tracker, RESCAN_INTERVAL_TICKS).setMinChunksPerTick(1);
		tracker.addListener(this);
	}

	/** Testler için: chunk'ın son kararı (taranmadıysa null). */
	public Verdict verdict(long chunkKey) {
		return verdicts.get(chunkKey);
	}

	public Map<Verdict, Integer> counts() {
		Map<Verdict, Integer> counts = new EnumMap<>(Verdict.class);
		for (Verdict verdict : verdicts.values()) {
			counts.merge(verdict, 1, Integer::sum);
		}
		return counts;
	}

	public NaturalChunkAnalyzer.Result result(long chunkKey) {
		return results.get(chunkKey);
	}

	/** Kuyrukta bekleyen chunk kalmadı mı (testler için). */
	public it.unimi.dsi.fastutil.longs.LongSet loadedKeys() {
		return tracker.loadedKeys();
	}

	public boolean idle() {
		return !tracker.loadedKeys().isEmpty() && tracker.loadedKeys().longStream().allMatch(results::containsKey);
	}

	@Override
	protected void onEnable() {
		clear();
		queue.enqueueAll();
	}

	@Override
	protected void onDisable() {
		clear();
	}

	private void clear() {
		results.clear();
		rawVerdicts.clear();
		verdicts.clear();
		bells.clear();
		loggedTouched.clear();
		queue.clear();
		hudLines = List.of();
		scannedSettings = -1;
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled()) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		if (!isEnabled()) {
			return;
		}
		queue.enqueue(chunkKey);
		net.minecraft.core.BlockPos pos = ChunkTracker.lastChangedPos();
		Minecraft mc = Minecraft.getInstance();
		if (pos != null && mc.level != null && !com.emre.basefinder.scan.CavityScanner.isOpen(oldState) && com.emre.basefinder.scan.CavityScanner.isOpen(newState)
				&& pos.getY() < mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - 4) {
			revealed.addTo(chunkKey, 1);
		}
	}

	/** Testler için: chunk'ta görülen (açılan) yer altı hücresi. */
	public int revealed(long chunkKey) {
		return revealed.get(chunkKey);
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		results.remove(chunkKey);
		verdicts.remove(chunkKey);
		if (rawVerdicts.remove(chunkKey) == Verdict.TOUCHED) {
			verdictsDirty = true;
		}
		if (bells.remove(chunkKey)) {
			verdictsDirty = true;
		}
	}

	@Override
	public void onLevelChange() {
		clear();
		revealed.clear();
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		int settings = threshold.get() | (dig.get() ? 1 << 8 : 0) | (strict.get() ? 1 << 9 : 0) | (deepCheck.get() ? 1 << 10 : 0) | minRevealed.get() << 11;
		if (settings != scannedSettings) {
			boolean rescan = scannedSettings != -1 && (scannedSettings & 1 << 8) != (settings & 1 << 8);
			scannedSettings = settings;
			verdictsDirty = true;
			if (rescan) {
				results.clear();
				queue.clear();
				queue.enqueueAll();
			}
		}
		queue.tick((key, chunk) -> scan(mc, key, chunk));
		if (verdictsDirty) {
			verdictsDirty = false;
			for (Long2ObjectMap.Entry<NaturalChunkAnalyzer.Result> entry : results.long2ObjectEntrySet()) {
				rawVerdicts.put(entry.getLongKey(), decide(entry.getLongKey(), entry.getValue()));
			}
			for (long key : rawVerdicts.keySet()) {
				verdicts.put(key, withNeighbours(key, rawVerdicts.get(key)));
			}
		}
		updateHud();
		if (++ticksSinceLog >= LOG_INTERVAL_TICKS) {
			ticksSinceLog = 0;
			writeLog();
		}
	}

	private void scan(Minecraft mc, long key, LevelChunk chunk) {
		NaturalChunkAnalyzer.Result result = NaturalChunkAnalyzer.analyze(mc.level, chunk, dig.get());
		results.put(key, result);
		scannedThisMinute++;
		boolean bellChanged = result.bell() ? bells.add(key) : bells.remove(key);
		Verdict raw = decide(key, result);
		Verdict oldRaw = rawVerdicts.put(key, raw);
		if (bellChanged || (oldRaw == Verdict.TOUCHED) != (raw == Verdict.TOUCHED)) {
			// Köy çanı ya da değişmiş chunk geldi/gitti: çevresindeki chunk'ların kararı değişir
			verdictsDirty = true;
		}
		verdicts.put(key, withNeighbours(key, raw));
		Verdict verdict = verdicts.get(key);
		if (verdict == Verdict.TOUCHED && log.get() && loggedTouched.size() < MAX_DETAIL_LOGS && loggedTouched.add(key)) {
			ChunkPos pos = ChunkPos.unpack(key);
			BaseFinderClient.LOGGER.info("[Doğal Chunk] değişmiş {} {} (blok {} {}): güçlü {}, yapı {}, puan {}; {}", pos.x(), pos.z(),
					pos.getMiddleBlockX(), pos.getMiddleBlockZ(), result.strong(), result.built(), result.weakScore(), result.reasons());
		}
	}

	private String reason(long key, Verdict verdict, NaturalChunkAnalyzer.Result result) {
		return switch (verdict) {
			case STRUCTURE -> result.marker() ? "yapı: işaret bloğu" : result.mineshaft() ? "yapı: maden ocağı" : "yapı: köy yakını";
			case UNKNOWN -> result.upperMasked() ? "doğrulanamadı: üst katman dolu" : deepCheck.get() && result.lowerMasked() ? "doğrulanamadı: Y0 altı dolu"
					: "doğrulanamadı: yer altı görülmedi";
			case SUSPECT -> result.weakScore() > 0 ? "zayıf iz: puan" : strict.get() && !result.descents().isEmpty() ? "zayıf iz: kısa kazı" : "zayıf iz: kırmızı komşu";
			default -> verdict.label;
		};
	}

	private Verdict decide(long key, NaturalChunkAnalyzer.Result result) {
		if (result.strong() > 0 || result.dugDown()) {
			return Verdict.TOUCHED;
		}
		if (result.marker() || result.mineshaft() || nearBell(key)) {
			return Verdict.STRUCTURE;
		}
		int score = result.weakScore();
		if (score >= threshold.get()) {
			return Verdict.TOUCHED;
		}
		if (score > 0 || strict.get() && !result.descents().isEmpty()) {
			return Verdict.SUSPECT;
		}
		if (result.water()) {
			// Deniz/göl: altı görülemez, yüzeyi iz tutmaz; ne yeşil ne gri
			return Verdict.WATER;
		}
		if (strict.get() && (result.upperMasked() || deepCheck.get() && result.lowerMasked())) {
			return Verdict.UNKNOWN;
		}
		// Yer altı görülmediyse "kazılmamış" denemez: sunucu orayı doldurup gönderiyor
		if (strict.get() && revealed.get(key) < minRevealed.get()) {
			return Verdict.UNKNOWN;
		}
		return Verdict.NATURAL;
	}

	/** Sıkı filtre: değişmiş bir chunk'a komşu olan doğal chunk yeşil sayılmaz (kazı ve yapı yana taşar). */
	private Verdict withNeighbours(long key, Verdict raw) {
		if (raw != Verdict.NATURAL || !strict.get()) {
			return raw;
		}
		int cx = ChunkPos.getX(key);
		int cz = ChunkPos.getZ(key);
		for (int dz = -1; dz <= 1; dz++) {
			for (int dx = -1; dx <= 1; dx++) {
				if ((dx != 0 || dz != 0) && rawVerdicts.get(ChunkPos.pack(cx + dx, cz + dz)) == Verdict.TOUCHED) {
					return Verdict.SUSPECT;
				}
			}
		}
		return Verdict.NATURAL;
	}

	private boolean nearBell(long key) {
		if (bells.isEmpty()) {
			return false;
		}
		int cx = ChunkPos.getX(key);
		int cz = ChunkPos.getZ(key);
		for (long bell : bells) {
			if (Math.abs(ChunkPos.getX(bell) - cx) <= VILLAGE_RADIUS && Math.abs(ChunkPos.getZ(bell) - cz) <= VILLAGE_RADIUS) {
				return true;
			}
		}
		return false;
	}

	private boolean shown(Verdict verdict) {
		return switch (verdict) {
			case NATURAL -> showNatural.get();
			case TOUCHED -> showTouched.get();
			case SUSPECT -> showSuspect.get();
			case STRUCTURE -> showStructure.get();
			case UNKNOWN -> showUnknown.get();
			case WATER -> showWater.get();
		};
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		int alpha = opacity.get() << 24;
		for (Long2ObjectMap.Entry<Verdict> entry : verdicts.long2ObjectEntrySet()) {
			Verdict verdict = entry.getValue();
			if (!shown(verdict)) {
				continue;
			}
			NaturalChunkAnalyzer.Result result = results.get(entry.getLongKey());
			if (result == null) {
				continue;
			}
			long key = entry.getLongKey();
			double x0 = ChunkPos.getX(key) * 16 + INSET;
			double z0 = ChunkPos.getZ(key) * 16 + INSET;
			double x1 = x0 + 16 - 2 * INSET;
			double z1 = z0 + 16 - 2 * INSET;
			double y = result.surfaceY() + 0.05;
			EspDraw.highlightQuad(new Vec3(x0, y, z0), new Vec3(x1, y, z0), new Vec3(x1, y, z1), new Vec3(x0, y, z1), alpha | verdict.rgb, cameraPos);
			if (showDescents.get()) {
				for (com.emre.basefinder.scan.DescentScanner.Descent descent : result.descents()) {
					if (descent.skyMouth() || descent.depth() >= NaturalChunkAnalyzer.DEEP_DESCENT) {
						EspDraw.box(descent.box(), 0xFFFF3B3B, 2.0F, 0x30, cameraPos);
					}
				}
			}
		}
	}

	private void updateHud() {
		if (!hud.get()) {
			hudLines = List.of();
			return;
		}
		Map<Verdict, Integer> counts = counts();
		List<HudList.Line> lines = new ArrayList<>();
		for (Verdict verdict : Verdict.values()) {
			int count = counts.getOrDefault(verdict, 0);
			if (count > 0) {
				lines.add(new HudList.Line(Lang.t(verdict.label) + " " + count, 0xFF000000 | verdict.rgb));
			}
		}
		int loaded = tracker.loadedKeys().size();
		if (results.size() < loaded) {
			lines.add(new HudList.Line(Lang.t("taranıyor") + " " + results.size() + "/" + loaded, 0xFFB0B8C4));
		}
		hudLines = lines;
	}

	private void writeLog() {
		if (!log.get() || scannedThisMinute == 0) {
			scannedThisMinute = 0;
			loggedTouched.clear();
			return;
		}
		Map<Verdict, Integer> counts = counts();
		BaseFinderClient.LOGGER.info("[Doğal Chunk] son 1 dk: {} tarama; yüklü chunk'larda doğal {}, zayıf iz {}, değişmiş {}, yapı {}, doğrulanamadı {}",
				scannedThisMinute, counts.getOrDefault(Verdict.NATURAL, 0), counts.getOrDefault(Verdict.SUSPECT, 0),
				counts.getOrDefault(Verdict.TOUCHED, 0), counts.getOrDefault(Verdict.STRUCTURE, 0), counts.getOrDefault(Verdict.UNKNOWN, 0));
		// Gri / sarı chunk'lar neden öyle: filtre ayarı için
		Map<String, Integer> why = new java.util.TreeMap<>();
		for (Long2ObjectMap.Entry<Verdict> entry : verdicts.long2ObjectEntrySet()) {
			NaturalChunkAnalyzer.Result result = results.get(entry.getLongKey());
			if (result != null && entry.getValue() != Verdict.NATURAL && entry.getValue() != Verdict.TOUCHED) {
				why.merge(reason(entry.getLongKey(), entry.getValue(), result), 1, Integer::sum);
			}
		}
		BaseFinderClient.LOGGER.info("[Doğal Chunk] nedenler: {}", why);
		scannedThisMinute = 0;
		loggedTouched.clear();
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "naturalchunks.list", Lang.t(TITLE), HUD_LEFT, HUD_TOP, false);
		}
	}
}
