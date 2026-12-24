package com.emre.basefinder.modules;

import com.emre.basefinder.home.HomeBorder;
import com.emre.basefinder.home.HomeFile;
import com.emre.basefinder.home.HomeFile.Home;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Compass;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Projector;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Sunucuya kurulan home'u dünyada belirgin bir işaretle ve çevresindeki chunk alanıyla gösterir.
 *
 * Home'un yeri sunucudan istenemez; bu yüzden gönderilen "/sethome <ad>" komutu (elle ya da Home Yenile ile)
 * izlenir ve sunucu "Home set" diye onaylarsa oyuncunun komutu gönderdiği yer kaydedilir. "/delhome <ad>" ve
 * "Home deleted" cevabı kaydı siler. Onaysız komut kayıt bırakmaz: home sınırı dolduysa ya da ad yanlışsa sunucu
 * reddeder, yanlış yeri işaretlemek işaretsiz bırakmaktan kötüdür. Takip modül kapalıyken de çalışır.
 *
 * Alan, home'un chunk'ı merkezde olmak üzere (2r+1)x(2r+1) chunk'tır; sınırları chunk sınırlarına oturur.
 * Çizimler EspDraw'ın vurgulu yollarıyla yapılır (mesafe/odak soluklaşması yok): ekranda tek bir hedef var ve
 * her yönden seçilebilmesi isteniyor.
 */
public class HomeMarkerModule extends Module implements ChunkTracker.Listener {
	private static final String TITLE = "Home İşareti";
	private static final String DEFAULT_NAME = "home";
	private static final int COLOR_TOAST = 0xFFFDE047;
	/** Sunucu cevabı bu kadar süre içinde gelmezse gönderilen komut unutulur. */
	private static final long REPLY_TIMEOUT_MS = 5000L;
	private static final Pattern SET_REPLY = Pattern.compile("\\bhome\\b(\\s+\\S+)?\\s+(set|created|saved)\\b");
	private static final Pattern DELETE_REPLY = Pattern.compile("\\bhome\\b(\\s+\\S+)?\\s+(deleted|removed)\\b");
	private static final int CHUNK = 16;
	private static final float AREA_LINE_WIDTH = 1.5F;
	private static final float GRID_LINE_WIDTH = 1.0F;
	/** Kenar çizgisi zeminden bu kadar yukarıda durur ki blok yüzeyiyle titreşmesin. */
	private static final double BORDER_LIFT = 0.03;
	/** Kenardaki ışıltı perdesi: üst üste ince şeritler, yukarı çıktıkça saydamlaşır (dünya sınırı gibi). */
	private static final int GLOW_STRIPS = 4;
	private static final double GLOW_HEIGHT = 1.6;
	/** Perdenin en dipteki şeridinin, kenar çizgisinin opaklığına oranı. */
	private static final float GLOW_STRENGTH = 0.4F;
	/** Fener ışını: parlak ince bir çekirdek ve çevresinde çapraz iki yarı saydam yüzeyden hale; ikisi de yukarı doğru söner. */
	private static final int BEAM_SEGMENTS = 12;
	private static final float BEAM_CORE_WIDTH = 2.5F;
	private static final int BEAM_CORE_ALPHA = 0xE0;
	private static final double BEAM_HALO_HALF_WIDTH = 0.3;
	private static final int BEAM_HALO_ALPHA = 0x48;
	private static final float CORE_RADIUS = 0.45F;
	private static final int CORE_FILL_ALPHA = 0x70;
	private static final float RING_RADIUS = 1.4F;
	private static final int RING_ALPHA = 0x80;
	/** Ekrandaki rozet: home'un bu kadar yukarısına asılır ve ekran kenarından bu kadar içeride tutulur. */
	private static final double BADGE_HEIGHT = 2.5;
	private static final int BADGE_MARGIN = 12;
	private static final int BADGE_ICON = 13;
	private static final int BADGE_TEXT = 0xFF14141F;
	private static final int HUD_MARGIN = 4;
	/** Dünyaya girdikten sonra uzaklık kontrolüne başlamadan beklenen tick (2 sn). */
	private static final int SETTLE_TICKS = 40;
	private static final int COLOR_INSIDE = 0xFF86EFAC;
	private static final int COLOR_OUTSIDE = 0xFFB8B8C8;

