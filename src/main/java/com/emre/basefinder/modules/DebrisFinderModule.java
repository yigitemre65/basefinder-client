package com.emre.basefinder.modules;

import com.emre.basefinder.debris.DebrisLanes;
import com.emre.basefinder.debris.DebrisScanner;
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
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Antik kalıntı bulucu. Diğer client'lardaki bulucular (Meteor, Wurst X-Ray, Nether Compass) da yalnızca sunucunun
 * gönderdiği blokları görür; blok gizleyen sunucuda gömülü kalıntıyı uzaktan bulan dürüst bir yol yoktur. Bu modül
 * o yüzden işi iki yandan tutar:
 *
 * - Yakalama: sunucunun gönderdiği her kalıntı anında işaretlenir. Kazarken açığa çıkan kalıntı blok güncellemesiyle
 *   gelir; periyodik tarama beklenmez, chunk hemen yeniden taranır ve haber verilir. Bulunanlar oturum boyunca
 *   hatırlanır: chunk görüş mesafesinden çıksa da kutusu kalır, kazılınca silinir.
 * - Yönlendirme: kalıntının en yoğun olduğu kat (bkz. {@link DebrisLanes}) ve tünellerin arası. Şeritler,
 *   sunucunun her tünelin iki yanında açığa çıkardığı bantları boşluksuz yan yana dizer: aynı blok iki kez
 *   görülmez, arada da görülmemiş blok kalmaz.
 *
 * Kalıntı sadece Nether'da üretildiği için modül başka boyutta tarama yapmaz.
 */
public class DebrisFinderModule extends Module implements ChunkTracker.Listener {
	private static final String TITLE = "Kalıntı Bulucu";
	private static final int RESCAN_INTERVAL_TICKS = 60;
	private static final int REFRESH_INTERVAL_TICKS = 10;
	/** İki "bulundu" bildirimi arasındaki en kısa süre: yeni chunk'lar yüklenirken sohbet dolmasın. */
	private static final int ANNOUNCE_COOLDOWN_TICKS = 60;
	private static final int MAX_BLOCKS_PER_FRAME = 300;
	/** Hafıza bu kadar kalıntıyı geçerse en eski chunk'lar değil hepsi silinir: uzun oturumda sınırsız büyümesin. */
	private static final int MAX_REMEMBERED = 20_000;
	/** Kaybolan kalıntı oyuncuya bu kadar yakınsa (blok) onun kazdığı sayılır. */
	private static final double MINED_DISTANCE = 7.0;
	private static final int COLOR_BLOCK = 0xFF4ADE80;
	private static final int COLOR_LANE = 0xFF7DD3FC;
	private static final int COLOR_TITLE = 0xFFFFFFFF;
	private static final int COLOR_HINT = 0xFFB8B8C8;
	private static final int COLOR_GOOD = 0xFF86EFAC;
	private static final int COLOR_OKAY = 0xFFFDE047;
	private static final int COLOR_BAD = 0xFFFCA5A5;
	private static final float BLOCK_LINE_WIDTH = 2.0F;
	private static final int BLOCK_FILL_ALPHA = 0x40;
	private static final float TRACER_WIDTH = 1.5F;
	private static final float LANE_WIDTH = 1.5F;
	/** Şeritler oyuncunun her iki yanında bu kadar, önünde ve arkasında bu uzunlukta çizilir. */
	private static final int LANES_EACH_SIDE = 2;
	private static final double LANE_HALF_LENGTH = 24.0;
	/** Şerit yönü yürünen eksenden seçilir; yavaş sönen ortalama kısa bir yan adımda yönü değiştirmez. */
	private static final double AXIS_DECAY = 0.97;
	private static final int HUD_LEFT = 4;
	/** Base Finder listesinin (sol üst) altından başlar. */
	private static final int HUD_TOP = 92;
	private static final long NO_BLOCK = Long.MIN_VALUE;

	/** Hatırlanan kalıntı sayısı ve bu oturumda kazılanlar; HUD ve testler okur. */
	private static int knownCount;
	private static int minedCount;

