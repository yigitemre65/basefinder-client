package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudGrid;
import com.emre.basefinder.render.SitePanel;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.BlockCategory;
import com.emre.basefinder.scan.BlockClassifier;
import com.emre.basefinder.scan.ChunkCoverage;
import com.emre.basefinder.scan.HuntPlanner;
import com.emre.basefinder.scan.HuntTarget;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkScanResult;
import com.emre.basefinder.scan.ChunkScanResult.Marker;
import com.emre.basefinder.scan.ChunkScanner;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.scan.DiscoveredSites;
import com.emre.basefinder.scan.Site;
import com.emre.basefinder.scan.SiteMemory;
import com.emre.basefinder.scan.SiteType;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import com.emre.basefinder.gui.GlassHud;
import com.emre.basefinder.gui.GlassMotion;
import com.emre.basefinder.util.AlertSounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Yüklü chunk'ları tarayıp depolama, spawner, redstone ve farm işaretlerini bulur.
 *
 * Akış:
 * 1. Chunk yüklenince tarama kuyruğuna girer (ChunkTracker -> ChunkScanQueue).
 * 2. Her tick kuyruktan birkaç chunk taranır; böylece yük tick'lere yayılır ve FPS düşmez.
 * 3. Bulgular DiscoveredSites'a yazılır; orada komşu chunk'lar tek base olarak birleştirilir (chunk unload olunca bulgu silinir).
 * 4. Sonuçlar her karede Gizmos ile (duvar arkasından görünür şekilde) ve HUD'da çizilir.
 */
public class BaseFinderModule extends Module implements ChunkTracker.Listener {
	private static final int RESCAN_INTERVAL_TICKS = 100;
	private static final int SITE_SORT_INTERVAL_TICKS = 10;
	private static final int MAX_BOXES_PER_FRAME = 800;
	private static final int MAX_HUD_SITES = 3;
	/** Liste satırında en fazla bu kadar blok türü yazılır; tamamı "neden işaretlendi" kartındadır. */
	private static final int MAX_CONTENT_ITEMS = 4;
	/** Potansiyel haritası, oyuncunun chunk'ı ortada olmak üzere her yöne bu kadar chunk gösterir (8 chunk = 128 blok). */
	private static final int MAP_RADIUS = 8;
	private static final int MAP_CELLS = 2 * MAP_RADIUS + 1;
	private static final int MAP_CELL_SIZE = 4;
	/** Harita sağ kenarda, dikeyde ortada durur: üst köşeler listelerin, alt köşeler sohbetin ve modül listesinin. */
	private static final int MAP_MARGIN = 4;
	private static final int COLOR_MAP_UNLOADED = 0x30FFFFFF;
	private static final int COLOR_MAP_EMPTY = 0x60FFFFFF;
	/** Daha önce taranmış ama şu an yüklü olmayan chunk (bkz. ChunkCoverage). */
	private static final int COLOR_MAP_SEEN = 0x4060A5FA;
	/** Yer hedefine yatayda bu kadar yaklaşınca varılmış sayılır. */
	private static final double TARGET_ARRIVAL = 24.0;
	/** Bölge hedefinde en yakın taranmamış chunk bu kadar chunk içinde aranır. */
	private static final int UNSEEN_SEARCH_RADIUS = 48;
	/** Kamp eşiğinin altında ama boş da değil: tek tük sandık, yatak ya da tezgah. */
	private static final int COLOR_MAP_TRACE = 0xD07C8AA5;
	private static final int MAP_CELL_ALPHA = 0xD0000000;
	/** Nişangah bir yerin merkezine bu açıdan (8 derece) daha yakın bakıyorsa o yerin kartı gösterilir. */
	private static final double FOCUS_COSINE = Math.cos(Math.toRadians(8.0));
	/** Dünyada en fazla bu kadar hatırlanan yer yazılır (en yakınlar); daha fazlası ekranı doldurur, haritada hepsi var. */
	private static final int MAX_REMEMBERED_LABELS = 8;
	/** Hatırlanan yerin merkezi canlı bir yerin çerçevesine bu kadar yakınsa o yer zaten ekranda: tekrar yazılmaz. */
	private static final double REMEMBERED_LIVE_MARGIN = 16.0;
	private static final int REMEMBERED_ALPHA = 0xB0000000;
	private static final String[] RELATIVE_ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
	/** Minecraft yaw'ı: 0 = güney, 90 = batı, 180 = kuzey, 270 = doğu. */
	private static final String[] COMPASS = {"G", "GB", "B", "KB", "K", "KD", "D", "GD"};
	private static final String[] COMPASS_NAMES = {"Güney", "Güneybatı", "Batı", "Kuzeybatı", "Kuzey", "Kuzeydoğu", "Doğu", "Güneydoğu"};

