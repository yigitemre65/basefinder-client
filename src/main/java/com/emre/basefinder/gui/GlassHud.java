package com.emre.basefinder.gui;

import com.emre.basefinder.i18n.Lang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Oyun içindeki cam kutular: base listesi, açık modüller ve yeni base bildirimi. Cam menüyle aynı ölçek ve yazıyı
 * kullanır, bu yüzden GUI ölçeğinden bağımsızdır; çağıran, konumunu yine GUI koordinatıyla verir.
 */
public final class GlassHud {
	private static final int TEXT = 0xFFFAF7FF;
	private static final int TEXT_DIM = 0xFFCDC8DB;
	private static final int[][] NOTICE = {{0x2B2342, 0x261F39, 0x1F1A2F}, {0x271E3E, 0x211A33, 0x1A1529}};
	public static final int NOTICE_WIDTH = 145;
	public static final int NOTICE_HEIGHT = 38;

	private GlassHud() {
	}

	/** Bildirim kartının arka planını önceden hazırlar. */
	static void prepare() {
		Smooth.prepareSurface("notice", NOTICE, NOTICE_WIDTH, NOTICE_HEIGHT, 6.5f);
	}

	/** Bir cam biriminin kaç GUI birimi olduğu. */
	public static float ratio() {
		return (float) Smooth.glassScale() / Minecraft.getInstance().getWindow().getGuiScale();
	}

	/** Dünyadaki çizgilerin kalınlık çarpanı: yüksek çözünürlükte kıl gibi kalmasınlar. */
	public static float lineScale() {
		return Math.max(1, Smooth.glassScale() * .6f);
	}

	/** Kutuların ekran kenarına uzaklığı, GUI biriminde (taslakta 24 piksel). */
	public static int margin() {
		return Math.round(12 * ratio());
	}

	/** Çizimi cam ölçeğine geçirir; ardından mutlaka {@link #end} çağrılır. */
	public static void begin(GuiGraphicsExtractor g, float x, float y) {
		int scale = Smooth.glassScale();
		Smooth.override = scale;
		UiFont.beginGlass(scale);
		int gui = Minecraft.getInstance().getWindow().getGuiScale();
		g.pose().pushMatrix();
		// Köşe tam ekran pikseline oturur: dokular ve harfler bulanmaz
		g.pose().translate((float) Math.round(x * gui) / gui, (float) Math.round(y * gui) / gui);
		g.pose().scale((float) scale / gui, (float) scale / gui);
	}

	public static void end(GuiGraphicsExtractor g) {
		g.pose().popMatrix();
		UiFont.endGlass();
		Smooth.override = 0;
		Smooth.fade = 1;
	}

	/** Kutunun tamamının saydamlığı; {@link #end} geri alır. */
	public static void fade(float amount) {
		Smooth.fade = amount;
	}

	/** Metin genişliği, cam biriminde. */
	public static int width(String text) {
		UiFont.beginGlass(Smooth.glassScale());
		try {
			return Minecraft.getInstance().font.width(UiFont.regular(text));
		} finally {
			UiFont.endGlass();
		}
	}

	public static int smallWidth(String text) {
		UiFont.beginGlass(Smooth.glassScale());
		try {
			return Minecraft.getInstance().font.width(UiFont.small(text));
		} finally {
			UiFont.endGlass();
		}
	}

	/** begin / end arasında küçük yazının genişliği. */
	public static int smallInner(String text) {
		return Minecraft.getInstance().font.width(UiFont.small(text));
	}

	/** begin / end arasında normal yazının genişliği. */
	public static int inner(String text) {
		return Minecraft.getInstance().font.width(UiFont.regular(text));
	}

	public static int boldInner(String text) {
		return Minecraft.getInstance().font.width(UiFont.bold(text));
	}

