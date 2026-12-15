package com.emre.basefinder.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * HUD parçalarının (performans kutuları, durum çubukları, modül listesi, bildirimler) ortak görünümü: koyu lacivert,
 * köşeleri yumuşatılmış, ince kenarlıklı paneller ve küçültülmüş yazı. ClickGUI ile aynı renk ailesi.
 */
public final class HudDraw {
	public static final int COLOR_PANEL = 0xCC0D0E1F;
	public static final int COLOR_BORDER = 0xFF23264A;
	public static final int COLOR_TRACK = 0x33FFFFFF;
	public static final int COLOR_TEXT = 0xFFF1F2FA;
	public static final int COLOR_TEXT_DIM = 0xFF9EA2C2;
	public static final float SMALL = 0.75F;

	private HudDraw() {
	}

	/** Köşeleri birer piksel kırpılmış dikdörtgen. */
	public static void round(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
		graphics.fill(left + 1, top, right - 1, bottom, color);
		graphics.fill(left, top + 1, left + 1, bottom - 1, color);
		graphics.fill(right - 1, top + 1, right, bottom - 1, color);
	}

	/** Kenarlıklı panel: önce kenar, bir piksel içeride dolgu. */
	public static void panel(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom) {
		round(graphics, left, top, right, bottom, COLOR_BORDER);
		round(graphics, left + 1, top + 1, right - 1, bottom - 1, COLOR_PANEL);
	}

	/** Küçük yazı (normalin dörtte üçü). */
	public static void small(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(SMALL, SMALL);
		graphics.text(font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	public static int smallWidth(Font font, String text) {
		return Math.round(font.width(text) * SMALL);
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