	private record Pending(String name, BlockPos pos, ResourceKey<Level> dimension, long deadline) {
	}

	private final IntSetting radius = addSetting(new IntSetting("radius", "Chunk mesafesi", 2, 0, 16, 1));
	private final ColorSetting markerColor = addSetting(new ColorSetting("color", "İşaret rengi", 0xFFFDE047));
	private final ColorSetting areaColor = addSetting(new ColorSetting("areacolor", "Alan rengi", 0xFF5EEAD4));
	private final IntSetting beamHeight = addSetting(new IntSetting("beamheight", "Işın boyu", 32, 8, 256, 8));
	private final IntSetting areaOpacity = addSetting(new IntSetting("areaalpha", "Alan opaklığı (%)", 60, 20, 100, 10));
	private final BooleanSetting grid = addSetting(new BooleanSetting("grid", "Chunk ızgarası", false));
	private final BooleanSetting label = addSetting(new BooleanSetting("label", "Rozet (ad ve mesafe)", true));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD satırı", true));
	private final BooleanSetting allHomes = addSetting(new BooleanSetting("all", "Bütün home'ları göster", false));
	private final IntSetting forgetDistance = addSetting(new IntSetting("forget", "Uzaklaşınca sil (blok, 0 = silme)", 150, 0, 2000, 50));

	/** Bu boyutun home'ları, kurulma sırasıyla; file null iken boştur. */
	private final List<Home> homes = new ArrayList<>();
	private @Nullable Path file;
	private @Nullable Pending pendingSet;
	private @Nullable Pending pendingDelete;
	private List<HudList.Line> hudLines = List.of();
	private final float[] screen = new float[2];

	public HomeMarkerModule(ChunkTracker tracker) {
		super("homemarker", TITLE, "Kurduğun home'u ışınla ve çevresindeki chunk alanıyla gösterir (/sethome ile kaydedilir)",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
		tracker.addListener(this);
		ClientSendMessageEvents.COMMAND.register(this::onCommandSent);
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> onServerMessage(message.getString()));
	}

	@Override
	public boolean enabledByDefault() {
		return true;
	}

	@Override
	public void onLevelChange() {
		file = null;
		homes.clear();
		hudLines = List.of();
	}

	@Override
	protected void onDisable() {
		onLevelChange();
	}

	/** Bu boyutta kayıtlı home'lar; testler ve komutlar için. */
	public List<Home> homes() {
		return List.copyOf(homes);
	}

