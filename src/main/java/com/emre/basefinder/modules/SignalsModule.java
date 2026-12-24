package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudDraw;
import com.emre.basefinder.render.Projector;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.signal.EntitySignals;
import com.emre.basefinder.signal.SoundTrail;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Yer Altı İzleri: anti-xray'in gizleyemediği iki sinyalle base arar.
 * <ul>
 * <li>Varlık sinyali: Y sınırının altında doğal olarak bulunmayan varlıklar (köylü, çerçeve, zırh askılığı, hayvan,
 * isimli canlı, vagon); bkz. EntitySignals.</li>
 * <li>Ses izi: başka oyuncuların işinin sesi ve blok olayları (piston, sandık, kapı, blok koyma/kırma); bkz.
 * SoundTrail. Sesler ayarlanan süre kadar tutulur.</li>
 * </ul>
 * Dünyaya yalnızca çerçeve çizer; açıklama sadece nişangahla bakılan izin üstünde küçük bir kutuda görünür, ekran kalabalıklaşmasın.
 * Yeni iz sohbete bir kez yazılır. Kayıt dosyası tutulmaz.
 *
 * Hız: varlıklar saniyede bir, sesler yarım saniyede bir kümelenir; her karede yalnızca hazır çerçeveler çizilir.
 */
public class SignalsModule extends Module implements ChunkTracker.Listener {
	private static final int ENTITY_INTERVAL_TICKS = 20;
	private static final int SOUND_INTERVAL_TICKS = 10;
	private static final int MAX_ENTITIES = 512;
	private static final float FRAME_WIDTH = 2.0F;
	private static final double FOCUS_COSINE = Math.cos(Math.toRadians(10.0));
	/** Haberi verilmiş izin sınırı yeni ize bu kadar yakınsa aynı iz sayılır (iz büyüyünce tekrar haber yok). */
	private static final double SAME_SPOT_DISTANCE = 8.0;
	private static final int LABEL_PADDING = 4;
	private static final int LABEL_HEIGHT = 12;

	/** Son kümelemenin sonuçları; testler okur. */
	private static List<EntitySignals.Signal> lastEntitySignals = List.of();
	private static List<SoundTrail.Spot> lastSoundSpots = List.of();
	private static @Nullable String lastFocusedLabel;

