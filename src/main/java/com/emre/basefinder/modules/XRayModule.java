package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.CageModels;
import com.emre.basefinder.render.Compass;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.scan.BlockClassifier;
import com.emre.basefinder.scan.CavityScanner;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * X-Ray: dolu bloklar (taş, deepslate, toprak, tahta...) içi boş kafes olarak çizilir (bkz. CageModels). Arazi saydamlaşır,
 * havaya bakan yüzlerin çerçevesi kalır; mağara, tünel ve odalar tel kafes gibi görünür. Cevherler ve değerli bloklar
 * normal çizilir. İstenirse kazılmış gibi duran boşluklar ayrıca kutuyla işaretlenir (CavityScanner).
 *
 * Kafes chunk mesh derlenirken mixin'lerle uygulanır; bu metotlar derleme thread'lerinden çağrılır.
 * DonutSMP uzaktaki yer altını boşluksuz deepslate gönderiyor: boşluklar sunucunun gerçek blokları gönderdiği yerde görünür.
 */
public class XRayModule extends Module implements ChunkTracker.Listener {
	private static final int RESCAN_INTERVAL_TICKS = 600;
	private static final int HUD_INTERVAL_TICKS = 10;
	private static final int LOG_INTERVAL_TICKS = 1200;
	private static final int MAX_DRAWN = 1500;
	private static final int MAX_REMEMBERED = 50_000;
	private static final float LINE_WIDTH = 1.0F;
	private static final int FILL_ALPHA = 50;
	private static final int COLOR = 0xFF38BDF8;
	private static final int HUD_MARGIN = 4;
	private static final int HUD_TOP = 222;
	private static final int HUD_BOTTOM_CLEARANCE = 70;

	/** Kafes çizilmeyen (normal görünen) bloklar; chunk derleme thread'leri okur. */
	private static volatile Set<Block> visibleBlocks = Set.of();
	private static final Map<BlockState, Boolean> CAGE = new ConcurrentHashMap<>();
	private static volatile boolean active;
	private static volatile boolean hideSurface = true;