	/** Küçük yazıyı verilen genişliğe sığdırır; sığmazsa üç nokta koyar. begin / end arasında çağrılır. */
	public static String cutSmall(String text, int max) {
		if (smallInner(text) <= max) {
			return text;
		}
		int end = text.length();
		while (end > 0 && smallInner(text.substring(0, end) + "…") > max) {
			end--;
		}
		return text.substring(0, end).stripTrailing() + "…";
	}

	public static void dot(GuiGraphicsExtractor g, int left, int top, int size, int color) {
		Smooth.round(g, left, top, left + size, top + size, size / 2f, color | 0xFF000000);
	}

	/** begin / end arasında ince yatay ayraç. */
	public static void line(GuiGraphicsExtractor g, int left, int y, int right) {
		Smooth.line(g, left, y, right, 0x24F8EFFF);
	}

	public static void ring(GuiGraphicsExtractor g, int width, int height, float radius, int color) {
		Smooth.ring(g, 0, 0, width, height, radius, color);
	}

	/** Dünyadaki bir şeyin adını taşıyan küçük etiketin yüksekliği. */
	public static int tagHeight(boolean bar) {
		return bar ? 16 : 13;
	}

	/** begin / end arasında etiketin genişliği. */
	public static int tagWidth(String title, String info, boolean strong) {
		return 13 + (strong ? boldInner(title) : smallInner(title)) + (info.isEmpty() ? 0 : 5 + smallInner(info)) + 5;
	}

	/**
	 * Dünyaya asılı etiket: renkli nokta, ad, soluk bilgi; canlılarda altta can çubuğu.
	 *
	 * @param health kalan can oranı; eksi ise çubuk yok
	 */
	public static void tag(GuiGraphicsExtractor g, String title, String info, int color, boolean strong, float health, int barColor) {
		int width = tagWidth(title, info, strong), height = tagHeight(health >= 0);
		Smooth.round(g, 0, 0, width, height, 4, 0xD62C2444, 0xD61A1730);
		Smooth.ring(g, 0, 0, width, height, 4, strong ? Ui.fade(color | 0xFF000000, .55f) : 0x30F6ECFF);
		Smooth.round(g, 5, 5, 9, 9, 2, color | 0xFF000000);
		if (strong) {
			bold(g, title, 13, 6.6f, TEXT);
		} else {
			small(g, title, 13, 6.6f, TEXT);
		}
		if (!info.isEmpty()) {
			small(g, info, width - 5 - smallInner(info), 6.6f, TEXT_DIM);
		}
		if (health >= 0) {
			Smooth.round(g, 5, 12, width - 5, 14, 1, 0x30FFFFFF);
			int end = 5 + Math.round((width - 10) * Math.min(1, health));
			if (end > 6) {
				Smooth.round(g, 5, 12, end, 14, 1, barColor);
			}
		}
	}

	/** Menü yazısı GUI ölçeğinde keskin çizilebiliyor mu? (yazı 2, 3 ve 4 katı için hazır) */
	public static boolean guiText() {
		int gui = Minecraft.getInstance().getWindow().getGuiScale();
		return gui >= 2 && gui <= 4;
	}

	/** GUI koordinatında menü yazısı. @param top küçük piksel yazının üst kenarı: yazı aynı satıra oturur */
	public static void guiText(GuiGraphicsExtractor g, String text, int left, int top, int color, boolean bold) {
		UiFont.beginGlass(Minecraft.getInstance().getWindow().getGuiScale());
		try {
			put(g, bold ? UiFont.bold(text) : UiFont.regular(text), 7, 1, left, top + 3, color);
		} finally {
			UiFont.endGlass();
		}
	}

	public static int guiTextWidth(String text, boolean bold) {
		UiFont.beginGlass(Minecraft.getInstance().getWindow().getGuiScale());
		try {
			return Minecraft.getInstance().font.width(bold ? UiFont.bold(text) : UiFont.regular(text));
		} finally {
			UiFont.endGlass();
		}
	}

	/** Kutu: hafif mor geçiş, ince açık kenar. */
	public static void box(GuiGraphicsExtractor g, int width, int height) {
		Smooth.round(g, 0, 0, width, height, 6.5f, 0xE62C2444, 0xE61A1730);
		Smooth.ring(g, 0, 0, width, height, 6.5f, 0x3AF6ECFF);
	}

