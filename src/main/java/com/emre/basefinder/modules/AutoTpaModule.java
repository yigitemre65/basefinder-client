package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.emre.basefinder.util.Friends;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Işınlanma isteklerini kendiliğinden kabul eder: varsayılan olarak yalnızca arkadaş listesindekilerden (bkz.
 * Friends). "Buraya ışınlan" (tpahere) isteği kabul edilince oyuncu isteği gönderenin yanına gider ve tuzak olabilir;
 * o yüzden ayrıca açılmadıkça kabul edilmez. İstenirse belirli bir oyuncuya aralıklarla /tpa da gönderir.
 * "Herkese tpahere" açıksa tab listesindeki oyunculardan (arkadaşlar hariç) rastgele birine, tek tek /tpahere gönderir.
 *
 * İstek mesajları DonutSMP'nin İngilizce biçimine göre okunur ("X sent you a teleport request").
 */
public class AutoTpaModule extends Module {
	private static final Pattern FORMATTING = Pattern.compile("§.");
	private static final Pattern REQUEST = Pattern.compile("^(\\S+) sent you a teleport request$");
	private static final Path HERE_FILE = FabricLoader.getInstance().getConfigDir().resolve("basefinder").resolve("tpahere.properties");
	private static final Pattern PLAYER_NAME =Pattern.compile("^[A-Za-z0-9_]{3,16}$");
	private static final Pattern HERE_REQUEST =Pattern.compile("^(\\S+) sent you a teleport here request$");

	private final BooleanSetting everyone = addSetting(new BooleanSetting("everyone", "Herkesten kabul et (arkadaş olmasa da)", false));
	private final BooleanSetting acceptHere = addSetting(new BooleanSetting("here", "\"Buraya ışınlan\" isteklerini de kabul et", false));
	private final StringSetting acceptCommand = addSetting(new StringSetting("command", "Kabul komutu ({isim} = gönderen)", "/tpaccept {isim}", 64));
	private final IntSetting acceptDelay = addSetting(new IntSetting("delay", "Kabul gecikmesi (tick)", 10, 0, 100, 5));
	private final StringSetting sendTo = addSetting(new StringSetting("sendto", "Otomatik /tpa gönderilecek oyuncu (boş = gönderme)", "", 32));
	private final IntSetting sendInterval = addSetting(new IntSetting("interval", "Gönderme aralığı (saniye)", 30, 5, 300, 5));
	private final BooleanSetting hereAll = addSetting(new BooleanSetting("hereall", "Sunucudaki herkese /tpahere gönder (arkadaşlar hariç)", false));
	private final StringSetting hereCommand = addSetting(new StringSetting("herecommand", "Herkese gönderilecek komut ({isim} = oyuncu)", "/tpahere {isim}", 64));
	private final IntSetting hereInterval = addSetting(new IntSetting("hereinterval", "Herkese gönderme aralığı (saniye)", 5, 2, 60, 1));
	// Anahtar "herecooldown": eski "hererepeat" (10 dk) kayıtlı değeri yeni varsayılanı ezmesin
	private final IntSetting hereRepeat = addSetting(new IntSetting("herecooldown", "Aynı oyuncuya tekrar gönderme (dakika)", 60, 1, 1440, 5));

	private volatile @Nullable String pending;
	private int pendingTicks;
	private long nextSendAt;
	private long nextHereAt;
	/**
	 * küçük harfli isim -> son tpahere gönderme zamanı (ms). Oyun kapanıp açılınca ya da modül kapatılınca da
	 * bekleme sürsün diye {@link #HERE_FILE} dosyasında saklanır.
	 */
	private final Map<String, Long> hereSentAt = new HashMap<>();
	private boolean hereLoaded;

