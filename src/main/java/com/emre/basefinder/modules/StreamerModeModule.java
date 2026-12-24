package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Yayın / video kaydı için: kendi adını takma adla değiştirir (NameHiderModule'ün süzgecini kullanır) ve ekrandaki
 * her yazıda koordinat gibi görünen büyük sayıları yıldızlar. Yazının çizildiği tek nokta FontMixin olduğu için
 * Base Finder uyarıları, HUD, Base Haritası, waypoint'ler, F3 ekranı ve sohbet birlikte gizlenir. Yalnızca bu
 * oyuncunun ekranı değişir, sunucuya hiçbir şey gitmez; kayıtlı dosyalardaki gerçek koordinatlar değişmez.
 *
 * Sayı kuralı: en az {@code mindigits} basamaklı, harf / '_' / '$' ile bitişik olmayan tam ya da ondalıklı sayı
 * (önündeki eksi dahil). Böylece "-129515 -49 130166" yıldızlanır; "Steve1234", "$15000", "1840MB", Y değerleri ve
 * küçük sayılar (can, FPS, mesafe) olduğu gibi kalır. "1500 m" gibi mesafeler de gizlenmez.
 */
public class StreamerModeModule extends Module {
	private static StreamerModeModule instance;
	private static final char MASK = '*';

	private final BooleanSetting hideName = addSetting(new BooleanSetting("hidename", "Kendi adını gizle", true));
	private final StringSetting alias = addSetting(new StringSetting("alias", "Takma ad", "Player", 16));
	private final BooleanSetting coords = addSetting(new BooleanSetting("coords", "Koordinatları gizle", true));
	private final IntSetting minDigits = addSetting(new IntSetting("mindigits", "En az kaç basamaklı sayı gizlensin", 4, 3, 7, 1));

	public StreamerModeModule() {
		super("streamer", "Yayıncı Modu", "Video ve yayın için: kendi adını takma adla değiştirir, koordinatları her yazıda (Base Finder, HUD, harita, F3, sohbet) yıldızlar",
				Category.MISC, NO_KEY);
		instance = this;
	}

	@Override
	public boolean showInList() {
		// Ekrandaki modül listesinde görünmesin: kayıtta gereksiz yer kaplar
		return false;
	}

	/** Ad gizleme açıksa kullanılacak takma ad, değilse null (NameHiderModule bakar). */
	static String nameAlias() {
		StreamerModeModule module = instance;
		return module != null && module.isEnabled() && module.hideName.get() ? module.alias.get() : null;
	}

	private static int activeMinDigits() {
		StreamerModeModule module = instance;
		return module != null && module.isEnabled() && module.coords.get() ? module.minDigits.get() : 0;
	}

	/** Düz metin: koordinat yoksa aynı nesne döner. */
	public static String maskCoords(String text) {
		int min = activeMinDigits();
		if (min == 0 || text == null || !hasDigitRun(text, min)) {
			return text;
		}
		int[] codepoints = text.codePoints().toArray();
		boolean[] mask = maskFlags(codepoints, min);
		StringBuilder out = new StringBuilder(text.length());
		for (int i = 0; i < codepoints.length; i++) {
			out.appendCodePoint(mask[i] ? MASK : codepoints[i]);
		}
		return out.toString();
	}

	/** Biçimli metin: her karakter kendi stilini korur, yalnızca maskelenecek rakamlar '*' olur. */
	public static FormattedCharSequence maskCoords(FormattedCharSequence sequence) {
		int min = activeMinDigits();
		if (min == 0 || !hasDigitRun(sequence, min)) {
			return sequence;
		}
		IntArrayList codepoints = new IntArrayList();
		List<Style> styles = new ArrayList<>();
		sequence.accept((position, style, codepoint) -> {
			codepoints.add(codepoint);
			styles.add(style);
			return true;
		});
		int[] points = codepoints.toIntArray();
		boolean[] mask = maskFlags(points, min);
		Style[] finalStyles = styles.toArray(new Style[0]);
		return sink -> {
			for (int k = 0; k < points.length; k++) {
				if (!sink.accept(k, finalStyles[k], mask[k] ? MASK : points[k])) {
					return false;
				}
			}
			return true;
		};
	}

	/** Hızlı ön kontrol: en az min ardışık rakam var mı? Her karede yüzlerce yazı geldiği için bellek ayırmaz. */
	private static boolean hasDigitRun(String text, int min) {
		int run = 0;
		for (int i = 0; i < text.length(); i++) {
			if (isDigit(text.charAt(i))) {
				if (++run >= min) {
					return true;
				}
			} else {
				run = 0;
			}
		}
		return false;
	}

	private static final int[] RUN = new int[1];

	private static boolean hasDigitRun(FormattedCharSequence sequence, int min) {
		// Yazı çizimi yalnızca ana thread'de; paylaşılan sayaç güvenle yeniden kullanılır
		RUN[0] = 0;
		boolean[] found = {false};
		sequence.accept((position, style, codepoint) -> {
			if (isDigit(codepoint)) {
				if (++RUN[0] >= min) {
					found[0] = true;
					return false;
				}
			} else {
				RUN[0] = 0;
			}
			return true;
		});
		return found[0];
	}

	/** Hangi karakterler yıldızlanacak? (bkz. sınıf açıklamasındaki kural) Test için paket içinden de çağrılır. */
	static boolean[] maskFlags(int[] text, int min) {
		boolean[] mask = new boolean[text.length];
		int i = 0;
		while (i < text.length) {
			if (!isDigit(text[i])) {
				i++;
				continue;
			}
			int start = i;
			while (i < text.length && isDigit(text[i])) {
				i++;
			}
			int digits = i - start;
			int end = i;
			// Ondalık kısım: "130166.500"
			if (end + 1 < text.length && text[end] == '.' && isDigit(text[end + 1])) {
				end++;
				while (end < text.length && isDigit(text[end])) {
					end++;
				}
			}
			int from = start > 0 && text[start - 1] == '-' ? start - 1 : start;
			// "§e-129515": renk kodunun harfi sayıya bitişik sayılmaz
			int before = from > 0 && !(from >= 2 && text[from - 2] == '§') ? text[from - 1] : ' ';
			int after = end < text.length ? text[end] : ' ';
			boolean glued = isWordChar(before) || before == '$' || before == '.' || isWordChar(after);
			if (digits >= min && !glued && !isDistance(text, end)) {
				for (int k = from; k < end; k++) {
					mask[k] = true;
				}
			}
			i = end;
		}
		return mask;
	}

	/** "1500 m" / "1500 blok" / "1500 blocks" gibi mesafeler koordinat değildir. */
	private static boolean isDistance(int[] text, int end) {
		if (end >= text.length || text[end] != ' ') {
			return false;
		}
		int start = end + 1;
		int stop = start;
		while (stop < text.length && Character.isLetter(text[stop])) {
			stop++;
		}
		String word = new String(text, start, stop - start);
		return word.equals("m") || word.equals("ms") || word.equals("blok") || word.equals("block") || word.equals("blocks");
	}

	private static boolean isDigit(int codepoint) {
		return codepoint >= '0' && codepoint <= '9';
	}

	private static boolean isWordChar(int codepoint) {
		return Character.isLetter(codepoint) || codepoint == '_';
	}
}
