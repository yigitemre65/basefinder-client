package com.emre.basefinder.special;

import com.emre.basefinder.i18n.Lang;

/**
 * Özel Chunk Bulucu'nun baktığı izler: hepsi yalnızca chunk bir oyuncunun simülasyon mesafesinde (rastgele tick alırken)
 * kalınca oluşur. Değerler oyunun kaynağından ve worldgen verisinden doğrulandı (26.3).
 *
 * Yavaş izler ("tam büyümüş" oranına bakılır, süre kabaca alt sınırdır):
 * - Kelp: doğada uç yaşı 20-23, her büyümede bir artar (rastgele tick başına %14), 25'e ancak yüklü kalınca ulaşır.
 * - Ametist: tomurcuklanan bloğun her yüzü rastgele tick başına 1/30 şansla bir aşama büyür, küme 4. aşamadır.
 * - Nether sarmaşığı: doğada 17-25 eşit, rastgele tick başına %10 şansla büyür.
 *
 * Hızlı izler (yaşın kendisi süreyi verir): şeker kamışı ve kaktüs doğada yaş 0 üretilir ve üstü boşsa her rastgele
 * tick'te yaşları bir artar; Nether kalesinin siğilleri yaş 0 konur, rastgele tick başına %10 şansla büyür.
 */
public enum GrowthSignal {
	KELP("Kelp", 0xFF34D399, false, 30),
	AMETHYST("Ametist", 0xFFC084FC, false, 60),
	VINES("Nether sarmaşığı", 0xFFF472B6, false, 45),
	SUGAR_CANE("Şeker kamışı", 0xFFA3E635, true, 0),
	CACTUS("Kaktüs", 0xFFFACC15, true, 0),
	NETHER_WART("Nether siğili", 0xFFF87171, true, 0),
	/** Mağara sarmaşığı ucu: doğada yaş 23-25 eşit (%33'ü 25), rastgele tick başına %10 şansla bir yaş büyür. */
	CAVE_VINES("Mağara sarmaşığı", 0xFFFB923C, false, 20),
	/** Arı yuvası: doğada bal seviyesi 0; arılar ancak varlıklar işlenirken (oyuncu yakındayken) bal getirir. */
	BEE_NEST("Arı yuvası balı", 0xFFFFB347, true, 0),
	/** Tatlı böğürtlen: doğada yaş 3 (olgun) üretilir; daha küçüğü toplanmış ya da sonradan dikilmiştir. */
	SWEET_BERRY("Toplanmış böğürtlen", 0xFFE11D48, true, 0),
	/** Köy havucu / patatesi / pancarı: doğada yaş 0; büyümüşse rastgele tick almıştır (ya da oyuncu tarlasıdır). */
	CROPS("Büyümüş ekin", 0xFFD97706, true, 0);

	/** Bir bloğun bir dakikada aldığı ortalama rastgele tick: bölüm başına tick'te 3 (varsayılan hız) / 4096 blok × 1200 tick. */
	public static final double RANDOM_TICKS_PER_MINUTE = 3.0 * 1200.0 / 4096.0;

	private final String label;
	private final int defaultColor;
	private final boolean fast;
	private final int typicalMinutes;

	GrowthSignal(String label, int defaultColor, boolean fast, int typicalMinutes) {
		this.label = label;
		this.defaultColor = defaultColor;
		this.fast = fast;
		this.typicalMinutes = typicalMinutes;
	}

	public String label() {
		return Lang.t(label);
	}

	public int defaultColor() {
		return defaultColor;
	}

	/**
	 * Hızlı iz mi? Bunlar birkaç dakikada oluştuğu için oyuncunun kendisi de chunk'ın yakınında beklerken oluşturur;
	 * modül hızlı izleri yalnızca oyuncu chunk'ı simülasyon mesafesine almadan önceki ilk taramadan alır.
	 */
	public boolean fast() {
		return fast;
	}

	/** Yavaş izin oluşması için gereken yaklaşık en az süre (dakika); hızlı izlerde 0 (süre yaştan hesaplanır). */
	public int typicalMinutes() {
		return typicalMinutes;
	}
}
