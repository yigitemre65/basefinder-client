package com.emre.basefinder.setting;

import com.emre.basefinder.i18n.Lang;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hazır bir paletten seçilen renk ayarı. ClickGUI'de renk kutucuğu olarak çizilir; tıklandıkça sıradaki renge geçer.
 *
 * Serbest renk seçici yerine palet bilinçli: paletteki renklerin hepsi karanlık mağarada ve Nether'da seçilecek
 * kadar parlak ve birbirinden ayırt edilecek kadar farklıdır; serbest seçimde okunmayan bir renk seçmek kolaydır.
 */
public class ColorSetting extends Setting<Integer> {
	private record Option(String name, int argb) {
	}

	private static final List<Option> PALETTE = List.of(
			new Option("Turkuaz", 0xFF5EEAD4),
			new Option("Mavi", 0xFF7DD3FC),
			new Option("Yeşil", 0xFF4ADE80),
			new Option("Sarı", 0xFFFDE047),
			new Option("Turuncu", 0xFFFF8A3D),
			new Option("Kırmızı", 0xFFFF5C5C),
			new Option("Pembe", 0xFFF9A8D4),
			new Option("Mor", 0xFFC77DFF),
			new Option("Beyaz", 0xFFFFFFFF),
			new Option("Gri", 0xFFB8B8C8));
	private static final int HEX_RADIX = 16;

	/** Palet; modülün kendi varsayılan rengi palette yoksa başa "Varsayılan" olarak eklenir. */
	private final List<Option> options = new ArrayList<>();
	private int index;
	private final int defaultIndex;

	public ColorSetting(String id, String name, int defaultArgb) {
		super(id, name, defaultArgb);
		options.addAll(PALETTE);
		index = indexOf(defaultArgb);
		if (index < 0) {
			options.add(0, new Option("Varsayılan", defaultArgb));
			index = 0;
		}
		defaultIndex = index;
	}

	private int indexOf(int argb) {
		for (int i = 0; i < options.size(); i++) {
			if (options.get(i).argb() == argb) {
				return i;
			}
		}
		return -1;
	}

	/** Paletteki sıradaki (ya da bir önceki) renge geçer; sondan başa döner. */
	public void cycle(boolean forward) {
		index = Math.floorMod(index + (forward ? 1 : -1), options.size());
		value = options.get(index).argb();
	}

	@Override
	public void reset() {
		index = defaultIndex;
		value = options.get(index).argb();
	}

	@Override
	public String display() {
		return Lang.t(options.get(index).name());
	}

	@Override
	public String serialize() {
		return String.format(Locale.ROOT, "%08X", value);
	}

	@Override
	public void deserialize(String raw) {
		try {
			int found = indexOf(Integer.parseUnsignedInt(raw.trim(), HEX_RADIX));
			// Palette olmayan (eski sürümden kalma ya da elle yazılmış) renk yok sayılır
			if (found >= 0) {
				index = found;
				value = options.get(found).argb();
			}
		} catch (NumberFormatException ignored) {
			// Bozuk değer: varsayılan kalsın
		}
	}
}
