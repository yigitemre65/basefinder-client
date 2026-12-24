package com.emre.basefinder.render;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.config.WorldFiles;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HUD parçalarının kullanıcı tarafından taşınabilmesi için ortak kayıt: her parçanın kalıcı bir kimliği ve
 * varsayılan konumuna eklenen bir kayması (GUI pikseli) vardır. Modüller çizerken kaymayı buradan alır ve
 * parçanın ekranda kapladığı alanı bildirir; HUD düzenleyici o alanları gösterip sürüklenmesini sağlar.
 * Kaymalar modül ayarlarından ayrı bir dosyada durur: modül ayarları sıfırlansa da yerleşim kaybolmaz.
 * Sadece render thread'inden kullanılır.
 */
public final class HudLayout {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve(BaseFinderClient.MOD_ID + "-hud.properties");
	private static final char KEY_SEPARATOR = '=';
	private static final char VALUE_SEPARATOR = ',';
	/** Parçanın her zaman ekranda kalan en küçük kısmı: pencere küçülse de tutup geri çekilebilsin. */
	private static final int MIN_VISIBLE = 8;

	/**
	 * Bir HUD parçası. Her karede yeni nesne üretmemek için değiştirilebilir tutulur; alanlar son bildirilen
	 * kareye aittir.
	 */
	public static final class Element {
		private final String id;
		private String name;
		/** Kullanıcının kaydettiği kayma. */
		private int offsetX;
		private int offsetY;
		/** Son çizimde gerçekten uygulanan kayma: ekrana sığdırmak için kaydedilenden küçük olabilir. */
		private int appliedX;
		private int appliedY;
		private int left;
		private int top;
		private int right;
		private int bottom;
		/** Düzenleyicinin son okumasından beri bildirildi mi: kapalı modülün parçası düzenleyicide görünmesin. */
		private boolean fresh;
		private long seen;

		private Element(String id) {
			this.id = id;
			this.name = id;
		}

		public String id() {
			return id;
		}

		public String name() {
			return name;
		}

		public int left() {
			return left;
		}

		public int top() {
			return top;
		}

		public int right() {
			return right;
		}

		public int bottom() {
			return bottom;
		}

		public int width() {
			return right - left;
		}

		public int height() {
			return bottom - top;
		}

		/** Kayma uygulanmamış (varsayılan) sol kenar. */
		public int baseLeft() {
			return left - appliedX;
		}

		/** Kayma uygulanmamış (varsayılan) üst kenar. */
		public int baseTop() {
			return top - appliedY;
		}

		public boolean isMoved() {
			return offsetX != 0 || offsetY != 0;
		}
	}

	/** Ekleme sırası korunur: dosya her kayıtta aynı sırayla yazılır. */
	private static final Map<String, Element> ELEMENTS = new LinkedHashMap<>();
	/** Bu süredir bildirilmeyen parça artık çizilmiyor sayılır. */
	private static final long SEEN_NANOS = 300_000_000L;
	private static boolean loaded;

	private HudLayout() {
	}

	/** Kaydedilen yatay kayma; ekrana sığdırma yapılmaz (onun için {@link #clampedX}). */
	public static int offsetX(String id) {
		Element element = element(id);
		element.appliedX = element.offsetX;
		return element.offsetX;
	}

	/** Kaydedilen dikey kayma; ekrana sığdırma yapılmaz (onun için {@link #clampedY}). */
	public static int offsetY(String id) {
		Element element = element(id);
		element.appliedY = element.offsetY;
		return element.offsetY;
	}

	/**
	 * Parçaya uygulanacak yatay kayma: kaydedilen kayma, parçanın bir kısmı ekranda kalacak şekilde sınırlanır.
	 * Sınırlama kaydı değiştirmez: pencere yeniden büyüyünce parça kullanıcının bıraktığı yere döner.
	 *
	 * @param left     parçanın varsayılan (kaymasız) sol kenarı
	 * @param guiWidth ekranın GUI genişliği
	 */
	public static int clampedX(String id, int left, int width, int guiWidth) {
		Element element = element(id);
		// Taşınmamış parça hiç sınırlanmaz: varsayılan konum bu sistemden önceki ile birebir aynı kalır
		element.appliedX = element.offsetX == 0 ? 0 : clamp(element.offsetX, left, width, guiWidth);
		return element.appliedX;
	}

	/** {@link #clampedX} ile aynı, dikey eksende. */
	public static int clampedY(String id, int top, int height, int guiHeight) {
		Element element = element(id);
		element.appliedY = element.offsetY == 0 ? 0 : clamp(element.offsetY, top, height, guiHeight);
		return element.appliedY;
	}

