package com.emre.basefinder.util;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Pattern;

/**
 * Oyuncu bir dünyaya girince yeni sürüm var mı diye bakar, varsa kendi sohbetine bir satır yazar. Oynarken yeniden bakmaz.
 * Sitedeki version.txt dosyasından yalnızca son sürümün
 * numarasını okur; oyuncu ya da kurulum hakkında hiçbir şey göndermez, dosya indirmez. Sürüm numarasına benzemeyen yanıt
 * yok sayılır ve bağlantı koda yazılıdır; yani site üzerinden oyuncuya başka bir metin ya da adres gösterilemez.
 */
public final class UpdateCheck {
	private static final URI SITE = URI.create("https://basefinder.basefinder-client.workers.dev/");
	private static final String VERSION_FILE = SITE + "version.txt";
	/** Yalnızca geliştirme ortamında: testler sorguyu kendi yerel sunucusuna yönlendirir. */
	private static final String TEST_PROPERTY = "basefinder.updateUrl";
	private static final Pattern VERSION = Pattern.compile("\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}(-[a-z]{1,10})?");
	private static final Duration TIMEOUT = Duration.ofSeconds(10);
	/** Sunucunun karşılama mesajları ve Discord daveti satırı yukarı itmesin diye girişten bu kadar tick sonra yazılır. */
	private static final int DELAY_TICKS = 160;

	private static HttpClient client;
	private static int ticksInWorld;
	/** Sitede görülen, kurulu olandan yeni sürüm; yoksa null. */
	private static volatile String newer;
	/** Bu oturumda en son haber verilen sürüm: aynı sürüm için ikinci kez yazılmaz. */
	private static String announced;

	private UpdateCheck() {
	}

	/** Modül açıkken her tick çağrılır. */
	public static void tick(Minecraft mc) {
		if (mc.player == null) {
			ticksInWorld = 0;
			return;
		}
		if (ticksInWorld++ == 0) {
			check();
		}
		String version = newer;
		if (version != null && !version.equals(announced) && ticksInWorld >= DELAY_TICKS) {
			announced = version;
			mc.player.sendSystemMessage(message(version));
		}
	}

	private static void check() {
		String url = FabricLoader.getInstance().isDevelopmentEnvironment() ? System.getProperty(TEST_PROPERTY, "") : VERSION_FILE;
		if (url.isEmpty()) {
			return;
		}
		if (client == null) {
			client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
		}
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT).header("User-Agent", "BaseFinder").build();
		// Siteye ulaşılamazsa oyun etkilenmez, bir sonraki girişte yeniden denenir
		client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept(response -> {
			String latest = response.body().trim();
			if (response.statusCode() == 200 && isNewer(latest, BaseFinderClient.version())) {
				newer = latest;
			}
		}).exceptionally(error -> null);
	}

	/** latest geçerli bir sürüm numarası ve installed'dan yeni mi? */
	public static boolean isNewer(String latest, String installed) {
		if (!VERSION.matcher(latest).matches()) {
			return false;
		}
		try {
			return Version.parse(latest).compareTo(Version.parse(installed)) > 0;
		} catch (VersionParsingException e) {
			return false;
		}
	}

	private static Component message(String version) {
		return Component.literal("§d[BaseFinder] §f" + Lang.t("Yeni sürüm çıktı: ") + "§a" + version + "§f. ")
				.append(Component.literal(Lang.t("Siteden indir")).withStyle(style -> style.withColor(ChatFormatting.AQUA)
						.withUnderlined(true).withClickEvent(new ClickEvent.OpenUrl(SITE))));
	}

	/** Testler için: oyun yeni açılmış gibi yeniden başlatır. */
	public static void resetForTest() {
		ticksInWorld = 0;
		newer = null;
		announced = null;
	}

	/** Testler için: oyuncu dünyaya yeniden girmiş gibi olur, haber verilen sürüm hatırlanır. */
	public static void rejoinForTest() {
		ticksInWorld = 0;
	}

	/** Testler için: bu oturumda haber verilen sürüm. */
	public static String announcedForTest() {
		return announced;
	}
}
