package com.emre.basefinder.gui;

/**
 * Arayüzün kullanıcı tarafından değiştirilebilen renkleri. Ekranlar vurgu rengini sabitlerden değil buradan okur;
 * değerleri Arayüz Teması modülü yazar. Vurgu rengine bağlı yardımcı renkler (seçili sekme, açık kart parıltısı,
 * kaydırma çubuğu) ondan türetilir ki tek bir renk seçimi bütün arayüzü tutarlı biçimde değiştirsin.
 */
public final class Theme {
	public static final int DEFAULT_ACCENT = 0xFFFFDA87;
	/** 1.0.2 ve öncesinin varsayılanı: eski config'lerde seçim yapılmasa da kayıtlıdır. */
	public static final int OLD_DEFAULT_ACCENT = 0xFF8B5CF6;
	public static final int OLD_DEFAULT_ACCENT_2 = 0xFF3B82F6;
	public static final int DEFAULT_ACCENT_2 = 0xFFE8A657;
	public static final int DEFAULT_BACKDROP_PERCENT = 55;
	/** Seçili sekmenin zemini: pencere renginin vurguya doğru bu kadar çekilmiş hali. */
	private static final float SELECTED_TINT = 0.2F;
	private static final int WINDOW_BASE = 0xFF292340;
	private static final float PERCENT = 100.0F;
	private static final int OPAQUE = 0xFF000000;
	/** Algılanan parlaklığı (0-255) bunun üstünde olan vurgu "açık" sayılır. */
	private static final double LIGHT_ACCENT_LUMINANCE = 150.0;
	private static final int ON_LIGHT_ACCENT = 0xFF14161C;
	private static final int ON_DARK_ACCENT = 0xFFFFFFFF;

	private static int accent = DEFAULT_ACCENT;
	private static int accent2 = DEFAULT_ACCENT_2;
	private static int backdropPercent = DEFAULT_BACKDROP_PERCENT;
	private static boolean animations = true;
	private static boolean particles = true;

	private Theme() {
	}

	public static void apply(int accent, int accent2, int backdropPercent, boolean animations, boolean particles) {
		Theme.particles = particles;
		Theme.accent = accent | OPAQUE;
		Theme.accent2 = accent2 | OPAQUE;
		Theme.backdropPercent = backdropPercent;
		Theme.animations = animations;
	}

	public static void reset() {
		apply(DEFAULT_ACCENT, DEFAULT_ACCENT_2, DEFAULT_BACKDROP_PERCENT, true, true);
	}

	/** Ana vurgu rengi: açık anahtarlar, seçili sekme, bağlantı yazıları. */
	public static int accent() {
		return accent;
	}

	/**
	 * Vurgu renginin üstüne yazılan yazının ve anahtar topuzunun rengi: koyu vurguda beyaz, açık vurguda (beyaz, sarı,
	 * turkuaz) koyu. Sabit beyaz kullanılsaydı açık bir vurgu seçildiğinde topuz zeminle aynı renkte kaybolurdu.
	 */
	public static int onAccent() {
		double luminance = 0.2126 * (accent >> 16 & 0xFF) + 0.7152 * (accent >> 8 & 0xFF) + 0.0722 * (accent & 0xFF);
		return luminance > LIGHT_ACCENT_LUMINANCE ? ON_LIGHT_ACCENT : ON_DARK_ACCENT;
	}

	/** Vurgu geçişinin ikinci rengi: logo ve açık kart şeridi ana renkten buna geçer. */
	public static int accent2() {
		return accent2;
	}

	/** Seçili sekmenin zemini. */
	public static int selected() {
		return Ui.blend(WINDOW_BASE, accent, SELECTED_TINT);
	}

	/** Açık kartın üstündeki parıltının üst ve alt renkleri (saydam). */
	public static int glowTop() {
		return accent & 0x00FFFFFF | 0x30000000;
	}

	public static int glowBottom() {
		return accent2 & 0x00FFFFFF | 0x0C000000;
	}

	/** Ayar satırlarının solundaki kılavuz çizgisi. */
	public static int guide() {
		return accent & 0x00FFFFFF | 0x66000000;
	}

	public static int scrollbar() {
		return accent & 0x00FFFFFF | 0x80000000;
	}

	/** Ekranın arkasındaki karartma (siyaha yakın, ayarlanan yoğunlukta). */
	public static int backdrop() {
		return Math.round(backdropPercent / PERCENT * 0xFF) << 24 | 0x07090F;
	}

	/** Pencerenin arkasında süzülen parçacıklar çizilsin mi? */
	public static boolean particles() {
		return particles && animations;
	}

	/** Geçişler (anahtar kayması, üzerine gelme) oynatılsın mı; kapalıysa her şey anında değişir. */
	public static boolean animations() {
		return animations;
	}
}