	/**
	 * Bir eksendeki kaymayı, parçanın en az {@link #MIN_VISIBLE} pikseli ekranda kalacak şekilde sınırlar.
	 *
	 * @param start parçanın o eksendeki varsayılan başlangıcı (sol ya da üst kenar)
	 * @param size  parçanın o eksendeki uzunluğu
	 * @param limit ekranın o eksendeki uzunluğu
	 */
	public static int clamp(int offset, int start, int size, int limit) {
		int min = MIN_VISIBLE - start - size;
		int max = limit - MIN_VISIBLE - start;
		// Ekran, görünür kalması gereken kısımdan bile darsa sınırlamanın anlamı yok
		return min > max ? offset : Math.max(min, Math.min(max, offset));
	}

	/**
	 * Parçanın bu karede ekranda kapladığı alanı (kayma dahil) bildirir. Bildirilmeyen parça düzenleyicide görünmez.
	 *
	 * @param name düzenleyicide gösterilen ad
	 */
	public static void report(String id, String rawName, int left, int top, int right, int bottom) {
		String name = Lang.t(rawName);
		Element element = element(id);
		element.name = name;
		element.left = left;
		element.top = top;
		element.right = right;
		element.bottom = bottom;
		element.fresh = true;
		element.seen = System.nanoTime();
	}

	/**
	 * Son çağrıdan beri bildirilen parçaları listeye doldurur. Düzenleyici her karede çağırır: HUD her karede
	 * yeniden bildirdiği için, artık çizilmeyen parça bir sonraki karede listeden düşer.
	 */
	public static void collectReported(List<Element> target) {
		target.clear();
		for (Element element : ELEMENTS.values()) {
			if (element.fresh) {
				element.fresh = false;
				target.add(element);
			}
		}
	}

	/** Bu alan, şu an ekranda duran bir HUD kutusuyla çakışıyor mu? */
	static boolean covers(float left, float top, float right, float bottom) {
		long now = System.nanoTime();
		for (Element element : ELEMENTS.values()) {
			if (now - element.seen < SEEN_NANOS && left < element.right && element.left < right && top < element.bottom && element.top < bottom) {
				return true;
			}
		}
		return false;
	}

	/** Kaymayı bellekte değiştirir; dosyaya yazmak için {@link #save()} (sürüklerken her karede yazılmasın). */
	public static void setOffset(String id, int offsetX, int offsetY) {
		Element element = element(id);
		element.offsetX = offsetX;
		element.offsetY = offsetY;
	}

	/** Parçayı varsayılan konumuna döndürür ve kaydeder. */
	public static void reset(String id) {
		setOffset(id, 0, 0);
		save();
	}

	/** Bütün parçaları varsayılan konumlarına döndürür ve kaydeder. */
	public static void resetAll() {
		ensureLoaded();
		for (Element element : ELEMENTS.values()) {
			element.offsetX = 0;
			element.offsetY = 0;
		}
		save();
	}

	/** Taşınmış parçaları dosyaya yazar; hiçbiri taşınmamışsa dosya silinir. */
	public static void save() {
		ensureLoaded();
		List<String> lines = new ArrayList<>();
		for (Element element : ELEMENTS.values()) {
			if (element.isMoved()) {
				lines.add(element.id + KEY_SEPARATOR + element.offsetX + VALUE_SEPARATOR + element.offsetY);
			}
		}
		WorldFiles.writeLines(FILE, lines);
	}

	private static Element element(String id) {
		ensureLoaded();
		return ELEMENTS.computeIfAbsent(id, Element::new);
	}

	/** İlk kullanımda yüklenir: mod başlarken değil, HUD ilk çizildiğinde. */
	private static void ensureLoaded() {
		if (loaded) {
			return;
		}
		loaded = true;
		for (String line : WorldFiles.readLines(FILE)) {
			// Satır biçimi: kimlik=x,y. Elle bozulmuş satır atlanır, kalanı yine yüklenir
			int key = line.indexOf(KEY_SEPARATOR);
			int value = line.indexOf(VALUE_SEPARATOR, key + 1);
			if (key <= 0 || value < 0) {
				continue;
			}
			try {
				Element element = ELEMENTS.computeIfAbsent(line.substring(0, key).trim(), Element::new);
				element.offsetX = Integer.parseInt(line.substring(key + 1, value).trim());
				element.offsetY = Integer.parseInt(line.substring(value + 1).trim());
			} catch (NumberFormatException e) {
				BaseFinderClient.LOGGER.warn("HUD yerleşimi satırı okunamadı: {}", line);
			}
		}
	}
}
