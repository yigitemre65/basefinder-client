package com.emre.basefinder.scan;

import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Tek bir chunk'ın tarama sonucu.
 *
 * @param markers işaretlenecek kutular
 * @param finding chunk'taki ilgili blokların özeti; komşu chunk'larla birleştirilip base'e dönüştürülür
 * @param hidden  bunlardan kaçı yerinde görünmeyip sunucunun blok varlığı listesinden bulundu (bkz. BlockEntityLedger)
 */
public record ChunkScanResult(List<Marker> markers, ChunkFinding finding, int hidden) {
	/**
	 * @param box   bir bloğu ya da yan yana duran aynı tip blokları saran kutu (bkz. BoxMerger)
	 * @param color bloğa özgü ARGB kutu rengi
	 */
	public record Marker(AABB box, int color) {
	}

	/**
	 * Ham sayılar: sınıflandırma burada yapılmaz, çünkü bir base birden fazla chunk'a yayılabilir
	 * ve karar ancak komşu chunk'lar toplandıktan sonra verilebilir (bkz. DiscoveredSites).
	 *
	 * @param counts    BlockCategory.ordinal() ile indekslenen blok sayıları
	 * @param villagers chunk içindeki köylü sayısı
	 * @param sumX      ilgili blokların x koordinatları toplamı (ağırlık merkezi için; sumY/sumZ aynı)
	 * @param total     ilgili blok sayısı
	 * @param bounds    ilgili blokların tamamını saran kutu
	 */
	public record ChunkFinding(int[] counts, int villagers, long sumX, long sumY, long sumZ, int total, AABB bounds) {
	}
}