	private void onCommandSent(String command) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			return;
		}
		String[] parts = command.trim().split("\\s+");
		String verb = parts[0].toLowerCase(Locale.ROOT);
		int colon = verb.indexOf(':');
		if (colon >= 0) {
			verb = verb.substring(colon + 1); // "essentials:sethome" gibi ad alanlı yazım
		}
		String name = parts.length > 1 ? parts[1] : DEFAULT_NAME;
		long deadline = System.currentTimeMillis() + REPLY_TIMEOUT_MS;
		if (verb.equals("sethome")) {
			pendingSet = new Pending(name, player.blockPosition(), mc.level.dimension(), deadline);
		} else if (verb.equals("delhome")) {
			pendingDelete = new Pending(name, player.blockPosition(), mc.level.dimension(), deadline);
		}
	}

	private void onServerMessage(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		long now = System.currentTimeMillis();
		Pending set = pendingSet;
		if (set != null && now <= set.deadline() && SET_REPLY.matcher(lower).find()) {
			pendingSet = null;
			store(set, true);
			return;
		}
		Pending delete = pendingDelete;
		if (delete != null && now <= delete.deadline() && (DELETE_REPLY.matcher(lower).find() || lower.contains("home does not exist"))) {
			pendingDelete = null;
			store(delete, false);
		}
	}

	/** Kaydı o boyutun dosyasına yazar; o boyuttaysak ekrandaki liste de güncellenir. */
	private void store(Pending command, boolean add) {
		Minecraft mc = Minecraft.getInstance();
		boolean here = file != null && mc.level != null && mc.level.dimension() == command.dimension();
		Path target = here ? file : HomeFile.resolve(mc, command.dimension());
		List<Home> stored = here ? homes : new ArrayList<>(HomeFile.read(target));
		stored.removeIf(home -> home.name().equalsIgnoreCase(command.name()));
		if (add) {
			BlockPos pos = command.pos();
			stored.add(new Home(command.name(), pos.getX(), pos.getY(), pos.getZ()));
			int size = radius.get() * 2 + 1;
			Toasts.show(TITLE, Lang.f("Home %s işaretlendi: %d %d %d (%dx%d chunk)", command.name(), pos.getX(), pos.getY(), pos.getZ(), size, size),
					COLOR_TOAST);
		}
		HomeFile.write(target, stored);
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (mc.level == null || player == null) {
			return;
		}
		if (file == null) {
			file = HomeFile.resolve(mc, mc.level.dimension());
			homes.addAll(HomeFile.read(file));
		}
		// Girişten hemen sonra oyuncunun konumu henüz sunucudan gelmemiş olabilir (0 0 0): o anki uzaklık yanıltır
		if (forgetDistance.get() > 0 && player.tickCount > SETTLE_TICKS && forgetFarHomes(player)) {
			HomeFile.write(file, homes);
		}
		hudLines = hud.get() ? buildHudLines(player) : List.of();
	}

	/**
	 * Yatayda forgetDistance'tan uzaklaşılan home işaretlerini siler (sunucudaki home'a dokunmaz).
	 *
	 * @return bir şey silindiyse true
	 */
	private boolean forgetFarHomes(LocalPlayer player) {
		double limit = forgetDistance.get();
		boolean removed = false;
		for (Home home : List.copyOf(homes)) {
			if (Math.hypot(home.x() + 0.5 - player.getX(), home.z() + 0.5 - player.getZ()) > limit) {
				homes.remove(home);
				removed = true;
				Toasts.show(TITLE, Lang.f("Home %s işareti silindi: %d bloktan uzaklaştın", home.name(), forgetDistance.get()), COLOR_TOAST);
			}
		}
		return removed;
	}

	/** Çizilecek home'lar: ayara göre yalnızca en son kurulan ya da hepsi. */
	private List<Home> shown() {
		if (homes.isEmpty() || allHomes.get()) {
			return homes;
		}
		return homes.subList(homes.size() - 1, homes.size());
	}

	/** Home'un alanı: home'un chunk'ı merkezde, her yöne radius chunk; yükseklik çağıranın verdiği aralık. */
	private AABB area(Home home, double minY, double maxY) {
		int r = radius.get();
		int chunkX = Math.floorDiv(home.x(), CHUNK);
		int chunkZ = Math.floorDiv(home.z(), CHUNK);
		return new AABB((chunkX - r) * CHUNK, minY, (chunkZ - r) * CHUNK, (chunkX + r + 1) * CHUNK, maxY, (chunkZ + r + 1) * CHUNK);
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		for (Home home : shown()) {
			drawArea(home, cameraPos);
			drawMarker(home, cameraPos);
		}
	}

	/**
	 * Home'un yeri: zeminde dolgulu küçük bir çekirdek ve çevresinde ince bir halka, ondan göğe yükselen fener ışını.
	 * Hepsi sabit: hareketli parça yok.
	 */
	private void drawMarker(Home home, Vec3 cameraPos) {
		int rgb = markerColor.get() & 0x00FFFFFF;
		double cx = home.x() + 0.5;
		double cz = home.z() + 0.5;
		Vec3 ground = new Vec3(cx, home.y() + 0.05, cz);
		EspDraw.highlightCircle(ground, CORE_RADIUS, rgb | 0xFF000000, AREA_LINE_WIDTH, rgb | CORE_FILL_ALPHA << 24, cameraPos);
		EspDraw.highlightCircle(ground, RING_RADIUS, rgb | RING_ALPHA << 24, AREA_LINE_WIDTH, 0, cameraPos);

		double step = beamHeight.get() / (double) BEAM_SEGMENTS;
		double w = BEAM_HALO_HALF_WIDTH;
		for (int i = 0; i < BEAM_SEGMENTS; i++) {
			float fade = 1.0F - i / (float) BEAM_SEGMENTS;
			fade *= fade;
			double bottom = ground.y + i * step;
			double top = bottom + step;
			EspDraw.highlightLine(new Vec3(cx, bottom, cz), new Vec3(cx, top, cz), rgb | Math.round(BEAM_CORE_ALPHA * fade) << 24, BEAM_CORE_WIDTH, cameraPos);
			int halo = rgb | Math.round(BEAM_HALO_ALPHA * fade) << 24;
			// Fenerin ışını gibi çapraz iki yüzey: her yönden bakınca aynı genişlikte görünür
			EspDraw.highlightQuad(new Vec3(cx - w, bottom, cz), new Vec3(cx + w, bottom, cz), new Vec3(cx + w, top, cz), new Vec3(cx - w, top, cz), halo, cameraPos);
			EspDraw.highlightQuad(new Vec3(cx, bottom, cz - w), new Vec3(cx, bottom, cz + w), new Vec3(cx, top, cz + w), new Vec3(cx, top, cz - w), halo, cameraPos);
		}
	}

	/** Alanın sınırı: home'un yüksekliğinde sabit, ince bir kenar çizgisi ve onun üstünde yukarı doğru sönen alçak bir ışıltı. */
	private void drawArea(Home home, Vec3 cameraPos) {
		int alpha = Math.round(areaOpacity.get() * 2.55F);
		int rgb = areaColor.get() & 0x00FFFFFF;
		int line = rgb | alpha << 24;
		double y = home.y() + BORDER_LIFT;
		AABB area = area(home, y, y);
		for (HomeBorder.Run run : HomeBorder.build(area)) {
			EspDraw.highlightLine(new Vec3(run.x0(), y, run.z0()), new Vec3(run.x1(), y, run.z1()), line, AREA_LINE_WIDTH, cameraPos);
			drawGlow(run, y, rgb, alpha, cameraPos);
		}

		if (grid.get()) {
			int faint = rgb | (alpha / 3) << 24;
			for (double x = area.minX + CHUNK; x < area.maxX; x += CHUNK) {
				EspDraw.highlightLine(new Vec3(x, y, area.minZ), new Vec3(x, y, area.maxZ), faint, GRID_LINE_WIDTH, cameraPos);
			}
			for (double z = area.minZ + CHUNK; z < area.maxZ; z += CHUNK) {
				EspDraw.highlightLine(new Vec3(area.minX, y, z), new Vec3(area.maxX, y, z), faint, GRID_LINE_WIDTH, cameraPos);
			}
		}
	}

	/** Kenar parçasının üstündeki ışıltı: alttan üste karesel olarak sönen şeritler. */
	private static void drawGlow(HomeBorder.Run run, double y, int rgb, int alpha, Vec3 cameraPos) {
		double strip = GLOW_HEIGHT / GLOW_STRIPS;
		for (int i = 0; i < GLOW_STRIPS; i++) {
			float fade = 1.0F - i / (float) GLOW_STRIPS;
			int stripAlpha = Math.round(alpha * GLOW_STRENGTH * fade * fade);
			if (stripAlpha <= 0) {
				continue;
			}
			double bottom = y + i * strip;
			double top = bottom + strip;
			EspDraw.highlightQuad(new Vec3(run.x0(), bottom, run.z0()), new Vec3(run.x1(), bottom, run.z1()), new Vec3(run.x1(), top, run.z1()),
					new Vec3(run.x0(), top, run.z0()), rgb | stripAlpha << 24, cameraPos);
		}
	}

	/** En son home'a uzaklık, yön ve alanın içinde olup olmadığın. */
	private List<HudList.Line> buildHudLines(LocalPlayer player) {
		if (homes.isEmpty()) {
			return List.of();
		}
		Home home = homes.getLast();
		double cx = home.x() + 0.5;
		double cz = home.z() + 0.5;
		float yaw = Compass.yawTo(player.getX(), player.getZ(), cx, cz);
		long distance = Math.round(Math.hypot(cx - player.getX(), cz - player.getZ()));
		AABB area = area(home, 0.0, 1.0);
		boolean inside = player.getX() >= area.minX && player.getX() < area.maxX && player.getZ() >= area.minZ && player.getZ() < area.maxZ;
		int size = radius.get() * 2 + 1;
		List<HudList.Line> lines = new ArrayList<>(2);
		lines.add(new HudList.Line("Home " + home.name() + " " + distance + "m " + Compass.name(yaw) + " " + Compass.arrow(yaw, player.getYRot()),
				markerColor.get()));
		lines.add(new HudList.Line(inside ? Lang.f("Alanın içindesin (%dx%d chunk)", size, size) : Lang.f("Alanın dışındasın (%dx%d chunk)", size, size),
				inside ? COLOR_INSIDE : COLOR_OUTSIDE));
		return lines;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		Font font = Minecraft.getInstance().font;
		if (label.get()) {
			for (Home home : shown()) {
				drawBadge(graphics, font, home);
			}
		}
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, font, hudLines, "homemarker.hud", TITLE, HUD_MARGIN, graphics.guiHeight() / 2 + 20, false);
		}
	}

	/**
	 * Home'un üstüne asılı rozet (Xaero'nun waypoint simgesi gibi): renkli kare içinde home'un adı, altında koyu
	 * hapta mesafe. Dünyadaki yazının aksine her mesafede aynı boyutta ve keskin; ekranın kenarına yaklaşınca kenarda
	 * tutulur. Home kameranın arkasındaysa çizilmez (yönü HUD satırı gösterir).
	 */
	private void drawBadge(GuiGraphicsExtractor graphics, Font font, Home home) {
		Vec3 anchor = new Vec3(home.x() + 0.5, home.y() + BADGE_HEIGHT, home.z() + 0.5);
		if (!Projector.toScreen(anchor, graphics.guiWidth(), graphics.guiHeight(), screen)) {
			return;
		}
		int x = Math.round(Math.clamp(screen[0], BADGE_MARGIN, graphics.guiWidth() - BADGE_MARGIN));
		int y = Math.round(Math.clamp(screen[1], BADGE_MARGIN, graphics.guiHeight() - BADGE_MARGIN * 2));
		int color = markerColor.get() | 0xFF000000;

		int half = BADGE_ICON / 2;
		HudDraw.round(graphics, x - half - 1, y - half - 1, x + half + 2, y + half + 2, 0x80000000);
		HudDraw.round(graphics, x - half, y - half, x + half + 1, y + half + 1, color);
		// Kare altındaki küçük uç: rozetin home'u gösterdiği belli olsun
		graphics.fill(x - 2, y + half + 1, x + 3, y + half + 2, color);
		graphics.fill(x - 1, y + half + 2, x + 2, y + half + 3, color);
		String name = home.name().length() > 2 ? home.name().substring(0, 2) : home.name();
		HudDraw.bold(graphics, font, name, x - HudDraw.boldWidth(font, name) / 2, y - 3, BADGE_TEXT);

		String distance = Math.round(anchor.distanceTo(Projector.cameraPos())) + "m";
		int width = HudDraw.smallWidth(font, distance);
		int top = y + half + 5;
		HudDraw.panel(graphics, x - width / 2 - 3, top, x + width / 2 + 4, top + 10);
		HudDraw.small(graphics, font, distance, x - width / 2 + 1, top + 2, HudDraw.COLOR_TEXT);
	}
}
