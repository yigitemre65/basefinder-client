package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.StringSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Kendi kullanıcı adını ekrandaki her yazıda (sohbet, sekme listesi, skor tablosu, isim etiketleri, menüler) takma
 * bir adla değiştirir: yayın ya da ekran görüntüsü paylaşırken hesap görünmez. Yalnızca bu oyuncunun ekranı değişir;
 * sunucuya hiçbir şey gitmez, başkaları gerçek adı görmeye devam eder.
 *
 * Yazının çizildiği tek nokta (Font.prepareText) FontMixin ile yakalanır ve metin burada süzülür. Kapalıyken ya da
 * metinde ad geçmiyorsa metin olduğu gibi döner; açıkken bile ad geçmeyen yazılar yeni nesne üretmez.
 */
public class NameHiderModule extends Module {
	private static NameHiderModule instance;
	// Ön kontrolün durumu: yazı çizimi yalnızca ana thread'de olduğu için paylaşılan diziler güvenle yeniden kullanılır
	private static final int[] MATCHED = new int[1];
	private static final boolean[] FOUND = new boolean[1];
	private static String cachedName = "";
	private static int[] cachedTarget = new int[0];
	private static int[] cachedFailure = new int[0];

	private final StringSetting alias = addSetting(new StringSetting("alias", "Takma ad", "Ben", 16));

	public NameHiderModule() {
		super("namehider", "Name Hider", "Kendi adını ekrandaki her yazıda takma adla değiştirir (yalnızca senin ekranında)",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
		instance = this;
	}

	@Override
	public boolean showInList() {
		// Listede "Name Hider" yazması gizlenen bir ad olduğunu ele verir
		return false;
	}

	/** Gizlenecek ad; modül kapalıysa ya da oturum yoksa null. */
	private static String hiddenName() {
		String alias = alias();
		if (alias == null) {
			return null;
		}
		String name = Minecraft.getInstance().getUser().getName();
		return name == null || name.isEmpty() || name.equals(alias) ? null : name;
	}

	/** Kullanılacak takma ad: Yayıncı Modu'nun adı öncelikli, yoksa bu modülün (kapalıysa null). */
	private static String alias() {
		String streamer = StreamerModeModule.nameAlias();
		if (streamer != null) {
			return streamer;
		}
		NameHiderModule module = instance;
		return module != null && module.isEnabled() ? module.alias.get() : null;
	}

	/**
	 * Sırada ad geçiyor mu? Her karede yüzlerce yazı çizildiği için bellek ayırmadan, tek geçişte bakılır (KMP:
	 * eşleşme bozulunca baştan değil, adın kendi içindeki tekrarına göre devam eder; "aab" "aaab" içinde de bulunur).
	 */
	private static boolean contains(FormattedCharSequence sequence, String name) {
		if (!name.equals(cachedName)) {
			cachedName = name;
			cachedTarget = name.codePoints().toArray();
			cachedFailure = failureTable(cachedTarget);
		}
		int[] target = cachedTarget;
		int[] failure = cachedFailure;
		MATCHED[0] = 0;
		boolean[] found = FOUND;
		found[0] = false;
		sequence.accept((position, style, codepoint) -> {
			int matched = MATCHED[0];
			while (matched > 0 && codepoint != target[matched]) {
				matched = failure[matched - 1];
			}
			if (codepoint == target[matched]) {
				matched++;
			}
			if (matched == target.length) {
				found[0] = true;
				return false;
			}
			MATCHED[0] = matched;
			return true;
		});
		return found[0];
	}

	/** KMP hata tablosu: failure[i], target[0..i]'nin hem öneki hem soneki olan en uzun özparçanın uzunluğu. */
	private static int[] failureTable(int[] target) {
		int[] failure = new int[target.length];
		int length = 0;
		for (int i = 1; i < target.length; i++) {
			while (length > 0 && target[i] != target[length]) {
				length = failure[length - 1];
			}
			if (target[i] == target[length]) {
				length++;
			}
			failure[i] = length;
		}
		return failure;
	}

	public static String filter(String text) {
		String name = hiddenName();
		return name == null || text == null || !text.contains(name) ? text : text.replace(name, alias());
	}

	/**
	 * Biçimli metin karakter karakter, stiliyle birlikte gelir. Önce düz metin çıkarılır; ad geçmiyorsa aynı nesne döner.
	 * Geçiyorsa her geçiş takma adla değiştirilir; takma adın harfleri yerine geçtiği adın ilk harfinin stilini alır
	 * (renkli bir sohbet adı takma adda da aynı renkte görünür).
	 */
	public static FormattedCharSequence filter(FormattedCharSequence sequence) {
		String name = hiddenName();
		if (name == null || !contains(sequence, name)) {
			return sequence;
		}
		IntArrayList codepoints = new IntArrayList();
		List<Style> styles = new ArrayList<>();
		sequence.accept((position, style, codepoint) -> {
			codepoints.add(codepoint);
			styles.add(style);
			return true;
		});
		String plain = new String(codepoints.toIntArray(), 0, codepoints.size());
		int index = plain.indexOf(name);
		if (index < 0) {
			return sequence;
		}
		String replacement = alias();
		IntArrayList outCodepoints = new IntArrayList(codepoints.size());
		List<Style> outStyles = new ArrayList<>(styles.size());
		// plain'in indisleri char cinsindendir; BMP dışı karakterler iki char tuttuğu için codepoint sırasıyla ayrı izlenir
		int count = codepoints.size();
		int charIndex = 0;
		int i = 0;
		while (i < count) {
			if (charIndex == index) {
				Style style = styles.get(i);
				replacement.codePoints().forEach(codepoint -> {
					outCodepoints.add(codepoint);
					outStyles.add(style);
				});
				int consumed = 0;
				while (consumed < name.length() && i < count) {
					int chars = Character.charCount(codepoints.getInt(i));
					consumed += chars;
					charIndex += chars;
					i++;
				}
				index = plain.indexOf(name, charIndex);
				continue;
			}
			outCodepoints.add(codepoints.getInt(i));
			outStyles.add(styles.get(i));
			charIndex += Character.charCount(codepoints.getInt(i));
			i++;
		}
		int[] finalCodepoints = outCodepoints.toIntArray();
		Style[] finalStyles = outStyles.toArray(new Style[0]);
		return sink -> {
			for (int k = 0; k < finalCodepoints.length; k++) {
				if (!sink.accept(k, finalStyles[k], finalCodepoints[k])) {
					return false;
				}
			}
			return true;
		};
	}
}
