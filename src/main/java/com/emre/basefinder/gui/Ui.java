package com.emre.basefinder.gui;

import com.emre.basefinder.module.Category;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Arayüz ekranlarının ortak çizim parçaları: yuvarlak köşeli yüzeyler, gölge, simgeler ve renk karışımı.
 * Oyunun çizim arayüzü sadece dikdörtgen ve dikey geçiş sunar; buradaki her şekil onlardan kurulur.
 */
final class Ui {
	private static final int SHADOW_LAYERS = 6;
	private static final int SHADOW_ALPHA_STEP = 5;
	/** Gölge pencerenin biraz altına düşer: ışık yukarıdan geliyormuş gibi. */
	private static final int SHADOW_DROP = 2;
	private static final float SMALL_SCALE = 0.75F;

	private Ui() {
	}

	/** Köşeleri birer piksel kırpılmış dikdörtgen: kartlar, rozetler, anahtarlar. */
	static void round(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
		if (Math.min(right - left, bottom - top) >= 4) {
			Smooth.round(graphics, left, top, right, bottom, 3, color);
			return;
		}
		graphics.fill(left + 1, top, right - 1, bottom, color);
		graphics.fill(left, top + 1, left + 1, bottom - 1, color);
		graphics.fill(right - 1, top + 1, right, bottom - 1, color);
	}

	/** Köşeleri iki satırda yuvarlanan büyük yüzey: pencereler. */
	static void panel(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
		Smooth.round(graphics, left, top, right, bottom, 7, color);
	}

	/**
	 * Pencerenin arkasına yumuşak gölge: içten dışa büyüyen, giderek saydamlaşan katmanlar üst üste binerek
	 * kenardan uzaklaştıkça açılan bir karartma oluşturur. Pencereyi arkadaki dünyadan ayırır.
	 */
	static void shadow(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom) {
		for (int layer = SHADOW_LAYERS; layer >= 1; layer--) {
			int alpha = (SHADOW_LAYERS - layer + 1) * SHADOW_ALPHA_STEP;
			panel(graphics, left - layer, top - layer + SHADOW_DROP, right + layer, bottom + layer + SHADOW_DROP, alpha << 24);
		}
	}

	/** Açılır bölüm oku: kapalıyken sağa, açıkken aşağı bakar. Beş piksellik bir karenin içine çizilir. */
	static void chevron(GuiGraphicsExtractor graphics, int x, int y, boolean open, int color) {
		Smooth.icon(graphics, open ? "chevron_down" : "chevron_right", x - 1, y - 1, 7, color);
	}

	/** Favori işareti: yedi piksellik karenin içinde baklava; dolu (favori) ya da sadece kenar çizgisi. */
	static void star(GuiGraphicsExtractor graphics, int x, int y, boolean filled, int color) {
		Smooth.icon(graphics, "star", x - 1, y - 1, 9, color, filled);
	}

	/**
	 * Kategori simgesi, sekiz piksellik bir karenin içinde: büyüteç (bulucu), göz (görüntü), kılıç (savaş), ok (hareket),
	 * blok (dünya), ayar çubukları (diğer).
	 */
	static void icon(GuiGraphicsExtractor graphics, Category category, int x, int y, int color) {
		Smooth.icon(graphics, category.name(), x - 1, y - 1, 10, color);
	}

	/** Kenar çubuğunun "Genel" bölümündeki satırlar; her biri kendi simgesiyle çizilir. */
	enum General {
		THEME,
		CONFIGS,
		HUD,
		KEYBINDS,
		SETTINGS,
		INFO
	}

	/** Genel bölüm simgesi, sekiz piksellik karede: palet (tema), pencere düzeni (HUD), klavye (tuşlar). */
	static void icon(GuiGraphicsExtractor graphics, General kind, int x, int y, int color) {
		Smooth.icon(graphics, switch (kind) {
			case THEME -> "theme_page";
			case CONFIGS -> "configs";
			case HUD -> "targethud";
			case KEYBINDS -> "keyboard";
			case SETTINGS -> "gear";
			case INFO -> "info";
		}, x - 1, y - 1, 10, color);
	}

