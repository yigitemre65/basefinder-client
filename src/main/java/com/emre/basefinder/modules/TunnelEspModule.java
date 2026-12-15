package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.render.Compass;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.scan.TunnelScanner;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Aşağı doğru kazılmış kuyuları duvar arkasından işaretler (bkz. TunnelScanner): gizli base'lere çoğu zaman sandıklar değil,
 * onlara inen kuyu ele verir. Sandıkları gizleyen sunucularda bile kuyunun kendisi (boşluk) gizlenemez.
 */
public class TunnelEspModule extends Module implements ChunkTracker.Listener {
	/** Kuyular kendiliğinden değişmez; değişen chunk blok güncellemesiyle zaten yeniden taranır. */
	private static final int RESCAN_INTERVAL_TICKS = 600;
	private static final int HUD_INTERVAL_TICKS = 10;
	/** Bir karede çizilen en fazla parça: maden ağı gibi yoğun yerlerde çizim yükü sınırsız büyümesin. */
	private static final int MAX_DRAWN = 300;
	private static final float LINE_WIDTH = 1.5F;
	private static final int COLOR = 0xFF5EEAD4;
	private static final int HUD_MARGIN = 4;
	/** Sol kenarda, Base Finder listesinin altı. */
	private static final int HUD_TOP = 208;
	/** Ekranın altında hotbar ve sohbet için bırakılan pay. */
	private static final int HUD_BOTTOM_CLEARANCE = 70;

	private final IntSetting minLength = addSetting(new IntSetting("minlength", "En kısa kuyu (blok)", 8, 4, 24, 2));
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 128, 32, 256, 32));
	private final BooleanSetting tracer = addSetting(new BooleanSetting("tracer", "En yakına çizgi", false));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD satırı", true));
	private final ColorSetting color = addSetting(new ColorSetting("color", "Renk", COLOR));

	private final ChunkTracker tracker;
	private final ChunkScanQueue queue;
	private final Long2ObjectMap<List<AABB>> tunnels = new Long2ObjectOpenHashMap<>();
	private int scannedLength;
	private @Nullable AABB nearest;
	private List<HudList.Line> hudLines = List.of();
	private int ticksSinceHud;

	public TunnelEspModule(ChunkTracker tracker) {
		super("tunnelesp", "Tünel ESP", "Aşağı doğru kazılmış dar kuyuları duvar arkasından işaretler",
				Category.FINDER, InputConstants.UNKNOWN.getValue());
		this.tracker = tracker;
		this.queue = new ChunkScanQueue(tracker, RESCAN_INTERVAL_TICKS);
		tracker.addListener(this);
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled()) {
			queue.enqueue(chunkKey);
			// Kenardaki kuyunun duvarı komşu chunk'tadır: o yüklenince sonucu değişir; periyodik tarama değişmeyen chunk'a dönmez
			int x = ChunkPos.getX(chunkKey);
			int z = ChunkPos.getZ(chunkKey);
			for (long neighbour : new long[] {ChunkPos.pack(x + 1, z), ChunkPos.pack(x - 1, z),
					ChunkPos.pack(x, z + 1), ChunkPos.pack(x, z - 1)}) {
				if (tracker.isLoaded(neighbour)) {
					queue.enqueue(neighbour);
				}
			}
		}
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		// Kuyuyu sadece bir bloğun dolu/boş hali değiştirir (kazma, doldurma); ışık ya da durum değişimleri değil
		if (isEnabled() && oldState.isAir() != newState.isAir()) {
			queue.enqueueUrgent(chunkKey);
		}
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		tunnels.remove(chunkKey);
	}

	@Override
	public void onLevelChange() {
		clear();
	}

	@Override
	protected void onEnable() {
		queue.enqueueAll();
	}

	@Override
	protected void onDisable() {
		clear();
	}

	private void clear() {
		tunnels.clear();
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
		// Ayar değişti: eski sonuçlar eski eşikle bulundu, her chunk baştan taranmalı
		if (scannedLength != minLength.get()) {
			scannedLength = minLength.get();
			tunnels.clear();
			queue.enqueueAll();
		}
		queue.tick((key, chunk) -> {
			List<AABB> found = TunnelScanner.scan(mc.level, chunk, scannedLength);
			if (found.isEmpty()) {
				tunnels.remove(key);
			} else {
				tunnels.put(key, found);
			}
		});

		if (++ticksSinceHud >= HUD_INTERVAL_TICKS) {
			ticksSinceHud = 0;
			refreshNearest(player);
		}
	}

	/** En yakın kuyuyu ve HUD satırını günceller. */
	private void refreshNearest(LocalPlayer player) {
		Vec3 origin = player.position();
		double maxDistanceSqr = (double) range.get() * range.get();
		AABB best = null;
		double bestDistance = maxDistanceSqr;
		int inRange = 0;
		for (List<AABB> boxes : tunnels.values()) {
			for (AABB box : boxes) {
				double distance = box.distanceToSqr(origin);
				if (distance <= maxDistanceSqr) {
					inRange++;
					if (distance < bestDistance) {
						bestDistance = distance;
						best = box;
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
		hudLines = List.of(new HudList.Line(Lang.t("Kuyu: ") + inRange + Lang.t(" adet, en yakın ") + Math.round(Math.sqrt(bestDistance)) + "m "
				+ Compass.name(yaw) + " " + Compass.arrow(yaw, player.getYRot()), color.get()));
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		double maxDistance = range.get();
		double maxDistanceSqr = maxDistance * maxDistance;
		int drawn = 0;
		for (Long2ObjectMap.Entry<List<AABB>> entry : tunnels.long2ObjectEntrySet()) {
			// Her kutu yalnızca kendi chunk'ındaki parçayı sarar; chunk menzil dışındaysa kutuları da öyledir
			if (!EspDraw.chunkInRange(entry.getLongKey(), cameraPos, maxDistance)) {
				continue;
			}
			for (AABB box : entry.getValue()) {
				// Çerçeve: kuyunun içi boş kalır, derin sütun tek bir ince kutu olarak görünür. Ekran dışındakiler sayılmaz.
				if (box.distanceToSqr(cameraPos) > maxDistanceSqr || !EspDraw.frame(box, color.get(), LINE_WIDTH, cameraPos)) {
					continue;
				}
				if (++drawn >= MAX_DRAWN) {
					return;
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
			// Küçük pencerede sabit konum hotbar'ın üstüne düşer; satır o zaman yukarı alınır
			int top = Math.min(HUD_TOP, graphics.guiHeight() - HUD_BOTTOM_CLEARANCE);
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "tunnelesp.list", Lang.t("Tünel ESP"), HUD_MARGIN, top, false);
		}
	}
}
