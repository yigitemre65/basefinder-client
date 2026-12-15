package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.render.Compass;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.waypoint.DeathLog;
import com.emre.basefinder.waypoint.ProximityAlerts;
import com.emre.basefinder.waypoint.Waypoint;
import com.emre.basefinder.waypoint.WaypointFile;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Kaydedilen yerleri (base, portal, maden, ölüm noktası) dünyada işaretler ve HUD'da yönüyle listeler.
 *
 * Noktalar dünya ve boyut başına dosyada tutulur: oyun kapatılıp açılınca kaybolmaz, Nether'ın noktaları
 * Overworld'de görünmez. /wp komutuyla eklenir ve silinir (bkz. WaypointCommand).
 * Oyuncu ölünce öldüğü yer kendiliğinden "Ölüm" adıyla kaydedilir: eşyaların yerde beş dakika kalır ve o panikte
 * koordinata bakmak akla gelmez. Her ölüm bir öncekinin yerini alır.
 * Koordinatı elle girilen noktalar (/wp at) alarmlıdır: oyuncu bildirim mesafesine girince kutu ve ses gelir.
 */
public class WaypointsModule extends Module implements ChunkTracker.Listener {
	public static final String DEATH_NAME = "Ölüm";
	private static final String CHAT_PREFIX = "§d[Waypoint] §f";
	private static final int COLOR_DEATH_TOAST = 0xFFFF5C5C;
	private static final int MAX_NAME_LENGTH = 32;
	private static final int MAX_HUD_ROWS = 6;
	private static final int HUD_MARGIN = 4;
	/** Sağ kenardaki Base Finder haritasının hemen altı. */
	private static final int HUD_OFFSET_FROM_CENTER = 44;
	private static final float BEAM_WIDTH = 2.0F;
	/** Uzak yazılar bu mesafedeymiş gibi boyutlanır; aksi halde okunamayacak kadar küçülürler. */
	private static final double LABEL_MAX_DISTANCE = 40.0;
	private static final double LABEL_SCALE_PER_BLOCK = 0.035;
	private static final double LABEL_MIN_SCALE = 0.3;
	private static final int COLOR_DEATH = 0xFFFF5C5C;
	/** Normal noktaların renkleri; sırayla dağıtılır ki yan yana duran noktalar karışmasın. */
	private static final int[] COLORS = {0xFF7DD3FC, 0xFF4ADE80, 0xFFFDE047, 0xFFC77DFF, 0xFFFF8A3D, 0xFFF9A8D4};

	private final BooleanSetting labels = addSetting(new BooleanSetting("labels", "Yazılar", true));
	private final BooleanSetting beams = addSetting(new BooleanSetting("beams", "Dikey çizgi", true));
	private final BooleanSetting tracers = addSetting(new BooleanSetting("tracers", "Yön çizgileri", false));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD listesi", true));
	private final BooleanSetting deathPoint = addSetting(new BooleanSetting("death", "Ölüm noktasını kaydet", true));
	private final IntSetting beamHeight = addSetting(new IntSetting("beamheight", "Dikey çizgi boyu", 6, 2, 32, 2));
	private final IntSetting alertRange = addSetting(new IntSetting("alertrange", "Bildirim mesafesi", 100, 10, 1000, 10));
	private final BooleanSetting alertSound = addSetting(new BooleanSetting("alertsound", "Bildirim sesi", true));

	private final List<Waypoint> waypoints = new ArrayList<>();
	private final ProximityAlerts alerts = new ProximityAlerts();
	/** İçinde bulunulan dünya ve boyutun dosyası; null: henüz bir dünyaya bağlanılmadı. */
	private @Nullable Path file;
	private List<HudList.Line> hudLines = List.of();
	private boolean wasDead;
	/** En son işlenen sunucu ölüm konumu; boyut değişse de korunur ki aynı ölüm tekrar işlenmesin. */
	private @Nullable GlobalPos seenDeath;

	public WaypointsModule(ChunkTracker tracker) {
		super("waypoints", "Waypoint", "Kaydettiğin yerleri ve ölüm noktanı dünyada işaretler (/wp add <isim>)",
				Category.RENDER, InputConstants.KEY_R);
		tracker.addListener(this);
	}

	@Override
	public void onLevelChange() {
		// Başka boyuta ya da dünyaya geçildi: bir sonraki tick yeni dosyayı yükler
		file = null;
		waypoints.clear();
		alerts.reset();
		hudLines = List.of();
	}

	@Override
	protected void onDisable() {
		onLevelChange();
	}

	/** Nokta listesi, eklenme sırasıyla. */
	public List<Waypoint> waypoints() {
		return Collections.unmodifiableList(waypoints);
	}

	/**
	 * Oyuncunun durduğu yeri kaydeder; aynı isimli nokta varsa yerini alır.
	 *
	 * @return kaydedilen nokta; modül kapalıysa, dünyada değilse ya da isim boşsa null
	 */
	public @Nullable Waypoint add(String name) {
		LocalPlayer player = Minecraft.getInstance().player;
		String trimmed = name.trim();
		if (!isEnabled() || file == null || player == null || trimmed.isEmpty()) {
			return null;
		}
		Waypoint waypoint = new Waypoint(clip(trimmed), player.getBlockX(), player.getBlockY(), player.getBlockZ(), false, false);
		put(waypoint);
		return waypoint;
	}

