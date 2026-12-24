package com.emre.basefinder.i18n;

import com.emre.basefinder.BaseFinderClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Menüdeki Info sayfasının metinleri: her modülün nasıl çalıştığı, iki dilde. Kısa açıklamalardan ({@link Lang}) ayrı
 * dosyada durur; uzun metinler sözlüğün anahtarı olsaydı düzeltilen her cümle çeviriyi koparırdı.
 */
public final class ModuleInfo {
	private static final String FILE = "/assets/basefinder/info/modules.json";

	private static @Nullable Map<String, Entry> entries;

	private record Entry(String turkish, String english) {
	}

	private ModuleInfo() {
	}

	/** Modülün seçili dildeki açıklaması; satır sonu paragraf ayırır. Yazılmamışsa null. */
	public static @Nullable String text(String moduleId) {
		Entry entry = all().get(moduleId);
		return entry == null ? null : Lang.isEnglish() ? entry.english : entry.turkish;
	}

	private static Map<String, Entry> all() {
		Map<String, Entry> loaded = entries;
		if (loaded == null) {
			loaded = load();
			entries = loaded;
		}
		return loaded;
	}

	private static Map<String, Entry> load() {
		Map<String, Entry> map = new HashMap<>();
		try (InputStream stream = ModuleInfo.class.getResourceAsStream(FILE)) {
			if (stream == null) {
				BaseFinderClient.LOGGER.warn("Modül açıklamaları bulunamadı: {}", FILE);
				return map;
			}
			try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
				for (Map.Entry<String, JsonElement> module : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
					JsonObject texts = module.getValue().getAsJsonObject();
					map.put(module.getKey(), new Entry(texts.get("tr").getAsString(), texts.get("en").getAsString()));
				}
			}
		} catch (Exception e) {
			BaseFinderClient.LOGGER.warn("Modül açıklamaları okunamadı", e);
		}
		return map;
	}
}