	private final IntSetting maxY = addSetting(new IntSetting("maxy", "En yüksek Y", 0, -64, 320, 8));
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 128, 32, 512, 32));
	private final BooleanSetting entities = addSetting(new BooleanSetting("entities", "Varlık sinyali", true));
	private final IntSetting minScore = addSetting(new IntSetting("minscore", "Varlık sinyali eşiği", 4, 1, 20, 1));
	private final BooleanSetting sounds = addSetting(new BooleanSetting("sounds", "Ses izi", true));
	private final IntSetting minSounds = addSetting(new IntSetting("minsounds", "En az ses", 2, 1, 20, 1));
	private final IntSetting keepMinutes = addSetting(new IntSetting("keep", "Ses izi süresi (dk)", 10, 1, 60, 1));
	private final BooleanSetting notify = addSetting(new BooleanSetting("notify", "Yeni izde haber ver", true));
	private final ColorSetting entityColor = addSetting(new ColorSetting("entitycolor", "Varlık rengi", 0xFF4ADE80));
	private final ColorSetting soundColor = addSetting(new ColorSetting("soundcolor", "Ses rengi", 0xFFFB923C));

	/** Çizime hazır iz: çerçeve, rengi ve nişangahla bakınca görünen yazı. */
	private record View(AABB bounds, int color, String label) {
	}

	private List<View> entityViews = List.of();
	private List<View> soundViews = List.of();
	private @Nullable View focused;
	/** Bu dünyada haberi verilmiş varlık kümeleri; ses izleri sönünce kendi listesinden düşer. */
	private final List<AABB> announcedEntities = new ArrayList<>();
	private final List<AABB> announcedSounds = new ArrayList<>();
	private int entityTicks = ENTITY_INTERVAL_TICKS;
	private int soundTicks = SOUND_INTERVAL_TICKS;
	private final float[] screen = new float[2];

	public SignalsModule(ChunkTracker tracker) {
		super("signals", "Yer Altı İzleri", "Y sınırının altındaki köylü, çerçeve, hayvan gibi varlıkları ve piston, sandık, kapı seslerini base izi olarak çerçeveler",
				Category.FINDER, InputConstants.UNKNOWN.getValue());
		tracker.addListener(this);
	}

	public static List<EntitySignals.Signal> entitySignals() {
		return lastEntitySignals;
	}

	public static List<SoundTrail.Spot> soundSpots() {
		return lastSoundSpots;
	}

	/** Nişangahın baktığı izin yazısı; testler okur. */
	public static @Nullable String focusedLabel() {
		return lastFocusedLabel;
	}

	@Override
	public void onLevelChange() {
		SoundTrail.clear();
		announcedEntities.clear();
		announcedSounds.clear();
		reset();
	}

	@Override
	protected void onDisable() {
		SoundTrail.configure(false, maxY.get());
		reset();
	}

	private void reset() {
		entityViews = List.of();
		soundViews = List.of();
		focused = null;
		lastEntitySignals = List.of();
		lastSoundSpots = List.of();
		lastFocusedLabel = null;
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		SoundTrail.configure(sounds.get(), maxY.get());
		if (++entityTicks >= ENTITY_INTERVAL_TICKS) {
			entityTicks = 0;
			refreshEntities(mc, mc.player);
		}
		if (++soundTicks >= SOUND_INTERVAL_TICKS) {
			soundTicks = 0;
			refreshSounds(mc.player);
		}
		focused = pickFocused(mc.player);
		lastFocusedLabel = focused == null ? null : focused.label();
	}

	private void refreshEntities(Minecraft mc, LocalPlayer player) {
		if (!entities.get()) {
			lastEntitySignals = List.of();
			entityViews = List.of();
			return;
		}
		Vec3 origin = player.position();
		double limit = (double) range.get() * range.get();
		List<EntitySignals.Found> found = new ArrayList<>();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (found.size() >= MAX_ENTITIES) {
				break;
			}
			if (entity.getBlockY() > maxY.get() || entity.distanceToSqr(origin) > limit) {
				continue;
			}
			EntitySignals.Kind kind = EntitySignals.classify(entity);
			if (kind != null) {
				found.add(new EntitySignals.Found(kind, entity.getBoundingBox()));
			}
		}
		List<EntitySignals.Signal> signals = EntitySignals.cluster(found, minScore.get());
		lastEntitySignals = signals;
		List<View> views = new ArrayList<>(signals.size());
		for (EntitySignals.Signal signal : signals) {
			String summary = signal.summary();
			views.add(new View(signal.bounds(), entityColor.get(), Lang.t("Varlık: ") + summary));
			if (isNew(announcedEntities, signal.bounds()) && notify.get()) {
				Toasts.show("Varlık izi", summary + where(signal.bounds(), player), entityColor.get());
			}
		}
		entityViews = views;
	}

	private void refreshSounds(LocalPlayer player) {
		if (!sounds.get()) {
			lastSoundSpots = List.of();
			soundViews = List.of();
			announcedSounds.clear();
			return;
		}
		List<SoundTrail.Spot> spots = SoundTrail.spots(keepMinutes.get() * 60_000L, minSounds.get());
		lastSoundSpots = spots;
		// Sönen izler unutulur: aynı yerde sonra yeniden ses çıkarsa tekrar haber verilsin
		announcedSounds.removeIf(box -> spots.stream().noneMatch(spot -> box.inflate(SAME_SPOT_DISTANCE).intersects(spot.bounds())));
		long now = SoundTrail.now();
		List<View> views = new ArrayList<>(spots.size());
		for (SoundTrail.Spot spot : spots) {
			String summary = spot.summary();
			views.add(new View(spot.bounds(), soundColor.get(), Lang.t("Ses: ") + summary + " · " + age(now - spot.lastMillis())));
			if (isNew(announcedSounds, spot.bounds()) && notify.get()) {
				Toasts.show("Ses izi", summary + where(spot.bounds(), player), soundColor.get());
			}
		}
		soundViews = views;
	}

	/** İz daha önce haberi verilmiş bir izle örtüşmüyorsa listeye ekler ve true döner. */
	private static boolean isNew(List<AABB> announced, AABB bounds) {
		for (AABB box : announced) {
			if (box.inflate(SAME_SPOT_DISTANCE).intersects(bounds)) {
				return false;
			}
		}
		announced.add(bounds);
		return true;
	}

	private static String where(AABB bounds, LocalPlayer player) {
		return "  Y " + Mth.floor(bounds.minY) + "  " + Math.round(Math.sqrt(bounds.distanceToSqr(player.position()))) + "m";
	}

	private static String age(long millis) {
		long seconds = millis / 1000L;
		return seconds < 60 ? Lang.f("%d sn önce", seconds) : Lang.f("%d dk önce", seconds / 60);
	}

	private @Nullable View pickFocused(LocalPlayer player) {
		Vec3 eyes = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		View best = null;
		double bestCosine = FOCUS_COSINE;
		for (List<View> views : List.of(entityViews, soundViews)) {
			for (View view : views) {
				Vec3 toCenter = view.bounds().getCenter().subtract(eyes);
				double distance = toCenter.length();
				double cosine = distance < 1.0E-3 ? 1.0 : toCenter.dot(look) / distance;
				if (cosine > bestCosine) {
					bestCosine = cosine;
					best = view;
				}
			}
		}
		return best;
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		double limit = (double) range.get() * range.get();
		for (List<View> views : List.of(entityViews, soundViews)) {
			for (View view : views) {
				if (view.bounds().distanceToSqr(cameraPos) <= limit) {
					EspDraw.frame(view.bounds().inflate(0.25), view.color(), FRAME_WIDTH, cameraPos);
				}
			}
		}
	}

	/** Nişangahın baktığı izin açıklaması: çerçevenin üstünde, ekrana izdüşürülmüş tek satırlık küçük kutu. */
	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		View target = focused;
		if (target == null) {
			return;
		}
		AABB bounds = target.bounds();
		Vec3 anchor = new Vec3((bounds.minX + bounds.maxX) * 0.5, bounds.maxY + 0.5, (bounds.minZ + bounds.maxZ) * 0.5);
		if (!Projector.toScreen(anchor, graphics.guiWidth(), graphics.guiHeight(), screen)) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		int width = HudDraw.smallWidth(font, target.label()) + LABEL_PADDING * 2;
		int left = Mth.clamp(Math.round(screen[0]) - width / 2, 0, Math.max(0, graphics.guiWidth() - width));
		int bottom = Math.round(screen[1]);
		int top = bottom - LABEL_HEIGHT;
		HudDraw.panel(graphics, left, top, left + width, bottom);
		graphics.fill(left + 1, top + 1, left + 3, bottom - 1, target.color());
		HudDraw.small(graphics, font, target.label(), left + LABEL_PADDING + 1, top + 3, HudDraw.COLOR_TEXT);
	}
}