	/**
	 * Elle girilen koordinatı kaydeder; nokta alarmlıdır, yaklaşınca bildirim gelir. Aynı isim varsa yerini alır.
	 *
	 * @return kaydedilen nokta; modül kapalıysa, dünyada değilse ya da isim boşsa null
	 */
	public @Nullable Waypoint addAt(String name, int x, int y, int z) {
		String trimmed = name.trim();
		if (!isEnabled() || file == null || trimmed.isEmpty()) {
			return null;
		}
		Waypoint waypoint = new Waypoint(clip(trimmed), x, y, z, false, true);
		put(waypoint);
		return waypoint;
	}

	/**
	 * Noktanın yaklaşma bildirimini açar ya da kapatır.
	 *
	 * @return noktanın yeni hali; o isimde nokta yoksa ya da ölüm noktasıysa null
	 */
	public @Nullable Waypoint toggleAlert(String name) {
		if (file == null) {
			return null;
		}
		for (int i = 0; i < waypoints.size(); i++) {
			Waypoint waypoint = waypoints.get(i);
			if (!waypoint.death() && waypoint.name().equalsIgnoreCase(name.trim())) {
				Waypoint toggled = waypoint.withAlert(!waypoint.alert());
				waypoints.set(i, toggled);
				WaypointFile.write(file, waypoints);
				return toggled;
			}
		}
		return null;
	}

	public int alertRange() {
		return alertRange.get();
	}

	private static String clip(String name) {
		return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name;
	}

	/** @return o isimde bir nokta var mıydı */
	public boolean remove(String name) {
		if (file == null || !waypoints.removeIf(waypoint -> waypoint.name().equalsIgnoreCase(name.trim()))) {
			return false;
		}
		WaypointFile.write(file, waypoints);
		return true;
	}

	/** @return silinen nokta sayısı; modül kapalıysa ya da dünyada değilse -1 */
	public int clear() {
		if (!isEnabled() || file == null) {
			return -1;
		}
		int removed = waypoints.size();
		waypoints.clear();
		WaypointFile.write(file, waypoints);
		return removed;
	}

	private void put(Waypoint waypoint) {
		waypoints.removeIf(existing -> existing.name().equalsIgnoreCase(waypoint.name()));
		waypoints.add(waypoint);
		WaypointFile.write(file, waypoints);
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (mc.level == null || player == null) {
			return;
		}
		if (file == null) {
			file = WaypointFile.resolve(mc, mc.level);
			waypoints.addAll(WaypointFile.read(file));
		}

		for (Waypoint reached : alerts.update(waypoints, player.getX(), player.getZ(), alertRange.get())) {
			notifyReached(player, reached);
		}

		if (hud.get()) {
			hudLines = buildHudLines(player);
		}
	}

	/**
	 * Ölüm takibi; modül kapalıyken de her tick çağrılır (BaseFinderClient): ölüm kaydı, noktaları ekranda gösterip
	 * göstermemekten bağımsız olmalı. Yalnızca "Ölüm noktasını kaydet" ayarı kapatır.
	 */
	public void trackDeaths(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (mc.level == null || player == null || !deathPoint.get()) {
			wasDead = false;
			return;
		}
		// Ölüm anı: "ölü" durumuna geçilen ilk tick. Yeniden doğana kadar her tick tekrar kaydedilmesin
		boolean dead = player.isDeadOrDying();
		if (dead && !wasDead) {
			saveDeath(mc, mc.level.dimension(), player.blockPosition());
		}
		wasDead = dead;
		recordServerDeath(mc, player);
	}

	/**
	 * Sunucunun bildirdiği son ölüm konumu (kurtarma pusulasının gösterdiği yer). Anında yeniden doğuran sunucularda
	 * (DonutSMP) oyuncu hiçbir tick'te ölü görünmez ve yukarıdaki kontrol ölümü kaçırır; bu konum ise yeniden doğuşta ve
	 * girişte gelir.
	 */
	private void recordServerDeath(Minecraft mc, LocalPlayer player) {
		GlobalPos death = player.getLastDeathLocation().orElse(null);
		if (death == null || death.equals(seenDeath)) {
			return;
		}
		seenDeath = death;
		saveDeath(mc, death.dimension(), death.pos());
	}

