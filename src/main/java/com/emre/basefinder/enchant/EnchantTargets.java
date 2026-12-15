package com.emre.basefinder.enchant;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Oto Büyü'nün aradığı büyüler ve her birinin kabul edilen en düşük seviyesi.
 *
 * Ayar metni "efficiency:4, unbreaking:3, silk_touch" biçimindedir: seviyesi yazılmayan büyünün her seviyesi kabul
 * edilir. "minecraft:" öneki yazılsa da yazılmasa da aynı büyüye denk gelir. Liste boşsa her büyü kabul edilir.
 * Değiştirilemez; ekleme/silme yeni bir örnek döndürür.
 */
public final class EnchantTargets {
	private static final String NAMESPACE = "minecraft:";
	private static final int ANY_LEVEL = 1;

	private final Map<String, Integer> minLevels;

	private EnchantTargets(Map<String, Integer> minLevels) {
		this.minLevels = Collections.unmodifiableMap(minLevels);
	}

	public static EnchantTargets parse(String raw) {
		Map<String, Integer> parsed = new LinkedHashMap<>();
		for (String part : raw.split("[,;\\s]+")) {
			if (part.isBlank()) {
				continue;
			}
			String id = part;
			int level = ANY_LEVEL;
			int colon = part.lastIndexOf(':');
			// "minecraft:efficiency" önekindeki iki nokta seviye ayıracı değil: sonrası sayı değilse id'nin parçası
			if (colon > 0 && colon < part.length() - 1) {
				try {
					level = Math.max(ANY_LEVEL, Integer.parseInt(part.substring(colon + 1)));
					id = part.substring(0, colon);
				} catch (NumberFormatException ignored) {
					// Seviye yok: bütün metin id
				}
			}
			String path = path(id);
			if (!path.isEmpty()) {
				parsed.put(path, level);
			}
		}
		return new EnchantTargets(parsed);
	}

	/** Kayıt adından ("minecraft:efficiency" ya da "efficiency") karşılaştırmada kullanılan kısa ad. */
	public static String path(String id) {
		String lower = id.trim().toLowerCase(Locale.ROOT);
		return lower.startsWith(NAMESPACE) ? lower.substring(NAMESPACE.length()) : lower;
	}

	public boolean isEmpty() {
		return minLevels.isEmpty();
	}

	/** Bu seviyedeki büyü aranıyor mu? Liste boşken her büyü aranıyor sayılır. */
	public boolean accepts(String id, int level) {
		if (minLevels.isEmpty()) {
			return true;
		}
		Integer min = minLevels.get(path(id));
		return min != null && level >= min;
	}

	/**
	 * Bir büyüleme sonucu listedeki büyülerin HEPSİNİ istenen seviyede içeriyor mu? (Kazma setleri bu anlamla
	 * kullanılır; {@link #accepts} ise "herhangi biri" demektir.) Boş liste hiçbir sonuçla tamamlanmış sayılmaz.
	 *
	 * @param result kısa kayıt adı → seviye
	 */
	public boolean satisfiedBy(Map<String, Integer> result) {
		if (minLevels.isEmpty()) {
			return false;
		}
		for (Map.Entry<String, Integer> entry : minLevels.entrySet()) {
			if (result.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
				return false;
			}
		}
		return true;
	}

	/** Listede bu büyü (seviyesi ne olursa olsun) var mı? */
	public boolean contains(String id) {
		return minLevels.containsKey(path(id));
	}

	/** Kısa ad → en düşük seviye, yazıldığı sırayla. */
	public Map<String, Integer> entries() {
		return minLevels;
	}

	public EnchantTargets with(String id, int minLevel) {
		Map<String, Integer> copy = new LinkedHashMap<>(minLevels);
		copy.put(path(id), Math.max(ANY_LEVEL, minLevel));
		return new EnchantTargets(copy);
	}

	public EnchantTargets without(String id) {
		Map<String, Integer> copy = new LinkedHashMap<>(minLevels);
		copy.remove(path(id));
		return new EnchantTargets(copy);
	}

	/** Ayar metnine geri çevirir; {@link #parse} ile okununca aynı listeyi verir. */
	public String format() {
		StringBuilder text = new StringBuilder();
		for (Map.Entry<String, Integer> entry : minLevels.entrySet()) {
			if (!text.isEmpty()) {
				text.append(',');
			}
			text.append(entry.getKey());
			if (entry.getValue() > ANY_LEVEL) {
				text.append(':').append(entry.getValue());
			}
		}
		return text.toString();
	}
}
