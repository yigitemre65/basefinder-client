package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.scan.DiscoveredSites;
import com.emre.basefinder.scan.Site;
import com.emre.basefinder.scan.SiteType;
import com.emre.basefinder.setting.BlockListSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.emre.basefinder.util.AlertSounds;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Rastgele ışınlanma komutunu gönderir, varılan yeri tarar, boşsa yeniden ışınlanır. Yeterince yüksek puanlı bir base
 * ya da listedeki bloklardan biri bulununca durur ve sesle haber verir.
 *
 * Yalnızca komut gönderir: oyuncuyu yürütmez, blok kırmaz. Can azalınca, komut üst üste sonuç vermeyince ya da
 * ışınlanma sınırına gelince kendini kapatır; başıboş kalan bir döngü sunucuya sonsuza dek komut yollamasın.
 */
public class AutoRtpModule extends Module implements ChunkTracker.Listener {
	private static final String TITLE = "Oto RTP";
	private static final int COLOR_FOUND = 0xFF4CD964;
	private static final int COLOR_STOPPED = 0xFFFFAA00;
	private static final int TICKS_PER_SECOND = 20;
	private static final int MAX_COMMAND_LENGTH = 100;
	/** Bir tick'te bundan uzağa gitmek yürüyerek, uçarak ya da ender incisiyle olmaz: ışınlanmadır. */
	private static final double TELEPORT_DISTANCE = 300.0;
	private static final int MAX_FAILURES = 3;
	/** Bölge sunucusu değişirken oyuncu kısa süre yoktur; bundan uzun sürerse bağlantı gerçekten kopmuştur. */
	private static final int MAX_ABSENT_TICKS = 30 * TICKS_PER_SECOND;

	private final StringSetting command = addSetting(new StringSetting("command", "Komut", "/rtp", MAX_COMMAND_LENGTH));
	private final IntSetting scanSeconds = addSetting(new IntSetting("scanseconds", "Tarama süresi (sn)", 15, 5, 120, 5));
	private final IntSetting timeout = addSetting(new IntSetting("timeout", "Işınlanmayı bekleme (sn)", 30, 10, 180, 5));
	private final IntSetting minScore = addSetting(new IntSetting("minscore", "Durulacak base puanı (0 = kapalı)", 30, 0, 100, 5));
	private final BlockListSetting blocks = addSetting(new BlockListSetting("blocks", "Durulacak bloklar",
			List.of(Blocks.BEACON, Blocks.NETHERITE_BLOCK, Blocks.DIAMOND_BLOCK)));
	private final IntSetting healthLimit = addSetting(new IntSetting("health", "Can sınırı (yarım kalp, 0 = kapalı)", 10, 0, 19, 1));
	private final IntSetting maxTeleports = addSetting(new IntSetting("maxteleports", "En fazla ışınlanma (0 = sınırsız)", 50, 0, 500, 10));

	private final DiscoveredSites sites;
	private final Module baseFinder;
	private final ChunkScanQueue queue;

	private boolean scanning;
	private int phaseTicks;
	private int absentTicks;
	private int failures;
	private int teleports;
	private float lastHealth;
	private @Nullable Vec3 lastPosition;
	/** Son ışınlanmanın kalkış noktası; boyut ya da sunucu değiştiyse null. */
	private @Nullable Vec3 departure;
	private @Nullable ClientLevel lastLevel;
	private @Nullable String server;
	private @Nullable Block foundBlock;
	private String lastResult = "";

	public AutoRtpModule(ChunkTracker tracker, DiscoveredSites sites, Module baseFinder) {
		super("autortp", TITLE, "RTP komutunu tekrarlar, vardığı yeri tarar; base ya da seçtiğin blok çıkınca durup haber verir",
				Category.FINDER, NO_KEY);
		this.sites = sites;
		this.baseFinder = baseFinder;
		this.queue = new ChunkScanQueue(tracker, 100);
		tracker.addListener(this);
	}