	private final BooleanSetting baseBoxes = addSetting(new BooleanSetting("baseboxes", "Base ESP (çerçeve)", true));
	private final BooleanSetting boxes = addSetting(new BooleanSetting("boxes", "Blok kutuları", true));
	private final BooleanSetting enderChests = addSetting(new BooleanSetting("enderchests", "Ender sandıkları", true));
	private final BooleanSetting craftingTables = addSetting(new BooleanSetting("craftingtables", "Çalışma masaları", true));
	private final BooleanSetting portals = addSetting(new BooleanSetting("portals", "Nether portalları", true));
	/** Bulunan yerin bilgisi nerede yazsın: her biri ayrı açılır; aynı bilgi tekrarlanmasın diye yalnızca liste açık gelir. */
	private final BooleanSetting infoList = addSetting(new BooleanSetting("infolist", "Bilgi: sol üst liste", true));
	private final BooleanSetting infoLabel = addSetting(new BooleanSetting("infolabel", "Bilgi: base üstünde yazı", false));
	private final BooleanSetting infoCard = addSetting(new BooleanSetting("infocard", "Bilgi: bakınca kart", false));
	private final BooleanSetting tracers = addSetting(new BooleanSetting("tracers", "Yön çizgileri", true));
	private final BooleanSetting details = addSetting(new BooleanSetting("details", "Yazılarda içerik özeti", false));
	private final BooleanSetting notify = addSetting(new BooleanSetting("notify", "Yeni base bildirimi", true));
	private final BooleanSetting noticeCard = addSetting(new BooleanSetting("noticecard", "Bildirim: ekranda kart", true));
	private final BooleanSetting noticeChat = addSetting(new BooleanSetting("noticechat", "Bildirim: sohbet mesajı", false));
	private final BooleanSetting noticeSound = addSetting(new BooleanSetting("noticesound", "Bildirim: ses", true));
	private final ChoiceSetting noticePlace = addSetting(new ChoiceSetting("noticeplace", "Bildirim yeri", 0, "Altta", "Üstte"));
	private final IntSetting noticeSeconds = addSetting(new IntSetting("noticeseconds", "Bildirim süresi (sn)", 3, 2, 10, 1));
	private final IntSetting noticeScore = addSetting(new IntSetting("noticescore", "Bildirim için en az puan", 0, 0, 100, 5));
	private final IntSetting range = addSetting(new IntSetting("range", "Kutu menzili", 128, 32, 256, 32));
	private final IntSetting baseRange = addSetting(new IntSetting("baserange", "Base ESP menzili", 128, 32, 512, 32));
	private final IntSetting minScore = addSetting(new IntSetting("minscore", "Min. base puanı", 0, 0, 100, 5));
	private final BooleanSetting villages = addSetting(new BooleanSetting("villages", "Köyleri göster", false));
	private final BooleanSetting sortByScore = addSetting(new BooleanSetting("sortbyscore", "HUD: puana göre sırala", false));
	private final BooleanSetting potentialMap = addSetting(new BooleanSetting("potentialmap", "Chunk potansiyel haritası", true));
	private final BooleanSetting growth = addSetting(new BooleanSetting("growth", "Büyüme izleri (kelp, ametist, sarmaşık)", true));
	private final BooleanSetting lights = addSetting(new BooleanSetting("lights", "Işık izleri (yer altındaki meşale, fener; gizlenmiş ışık)", true));
	private final BooleanSetting remembered = addSetting(new BooleanSetting("remembered", "Hatırlanan yerleri dünyada göster", true));
	private final IntSetting rememberedRange = addSetting(new IntSetting("rememberedrange", "Hatırlanan yer menzili", 2000, 250, 10000, 250));
	private final BooleanSetting stray = addSetting(new BooleanSetting("stray", "Tekil izleri göster (tek ender sandığı vb.)", false));
	private final BooleanSetting target = addSetting(new BooleanSetting("target", "Av hedefine yön çizgisi", true));

	private final ChunkTracker tracker;
	private final DiscoveredSites sites;
	private final ChunkScanQueue queue;
	/** Sadece o an yüklü chunk'ların blok işaretleri; chunk unload olunca silinir. */
	private final Long2ObjectMap<List<Marker>> markers = new Long2ObjectOpenHashMap<>();
	/** Chunk başına, yerinde görünmeyip sunucunun blok varlığı listesinden bulunan blok sayısı. */
	private final Long2IntMap hiddenByChunk = new Long2IntOpenHashMap();

