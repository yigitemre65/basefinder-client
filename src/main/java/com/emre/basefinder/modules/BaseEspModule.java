package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.baseesp.ClusterReport;
import com.emre.basefinder.baseesp.StorageClusters;
import com.emre.basefinder.baseesp.StorageScanner;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.Projector;
import com.emre.basefinder.render.SitePanel;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.scan.StorageMemory;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongList;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Base ESP: Base Finder'dan ayrı, yalnızca depolama kümelerine bakan modül. Varsayılan olarak Y 0'ın altındaki
 * sandık, fıçı, shulker, huni ve dağıtıcıları birbirine yakınlığa göre kümeler; her kümenin çevresine çerçeve,
 * sandıklarına dolgulu kutu çizer ve kümenin üstüne dünyaya asılı küçük bir kart koyar: mesafe, durum (Aktif /
 * Belirsiz, bkz. ClusterReport), puan ve "22 redstone, 21 sandık, 6 huni, 1 makine" özeti. Nişangahın üstündeki
 * kart büyür ve kenarı vurgulanır.
 *
 * Base Finder bütün yerleşim izlerini puanlar ve listeler; Base ESP ise yer altında saklanan depoyu doğrudan gösterir.
 * Kalıcı kayıt tutulmaz: chunk boşalınca küme de düşer. Görülmüş depolar ise sunucu onları yaklaşan oyuncudan
 * gizlese de oyuncu uzaklaşana kadar sayılmaya devam eder (bkz. StorageMemory).
 *
 * Hız: chunk taraması blok varlığı listesini okur (blok gezmez). Kümeler yalnızca bir chunk'ın sonucu değişince
 * yeniden kurulur; o zaman her küme için kutular, redstone sayımı ve özet bir kez hazırlanır. Her karede sadece
 * hazır kutular ve kartlar çizilir.
 */
public class BaseEspModule extends Module implements ChunkTracker.Listener {
	private static final int RESCAN_INTERVAL_TICKS = 100;
	private static final int REFRESH_INTERVAL_TICKS = 10;
	/** Durum (yakındaki oyuncu) bu aralıkla yeniden değerlendirilir. */
	private static final int ASSESS_INTERVAL_TICKS = 20;
	private static final int MAX_CONTAINER_BOXES = 400;
	private static final int COLOR_FRAME = 0xFFFACC15;
	private static final int CONTAINER_FILL_ALPHA = 0x60;
	private static final float FRAME_WIDTH = 2.5F;
	private static final float CONTAINER_WIDTH = 1.5F;
	/** Nişangah bir kümenin kartının iliştiği noktaya bu açıdan (8 derece) daha yakın bakıyorsa o kart vurgulanır. */
	private static final double FOCUS_COSINE = Math.cos(Math.toRadians(8.0));
	/** Haberi verilmiş kümenin köşesi yeni kümeye bu kadar yakınsa aynı küme sayılır (küme büyüyünce tekrar haber yok). */
	private static final double SAME_CLUSTER_DISTANCE = 8.0;

	/** Son yenilemede bulunan kümeler; testler okur. */
	private static List<StorageClusters.Cluster> lastClusters = List.of();

