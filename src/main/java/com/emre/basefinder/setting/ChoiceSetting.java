package com.emre.basefinder.setting;

import com.emre.basefinder.i18n.Lang;
import java.util.List;

/**
 * Sabit seçeneklerden biri (ör. ekranın hangi köşesi). Değer seçeneğin sırasıdır; ClickGUI'de seçeneğin adı yazılır
 * ve tıklandıkça sıradakine geçilir.
 */
public class ChoiceSetting extends Setting<Integer> {
	private final List<String> options;

	public ChoiceSetting(String id, String name, int defaultIndex, String... options) {
		super(id, name, defaultIndex);
		this.options = List.of(options);
	}

	/** Sıradaki (ya da bir önceki) seçeneğe geçer; sondan başa döner. */
	public void cycle(boolean forward) {
		value = Math.floorMod(value + (forward ? 1 : -1), options.size());
	}

	@Override
	public String display() {
		return Lang.t(options.get(value));
	}

	@Override
	public void deserialize(String raw) {
		try {
			int parsed = Integer.parseInt(raw.trim());
			if (parsed >= 0 && parsed < options.size()) {
				value = parsed;
			}
		} catch (NumberFormatException ignored) {
			// Bozuk değer: varsayılan kalsın
		}
	}
}
