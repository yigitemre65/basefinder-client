package com.emre.basefinder.util;

import com.emre.basefinder.BaseFinderClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Modu kaç kişinin kullandığını saymak için oyuncu bir dünyaya girince ve çıkınca birer küçük sinyal gönderir.
 * Arada düzenli sinyal yoktur; yalnızca giriş sinyali ulaşmazsa bir dakika sonra yeniden denenir.
 *
 * Gönderilen her şey: bu kuruluma özel rastgele bir numara, mod sürümü ve girdi/çıktı bilgisi. Oyuncu adı, sunucu,
 * koordinat, base ya da ayar gönderilmez. Sayım README'de, sitede ve modülün "Nasıl çalışır" sayfasında açıklanır; içerik
 * değişirse oralar da değişmeli. "Kullanıcı Sayımı" modülü kapatılınca oyuncu dünyadaysa son bir çıkış sinyali gider,
 * sonra hiçbir şey gönderilmez.
 */
public final class UserCount {
	/** Sayaç sunucusunun adresi. Boşsa hiçbir şey gönderilmez. */
	private static final String ENDPOINT = "https://basefinder-sayac.basefinder-client.workers.dev/ping";
	/** Yalnızca geliştirme ortamında: testler sinyali kendi yerel sunucusuna yönlendirir. */
	private static final String TEST_PROPERTY = "basefinder.countUrl";
	private static final long RETRY_MILLIS = Duration.ofMinutes(1).toMillis();
	private static final Duration TIMEOUT = Duration.ofSeconds(10);
	/** Oyun kapanırken çıkış sinyali için en fazla bu kadar beklenir. */
	private static final long EXIT_WAIT_SECONDS = 3;

	private static HttpClient client;
	/** Rastgele kurulum numarası; ilk girişte oluşturulur ve dosyada saklanır. */
	private static String id;
	/** Son gönderilen durum: oyuncu bir dünyada mı. */
	private static volatile boolean online;
	/** Giriş sinyali ulaşmadıysa bu zamandan önce yeniden denenmez. */
	private static volatile long retryAt;
	/** Sinyaller sırayla gider; çıkış, girişin önüne geçemez. */
	private static CompletableFuture<Void> queue = CompletableFuture.completedFuture(null);
	private static boolean exitHook;

	private UserCount() {
	}

	/** Modül açıkken her tick çağrılır; yalnızca durum değişince sinyal gönderir. */
	public static void tick(Minecraft mc) {
		if (mc.player == null) {
			leave();
		} else if (!online && System.currentTimeMillis() >= retryAt) {
			join();
		}
	}

	private static void join() {
		String url = endpoint();
		if (url.isEmpty()) {
			return;
		}
		if (id == null) {
			id = read();
		}
		if (id == null) {
			id = UUID.randomUUID().toString();
			write(id);
		}
		if (!exitHook) {
			exitHook = true;
			// Oyun dünyadayken kapatılır ya da çökerse de çıkış sinyali gitsin
			Runtime.getRuntime().addShutdownHook(new Thread(UserCount::leaveOnExit, "BaseFinder çıkış sinyali"));
		}
		online = true;
		send(url, true);
	}

	/** Oyuncu dünyadan çıkınca ya da modül kapatılınca çağrılır; zaten çıkmışsa bir şey yapmaz. */
	public static void leave() {
		if (online) {
			online = false;
			retryAt = 0;
			String url = endpoint();
			if (!url.isEmpty()) {
				send(url, false);
			}
		}
	}

	private static void leaveOnExit() {
		leave();
		try {
			queue.get(EXIT_WAIT_SECONDS, TimeUnit.SECONDS);
		} catch (InterruptedException | ExecutionException | TimeoutException e) {
			// Oyun zaten kapanıyor; sunucu kaydı bir süre sonra kendiliğinden düşürür
		}
	}

	private static String endpoint() {
		return FabricLoader.getInstance().isDevelopmentEnvironment() ? System.getProperty(TEST_PROPERTY, "") : ENDPOINT;
	}

	private static void send(String url, boolean joined) {
		if (client == null) {
			client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
		}
		String version = FabricLoader.getInstance().getModContainer(BaseFinderClient.MOD_ID)
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT)
				.header("Content-Type", "application/json").header("User-Agent", "BaseFinder")
				.POST(HttpRequest.BodyPublishers.ofString("{\"id\":\"" + id + "\",\"v\":\"" + version + "\",\"on\":" + joined + "}")).build();
		// Sunucuya ulaşılamazsa oyun etkilenmez
		queue = queue.thenCompose(done -> client.sendAsync(request, HttpResponse.BodyHandlers.discarding()))
				.handle((response, error) -> {
					if (joined && online && (error != null || response.statusCode() >= 500)) {
						retryAt = System.currentTimeMillis() + RETRY_MILLIS;
						online = false;
					}
					return null;
				});
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("basefinder").resolve("user-count-id.txt");
	}

	private static String read() {
		try {
			return Files.exists(file()) ? UUID.fromString(Files.readString(file()).trim()).toString() : null;
		} catch (IOException | IllegalArgumentException e) {
			return null;
		}
	}

	private static void write(String value) {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), value);
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Sayım numarası yazılamadı: {}", file(), e);
		}
	}

	/** Testler için: mod ilk kez kurulmuş gibi başlatır. */
	public static void resetForTest() throws IOException {
		Files.deleteIfExists(file());
		id = null;
		online = false;
		retryAt = 0;
	}
}
