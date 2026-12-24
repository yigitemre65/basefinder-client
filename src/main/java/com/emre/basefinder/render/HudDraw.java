package com.emre.basefinder.render;

import com.emre.basefinder.gui.GlassHud;
import com.emre.basefinder.gui.Smooth;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * HUD parçalarının (performans kutuları, durum çubukları, modül listesi, bildirimler) ortak görünümü: koyu lacivert,
 * köşeleri yumuşatılmış, ince kenarlıklı paneller ve küçültülmüş yazı. ClickGUI ile aynı renk ailesi.
 */
public final class HudDraw {
	private static final int COLOR_PANEL_TOP = 0xE62C2444;
	private static final int COLOR_PANEL_BOTTOM = 0xE61A1730;
	private static final int COLOR_BORDER = 0x3AF6ECFF;
	public static final int COLOR_TRACK = 0x33FFFFFF;
	public static final int COLOR_TEXT = 0xFFF1F2FA;
	public static final int COLOR_TEXT_DIM = 0xFFCDC8DB;
	public static final float SMALL = 0.75F;

	private HudDraw() {
	}

	/** Köşeleri birer piksel kırpılmış dikdörtgen. */
	public static void round(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
		Smooth.round(graphics, left, top, right, bottom, 4, color);
	}

	/** Cam panel: hafif mor geçiş ve ince açık kenar (bkz. GlassHud.box). */
	public static void panel(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom) {
		Smooth.round(graphics, left, top, right, bottom, 4, COLOR_PANEL_TOP, COLOR_PANEL_BOTTOM);
		Smooth.ring(graphics, left, top, right, bottom, 4, COLOR_BORDER);
	}

	/** Küçük yazı: menünün yazısıyla, GUI ölçeği buna uygun değilse oyunun küçültülmüş yazısıyla. */
	public static void small(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
		text(graphics, font, text, x, y, color, false);
	}

	public static void bold(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
		text(graphics, font, text, x, y, color, true);
	}

	private static void text(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color, boolean bold) {
		if (GlassHud.guiText()) {
			GlassHud.guiText(graphics, text, x, y, color, bold);
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(SMALL, SMALL);
		graphics.text(font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	public static int smallWidth(Font font, String text) {
		return GlassHud.guiText() ? GlassHud.guiTextWidth(text, false) : Math.round(font.width(text) * SMALL);
	}

	public static int boldWidth(Font font, String text) {
		return GlassHud.guiText() ? GlassHud.guiTextWidth(text, true) : Math.round(font.width(text) * SMALL);
	}

	/** İnce ilerleme çubuğu: boş kısım soluk, dolu kısım renkli. */
	public static void bar(GuiGraphicsExtractor graphics, int left, int top, int right, int height, float fraction, int color) {
		graphics.fill(left, top, right, top + height, COLOR_TRACK);
		int filled = left + Math.round((right - left) * Math.max(0.0F, Math.min(1.0F, fraction)));
		if (filled > left) {
			graphics.fill(left, top, filled, top + height, color);
		}
	}

	/** Parçalı çubuk (can): segments eşit parça, aralarında bir piksel boşluk; dolu parçalar renkli. */
	public static void segmentedBar(GuiGraphicsExtractor graphics, int left, int top, int right, int height, float fraction, int segments, int color) {
		float width = (float) (right - left + 1) / segments;
		float filled = Math.max(0.0F, Math.min(1.0F, fraction)) * segments;
		for (int i = 0; i < segments; i++) {
			int x0 = left + Math.round(i * width);
			int x1 = left + Math.round((i + 1) * width) - 1;
			graphics.fill(x0, top, x1, top + height, COLOR_TRACK);
			float part = Math.min(1.0F, filled - i);
			if (part > 0.0F) {
				graphics.fill(x0, top, x0 + Math.max(1, Math.round((x1 - x0) * part)), top + height, color);
			}
		}
	}
}
