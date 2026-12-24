package com.emre.basefinder.gui;

import java.util.List;

/**
 * Hazır renk temaları: her biri bir ana vurgu ve bir geçiş rengidir. Temalar sayfasında kart olarak gösterilir;
 * seçilen tema Arayüz Teması modülünün "Hazır tema" ayarına yazılır. Kalıcı 15 numaralı seçenek "Özel"dir: o zaman modülün kendi
 * renk ayarları kullanılır.
 */
public final class ThemePresets {
	/**
	 * @param subtitle temanın kısa tarifi (kartın alt satırı)
	 */
	public record Preset(String name, String subtitle, int accent, int accent2) {
	}

	public static final List<Preset> ALL = List.of(
			new Preset("Signature", "Marka moru", 0xFF8B5CF6, 0xFFA5B4FC),
			new Preset("Iris", "Koyu menekşe-mavi", 0xFF6D5BF0, 0xFF8B8BF5),
			new Preset("Void", "Çok koyu boşluk", 0xFFA43BEA, 0xFFC084FC),
			new Preset("Midnight", "Derin uzay çividi", 0xFF4F5BD5, 0xFF7C8CF8),
			new Preset("Cobalt", "Doygun elektrik mavisi", 0xFF3B82F6, 0xFF60A5FA),
			new Preset("Glacier", "Buz mavisi", 0xFF7DD3FC, 0xFFBAE6FD),
			new Preset("Aurora", "Kutup camgöbeği", 0xFF2DD4BF, 0xFF5EEAD4),
			new Preset("Sage", "Yumuşak bitki yeşili", 0xFF6BCB77, 0xFFA7E8AE),
			new Preset("Toxic", "Elektrik limon", 0xFF84CC16, 0xFFBEF264),
			new Preset("Honey", "Akışkan altın", 0xFFEAB308, 0xFFFDE047),
			new Preset("Ember", "Sıcak turuncu kor", 0xFFF97316, 0xFFFDBA74),
			new Preset("Crimson", "Cesur kırmızı", 0xFFE11D48, 0xFFFB7185),
			new Preset("Coral", "Yumuşak mercan", 0xFFFB7185, 0xFFFDA4AF),
			new Preset("Plasma", "Sıcak pembe plazma", 0xFFEC4899, 0xFFF9A8D4),
			new Preset("Phantom", "Saf gümüş", 0xFFA1A1AA, 0xFFE4E4E7));

	// 0..14 ve Özel (15) daha önce kaydedilmiş profillerdeki değerlerini korur.
	public static final int CUSTOM = 15;
	public static final int GOLD = 16;
	public static final int COUNT = 17;
	private static final Preset GOLD_PRESET = new Preset("Altın", "Cam menünün varsayılanı", Theme.DEFAULT_ACCENT, Theme.DEFAULT_ACCENT_2);

	private ThemePresets() {}

	public static Preset preset(int id) {
		return id == GOLD ? GOLD_PRESET : ALL.get(id);
	}

	public static String[] optionNames() {
		String[] names = new String[COUNT];
		for (int id = 0; id < COUNT; id++) {
			names[id] = id == CUSTOM ? "Özel" : preset(id).name();
		}
		return names;
	}
}
