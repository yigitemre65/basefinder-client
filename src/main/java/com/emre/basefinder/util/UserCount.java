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

/**
 * Modu kaç kişinin kullandığını saymak için, oyuncu bir dünyadayken birkaç dakikada bir küçük bir sinyal gönderir.
 *
 * Gönderilen her şey: bu kuruluma özel rastgele bir numara ve mod sürümü. Oyuncu adı, sunucu, koordinat, base ya da ayar
 * gönderilmez. Sayım README'de, sitede ve modülün "Nasıl çalışır" sayfasında açıklanır; içerik değişirse oralar da
 * değişmeli. "Kullanıcı Sayımı" modülü kapatılınca hiçbir şey gönderilmez.
 */
public final class UserCount {
	/** Sayaç sunucusunun adresi. Boşsa hiçbir şey gönderilmez. */
	private static final String ENDPOINT = "https://basefinder-sayac.basefinder-client.workers.dev/ping";
	/** Yalnızca geliştirme ortamında: testler sinyali kendi yerel sunucusuna yönlendirir. */
	private static final String TEST_PROPERTY = "basefinder.countUrl";
	private static final long INTERVAL_MILLIS = Duration.ofMinutes(5).toMillis();
	private static final Duration TIMEOUT = Duration.ofSeconds(10);

	private static HttpClient client;
	/** Rastgele kurulum numarası; ilk sinyalde oluşturulur ve dosyada saklanır. */
	private static String id;
	private static long nextSend;

	private UserCount() {
	}

	/** Modül açıkken her tick çağrılır. */
	public static void tick(Minecraft mc) {
		String url = endpoint();
		if (url.isEmpty() || mc.player == null) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now >= nextSend) {
			nextSend = now + INTERVAL_MILLIS;
			if (id == null) {
				id = read();
			}
			if (id == null) {
				id = UUID.randomUUID().toString();
				write(id);
			}
			send(url);
		}
	}

	private static String endpoint() {
		return FabricLoader.getInstance().isDevelopmentEnvironment() ? System.getProperty(TEST_PROPERTY, "") : ENDPOINT;
	}

	private static void send(String url) {
		if (client == null) {
			client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
		}
		String version = FabricLoader.getInstance().getModContainer(BaseFinderClient.MOD_ID)
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT)
				.header("Content-Type", "application/json").header("User-Agent", "BaseFinder")
				.POST(HttpRequest.BodyPublishers.ofString("{\"id\":\"" + id + "\",\"v\":\"" + version + "\"}")).build();
		// Sonuç önemsiz: sunucuya ulaşılamazsa oyun etkilenmez, bir sonraki aralıkta yeniden denenir
		client.sendAsync(request, HttpResponse.BodyHandlers.discarding()).exceptionally(error -> null);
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
		nextSend = 0;
	}

	/** Testler için: bir sonraki sinyali beklemeden gönderilebilir yapar. */
	public static void dueForTest() {
		nextSend = 0;
	}
}
