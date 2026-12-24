package com.emre.basefinder.market;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Eşyaların "normal" fiyatı: gerçekleşmiş son satışların tane fiyatlarının ortancası.
 *
 * İlan fiyatları yerine satışlar kullanılır: kimsenin almadığı pahalı ilanlar ortalamayı şişirmesin. Ortalama yerine
 * ortanca: tek bir uçuk (ya da bilerek yapılmış) satış referansı kaydırmasın.
 */
public final class PriceBook {
	/** Eşya başına tutulan son satış sayısı. */
	private static final int MAX_SAMPLES = 40;
	/** Aynı satışı yeniden saymamak için hatırlanan satış sayısı. */
	private static final int MAX_SEEN = 4000;

	private final Map<String, Deque<Long>> samples = new HashMap<>();
	private final Set<String> seen = Collections.newSetFromMap(new LinkedHashMap<>() {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
			return size() > MAX_SEEN;
		}
	});

	/** @return satış yeni miydi (daha önce sayılmadıysa true) */
	public boolean add(MarketParser.Sale sale) {
		MarketListing listing = sale.listing();
		if (listing.container() || !seen.add(listing.identity() + "@" + sale.soldAt())) {
			return false;
		}
		Deque<Long> prices = samples.computeIfAbsent(listing.key(), key -> new ArrayDeque<>());
		prices.addLast(listing.unitPrice());
		if (prices.size() > MAX_SAMPLES) {
			prices.removeFirst();
		}
		return true;
	}

	/** Eşyanın tane başına normal fiyatı; en az {@code minSamples} satış görülmediyse 0 (henüz bilinmiyor). */
	public long reference(String key, int minSamples) {
		Deque<Long> prices = samples.get(key);
		if (prices == null || prices.size() < minSamples) {
			return 0L;
		}
		long[] sorted = prices.stream().mapToLong(Long::longValue).sorted().toArray();
		int middle = sorted.length / 2;
		return sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
	}

	/** Fiyatı bilinen (en az bir satışı görülmüş) eşya sayısı. */
	public int itemCount() {
		return samples.size();
	}

	public void clear() {
		samples.clear();
		seen.clear();
	}
}
