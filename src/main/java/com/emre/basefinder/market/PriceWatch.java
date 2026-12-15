package com.emre.basefinder.market;

import com.emre.basefinder.donut.DonutLedger;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tek bir eşyanın ihale evinde görülen ilanlarını tutar ve en ucuzunu verir.
 *
 * İlanlar iki yoldan gelir: oyuncunun açtığı /ah menüsündeki eşyaların açıklaması (fiyat ve satıcı oradan okunur) ve
 * Market modülü açıksa API'den gelen yeni ilanlar. İlanın satılıp satılmadığı menüden bilinemediği için her görülme
 * {@link #MAX_AGE_MS} sonra unutulur; aynı ilan tekrar görülürse süresi yenilenir.
 *
 * Menü açıklamasındaki fiyat ve satıcı yazımı DonutSMP'de doğrulanmadı: "$" ile başlayan ilk tutar (fiyat kelimesi
 * geçen satır öncelikli) ve "Seller:" benzeri satır aranır.
 */
public final class PriceWatch {
	/**
	 * Görülen bir ilan.
	 *
	 * @param durability kalan dayanıklılık yüzdesi; bilinmiyorsa (API) -1
	 */
	public record Sighting(long price, String seller, int durability, boolean enchanted, long seenAt) {
		String identity() {
			return seller.toLowerCase(Locale.ROOT) + "/" + price + "/" + durability;
		}
	}

	private static final long MAX_AGE_MS = 30 * 60_000L;
	private static final int MAX_SIGHTINGS = 200;
	private static final Pattern FORMATTING = Pattern.compile("§.");
	private static final Pattern MONEY = Pattern.compile("\\$\\s?([0-9][0-9.,]*\\s?[KMBTkmbt]?)(?![A-Za-z0-9])");
	private static final Pattern PRICE_WORD = Pattern.compile("(?i)price|fiyat|cost|bedel");
	private static final Pattern SELLER = Pattern.compile("(?i)(?:seller|satıcı|satici|owner|sahibi)\\s*[:»>\\-]?\\s*([A-Za-z0-9_.]{3,17})");

	private final Map<String, Sighting> sightings = new LinkedHashMap<>();

	/**
	 * İlanı ekler (ya da süresini yeniler).
	 *
	 * @return ilan daha önce görülmemişse true
	 */
	public boolean add(Sighting sighting) {
		Sighting previous = sightings.remove(sighting.identity());
		sightings.put(sighting.identity(), sighting);
		if (sightings.size() > MAX_SIGHTINGS) {
			sightings.remove(sightings.keySet().iterator().next());
		}
		return previous == null;
	}

	/** Bayatlamış görülmeleri atar. */
	public void expire(long now) {
		sightings.values().removeIf(sighting -> now - sighting.seenAt() > MAX_AGE_MS);
	}

	public void clear() {
		sightings.clear();
	}

	public @Nullable Sighting cheapest() {
		return sightings.values().stream().min(Comparator.comparingLong(Sighting::price)).orElse(null);
	}

	/** En ucuzdan pahalıya ilk {@code limit} ilan. */
	public List<Sighting> cheapest(int limit) {
		List<Sighting> sorted = new ArrayList<>(sightings.values());
		sorted.sort(Comparator.comparingLong(Sighting::price));
		return sorted.subList(0, Math.min(limit, sorted.size()));
	}

	public int size() {
		return sightings.size();
	}

	/** İlan açıklamasındaki fiyat; bulunamazsa 0. Fiyat kelimesi geçen satır, geçmeyenlerden önce gelir. */
	public static long lorePrice(List<String> lore) {
		long fallback = 0L;
		for (String raw : lore) {
			String line = FORMATTING.matcher(raw).replaceAll("");
			Matcher money = MONEY.matcher(line);
			if (!money.find()) {
				continue;
			}
			long price = DonutLedger.parseMoney(money.group(1));
			if (price <= 0) {
				continue;
			}
			if (PRICE_WORD.matcher(line).find()) {
				return price;
			}
			if (fallback == 0L) {
				fallback = price;
			}
		}
		return fallback;
	}

	/** İlan açıklamasındaki satıcı adı; bulunamazsa boş. */
	public static String loreSeller(List<String> lore) {
		for (String raw : lore) {
			Matcher seller = SELLER.matcher(FORMATTING.matcher(raw).replaceAll(""));
			if (seller.find()) {
				return seller.group(1);
			}
		}
		return "";
	}
}