	private final IntSetting maxY = addSetting(new IntSetting("maxy", "En yüksek Y", 0, -64, 320, 8));
	private final IntSetting minBlocks = addSetting(new IntSetting("minblocks", "En az blok (sandık + huni)", 6, 2, 40, 1));
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 128, 32, 512, 32));
	private final BooleanSetting containerBoxes = addSetting(new BooleanSetting("boxes", "Sandık kutuları", true));
	private final BooleanSetting card = addSetting(new BooleanSetting("card", "Dünyada bilgi kartları", true));
	private final BooleanSetting notify = addSetting(new BooleanSetting("notify", "Yeni kümede haber ver", true));
	private final ColorSetting color = addSetting(new ColorSetting("color", "Çerçeve rengi", COLOR_FRAME));
	private final IntSetting maxCards = addSetting(new IntSetting("maxcards", "En fazla kart", 3, 1, 12, 1));
	/** Görülmüş depo hafızası (StorageMemory) bu mesafede silinir; Storage ESP ve Base Finder da aynı hafızayı kullanır. */
	private final IntSetting forgetDistance = addSetting(new IntSetting("forget", "Hafıza silme mesafesi",
			StorageMemory.DEFAULT_FORGET_DISTANCE, 32, 512, 16));

	private final ChunkScanQueue queue;
	private final Long2ObjectMap<List<StorageScanner.Entry>> byChunk = new Long2ObjectOpenHashMap<>();
	private List<ClusterView> views = List.of();
	/** Bu dünyada haberi verilmiş kümelerin sınırları. */
	private final List<AABB> announced = new ArrayList<>();
	private boolean changed;
	private int ticksSinceRefresh;
	private int ticksSinceAssess;
	private int scannedMaxY = Integer.MIN_VALUE;
	/** Bu karede çizilecek kartlar (en yakından uzağa) ve nişangahın üstündeki; tick'te hazırlanır. */
	private List<ClusterView> cardViews = List.of();
	private @Nullable ClusterView focused;
	private final float[] screen = new float[2];

	/**
	 * Bir kümenin çizime hazır hali. Küme değişmedikçe yeniden hesaplanmaz.
	 *
	 * @param boxes        sandık kutuları (her karede yeni AABB üretmemek için önceden)
	 * @param anchor       kartın iliştiği nokta: kümenin üst yüzünün ortası
	 * @param score        depolama + redstone puanı
	 */
	private record ClusterView(StorageClusters.Cluster cluster, List<AABB> boxes, Vec3 anchor, int score, String summary,
			int redstoneParts, ClusterReport.Assessment assessment) {
		ClusterView withAssessment(ClusterReport.Assessment updated) {
			return new ClusterView(cluster, boxes, anchor, score, summary, redstoneParts, updated);
		}
	}

	public BaseEspModule(ChunkTracker tracker) {
		super("baseesp", "Base ESP", "Y 0 altındaki sandık ve redstone kümelerini çerçeveler, üstlerinde durum kartı gösterir",
				Category.FINDER, InputConstants.UNKNOWN.getValue());
		this.queue = new ChunkScanQueue(tracker, RESCAN_INTERVAL_TICKS);
		tracker.addListener(this);
		StorageMemory.forgetDistance(forgetDistance::get);
	}

	/** Testler için: son yenilemede bulunan kümeler. */
	public static List<StorageClusters.Cluster> clusters() {
		return lastClusters;
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled()) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		// Sandık konunca, kırılınca ya da fırın yanınca/sönünce küme hemen güncellensin
		if (isEnabled() && (oldState.hasBlockEntity() || newState.hasBlockEntity())) {
			queue.enqueueUrgent(chunkKey);
		}
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		if (byChunk.remove(chunkKey) != null) {
			changed = true;
		}
	}

	@Override
	public void onLevelChange() {
		reset();
		announced.clear();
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
		byChunk.clear();
		queue.clear();
		views = List.of();
		cardViews = List.of();
		focused = null;
		lastClusters = List.of();
		changed = false;
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		// Y sınırı değişti: eski taramalar başka bir sınırla yapıldı, hepsi baştan
		if (maxY.get() != scannedMaxY) {
			scannedMaxY = maxY.get();
			byChunk.clear();
			changed = true;
			queue.enqueueAll();
		}
		queue.tick((key, chunk) -> {
			List<StorageScanner.Entry> entries = StorageScanner.scan(chunk, scannedMaxY);
			List<StorageScanner.Entry> previous = entries.isEmpty() ? byChunk.remove(key) : byChunk.put(key, entries);
			changed |= previous != null || !entries.isEmpty();
		});

		if (++ticksSinceRefresh >= REFRESH_INTERVAL_TICKS) {
			ticksSinceRefresh = 0;
			if (changed) {
				changed = false;
				List<StorageClusters.Cluster> clusters = StorageClusters.cluster(byChunk.values(), minBlocks.get());
				lastClusters = clusters;
				views = buildViews(clusters, mc.level, mc.player);
				announceNew(mc.player);
			}
		}
		if (++ticksSinceAssess >= ASSESS_INTERVAL_TICKS) {
			ticksSinceAssess = 0;
			List<ClusterView> assessed = new ArrayList<>(views.size());
			for (ClusterView view : views) {
				assessed.add(view.withAssessment(ClusterReport.assess(view.cluster(), mc.level, mc.player)));
			}
			views = assessed;
		}
		prepareCards(mc.player);
	}

	private static List<ClusterView> buildViews(List<StorageClusters.Cluster> clusters, ClientLevel level, LocalPlayer player) {
		List<ClusterView> built = new ArrayList<>(clusters.size());
		for (StorageClusters.Cluster cluster : clusters) {
			LongList containers = cluster.containers();
			List<AABB> boxes = new ArrayList<>(containers.size());
			for (int i = 0; i < containers.size(); i++) {
				boxes.add(new AABB(BlockPos.of(containers.getLong(i))));
			}
			AABB bounds = cluster.bounds();
			Vec3 anchor = new Vec3((bounds.minX + bounds.maxX) * 0.5, bounds.maxY + 0.5, (bounds.minZ + bounds.maxZ) * 0.5);
			int redstone = ClusterReport.countRedstoneParts(level, bounds);
			built.add(new ClusterView(cluster, List.copyOf(boxes), anchor, ClusterReport.score(cluster, redstone),
					ClusterReport.summary(cluster, redstone), redstone, ClusterReport.assess(cluster, level, player)));
		}
		return built;
	}

	/** Menzildeki en yakın kümeler ve nişangahın baktığı küme. */
	private void prepareCards(LocalPlayer player) {
		Vec3 eyes = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		List<ClusterView> inRange = new ArrayList<>();
		ClusterView best = null;
		double bestCosine = FOCUS_COSINE;
		for (ClusterView view : views) {
			if (!inRange(view.cluster(), eyes)) {
				continue;
			}
			inRange.add(view);
			Vec3 toAnchor = view.anchor().subtract(eyes);
			double distance = toAnchor.length();
			double cosine = distance < 1.0E-3 ? 0.0 : toAnchor.dot(look) / distance;
			if (cosine > bestCosine) {
				bestCosine = cosine;
				best = view;
			}
		}
		inRange.sort(Comparator.comparingDouble(view -> view.anchor().distanceToSqr(eyes)));
		cardViews = inRange.size() > maxCards.get() ? List.copyOf(inRange.subList(0, maxCards.get())) : inRange;
		focused = best;
	}

	private void announceNew(LocalPlayer player) {
		for (ClusterView view : views) {
			StorageClusters.Cluster cluster = view.cluster();
			boolean known = false;
			for (AABB box : announced) {
				known |= box.inflate(SAME_CLUSTER_DISTANCE).intersects(cluster.bounds());
			}
			if (known) {
				continue;
			}
			announced.add(cluster.bounds());
			if (notify.get()) {
				Toasts.show("Base ESP", view.summary() + "  Y " + Mth.floor(view.anchor().y) + "  "
						+ Math.round(view.anchor().distanceTo(player.position())) + "m", color.get());
			}
		}
	}

	private boolean inRange(StorageClusters.Cluster cluster, Vec3 origin) {
		double limit = range.get();
		return cluster.bounds().distanceToSqr(origin) <= limit * limit;
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		int drawn = 0;
		for (ClusterView view : views) {
			if (!inRange(view.cluster(), cameraPos)) {
				continue;
			}
			EspDraw.frame(view.cluster().bounds().inflate(0.5), color.get(), FRAME_WIDTH, cameraPos);
			if (!containerBoxes.get()) {
				continue;
			}
			for (AABB box : view.boxes()) {
				if (drawn >= MAX_CONTAINER_BOXES) {
					return;
				}
				if (EspDraw.box(box, color.get(), CONTAINER_WIDTH, CONTAINER_FILL_ALPHA, cameraPos)) {
					drawn++;
				}
			}
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!card.get() || cardViews.isEmpty()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		Vec3 cameraPos = Projector.cameraPos();
		// Uzaktan yakına: yakındaki kartlar uzaktakilerin üstüne binsin; nişangahtaki en son (en üstte)
		for (int i = cardViews.size() - 1; i >= 0; i--) {
			ClusterView view = cardViews.get(i);
			if (view != focused) {
				drawCard(graphics, font, view, cameraPos, false);
			}
		}
		if (focused != null && cardViews.contains(focused)) {
			drawCard(graphics, font, focused, cameraPos, true);
		}
	}

	private void drawCard(GuiGraphicsExtractor graphics, Font font, ClusterView view, Vec3 cameraPos, boolean highlighted) {
		if (!Projector.toScreen(view.anchor(), graphics.guiWidth(), graphics.guiHeight(), screen)) {
			return;
		}
		ClusterReport.Assessment assessment = view.assessment();
		SitePanel.FloatingCard floating = new SitePanel.FloatingCard("BASE ESP", Math.round(view.anchor().distanceTo(cameraPos)) + "m",
				assessment.condition().label(), assessment.condition().color(), Lang.count(view.score(), " puan"), view.summary(), assessment.evidence());
		SitePanel.drawFloating(graphics, font, floating, screen[0], screen[1], highlighted);
	}
}