	/** Marka simgesi: üç dişli küçük taç, dokuz piksellik karede. */
	static void crown(GuiGraphicsExtractor graphics, int x, int y, int color) {
		graphics.fill(x, y + 1, x + 1, y + 7, color);
		graphics.fill(x + 4, y, x + 5, y + 7, color);
		graphics.fill(x + 8, y + 1, x + 9, y + 7, color);
		graphics.fill(x + 1, y + 3, x + 2, y + 7, color);
		graphics.fill(x + 3, y + 2, x + 4, y + 7, color);
		graphics.fill(x + 5, y + 2, x + 6, y + 7, color);
		graphics.fill(x + 7, y + 3, x + 8, y + 7, color);
		graphics.fill(x + 2, y + 4, x + 7, y + 7, color);
		graphics.fill(x, y + 8, x + 9, y + 9, color);
	}

	/** Arama kutusunun büyüteci, sekiz piksellik karede. */
	static void magnifier(GuiGraphicsExtractor graphics, int x, int y, int color) {
		Smooth.icon(graphics, "search", x - 1, y - 1, 10, color);
	}

	/** Liste (üç çizgi) ya da ızgara (dört kare) simgesi, sekiz piksellik karede. */
	static void viewIcon(GuiGraphicsExtractor graphics, boolean grid, int x, int y, int color) {
		if (grid) {
			graphics.fill(x, y, x + 3, y + 3, color);
			graphics.fill(x + 5, y, x + 8, y + 3, color);
			graphics.fill(x, y + 5, x + 3, y + 8, color);
			graphics.fill(x + 5, y + 5, x + 8, y + 8, color);
		} else {
			graphics.fill(x, y + 1, x + 8, y + 2, color);
			graphics.fill(x, y + 4, x + 8, y + 5, color);
			graphics.fill(x, y + 7, x + 8, y + 8, color);
		}
	}

	/**
	 * Pencerenin arkasında yavaşça yukarı süzülen, yanıp sönen küçük noktalar. Her noktanın yolu sırasından türetilir
	 * (rastgele sayı üretilmez, durum tutulmaz): konum yalnızca zamanın fonksiyonudur, kare başına maliyet sabittir.
	 */
	static void particles(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int count, long nanos, int color) {
		int width = right - left;
		int height = bottom - top;
		double seconds = nanos / 1.0E9;
		for (int i = 0; i < count; i++) {
			// Sabit ama dağınık başlangıçlar: altın oran adımı noktaları alana eşit yayar
			double seedX = (i * 0.618034) % 1.0;
			double seedY = (i * 0.414214 + 0.17) % 1.0;
			double speed = 4.0 + (i % 5) * 2.5;
			int x = left + (int) ((seedX * width + Math.sin(seconds * 0.4 + i) * 6.0 + width) % width);
			int y = bottom - 1 - (int) ((seedY * height + seconds * speed) % height);
			double pulse = 0.5 + 0.5 * Math.sin(seconds * 1.3 + i * 1.7);
			int alpha = (int) (24 + pulse * 70);
			int size = i % 4 == 0 ? 2 : 1;
			graphics.fill(x, y, Math.min(right, x + size), Math.min(bottom, y + size), color & 0x00FFFFFF | alpha << 24);
		}
	}

	/** Bölüm başlıkları ve alt yazılar için küçültülmüş yazı (normalin dörtte üçü). */
	static void small(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
		if (UiFont.glass()) {
			graphics.text(font, UiFont.small(text), x, y - 1, color, false);
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(SMALL_SCALE, SMALL_SCALE);
		graphics.text(font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	static int smallWidth(Font font, String text) {
		return UiFont.glass() ? font.width(UiFont.small(text)) : Math.round(font.width(text) * SMALL_SCALE);
	}

	/** Kenarlıklı yuvarlak yüzey: önce kenar rengi, bir piksel içeride dolgu. Kartlar ve kutular. */
	static void bordered(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int border, int fill) {
		Smooth.round(graphics, left, top, right, bottom, 4, fill);
		Smooth.ring(graphics, left, top, right, bottom, 4, border);
	}

	/** İki ARGB rengin karışımı: amount 0 iken from, 1 iken to. */
	static int blend(int from, int to, float amount) {
		int result = 0;
		for (int shift = 0; shift < Integer.SIZE; shift += Byte.SIZE) {
			int a = from >>> shift & 0xFF;
			int b = to >>> shift & 0xFF;
			result |= Math.round(a + (b - a) * amount) << shift;
		}
		return result;
	}

	/** Rengin saydamlığını verilen oranla çarpar (0 görünmez, 1 olduğu gibi). */
	static int fade(int color, float amount) {
		return color & 0x00FFFFFF | Math.round((color >>> 24) * amount) << 24;
	}
}
