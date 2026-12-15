package com.emre.basefinder.render;

/**
 * Bütün ESP çizimlerinin ortak görünüm ayarları. EspDraw her kutuyu, çizgiyi ve yazıyı buradaki değerlerle çizer;
 * değerleri ESP Görünümü modülü yazar. Modül kapalıyken hepsi "olduğu gibi" değerindedir.
 *
 * Amaç göz yorgunluğunu azaltmak: duvar arkasından görünen onlarca parlak, dolgulu, kalın çizgili kutu ekranı
 * doldurur ve asıl bakılan şeyi bastırır. Çizimi tamamen kapatmadan yormayan hale getirmenin yolu, her kutunun
 * dikkat çekme gücünü azaltmak ve dikkati bakılan yere toplamaktır.
 */
public final class EspStyle {
	/** Çizgilerin opaklığı (0-1). */
	static float opacity = 1.0F;
	/** Kutu dolgusunun gücü (0-1); 0 dolguyu tamamen kaldırır. */
	static float fill = 1.0F;
	/** Çizgi kalınlığı çarpanı. */
	static float thickness = 1.0F;
	/** Renk canlılığı (0 = gri, 1 = olduğu gibi). */
	static float saturation = 1.0F;
	/** Uzaktaki çizimler soluklaşsın mı? */
	static boolean distanceFade;
	/** Nişangahtan uzaktaki çizimler soluklaşsın mı (bakılan yer belirgin kalır)? */
	static boolean focus;

	private EspStyle() {
	}

	public static void apply(float opacity, float fill, float thickness, float saturation, boolean distanceFade, boolean focus) {
		EspStyle.opacity = opacity;
		EspStyle.fill = fill;
		EspStyle.thickness = thickness;
		EspStyle.saturation = saturation;
		EspStyle.distanceFade = distanceFade;
		EspStyle.focus = focus;
	}

	/** Oyunun ham görünümü: tam opak, tam dolgulu, tam canlı. */
	public static void reset() {
		apply(1.0F, 1.0F, 1.0F, 1.0F, false, false);
	}
}