	/** Daha önce bildirimi yapılmış base'lerin chunk'ları; aynı base büyüdükçe tekrar tekrar haber verilmesin. */
	private final LongSet announcedChunks = new LongOpenHashSet();
	/** Bulunan yerlerin kalıcı kaydı (bkz. SiteMemory); Base Haritası da buradan okur. */
	private final SiteMemory memory = new SiteMemory();
	/** Menzildeki, şu an yüklü olmayan (canlı karşılığı olmayan) hatırlanan yerler; sıralama tick'inde hazırlanır. */
	private List<SiteMemory.Entry> rememberedNearby = List.of();

	/** Son taramalarda kapalı sayılan kategoriler; ayarlar değişince yeniden tarama tetiklemek için tutulur. */
	private Set<BlockCategory> disabledCategories = EnumSet.noneOf(BlockCategory.class);
	private List<Site> nearestSites = List.of();
	private List<SitePanel.Row> hudRows = List.of();
	private String hudChip = "";
	/** Nişangahın baktığı yerin kartı; hiçbir yere bakılmıyorsa null. */
	private SitePanel.@Nullable Card focusCard;
	private int ticksSinceSort;
	/** Potansiyel haritasının hücre renkleri, satır satır (kuzey üstte); her hücre bir chunk. */
	private final int[] mapColors = new int[MAP_CELLS * MAP_CELLS];
	/** Haritanın ortasındaki chunk; oyuncu başka chunk'a geçince harita kayar. */
	private int mapChunkX;
	private int mapChunkZ;
	/** Av hedefinde yön çizgisinin gittiği nokta (yer ya da bölgedeki en yakın taranmamış chunk); hedef yoksa null. */
	private @Nullable Vec3 targetAim;
	private String targetInfo = "";

