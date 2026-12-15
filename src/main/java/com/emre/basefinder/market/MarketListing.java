package com.emre.basefinder.market;

import java.util.Locale;

/**
 * İhale evindeki tek bir ilan (ya da gerçekleşmiş bir satış), DonutSMP API'sinden okunduğu haliyle.
 *
 * @param itemId    eşya kimliği, ad alanı olmadan ve küçük harfle (ör. "totem_of_undying")
 * @param variant   aynı eşyanın fiyatı değiştiren farkı: büyüler ve zırh süsü (yoksa boş)
 * @param container içinde eşya var mı (shulker, bohça); değeri içeriğe bağlı olduğundan fiyat karşılaştırmasına girmez
 * @param price     ilanın toplam fiyatı (yığının tamamı)
 */
public record MarketListing(String itemId, String name, int count, long price, String seller, String sellerUuid, String variant, boolean container) {
	private static final String NAMESPACE = "minecraft:";

	/** "minecraft:Diamond" -> "diamond": API ile oyunun eşya kimlikleri aynı biçimde karşılaştırılsın. */
	public static String normalizeId(String id) {
		String lower = id.trim().toLowerCase(Locale.ROOT);
		return lower.startsWith(NAMESPACE) ? lower.substring(NAMESPACE.length()) : lower;
	}

	/** Fiyatı karşılaştırılabilir eşyaların ortak anahtarı. */
	public String key() {
		return variant.isEmpty() ? itemId : itemId + "|" + variant;
	}

	public long unitPrice() {
		return price / Math.max(1, count);
	}

	/** Aynı ilan iki kez haber verilmesin diye kimlik; kalan süre her sorguda değiştiği için dahil değil. */
	public String identity() {
		return sellerUuid + "/" + key() + "/" + count + "/" + price;
	}
}