	/**
	 * Ölümü iki yere yazar: ölüm geçmişine (bütün ölümler, bkz. DeathLog) ve öldüğü boyutun "Ölüm" waypoint'ine (o
	 * boyutta yalnızca son ölüm; Nether'de ölüp dünyada doğulsa da Nether dosyasına). Aynı ölüm iki yoldan da gelebilir
	 * (ölüm anı ve sunucunun yeniden doğuşta / girişte bildirmesi); ikisi de zaten kayıtlıysa bildirim çıkmaz.
	 */
	private void saveDeath(Minecraft mc, ResourceKey<Level> dimension, BlockPos pos) {
		boolean logged = DeathLog.record(mc, dimension, pos);
		Waypoint point = new Waypoint(DEATH_NAME, pos.getX(), pos.getY(), pos.getZ(), true, false);
		// Bu boyutun noktaları yalnızca modül açıkken bellekte; kapalıyken dosyaya doğrudan yazılır
		boolean here = file != null && dimension == mc.level.dimension();
		Path target = here ? file : WaypointFile.resolve(mc, dimension);
		List<Waypoint> stored = here ? waypoints : new ArrayList<>(WaypointFile.read(target));
		boolean marked = !stored.contains(point);
		if (marked && here) {
			put(point);
		} else if (marked) {
			stored.removeIf(existing -> existing.name().equalsIgnoreCase(DEATH_NAME));
			stored.add(point);
			WaypointFile.write(target, stored);
		}
		if (logged || marked) {
			Toasts.show("Ölüm", Lang.t(DeathLog.dimensionName(dimension)) + ": §e" + pos.getX() + " " + pos.getY() + " " + pos.getZ() + Lang.t(" §7(kaydedildi)"),
					COLOR_DEATH_TOAST);
		}
	}

	private void notifyReached(LocalPlayer player, Waypoint waypoint) {
		Vec3 center = waypoint.center();
		float yaw = Compass.yawTo(player.getX(), player.getZ(), center.x, center.z);
		long distance = Math.round(ProximityAlerts.horizontalDistance(waypoint, player.getX(), player.getZ()));
		Toasts.show("Waypoint", Lang.t("Yaklaştın: §f") + waypoint.name() + " §e" + distance + "m " + Compass.name(yaw),
				color(waypoint, waypoints.indexOf(waypoint)));
		if (alertSound.get()) {
			player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 1.4F);
		}
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		Vec3 tracerStart = EspDraw.tracerStart(context.camera());
		for (int i = 0; i < waypoints.size(); i++) {
			Waypoint waypoint = waypoints.get(i);
			int color = color(waypoint, i);
			Vec3 center = waypoint.center();

			EspDraw.box(new AABB(waypoint.x(), waypoint.y(), waypoint.z(), waypoint.x() + 1.0, waypoint.y() + 1.0, waypoint.z() + 1.0), color, cameraPos);
			if (beams.get()) {
				EspDraw.line(center, center.add(0.0, beamHeight.get(), 0.0), color, BEAM_WIDTH, cameraPos);
			}
			if (tracers.get()) {
				EspDraw.tracer(tracerStart, center, color, 1.0F, cameraPos);
			}
			if (labels.get()) {
				drawLabel(waypoint, color, cameraPos);
			}
		}
	}

	private static void drawLabel(Waypoint waypoint, int color, Vec3 cameraPos) {
		Vec3 pos = waypoint.center().add(0.0, 1.5, 0.0);
		double distance = pos.distanceTo(cameraPos);
		double apparentDistance = Math.min(distance, LABEL_MAX_DISTANCE);
		if (apparentDistance < 1.0E-3) {
			return;
		}
		// Ekranda apparentDistance'taki bir yazı kadar yer kaplaması için boyut gerçek mesafeye göre büyütülür
		double scale = Math.max(LABEL_MIN_SCALE, apparentDistance * LABEL_SCALE_PER_BLOCK) * distance / apparentDistance;
		EspDraw.text(waypoint.name() + " " + Math.round(distance) + "m", pos, color, scale, cameraPos);
	}

	private static int color(Waypoint waypoint, int index) {
		return waypoint.death() ? COLOR_DEATH : COLORS[index % COLORS.length];
	}

	/** En yakın noktalar, yön oku ve mesafeyle; çizim (onHud) her karede sadece bu hazır listeyi basar. */
	private List<HudList.Line> buildHudLines(LocalPlayer player) {
		Vec3 origin = player.position();
		List<Waypoint> nearest = new ArrayList<>(waypoints);
		nearest.sort(Comparator.comparingDouble(waypoint -> waypoint.center().distanceToSqr(origin)));

		List<HudList.Line> lines = new ArrayList<>(MAX_HUD_ROWS);
		for (Waypoint waypoint : nearest.subList(0, Math.min(nearest.size(), MAX_HUD_ROWS))) {
			Vec3 center = waypoint.center();
			float yaw = Compass.yawTo(origin.x, origin.z, center.x, center.z);
			String line = waypoint.name() + " " + Math.round(center.distanceTo(origin)) + "m " + Compass.name(yaw) + " " + Compass.arrow(yaw, player.getYRot());
			lines.add(new HudList.Line(line, color(waypoint, waypoints.indexOf(waypoint))));
		}
		return lines;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get() && !hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "waypoints.list", "Waypoint",
					graphics.guiWidth() - HUD_MARGIN, graphics.guiHeight() / 2 + HUD_OFFSET_FROM_CENTER, true);
		}
	}
}