	public BaseFinderModule(ChunkTracker tracker, DiscoveredSites sites) {
		super("basefinder", "Base Finder", "Sandık, shulker, spawner, redstone ve farm bulur; base'leri çerçeveler",
				Category.FINDER, InputConstants.KEY_B);
		this.tracker = tracker;
		this.sites = sites;
		this.queue = new ChunkScanQueue(tracker, RESCAN_INTERVAL_TICKS);
		tracker.addListener(this);
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled()) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		if (isEnabled() && (BlockClassifier.isInteresting(oldState) || BlockClassifier.isInteresting(newState))) {
			queue.enqueueUrgent(chunkKey);
		}
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		markers.remove(chunkKey);
		hiddenByChunk.remove(chunkKey);
	}

	@Override
	public void onLevelChange() {
		announcedChunks.clear();
		memory.close();
		rememberedNearby = List.of();
		clearScanState();
	}

	private void clearScanState() {
		Toasts.clearDiscovery();
		markers.clear();
		hiddenByChunk.clear();
		queue.clear();
		nearestSites = List.of();
		hudRows = List.of();
		focusCard = null;
	}

	@Override
	protected void onEnable() {
		queue.enqueueAll();
	}

	@Override
	protected void onDisable() {
		clearScanState();
		memory.save();
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}

		// Ayar değişti: eski tarama sonuçları kapatılan blokları içeriyor (ya da açılanı içermiyor); her chunk baştan taranmalı
		Set<BlockCategory> disabled = disabledCategories();
		if (!disabled.equals(disabledCategories)) {
			disabledCategories = disabled;
			queue.enqueueAll();
		}

		queue.tick((key, chunk) -> {
			ChunkScanResult result = ChunkScanner.scan(mc.level, chunk, disabledCategories);
			if (result == null) {
				markers.remove(key);
				hiddenByChunk.remove(key);
				sites.update(key, null);
			} else {
				markers.put(key, result.markers());
				if (result.hidden() > 0) {
					hiddenByChunk.put(key, result.hidden());
				} else {
					hiddenByChunk.remove(key);
				}
				sites.update(key, result.finding());
			}
		});

		if (++ticksSinceSort >= SITE_SORT_INTERVAL_TICKS) {
			ticksSinceSort = 0;
			memory.open(mc, mc.level);
			for (Site site : sites.sites()) {
				memory.remember(site);
			}
			memory.saveIfDue();
			rememberedNearby = collectRemembered(mc.player.position());
			nearestSites = collectNearestSites(mc.player.position());
			refreshPotentialMap(mc.player);
			announceNewSites(mc.player);
			updateTarget(mc);
		}
		// Her tick: oklar oyuncunun baktığı yöne göre döndüğü için satırlar sıralamadan daha sık yenilenmeli
		if (infoList.get()) {
			buildHud(mc.player);
		}
		focusCard = infoCard.get() ? buildFocusCard(mc.player) : null;
	}

	private Set<BlockCategory> disabledCategories() {
		Set<BlockCategory> disabled = EnumSet.noneOf(BlockCategory.class);
		if (!enderChests.get()) {
			disabled.add(BlockCategory.ENDER_CHEST);
		}
		if (!craftingTables.get()) {
			disabled.add(BlockCategory.CRAFTING_TABLE);
		}
		if (!portals.get()) {
			disabled.add(BlockCategory.PORTAL);
		}
		if (!growth.get()) {
			disabled.add(BlockCategory.KELP_GROWTH);
			disabled.add(BlockCategory.AMETHYST_GROWTH);
			disabled.add(BlockCategory.VINE_GROWTH);
		}
		if (!lights.get()) {
			disabled.add(BlockCategory.LIGHT);
			disabled.add(BlockCategory.HIDDEN_LIGHT);
		}
		return disabled;
	}

	private List<Site> collectNearestSites(Vec3 origin) {
		List<Site> sorted = new ArrayList<>(sites.sites());
		sorted.removeIf(site -> !isShown(site, origin));
		Comparator<Site> byDistance = Comparator.comparingDouble(site -> site.center().distanceToSqr(origin));
		// Puana göre: en değerli hedef en üstte; eşit puanlılar (ve puansız tipler) yakından uzağa
		sorted.sort(sortByScore.get() ? Comparator.comparingInt(Site::score).reversed().thenComparing(byDistance) : byDistance);
		return sorted.size() > MAX_HUD_SITES ? List.copyOf(sorted.subList(0, MAX_HUD_SITES)) : sorted;
	}

	/** Bulunan yerlerin kalıcı kaydı; Base Haritası çizer, kayıt silebilir. */
	public SiteMemory memory() {
		return memory;
	}

	/**
	 * Dünyada yazıyla gösterilecek hatırlanan yerler: menzilde olan ve yakınında canlı (şu an yüklü) bir karşılığı
	 * olmayanlar. Canlı olanı zaten çerçevesi ve yazısıyla çiziliyor; ikinci bir yazı karışıklık olurdu.
	 */
	private List<SiteMemory.Entry> collectRemembered(Vec3 origin) {
		if (!remembered.get()) {
			return List.of();
		}
		double range = rememberedRange.get();
		List<SiteMemory.Entry> nearby = new ArrayList<>();
		for (SiteMemory.Entry entry : memory.entries()) {
			if (entry.horizontalDistanceSq(origin.x, origin.z) > range * range || !isRememberedShown(entry)) {
				continue;
			}
			boolean live = false;
			for (Site site : sites.sites()) {
				if (site.bounds().inflate(REMEMBERED_LIVE_MARGIN).contains(entry.center())) {
					live = true;
					break;
				}
			}
			if (!live) {
				nearby.add(entry);
			}
		}
		nearby.sort(Comparator.comparingDouble(entry -> entry.horizontalDistanceSq(origin.x, origin.z)));
		return nearby.size() > MAX_REMEMBERED_LABELS ? List.copyOf(nearby.subList(0, MAX_REMEMBERED_LABELS)) : nearby;
	}

	/** Hatırlanan yerde de ayar filtreleri geçerli: puan eşiği yalnızca oyuncu yerleşimlerine uygulanır. */
	private boolean isRememberedShown(SiteMemory.Entry entry) {
		if (entry.type() == SiteType.STRAY) {
			return stray.get();
		}
		return !entry.type().isPlayerBase() || entry.score() >= minScore.get();
	}

	/**
	 * Av hedefinin yön noktasını yeniler. Yere varınca (yatayda TARGET_ARRIVAL blok) ya da bölge yeterince taranınca
	 * hedef kalkar ve haber verilir. Bölgenin içindeyken çizgi en yakın taranmamış chunk'a döner: böylece bölge şerit
	 * şerit, boşluk bırakmadan taranır.
	 */
	private void updateTarget(Minecraft mc) {
		HuntTarget.Target hunt = HuntTarget.get();
		LocalPlayer player = mc.player;
		if (hunt == null || player == null || mc.level == null || !hunt.dimension().equals(mc.level.dimension().identifier().toString())) {
			targetAim = null;
			return;
		}
		if (hunt.kind() == HuntTarget.Kind.SITE) {
			double dx = hunt.x() + 0.5 - player.getX();
			double dz = hunt.z() + 0.5 - player.getZ();
			if (dx * dx + dz * dz <= TARGET_ARRIVAL * TARGET_ARRIVAL) {
				Toasts.show("Base Finder", Lang.t("Hedefe vardın: ") + hunt.label(), hunt.color());
				AlertSounds.play(AlertSounds.Alert.ARRIVAL);
				HuntTarget.clear();
				targetAim = null;
				return;
			}
			targetAim = new Vec3(hunt.x() + 0.5, hunt.y() + 0.5, hunt.z() + 0.5);
			targetInfo = "X " + hunt.x() + " Y " + hunt.y() + " Z " + hunt.z();
			return;
		}
		ChunkCoverage coverage = ChunkCoverage.instance();
		if (coverage == null) {
			targetAim = null;
			return;
		}
		double covered = HuntPlanner.coverage(coverage, hunt.cellX(), hunt.cellZ());
		if (covered >= HuntPlanner.MAX_COVERAGE) {
			Toasts.show("Base Finder", Lang.t("Bölge tarandı: ") + hunt.label() + " (%" + Math.round(covered * 100) + ")", hunt.color());
			HuntTarget.clear();
			targetAim = null;
			return;
		}
		boolean inside = HuntPlanner.cellOf(player.getX()) == hunt.cellX() && HuntPlanner.cellOf(player.getZ()) == hunt.cellZ();
		int[] unseen = inside ? HuntPlanner.nearestUnseen(coverage, hunt.cellX(), hunt.cellZ(), player.getX(), player.getZ(), UNSEEN_SEARCH_RADIUS) : null;
		double y = Math.max(player.getY(), mc.level.getSeaLevel());
		targetAim = unseen != null ? new Vec3(unseen[0], y, unseen[1]) : new Vec3(hunt.x() + 0.5, y, hunt.z() + 0.5);
		targetInfo = Lang.t("bölge %") + Math.round(covered * 100) + Lang.t(" tarandı") + (unseen != null ? Lang.t(" · taranmamış yere") : "");
	}

	/** Hiçbir chunk'ı daha önce duyurulmamış yerleri haber verir; aynı anda bulunanlar tek, kısa bir bildirimde toplanır. */
	/** Oyuncu yerleşimlerinde bildirim için ayrıca en az puan aranır. */
	private boolean isNoticeable(Site site) {
		return isRelevant(site) && (!site.type().isPlayerBase() || site.score() >= noticeScore.get());
	}

	private void announceNewSites(LocalPlayer player) {
		Site best = null;
		int found = 0;
		for (Site site : sites.sites()) {
			boolean known = false;
			for (long chunk : site.chunks()) {
				known |= !announcedChunks.add(chunk);
			}
			if (known || !notify.get() || !isNoticeable(site)) {
				continue;
			}
			found++;
			if (best == null || site.score() > best.score()) {
				best = site;
			}
		}
		if (best == null) {
			return;
		}
		if (noticeChat.get()) {
			String text = title(best) + " " + direction(player, best);
			Toasts.show("Base Finder", found > 1 ? text + " §7+" + Lang.count(found - 1, " yer") : text, best.type().color());
		}
		if (noticeCard.get()) {
			String extra = found > 1 ? " · +" + Lang.count(found - 1, " yer") : "";
			Vec3 origin = player.position();
			String way = Lang.t(COMPASS_NAMES[octant(yawTo(origin, best.center()))]);
			// Köy, tarla gibi puansız yerlerde kart yerin adını yazar, puan sütunu çizilmez
			boolean base = best.type().isPlayerBase();
			Toasts.discovery(base ? Lang.t("Yeni üs bulundu") : best.type().label(), Math.round(best.center().distanceTo(origin)) + " m · " + way + extra,
					base ? best.score() : 0, noticeSeconds.get(), noticePlace.get() == 1);
		}
		if (noticeSound.get()) {
			AlertSounds.play(switch (best.type()) {
				case LARGE_BASE -> AlertSounds.Alert.LARGE_BASE;
				case BASE -> AlertSounds.Alert.BASE;
				case CAMP -> AlertSounds.Alert.CAMP;
				default -> AlertSounds.Alert.PLACE;
			});
		}
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Camera camera = context.camera();
		Vec3 cameraPos = camera.position();
		Vec3 tracerStart = EspDraw.tracerStart(camera);

		if (boxes.get()) {
			drawBlockBoxes(camera);
		}

		for (Site site : sites.sites()) {
			if (!isShown(site, cameraPos)) {
				continue;
			}
			if (baseBoxes.get()) {
				// Base ESP: base'e ait tüm blokları saran tek bir çerçeve
				EspDraw.frame(site.bounds().inflate(0.25), site.type().color(), 3.0F, cameraPos);
			}
			if (tracers.get()) {
				EspDraw.tracer(tracerStart, site.center(), site.type().color(), 1.5F, cameraPos);
			}
			if (infoLabel.get()) {
				drawLabel(cameraPos, site);
			}
		}
		for (SiteMemory.Entry entry : rememberedNearby) {
			drawRememberedLabel(cameraPos, entry);
		}
		HuntTarget.Target hunt = HuntTarget.get();
		Vec3 aim = targetAim;
		if (target.get() && hunt != null && aim != null) {
			EspDraw.tracer(tracerStart, aim, hunt.color(), 2.5F, cameraPos);
			double distance = aim.distanceTo(cameraPos);
			EspDraw.label("⌖ " + hunt.label(), Math.round(distance) + " m", aim.add(0.0, 2.0, 0.0), hunt.color(), true, cameraPos);
		}
	}

	/** Hatırlanan (şu an yüklü olmayan) yer: soluk renkte, "hafıza" işaretiyle ve uzaklığıyla. */
	private static void drawRememberedLabel(Vec3 cameraPos, SiteMemory.Entry entry) {
		Vec3 pos = entry.center().add(0.0, 1.5, 0.0);
		double distance = pos.distanceTo(cameraPos);
		String title = entry.type().isPlayerBase() ? entry.type().label() + " (" + entry.score() + "p)" : entry.type().label();
		int color = entry.type().color() & 0x00FFFFFF | REMEMBERED_ALPHA;
		EspDraw.label("⌚ " + title, Math.round(distance) + " m", pos, color, false, cameraPos);
	}

	/** Ayarlardaki filtrelerden geçiyor mu? Puan eşiği sadece oyuncu yerleşimlerine (kamp / base / büyük base) uygulanır. */
	private boolean isRelevant(Site site) {
		if (site.type() == SiteType.VILLAGE) {
			return villages.get();
		}
		if (site.type() == SiteType.STRAY) {
			return stray.get();
		}
		return !site.type().isPlayerBase() || site.score() >= minScore.get();
	}

	private boolean isShown(Site site, Vec3 origin) {
		return isRelevant(site) && inBaseRange(site, origin);
	}

	/**
	 * "Base (34p)": oyuncu yerleşimlerinde puan da yazılır ki hangisinin daha değerli olduğu görülsün. Büyüme izinde
	 * hangi izin bulunduğu yazılır ("Uzun süre yüklü alan: 9 tam büyümüş kelp").
	 */
	private static String title(Site site) {
		if (site.type() == SiteType.LOADED_AREA && !site.reasons().isEmpty()) {
			return site.type().label() + ": " + site.reasons().get(0).text();
		}
		return site.type().isPlayerBase() ? site.type().label() + " (" + site.score() + "p)" : site.type().label();
	}

	/** Base'in en yakın noktası menzilde mi? Merkeze değil kutuya bakılır ki büyük bir base'in içindeyken kaybolmasın. */
	private boolean inBaseRange(Site site, Vec3 origin) {
		double maxDistance = baseRange.get();
		return site.bounds().distanceToSqr(origin) <= maxDistance * maxDistance;
	}

	private void drawBlockBoxes(Camera camera) {
		Vec3 cameraPos = camera.position();
		double maxDistance = range.get();
		double maxDistanceSqr = maxDistance * maxDistance;
		int drawn = 0;

		for (Long2ObjectMap.Entry<List<Marker>> entry : markers.long2ObjectEntrySet()) {
			if (!EspDraw.chunkInRange(entry.getLongKey(), cameraPos, maxDistance)) {
				continue;
			}
			for (Marker marker : entry.getValue()) {
				AABB box = marker.box();
				// Ekran dışındaki kutular sınıra sayılmaz: bakılan yöndekiler başka yöndekiler yüzünden kesilmesin
				if (box.distanceToSqr(cameraPos) > maxDistanceSqr || !EspDraw.box(box, marker.color(), cameraPos)) {
					continue;
				}
				if (++drawn >= MAX_BOXES_PER_FRAME) {
					return;
				}
			}
		}
	}

	private void drawLabel(Vec3 cameraPos, Site site) {
		Vec3 pos = site.center().add(0.0, 1.5, 0.0);
		double distance = pos.distanceTo(cameraPos);
		EspDraw.label(title(site), (details.get() ? site.summary() + " · " : "") + Math.round(distance) + " m", pos, site.type().color(), true, cameraPos);
	}

	/**
	 * Çevredeki her chunk'ı base potansiyeline göre renklendirir. Liste ve çerçeveler "nerede base var" der; harita
	 * ise taranan alanın tamamını bir bakışta gösterir: nereler boş, izler hangi yöne yoğunlaşıyor, base hangi
	 * chunk'lara yayılıyor. Renkler base kademeleriyle aynıdır (sarı kamp, turuncu base, pembe büyük base).
	 */
	private void refreshPotentialMap(LocalPlayer player) {
		if (!potentialMap.get()) {
			return;
		}
		mapChunkX = SectionPos.blockToSectionCoord(player.getX());
		mapChunkZ = SectionPos.blockToSectionCoord(player.getZ());
		for (int row = 0; row < MAP_CELLS; row++) {
			for (int column = 0; column < MAP_CELLS; column++) {
				// Kuzey (-Z) üstte, doğu (+X) sağda
				long key = ChunkPos.pack(mapChunkX + column - MAP_RADIUS, mapChunkZ + row - MAP_RADIUS);
				mapColors[row * MAP_CELLS + column] = potentialColor(key);
			}
		}
	}

	private int potentialColor(long chunkKey) {
		if (!tracker.isLoaded(chunkKey)) {
			// Daha önce geçilmiş (taranmış) ama şu an yüklü olmayan chunk: boş yerden ayırt edilsin
			ChunkCoverage coverage = ChunkCoverage.instance();
			return coverage != null && coverage.seen(ChunkPos.getX(chunkKey), ChunkPos.getZ(chunkKey)) ? COLOR_MAP_SEEN : COLOR_MAP_UNLOADED;
		}
		int score = sites.chunkScore(chunkKey);
		if (score <= 0) {
			return COLOR_MAP_EMPTY;
		}
		SiteType tier = SiteType.tier(score);
		if (tier == null && sites.chunkHasGrowth(chunkKey)) {
			// Base kademesine ulaşmayan izli chunk soluk gri değil kendi renginde: "burada biri uzun süre durdu"
			return SiteType.LOADED_AREA.color() & 0x00FFFFFF | MAP_CELL_ALPHA;
		}
		return tier == null ? COLOR_MAP_TRACE : tier.color() & 0x00FFFFFF | MAP_CELL_ALPHA;
	}

	/** HUD panelinin satırlarını hazırlar; çizim (onHud) her karede sadece bu hazır veriyi basar. */
	private void buildHud(LocalPlayer player) {
		hudChip = Lang.count(sites.sites().stream().filter(this::isRelevant).count(), " yer");
		// Sunucunun gizlediği ama blok varlığı listesinden yakalanan blok sayısı: 0'dan büyükse yöntem bu sunucuda işliyor
		int hidden = hiddenByChunk.values().intStream().sum();
		if (hidden > 0) {
			hudChip += " · " + hidden + Lang.t(" gizli");
		}

		List<SitePanel.Row> rows = new ArrayList<>(nearestSites.size() + 1);
		HuntTarget.Target hunt = HuntTarget.get();
		if (target.get() && hunt != null && targetAim != null) {
			String title = Lang.t("Hedef: ") + hunt.label();
			rows.add(new SitePanel.Row(title, place(player, targetAim), targetInfo, SitePanel.NO_SCORE, hunt.color()));
		}
		for (Site site : nearestSites) {
			rows.add(new SitePanel.Row(site.type().label(), place(player, site.center()), content(site), score(site), site.type().color()));
		}
		hudRows = rows;
	}

	/** Listede gösterilen kısa içerik özeti: puana en çok katkı yapan birkaç blok türü ("7 depo, 1 shulker"). */
	private static String content(Site site) {
		StringJoiner joiner = new StringJoiner(", ");
		List<Site.Reason> reasons = site.reasons();
		for (int i = 0; i < Math.min(reasons.size(), MAX_CONTENT_ITEMS); i++) {
			joiner.add(reasons.get(i).text());
		}
		return joiner.toString();
	}

	/** Panelde ve kartta gösterilecek puan: sadece puanla derecelendirilen oyuncu yerleşimlerinde anlamlıdır. */
	private static int score(Site site) {
		return site.type().isPlayerBase() ? site.score() : SitePanel.NO_SCORE;
	}

	/** "↗ 34m GD": oyuncunun bakışına göre ok, mesafe ve pusula yönü. */
	private static String direction(LocalPlayer player, Site site) {
		return direction(player, site.center());
	}

	/** atan2(-dx, dz): Minecraft'ın yaw tanımıyla aynı açı (0 = güney, saat yönünde artar). */
	private static float yawTo(Vec3 origin, Vec3 center) {
		return (float) Math.toDegrees(Math.atan2(origin.x - center.x, center.z - origin.z));
	}

	/** HUD kutusundaki yer: bakış yönüne göre ok, pusula yönü ve uzaklık. */
	private static String place(LocalPlayer player, Vec3 center) {
		Vec3 origin = player.position();
		float yaw = yawTo(origin, center);
		return Lang.t(COMPASS[octant(yaw)]) + " · " + Math.round(center.distanceTo(origin)) + " m " + RELATIVE_ARROWS[octant(yaw - player.getYRot())];
	}

	private static String direction(LocalPlayer player, Vec3 center) {
		Vec3 origin = player.position();
		float yawToSite = yawTo(origin, center);
		return RELATIVE_ARROWS[octant(yawToSite - player.getYRot())] + " " + Math.round(center.distanceTo(origin)) + "m " + Lang.t(COMPASS[octant(yawToSite)]);
	}

	/**
	 * Nişangahın baktığı yerin "neden işaretlendi" kartı; hiçbir yere bakılmıyorsa null.
	 * Bakılan yer, merkezi bakış yönüne açıca en yakın olandır (duvarın arkasındaki yere de bakılabilir);
	 * hiçbirinin merkezine bakılmıyorsa bakış çizgisinin içinden geçtiği çerçeve sayılır.
	 */
	private SitePanel.@Nullable Card buildFocusCard(LocalPlayer player) {
		Vec3 eyes = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		Vec3 reach = eyes.add(look.scale(baseRange.get()));
		Site focused = null;
		double best = FOCUS_COSINE;
		for (Site site : sites.sites()) {
			if (!isShown(site, eyes)) {
				continue;
			}
			Vec3 toSite = site.center().subtract(eyes);
			double distance = toSite.length();
			double cosine = distance < 1.0E-3 ? 0.0 : toSite.dot(look) / distance;
			if (cosine > best) {
				best = cosine;
				focused = site;
			} else if (focused == null && (site.bounds().contains(eyes) || site.bounds().clip(eyes, reach).isPresent())) {
				// Yakındaki büyük base'in merkezi nişangahtan uzak kalır; çerçevesinin içine bakmak da yeter
				focused = site;
			}
		}
		if (focused == null) {
			return null;
		}
		AABB bounds = focused.bounds();
		String info = direction(player, focused) + "  Y " + Mth.floor(bounds.minY) + ".." + Mth.floor(bounds.maxY)
				+ "  " + Lang.count(focused.chunks().size(), " chunk");
		String footer = focused.type().isPlayerBase() ? Lang.t("Toplam ") + Lang.count(focused.score(), " puan") : Lang.t("Puanla değil, blok türüne göre sınıflandı");
		return new SitePanel.Card(focused.type().label(), score(focused), focused.type().color(), info, focused.reasons(), footer);
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		Font font = Minecraft.getInstance().font;
		if (infoList.get()) {
			graphics.pose().pushMatrix();
			try {
				graphics.pose().translate(-6 * (1 - GlassMotion.hudEntry()), 0);
				SitePanel.drawList(graphics, font, "basefinder.list", "Base Finder", GlassHud.margin(), GlassHud.margin(), "Base Finder", hudChip, hudRows);
			} finally {
				graphics.pose().popMatrix();
			}
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (potentialMap.get() && player != null) {
			int size = HudGrid.size(MAP_CELLS, MAP_CELL_SIZE);
			// Harita chunk ızgarasına oturur ve ancak oyuncu başka chunk'a geçince kayar; arada sadece nokta ilerler
			double markerX = MAP_RADIUS + (player.getX() - SectionPos.sectionToBlockCoord(mapChunkX)) / 16.0;
			double markerY = MAP_RADIUS + (player.getZ() - SectionPos.sectionToBlockCoord(mapChunkZ)) / 16.0;
			HudGrid.draw(graphics, "basefinder.map", Lang.t("Base Finder haritası"), graphics.guiWidth() - MAP_MARGIN - size,
					(graphics.guiHeight() - size) / 2, MAP_CELLS, MAP_CELL_SIZE, mapColors, markerX, markerY);
		}
		// Kart en son çizilir: nişangahın yanında durduğu için haritayla çakışabilir ve üstte kalmalı
		if (focusCard != null) {
			SitePanel.drawCard(graphics, font, focusCard);
		}
	}

	/** Açıyı 45 derecelik 8 dilimden birine indirger (0 = tam karşı / güney). */
	private static int octant(float degrees) {
		return Mth.positiveModulo(Math.round(Mth.wrapDegrees(degrees) / 45.0F), 8);
	}
}
