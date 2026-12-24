package com.emre.basefinder.debris;

import net.minecraft.util.Mth;

/**
 * Kalıntı kazısının hesapları: hangi Y'de kazılmalı, tüneller arasında kaç blok bırakılmalı.
 *
 * Kalıntı vanilla'da iki yolla üretilir (26.3 worldgen verisi): her chunk'ta bir büyük damar Y 8-24 arasında, ortası
 * Y 16 olan üçgen dağılımla; bir küçük damar Y 8-119 arasında eşit dağılımla. İkisi de havaya bakan yüzü olursa
 * hiç yerleştirilmez, yani doğal kalıntı her zaman gömülüdür ve görünmez. En yoğun kat bu yüzden Y 13-17'dir (lav
 * denizinin, Y 31'in, çok altı).
 *
 * Blok gizleyen sunucular (Paper anti-xray) gömülü kalıntıyı netherrack gösterir ve ancak yanındaki bir blok
 * kırılınca, kırılan bloğun en çok "açığa çıkma yarıçapı" (Paper'da update-radius, varsayılan 2) uzağındaki
 * blokları gerçek haliyle gönderir. 1x2 bir tünel böylece iki yanında yarıçap kadar bloğu açığa çıkarır;
 * tüneller arasında 2r blok bırakılırsa (merkezden merkeze 2r+1) arada hiç görülmemiş blok kalmaz.
 */
public final class DebrisLanes {
	public static final int BEST_Y = 15;
	/** Büyük damarların dağılımının yoğun kısmı: bu aralıkta kazmak verimlidir. */
	public static final int GOOD_MIN_Y = 12;
	public static final int GOOD_MAX_Y = 18;
	/** Büyük damarların üretildiği aralık; bunun dışında yalnızca küçük damarlar çıkar. */
	public static final int VEIN_MIN_Y = 8;
	public static final int VEIN_MAX_Y = 24;

	private DebrisLanes() {
	}

	/** Verilen açığa çıkma yarıçapında iki tünelin merkezleri arası mesafe. */
	public static int spacing(int revealRadius) {
		return 2 * revealRadius + 1;
	}

	/**
	 * Koordinata en yakın şeridin blok koordinatı. Şeritler dünya ızgarasına bağlıdır (0, ±aralık, ±2·aralık...),
	 * böylece aynı yere her gelişte aynı şeritler çıkar.
	 */
	public static int nearestLane(double coordinate, int spacing) {
		return Math.round((float) (Mth.floor(coordinate) / (double) spacing)) * spacing;
	}

	/** Y bu katta ne kadar verimli: 2 = en yoğun aralık, 1 = büyük damar aralığı, 0 = yalnızca küçük damarlar. */
	public static int yieldLevel(int y) {
		if (y >= GOOD_MIN_Y && y <= GOOD_MAX_Y) {
			return 2;
		}
		return y >= VEIN_MIN_Y && y <= VEIN_MAX_Y ? 1 : 0;
	}
}
