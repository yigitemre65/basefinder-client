package com.emre.basefinder.i18n;

import com.emre.basefinder.BaseFinderClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Arayüz dili. Kaynak koddaki Türkçe metin aynı zamanda çeviri anahtarıdır: {@link #t} İngilizce seçiliyken
 * {@code assets/basefinder/i18n/en.json} sözlüğündeki karşılığı döndürür, karşılığı yoksa metni olduğu gibi bırakır.
 * Böylece yeni metin eklemek çeviriyi bozmaz, yalnızca o metin Türkçe kalır.
 *
 * Modül, ayar, kategori ve seçenek adları kendi erişim metotlarında çevrilir; dil oyun açıkken değiştirilebilir.
 */
public final class Lang {
	public static final int MODE_AUTO = 0;
	public static final int MODE_TURKISH = 1;
	public static final int MODE_ENGLISH = 2;
	/** Dil ayarının seçenekleri; Türkçe ve English bilerek çevrilmez, herkes kendi dilini tanısın. */
	public static final String[] MODE_NAMES = {"Otomatik (oyun dili)", "Türkçe", "English"};

	private static final String DICTIONARY = "/assets/basefinder/i18n/en.json";

	private static IntSupplier modeSource = () -> MODE_AUTO;
	/** Testler için: ayarı ve oyun dilini yok sayar; negatifse kullanılmaz. */
	private static int forcedMode = -1;
	private static Map<String, String> english;

	private Lang() {
	}

	/** Dil ayarını tutan yer (Arayüz Teması modülü) kendini buraya bağlar. */
	public static void setModeSource(IntSupplier source) {
		modeSource = source;
	}

	public static void force(int mode) {
		forcedMode = mode;
	}

	/** Şu an İngilizce mi gösteriliyor? Otomatik modda oyunun dili Türkçe değilse İngilizce. */
	public static boolean isEnglish() {
		int mode = forcedMode >= 0 ? forcedMode : modeSource.getAsInt();
		if (mode == MODE_AUTO) {
			Minecraft mc = Minecraft.getInstance();
			return mc == null || mc.options == null || !mc.options.languageCode.startsWith("tr");
		}
		return mode == MODE_ENGLISH;
	}

	/** Türkçe metnin seçili dildeki hali. */
	public static String t(String text) {
		if (text == null || !isEnglish()) {
			return text;
		}
		return dictionary().getOrDefault(text, text);
	}

	/**
	 * Sayıyla kullanılan adın doğru biçimi. İngilizcede tekil "1|ad", ayrı çoğul "n|ad" anahtarında durur; yoksa adın kendi
	 * karşılığı kullanılır. Türkçede ad sayıya göre değişmez.
	 */
	public static String form(long count, String text) {
		return isEnglish() ? dictionary().getOrDefault((count == 1 ? "1|" : "n|") + text, t(text)) : text;
	}

	/** Sayı ve ardından adı: {@code count(3, " yer")}. */
	public static String count(long count, String text) {
		return count + form(count, text);
	}

	/** Çevrilmiş kalıba değerleri yerleştirir ({@link String#format}, Locale.ROOT). */
	public static String f(String pattern, Object... args) {
		return String.format(Locale.ROOT, args.length > 0 && args[0] instanceof Integer count ? form(count, pattern) : t(pattern), args);
	}

	/** Metnin İngilizce karşılığı, dil ayarından bağımsız (ClickGUI araması iki dilde de bulsun). */
	public static String english(String text) {
		return text == null ? null : dictionary().getOrDefault(text, text);
	}

	/** Sözlükteki anahtar sayısı; testler sözlüğün yüklendiğini buradan anlar. */
	public static int size() {
		return dictionary().size();
	}

	private static Map<String, String> dictionary() {
		Map<String, String> loaded = english;
		if (loaded == null) {
			loaded = load();
			english = loaded;
		}
		return loaded;
	}

	private static Map<String, String> load() {
		Map<String, String> map = new HashMap<>();
		try (InputStream stream = Lang.class.getResourceAsStream(DICTIONARY)) {
			if (stream == null) {
				BaseFinderClient.LOGGER.warn("Çeviri sözlüğü bulunamadı: {}", DICTIONARY);
				return map;
			}
			try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
				JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
				for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
					map.put(entry.getKey(), entry.getValue().getAsString());
				}
			}
		} catch (Exception e) {
			BaseFinderClient.LOGGER.warn("Çeviri sözlüğü okunamadı", e);
		}
		return map;
	}
}