	private final BooleanSetting surface = addSetting(new BooleanSetting("hidesurface", "En üst yüzeyi gizle", true));
	private final BooleanSetting boxes = addSetting(new BooleanSetting("boxes", "Kazılmış yerleri kutuyla da işaretle", false));
	private final ChoiceSetting mode = addSetting(new ChoiceSetting("mode", "Gösterilen boşluklar", CavityScanner.MODE_DUG,
			"Kazılmış gibi", "Bütün boşluklar"));
	private final IntSetting top = addSetting(new IntSetting("top", "Üst sınır (Y)", 40, -48, 320, 8));
	private final IntSetting minSize = addSetting(new IntSetting("minsize", "En küçük boşluk (blok)", 8, 2, 64, 1));
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 96, 16, 256, 16));
	private final BooleanSetting tracer = addSetting(new BooleanSetting("tracer", "En yakına çizgi", false));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD satırı", true));
	private final BooleanSetting log = addSetting(new BooleanSetting("log", "Dakikalık özeti log'a yaz", true));
	private final ColorSetting color = addSetting(new ColorSetting("color", "Renk", COLOR));

	private final ChunkTracker tracker;
	private final ChunkScanQueue queue;
	private final Long2ObjectMap<List<CavityScanner.Group>> groups = new Long2ObjectOpenHashMap<>();
	private final LongSet seen = new LongOpenHashSet();
	private int scannedSettings = -1;
	private @Nullable AABB nearest;
	private List<HudList.Line> hudLines = List.of();
	private int ticksSinceHud;
	private int ticksSinceLog;
	// Dakikalık özet: sunucunun boşlukları hangi mesafede gönderdiğini ölçmek için
	private int newGroups;
	private double newFarthest;
	private double newNearest = Double.MAX_VALUE;
	private int opened;
	private double openedFarthest;
	private int closed;

	public XRayModule(ChunkTracker tracker) {
		super("xray", "X-Ray", "X-Ray: taş, deepslate gibi dolu blokları içi boş kafes olarak çizer; mağara ve kazılmış yerler tel kafes gibi görünür", Category.RENDER, InputConstants.KEY_X);
		this.tracker = tracker;
		this.queue = new ChunkScanQueue(tracker, RESCAN_INTERVAL_TICKS);
		tracker.addListener(this);
	}

	public static boolean isActive() {
		return active;
	}

	public static boolean hideSurface() {
		return hideSurface;
	}

	/** X-Ray açıkken bu blok kafes olarak mı çizilir: dolu, opak küp ve korunan bloklardan değil. */
	public static boolean isCage(BlockState state) {
		return active && CAGE.computeIfAbsent(state, s -> s.isSolidRender() && !visibleBlocks.contains(s.getBlock()));
	}

	/** Mesh derleyicisinin istediği model: dolu blokta kafes, cevher ve değerli blokta bütün yüzleri açık hali, diğerlerinde orijinali. */
	public static BlockStateModel model(BlockState state, BlockStateModel original) {
		if (active && state.is(Blocks.BEDROCK)) {
			return CageModels.empty(original);
		}
		if (isCage(state)) {
			return CageModels.cage(original);
		}
		return active && visibleBlocks.contains(state.getBlock()) ? CageModels.exposed(original) : original;
	}

	private static Set<Block> buildVisibleBlocks() {
		Set<Block> blocks = new ReferenceOpenHashSet<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			if (BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("_ore") || BlockClassifier.isInteresting(block.defaultBlockState())) {
				blocks.add(block);
			}
		}
		blocks.add(Blocks.ANCIENT_DEBRIS);
		return blocks;
	}

	/** Chunk mesh'leri önbelleklenir; değişikliğin görünmesi için hepsi yeniden derlenmeli (F3+A ile aynı). */
	private static void rebuildChunks() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			mc.levelExtractor.allChanged();
		}
	}

	/** Bulunan bütün gruplar (test için). */
	public List<CavityScanner.Group> all() {
		return groups.values().stream().flatMap(List::stream).toList();
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled() && boxes.get()) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		if (!isEnabled()) {
			return;
		}
		boolean wasOpen = CavityScanner.isOpen(oldState);
		if (wasOpen == CavityScanner.isOpen(newState)) {
			return;
		}
		BlockPos pos = ChunkTracker.lastChangedPos();
		if (pos == null || pos.getY() >= top.get()) {
			return;
		}
		if (boxes.get()) {
			queue.enqueueUrgent(chunkKey);
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (wasOpen) {
			closed++;
		} else {
			opened++;
			if (player != null) {
				openedFarthest = Math.max(openedFarthest, Math.sqrt(player.distanceToSqr(Vec3.atCenterOf(pos))));
			}
		}
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		groups.remove(chunkKey);
	}

	@Override
	public void onLevelChange() {
		clear();
	}

	@Override
	protected void onEnable() {
		visibleBlocks = buildVisibleBlocks();
		CAGE.clear();
		hideSurface = surface.get();
		CageModels.clear();
		active = true;
		rebuildChunks();
		scannedSettings = -1;
	}

	@Override
	protected void onDisable() {
		active = false;
		rebuildChunks();
		clear();
	}

	private void clear() {
		groups.clear();
		seen.clear();
		queue.clear();
		nearest = null;
		hudLines = List.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (mc.level == null || player == null) {
			return;
		}
		if (hideSurface != surface.get()) {
			hideSurface = surface.get();
			rebuildChunks();
		}
		if (!boxes.get()) {
			if (scannedSettings != -1) {
				scannedSettings = -1;
				groups.clear();
				queue.clear();
				nearest = null;
				hudLines = List.of();
			}
			if (++ticksSinceLog >= LOG_INTERVAL_TICKS) {
				ticksSinceLog = 0;
				writeLog();
			}
			return;
		}
		int settings = mode.get() | top.get() << 4 ^ minSize.get() << 20;
		if (settings != scannedSettings) {
			scannedSettings = settings;
			groups.clear();
			queue.enqueueAll();
		}
		queue.tick((key, chunk) -> {
			List<CavityScanner.Group> found = CavityScanner.scan(mc.level, chunk, mode.get(), top.get(), minSize.get());
			if (found.isEmpty()) {
				groups.remove(key);
				return;
			}
			groups.put(key, found);
			for (CavityScanner.Group group : found) {
				if (seen.size() < MAX_REMEMBERED && seen.add(CavityScanner.key(group))) {
					double distance = Math.sqrt(group.bounds().distanceToSqr(player.position()));
					newGroups++;
					newFarthest = Math.max(newFarthest, distance);
					newNearest = Math.min(newNearest, distance);
				}
			}
		});

		if (++ticksSinceHud >= HUD_INTERVAL_TICKS) {
			ticksSinceHud = 0;
			refreshNearest(player);
		}
		if (++ticksSinceLog >= LOG_INTERVAL_TICKS) {
			ticksSinceLog = 0;
			writeLog();
		}
	}

	private void writeLog() {
		if (log.get()) {
			int total = groups.values().stream().mapToInt(List::size).sum();
			BaseFinderClient.LOGGER.info(String.format(Locale.ROOT,
					"[X-Ray] son 1 dk: %d yeni boşluk (en yakın %s, en uzak %.0f m); Y<%d açılan blok %d (en uzak %.0f m), kapanan %d; yüklü chunk'larda %d boşluk",
					newGroups, newGroups == 0 ? "-" : String.format(Locale.ROOT, "%.0f m", newNearest), newFarthest, top.get(),
					opened, openedFarthest, closed, total));
		}
		newGroups = 0;
		newFarthest = 0;
		newNearest = Double.MAX_VALUE;
		opened = 0;
		openedFarthest = 0;
		closed = 0;
	}

	private void refreshNearest(LocalPlayer player) {
		Vec3 origin = player.position();
		double maxDistanceSqr = (double) range.get() * range.get();
		AABB best = null;
		double bestDistance = maxDistanceSqr;
		int inRange = 0;
		for (List<CavityScanner.Group> list : groups.values()) {
			for (CavityScanner.Group group : list) {
				double distance = group.bounds().distanceToSqr(origin);
				if (distance <= maxDistanceSqr) {
					inRange++;
					if (distance < bestDistance) {
						bestDistance = distance;
						best = group.bounds();
					}
				}
			}
		}
		nearest = best;
		if (!hud.get() || best == null) {
			hudLines = List.of();
			return;
		}
		Vec3 center = best.getCenter();
		float yaw = Compass.yawTo(origin.x, origin.z, center.x, center.z);
		hudLines = List.of(new HudList.Line(Lang.t("Boşluk: ") + inRange + Lang.t(" adet, en yakın ") + Math.round(Math.sqrt(bestDistance))
				+ "m Y" + (int) best.minY + " " + Compass.name(yaw) + " " + Compass.arrow(yaw, player.getYRot()), color.get()));
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		double maxDistance = range.get();
		double maxDistanceSqr = maxDistance * maxDistance;
		int drawn = 0;
		for (Long2ObjectMap.Entry<List<CavityScanner.Group>> entry : groups.long2ObjectEntrySet()) {
			if (!EspDraw.chunkInRange(entry.getLongKey(), cameraPos, maxDistance)) {
				continue;
			}
			for (CavityScanner.Group group : entry.getValue()) {
				if (group.bounds().distanceToSqr(cameraPos) > maxDistanceSqr) {
					continue;
				}
				for (AABB box : group.boxes()) {
					if (EspDraw.box(box, color.get(), LINE_WIDTH, FILL_ALPHA, cameraPos) && ++drawn >= MAX_DRAWN) {
						return;
					}
				}
			}
		}
		if (tracer.get() && nearest != null) {
			EspDraw.tracer(EspDraw.tracerStart(context.camera()), nearest.getCenter(), color.get(), 1.0F, cameraPos);
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			int top = Math.min(HUD_TOP, graphics.guiHeight() - HUD_BOTTOM_CLEARANCE);
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "xray.list", Lang.t("X-Ray"), HUD_MARGIN, top, false);
		}
	}
}