	/** Oyuna girer girmez ışınlanmaya başlamasın: her seferinde elle açılır. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		failures = 0;
		teleports = 0;
		absentTicks = 0;
		queue.clear();
		foundBlock = null;
		departure = null;
		if (mc.player == null) {
			setEnabled(false);
			return;
		}
		if (minScore.get() > 0 && !baseFinder.isEnabled()) {
			// Base puanlarını o modül hesaplar
			baseFinder.setEnabled(true);
		}
		server = serverOf(mc);
		remember(mc.player, mc.level);
		sendCommand(mc.player);
	}

	@Override
	protected void onDisable() {
		queue.clear();
		foundBlock = null;
		lastPosition = null;
		lastLevel = null;
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled()) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onLevelChange() {
		queue.clear();
		foundBlock = null;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			if (++absentTicks > MAX_ABSENT_TICKS) {
				setEnabled(false);
			}
			return;
		}
		absentTicks = 0;
		if (!Objects.equals(server, serverOf(mc))) {
			setEnabled(false);
			return;
		}

		float health = player.getHealth();
		boolean hurt = health < lastHealth && health <= healthLimit.get();
		Vec3 before = lastPosition;
		boolean levelChanged = lastLevel != mc.level;
		remember(player, mc.level);
		if (hurt || player.isDeadOrDying()) {
			stop(player, Lang.t("can azaldı"), COLOR_STOPPED);
			return;
		}
		if (teleported(before, player.position(), levelChanged)) {
			departure = levelChanged ? null : before;
			teleports++;
			failures = 0;
			scanning = true;
			phaseTicks = 0;
			// Eski yerin blok isabeti yeni yere sayılmasın
			foundBlock = null;
			queue.clear();
			queue.enqueueAll();
			return;
		}

		phaseTicks++;
		if (!scanning) {
			if (phaseTicks >= timeout.get() * TICKS_PER_SECOND) {
				if (++failures >= MAX_FAILURES) {
					stop(player, Lang.t("komut ışınlamadı: ") + command.get(), COLOR_STOPPED);
				} else {
					sendCommand(player);
				}
			}
			return;
		}

		queue.tick((key, chunk) -> scan(player, chunk));
		String found = finding(player);
		if (found != null) {
			stop(player, Lang.t("Bulundu: ") + found, COLOR_FOUND);
		} else if (phaseTicks >= scanSeconds.get() * TICKS_PER_SECOND) {
			if (maxTeleports.get() > 0 && teleports >= maxTeleports.get()) {
				stop(player, teleports + Lang.t(" ışınlanmada bir şey çıkmadı"), COLOR_STOPPED);
			} else {
				sendCommand(player);
			}
		}
	}

	/** Oyuncu bu tick'te ışınlandı mı? Boyut ya da bölge sunucusu değişince dünya nesnesi yenilenir. */
	public static boolean teleported(@Nullable Vec3 before, Vec3 now, boolean levelChanged) {
		return before != null && (levelChanged || before.subtract(now).horizontalDistance() >= TELEPORT_DISTANCE);
	}

	/** Oyuncu yerleşimi sayılan, puanı yeten yer mi? Köy gibi doğal yerlerde durulmaz. */
	public static boolean worthStopping(SiteType type, int score, int minScore) {
		return minScore > 0 && score >= minScore
				&& (type == SiteType.LARGE_BASE || type == SiteType.BASE || type == SiteType.CAMP);
	}

	/**
	 * Yer, kalkış noktasına mı daha yakın? Işınlanınca eski chunk'lar kısa süre daha yüklü kalır; arkada bırakılan
	 * base ya da blok yeni yerin bulgusu sayılmasın.
	 */
	public static boolean leftBehind(@Nullable Vec3 departure, Vec3 now, double x, double z) {
		return departure != null && squared(departure, x, z) < squared(now, x, z);
	}

	private static double squared(Vec3 from, double x, double z) {
		return (from.x - x) * (from.x - x) + (from.z - z) * (from.z - z);
	}

	private @Nullable String finding(LocalPlayer player) {
		if (foundBlock != null) {
			return foundBlock.getName().getString();
		}
		for (Site site : sites.sites()) {
			if (worthStopping(site.type(), site.score(), minScore.get())
					&& !leftBehind(departure, player.position(), site.center().x, site.center().z)) {
				return site.type().label() + " (" + site.score() + ")";
			}
		}
		return null;
	}

	private void scan(LocalPlayer player, LevelChunk chunk) {
		Set<Block> targets = blocks.get();
		if (foundBlock != null || targets.isEmpty() || leftBehind(departure, player.position(),
				chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ())) {
			return;
		}
		for (LevelChunkSection section : chunk.getSections()) {
			// Palet eski blokları da tutabilir: önce ucuz kontrol, sonra gerçekten var mı diye bakılır
			if (section.hasOnlyAir() || !section.maybeHas(state -> targets.contains(state.getBlock()))) {
				continue;
			}
			for (int i = 0; i < SectionPos.SECTION_SIZE * SectionPos.SECTION_SIZE * SectionPos.SECTION_SIZE; i++) {
				Block block = section.getBlockState(i & 15, i >> 8, i >> 4 & 15).getBlock();
				if (targets.contains(block)) {
					foundBlock = block;
					return;
				}
			}
		}
	}

	private void sendCommand(LocalPlayer player) {
		scanning = false;
		phaseTicks = 0;
		String text = command.get().trim();
		if (text.startsWith("/")) {
			text = text.substring(1);
		}
		if (text.isEmpty()) {
			stop(player, Lang.t("komut boş"), COLOR_STOPPED);
			return;
		}
		player.connection.sendCommand(text);
	}

	private void stop(LocalPlayer player, String reason, int color) {
		setEnabled(false);
		lastResult = reason;
		Toasts.show(TITLE, reason, color);
		AlertSounds.play(color == COLOR_FOUND ? AlertSounds.Alert.RTP_FOUND : AlertSounds.Alert.RTP_STOPPED);
	}

	/** Testler için: son çalışmanın neden durduğu. */
	public String lastResult() {
		return lastResult;
	}

	private void remember(LocalPlayer player, @Nullable ClientLevel level) {
		lastHealth = player.getHealth();
		lastPosition = player.position();
		lastLevel = level;
	}

	private static @Nullable String serverOf(Minecraft mc) {
		ServerData data = mc.getCurrentServer();
		return data == null ? null : data.ip;
	}
}