	public static void text(GuiGraphicsExtractor g, String text, float x, float middle, int color) {
		put(g, UiFont.regular(text), 7, 1, x, middle, color);
	}

	public static void bold(GuiGraphicsExtractor g, String text, float x, float middle, int color) {
		put(g, UiFont.bold(text), 7, 1, x, middle, color);
	}

	public static void small(GuiGraphicsExtractor g, String text, float x, float middle, int color) {
		put(g, UiFont.small(text), 6, 1, x, middle, color);
	}

	private static void put(GuiGraphicsExtractor g, Component text, float em, float scale, float x, float middle, int color) {
		Font font = Minecraft.getInstance().font;
		float s = Smooth.scale(), k = UiFont.glass() ? scale : em * scale / 9;
		float y = middle + (UiFont.glass() ? (.414f * em - 7) * k : -4 * k);
		g.pose().pushMatrix();
		g.pose().translate(Math.round(x * s) / s, Math.round(y * s) / s);
		g.pose().scale(k, k);
		g.text(font, text, 0, 0, color, false);
		g.pose().popMatrix();
	}

	private static void centered(GuiGraphicsExtractor g, Component text, float em, float scale, float center, float middle, int color) {
		float k = UiFont.glass() ? scale : em * scale / 9;
		put(g, text, em, scale, center - Minecraft.getInstance().font.width(text) * k / 2, middle, color);
	}

	/**
	 * "Yeni üs bulundu" kartı.
	 *
	 * @param age  kartın yaşı (ms)
	 * @param left kalan sürenin oranı; alttaki ince çizgi
	 */
	public static void notice(GuiGraphicsExtractor g, String title, String detail, int score, long age, float left) {
		boolean animate = Theme.animations();
		float base = Smooth.fade;
		int accent = Theme.accent();
		Smooth.surface(g, "notice", NOTICE, 0, 0, NOTICE_WIDTH, NOTICE_HEIGHT, 6.5f);
		Smooth.ring(g, 0, 0, NOTICE_WIDTH, NOTICE_HEIGHT, 6.5f, Ui.fade(accent, .35f));
		GlassMotion.cells(g, 9, 11, 4, animate ? GlassMotion.fraction(age, 261) : 1, accent, 0x4FEFDDFF);
		float reading = animate ? GlassMotion.ease(age - 85, 230) : 1, points = animate ? GlassMotion.ease(age - 140, 230) : 1;
		Smooth.fade = base * reading;
		put(g, UiFont.bold(title), 7, 1.07f, 31 - 4 * (1 - reading), 13.3f, accent);
		put(g, UiFont.regular(detail), 7, .93f, 31 - 4 * (1 - reading), 25.2f, 0xFFE0DBEF);
		if (score > 0) {
			Smooth.fade = base * points;
			g.fill(110, 9, 111, 28, Smooth.tint(0x22FFFFFF));
			int shown = animate ? Math.round(score * GlassMotion.ease(age - 135, 395)) : score;
			centered(g, UiFont.title(Integer.toString(shown)), 16, .75f, 127 + 4 * (1 - points), 16, accent);
			centered(g, UiFont.bold(Lang.isEnglish() ? "SCORE" : "PUAN"), 7, .66f, 127 + 4 * (1 - points), 25.8f, 0xFFE6D9C3);
		}
		Smooth.fade = base;
		if (animate && left > 0) {
			// Çizgi kartın yuvarlak köşesinin içinde başlar
			int end = Math.round((NOTICE_WIDTH - 4) * left);
			if (end > 4) g.fill(4, NOTICE_HEIGHT - 1, end, NOTICE_HEIGHT, Smooth.tint(accent));
		}
	}

	public static int textColor() {
		return TEXT;
	}

	public static int dimColor() {
		return TEXT_DIM;
	}
}