	public AutoTpaModule() {
		super("autotpa", "Auto Tpa", "Arkadaşlarından gelen ışınlanma isteklerini kendiliğinden kabul eder", Category.MISC, NO_KEY);
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay && isEnabled()) {
				onChat(message);
			}
		});
	}

	private void onChat(Component message) {
		String text = FORMATTING.matcher(message.getString()).replaceAll("").trim();
		Matcher request = REQUEST.matcher(text);
		Matcher here = HERE_REQUEST.matcher(text);
		String sender;
		if (request.matches()) {
			sender = request.group(1);
		} else if (here.matches() && acceptHere.get()) {
			sender = here.group(1);
		} else {
			return;
		}
		if (everyone.get() || Friends.isFriend(sender)) {
			pending = sender;
			pendingTicks = acceptDelay.get();
		}
	}

	@Override
	protected void onEnable() {
		pending = null;
		nextSendAt = 0;
		nextHereAt = 0;
	}

	private void loadHereSent() {
		hereLoaded = true;
		if (!Files.exists(HERE_FILE)) {
			return;
		}
		Properties properties = new Properties();
		try (Reader reader = Files.newBufferedReader(HERE_FILE)) {
			properties.load(reader);
		} catch (IOException | IllegalArgumentException e) {
			BaseFinderClient.LOGGER.warn("[Auto Tpa] {} okunamadı", HERE_FILE, e);
			return;
		}
		for (String name : properties.stringPropertyNames()) {
			try {
				hereSentAt.put(name, Long.parseLong(properties.getProperty(name)));
			} catch (NumberFormatException ignored) {
				// Bozuk satır atlanır
			}
		}
	}

	/** Süresi dolanlar atılarak kaydedilir, dosya büyümez. */
	private void saveHereSent(long now, long repeatMillis) {
		hereSentAt.values().removeIf(sentAt -> now - sentAt >= repeatMillis);
		Properties properties = new Properties();
		hereSentAt.forEach((name, sentAt) -> properties.setProperty(name, Long.toString(sentAt)));
		try {
			Files.createDirectories(HERE_FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(HERE_FILE)) {
				properties.store(writer, "Auto Tpa: tpahere gonderilen oyuncular (isim=zaman ms)");
			}
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("[Auto Tpa] {} yazılamadı", HERE_FILE, e);
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.player == null || mc.getConnection() == null) {
			return;
		}
		String sender = pending;
		if (sender != null && --pendingTicks <= 0) {
			pending = null;
			String command = acceptCommand.get().replace("{isim}", sender).trim();
			mc.getConnection().sendCommand(command.startsWith("/") ? command.substring(1) : command);
			mc.player.sendOverlayMessage(Component.literal(Lang.t("§aIşınlanma isteği kabul edildi: ") + sender));
		}
		String target = sendTo.get().trim();
		if (!target.isEmpty() && System.currentTimeMillis() >= nextSendAt) {
			nextSendAt = System.currentTimeMillis() + sendInterval.get() * 1000L;
			mc.getConnection().sendCommand("tpa " + target);
		}
		if (hereAll.get() && System.currentTimeMillis() >= nextHereAt) {
			sendHereToNext(mc);
		}
	}

	/**
	 * Tab listesinden rastgele bir oyuncuya tpahere gönderir: kendisi, arkadaşlar, geçersiz isimler (sunucunun tab
	 * listesine koyduğu süs satırları) ve son "tekrar" süresi içinde gönderilmiş olanlar atlanır. Her seferinde bir
	 * istek: sunucunun komut sınırına takılmamak için aralık ayarı korunur.
	 */
	private void sendHereToNext(Minecraft mc) {
		if (!hereLoaded) {
			loadHereSent();
		}
		long now = System.currentTimeMillis();
		long repeatMillis = hereRepeat.get() * 60_000L;
		String self = mc.player.getGameProfile().name();
		List<String> candidates = new ArrayList<>();
		for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
			String name = info.getProfile().name();
			if (!PLAYER_NAME.matcher(name).matches() || name.equalsIgnoreCase(self) || Friends.isFriend(name)) {
				continue;
			}
			Long sentAt = hereSentAt.get(name.toLowerCase(Locale.ROOT));
			if (sentAt == null || now - sentAt >= repeatMillis) {
				candidates.add(name);
			}
		}
		if (candidates.isEmpty()) {
			// Herkese gönderildi; yeni gelen ya da süresi dolan olunca devam edilir
			nextHereAt = now + 1000;
			return;
		}
		String name = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
		hereSentAt.put(name.toLowerCase(Locale.ROOT), now);
		saveHereSent(now, repeatMillis);
		nextHereAt = now + hereInterval.get() * 1000L;
		String command = hereCommand.get().replace("{isim}", name).trim();
		mc.getConnection().sendCommand(command.startsWith("/") ? command.substring(1) : command);
		BaseFinderClient.LOGGER.info("[Auto Tpa] tpahere gönderildi: {} (sırada {} oyuncu daha)", name, candidates.size() - 1);
	}
}
