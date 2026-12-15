package com.emre.basefinder.market;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/**
 * DonutSMP'nin resmi API'si (api.donutsmp.net). Anahtar oyunda /api komutuyla alınır; sınır dakikada 250 istek.
 * İstekler arka planda gider; sonuçları oyunun ana thread'ine taşımak çağıranın işidir.
 */
public final class MarketApi {
	/** Sunucu anahtarı reddetti (HTTP 401). */
	public static final class UnauthorizedException extends IOException {
		public UnauthorizedException() {
			super("API anahtarı geçersiz");
		}
	}

	private static final String BASE = "https://api.donutsmp.net/v1/auction/";
	/** En yeni ilanlar önce: ucuz ilan konduğu anda ilk sayfada görünür. */
	private static final String NEWEST_FIRST = "{\"sort\":\"recently_listed\"}";
	private static final Duration TIMEOUT = Duration.ofSeconds(10);
	private static final int HTTP_OK = 200;
	private static final int HTTP_UNAUTHORIZED = 401;

	private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

	/** En yeni ilanların verilen sayfası (1'den başlar). */
	public CompletableFuture<String> newestListings(String apiKey, int page) {
		// API, arama/sıralama bilgisini GET isteğinin gövdesinde bekler
		return send(request(apiKey, "list/" + page).method("GET", HttpRequest.BodyPublishers.ofString(NEWEST_FIRST)).build());
	}

	/** Gerçekleşmiş son satışların verilen sayfası (1'den başlar). */
	public CompletableFuture<String> recentSales(String apiKey, int page) {
		return send(request(apiKey, "transactions/" + page).GET().build());
	}

	private static HttpRequest.Builder request(String apiKey, String path) {
		return HttpRequest.newBuilder(URI.create(BASE + path))
				.timeout(TIMEOUT)
				.header("Authorization", "Bearer " + apiKey)
				.header("Content-Type", "application/json");
	}

	private CompletableFuture<String> send(HttpRequest request) {
		return client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenCompose(response -> {
			if (response.statusCode() == HTTP_OK) {
				return CompletableFuture.completedFuture(response.body());
			}
			return CompletableFuture.failedFuture(response.statusCode() == HTTP_UNAUTHORIZED
					? new UnauthorizedException()
					: new IOException("HTTP " + response.statusCode()));
		});
	}
}