	private final BooleanSetting blocks = addSetting(new BooleanSetting("blocks", "Kalıntı kutuları", true));
	private final BooleanSetting tracer = addSetting(new BooleanSetting("tracer", "En yakın kalıntıya çizgi", true));
	private final BooleanSetting notify = addSetting(new BooleanSetting("notify", "Kalıntı bulununca haber ver", true));
	private final BooleanSetting lanes = addSetting(new BooleanSetting("lanes", "Kazı şeritleri", true));
	private final IntSetting revealRadius = addSetting(new IntSetting("reveal", "Sunucunun açığa çıkarma yarıçapı", 2, 1, 4, 1));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD paneli", true));
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 128, 32, 512, 32));
	private final ColorSetting blockColor = addSetting(new ColorSetting("blockcolor", "Kalıntı rengi", COLOR_BLOCK));
	private final ColorSetting laneColor = addSetting(new ColorSetting("lanecolor", "Şerit rengi", COLOR_LANE));

	private final ChunkScanQueue queue;
	/** Chunk başına hatırlanan kalıntılar; chunk unload olunca silinmez (hafıza), yalnızca yeniden taranınca güncellenir. */
	private final Long2ObjectMap<LongList> blocksByChunk = new Long2ObjectOpenHashMap<>();
	/** Haberi verilmiş kalıntılar: aynı blok her taramada yeniden duyurulmasın. */
	private final LongSet announced = new LongOpenHashSet();

	private boolean inNether;
	private int ticksSinceRefresh;
	private int announceCooldown;
	private long nearestBlock = NO_BLOCK;
	private List<HudList.Line> hudLines = List.of();
	/** Son tick'lerde X ve Z ekseninde yürünen yolun sönen ortalaması; şeritler hangisi büyükse ona paralel. */
	private double travelX;
	private double travelZ;
	private double lastX = Double.NaN;
	private double lastZ;

	public DebrisFinderModule(ChunkTracker tracker) {
		super("debrisfinder", "Kalıntı Bulucu", "Nether'da sunucunun gönderdiği her kalıntıyı yakalar, en verimli kat ve tünel aralığını gösterir",
				Category.FINDER, InputConstants.KEY_K);
		this.queue = new ChunkScanQueue(tracker, RESCAN_INTERVAL_TICKS);
		tracker.addListener(this);
	}

	public static int knownCount() {
		return knownCount;
	}

	public static int minedCount() {
		return minedCount;
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled() && inNether) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		// Kazarken açığa çıkan kalıntıyı sunucu blok güncellemesiyle gönderir: periyodik taramayı bekleme
		if (isEnabled() && inNether && (oldState.is(Blocks.ANCIENT_DEBRIS) || newState.is(Blocks.ANCIENT_DEBRIS))) {
			queue.enqueueUrgent(chunkKey);
		}
	}

	@Override
	public void onLevelChange() {
		forget();
		// Boyut bir sonraki tick'te yeniden belirlenir ve Nether'daysa tarama baştan başlar
		inNether = false;
	}

	@Override
	protected void onDisable() {
		forget();
		inNether = false;
	}

	private void forget() {
		blocksByChunk.clear();
		announced.clear();
		queue.clear();
		knownCount = 0;
		nearestBlock = NO_BLOCK;
		hudLines = List.of();
		lastX = Double.NaN;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (mc.level == null || player == null) {
			return;
		}
		boolean nether = mc.level.dimension() == Level.NETHER;
		if (nether != inNether) {
			inNether = nether;
			forget();
			if (nether) {
				queue.enqueueAll();
			}
		}
		if (!inNether) {
			hudLines = hud.get() ? List.of(new HudList.Line(Lang.t("Antik Kalıntı"), COLOR_TITLE), new HudList.Line(Lang.t("Sadece Nether"), COLOR_HINT)) : List.of();
			return;
		}
		trackTravel(player);

		Vec3 origin = player.position();
		queue.tick((key, chunk) -> {
			LongList found = DebrisScanner.scan(chunk);
			LongList previous = found.isEmpty() ? blocksByChunk.remove(key) : blocksByChunk.put(key, found);
			countMined(previous, found, origin);
		});

		if (announceCooldown > 0) {
			announceCooldown--;
		}
		if (++ticksSinceRefresh >= REFRESH_INTERVAL_TICKS) {
			ticksSinceRefresh = 0;
			refresh(player);
		}
	}

	/** Önceki taramada olup şimdi olmayan, oyuncunun dibindeki kalıntılar kazılmış sayılır. */
	private static void countMined(LongList previous, LongList current, Vec3 origin) {
		if (previous == null) {
			return;
		}
		for (int i = 0; i < previous.size(); i++) {
			long block = previous.getLong(i);
			if (!current.contains(block) && center(block).distanceTo(origin) <= MINED_DISTANCE) {
				minedCount++;
			}
		}
	}

	private void trackTravel(LocalPlayer player) {
		if (!Double.isNaN(lastX)) {
			travelX = travelX * AXIS_DECAY + Math.abs(player.getX() - lastX);
			travelZ = travelZ * AXIS_DECAY + Math.abs(player.getZ() - lastZ);
		}
		lastX = player.getX();
		lastZ = player.getZ();
	}

	/** Şeritler X eksenine mi paralel (doğu-batı tüneli)? Oyuncu en çok hangi eksende yürüdüyse o; yürümediyse bakış yönü. */
	private boolean lanesAlongX(LocalPlayer player) {
		if (travelX + travelZ > 0.5) {
			return travelX >= travelZ;
		}
		Vec3 look = player.getLookAngle();
		return Math.abs(look.x) >= Math.abs(look.z);
	}

	/** Sayaçları, en yakın kalıntıyı ve HUD satırlarını yeniler; yeni görülen kalıntıyı haber verir. */
	private void refresh(LocalPlayer player) {
		Vec3 origin = player.position();
		int total = 0;
		int newBlocks = 0;
		long nearest = NO_BLOCK;
		double nearestDistance = Double.MAX_VALUE;
		long nearestNew = NO_BLOCK;
		double nearestNewDistance = Double.MAX_VALUE;
		// Bekleme süresindeyken bloklar "duyuruldu" sayılmaz: süre dolunca hâlâ yeniyse haber verilir
		boolean mayAnnounce = notify.get() && announceCooldown == 0;
		for (LongList chunkBlocks : blocksByChunk.values()) {
			for (int i = 0; i < chunkBlocks.size(); i++) {
				long block = chunkBlocks.getLong(i);
				double distance = center(block).distanceToSqr(origin);
				total++;
				if (distance < nearestDistance) {
					nearestDistance = distance;
					nearest = block;
				}
				if (mayAnnounce && announced.add(block)) {
					newBlocks++;
					if (distance < nearestNewDistance) {
						nearestNewDistance = distance;
						nearestNew = block;
					}
				}
			}
		}
		if (total > MAX_REMEMBERED) {
			blocksByChunk.clear();
			total = 0;
			nearest = NO_BLOCK;
		}
		knownCount = total;
		nearestBlock = nearest;
		if (newBlocks > 0) {
			announce(player, nearestNew, newBlocks);
		}
		hudLines = hud.get() ? buildHudLines(player) : List.of();
	}

	private void announce(LocalPlayer player, long block, int newBlocks) {
		announceCooldown = ANNOUNCE_COOLDOWN_TICKS;
		String others = newBlocks > 1 ? " §7+" + (newBlocks - 1) : "";
		Toasts.show(TITLE, Lang.t("Kalıntı: §e") + BlockPos.getX(block) + " " + BlockPos.getY(block) + " " + BlockPos.getZ(block) + others,
				blockColor.get());
		player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.0F);
	}

	private List<HudList.Line> buildHudLines(LocalPlayer player) {
		List<HudList.Line> lines = new ArrayList<>(5);
		lines.add(new HudList.Line(Lang.t("Antik Kalıntı"), COLOR_TITLE));
		lines.add(new HudList.Line(Lang.f("Görünen %d · kazılan %d", knownCount, minedCount), blockColor.get()));
		if (nearestBlock != NO_BLOCK) {
			Vec3 target = center(nearestBlock);
			float yaw = Compass.yawTo(player.getX(), player.getZ(), target.x, target.z);
			lines.add(new HudList.Line(Lang.t("En yakın: ") + Compass.arrow(yaw, player.getYRot()) + " " + Math.round(target.distanceTo(player.position()))
					+ "m §7" + BlockPos.getX(nearestBlock) + " " + BlockPos.getY(nearestBlock) + " " + BlockPos.getZ(nearestBlock), blockColor.get()));
		}
		int y = player.getBlockY();
		switch (DebrisLanes.yieldLevel(y)) {
			case 2 -> lines.add(new HudList.Line(Lang.f("Y %d · en verimli kat", y), COLOR_GOOD));
			case 1 -> lines.add(new HudList.Line(Lang.f("Y %d · iyi, en iyisi Y %d", y, DebrisLanes.BEST_Y), COLOR_OKAY));
			default -> lines.add(new HudList.Line(Lang.f("Y %d · az kalıntı, Y %d'e in", y, DebrisLanes.BEST_Y), COLOR_BAD));
		}
		int spacing = DebrisLanes.spacing(revealRadius.get());
		lines.add(new HudList.Line(Lang.f("Tüneller arası %d blok bırak", spacing - 1), COLOR_HINT));
		return lines;
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		if (!inNether) {
			return;
		}
		Camera camera = context.camera();
		if (lanes.get()) {
			drawLanes(camera);
		}
		if (blocks.get()) {
			drawBlocks(camera);
		}
	}

	/**
	 * Oyuncunun durduğu katın tabanında, tünel yönüne paralel çizgiler: her biri bir tünelin ortası. Yalnızca büyük
	 * damarların katında (Y 8-24) çizilir; yukarıda kazı önerisi anlamsızdır.
	 */
	private void drawLanes(Camera camera) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || DebrisLanes.yieldLevel(player.getBlockY()) == 0) {
			return;
		}
		Vec3 cameraPos = camera.position();
		int spacing = DebrisLanes.spacing(revealRadius.get());
		boolean alongX = lanesAlongX(player);
		double floor = player.getBlockY() + 0.02;
		double along = alongX ? player.getX() : player.getZ();
		int nearest = DebrisLanes.nearestLane(alongX ? player.getZ() : player.getX(), spacing);
		int color = laneColor.get();
		for (int i = -LANES_EACH_SIDE; i <= LANES_EACH_SIDE; i++) {
			double lane = nearest + i * spacing + 0.5;
			Vec3 start = alongX ? new Vec3(along - LANE_HALF_LENGTH, floor, lane) : new Vec3(lane, floor, along - LANE_HALF_LENGTH);
			Vec3 end = alongX ? new Vec3(along + LANE_HALF_LENGTH, floor, lane) : new Vec3(lane, floor, along + LANE_HALF_LENGTH);
			// Oyuncunun içinde durduğu şerit tam renkli, yandakiler soluk: hangisinin "benim tünelim" olduğu belli olsun
			EspDraw.line(start, end, i == 0 ? color : color & 0x00FFFFFF | 0x80000000, LANE_WIDTH, cameraPos);
		}
	}

	private void drawBlocks(Camera camera) {
		Vec3 cameraPos = camera.position();
		if (tracer.get() && nearestBlock != NO_BLOCK) {
			EspDraw.tracer(EspDraw.tracerStart(camera), center(nearestBlock), blockColor.get(), TRACER_WIDTH, cameraPos);
		}
		double maxDistanceSqr = (double) range.get() * range.get();
		int drawn = 0;
		for (Long2ObjectMap.Entry<LongList> entry : blocksByChunk.long2ObjectEntrySet()) {
			if (!EspDraw.chunkInRange(entry.getLongKey(), cameraPos, range.get())) {
				continue;
			}
			LongList chunkBlocks = entry.getValue();
			for (int i = 0; i < chunkBlocks.size(); i++) {
				AABB box = new AABB(BlockPos.of(chunkBlocks.getLong(i)));
				if (box.distanceToSqr(cameraPos) > maxDistanceSqr) {
					continue;
				}
				if (EspDraw.box(box, blockColor.get(), BLOCK_LINE_WIDTH, BLOCK_FILL_ALPHA, cameraPos) && ++drawn >= MAX_BLOCKS_PER_FRAME) {
					return;
				}
			}
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "debris.list", Lang.t(TITLE), HUD_LEFT, HUD_TOP, false);
		}
	}

	private static Vec3 center(long block) {
		return new Vec3(BlockPos.getX(block) + 0.5, BlockPos.getY(block) + 0.5, BlockPos.getZ(block) + 0.5);
	}
}
