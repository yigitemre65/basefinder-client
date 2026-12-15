package com.emre.basefinder.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * HUD'da küçük, kare hücreli bir harita çizer (ör. Base Finder'ın chunk haritası).
 * Dünya içine çizilen zemin karelerinin aksine ekranda sabit bir köşede durur: görüşü kapatmaz,
 * kamera dönünce ya da oyuncu zıplayınca kıpırdamaz.
 */
public final class HudGrid {
	private static final int COLOR_BORDER = 0xC0000000;
	private static final int COLOR_MARKER = 0xFFFFFFFF;
	private static final int COLOR_MARKER_SHADOW = 0xFF000000;
	private static final int BORDER = 1;
	/** Hücreler arasındaki boşluk: komşu aynı renkli hücreler tek lekeye dönüşmesin. */
	private static final int CELL_GAP = 1;

	private HudGrid() {
	}

	/** Haritanın (çerçevesi dahil) ekranda kapladığı kenar uzunluğu. */
	public static int size(int cells, int cellSize) {
		return cells * cellSize + CELL_GAP + 2 * BORDER;
	}

	/**
	 * Taşınabilir harita: kullanıcının HUD düzenleyicide verdiği kaymayı uygular ve kapladığı alanı
	 * {@link HudLayout}'a bildirir. Kayma sıfırken çizim, kimliksiz {@link #draw} ile birebir aynıdır.
	 *
	 * @param id   parçanın kalıcı kimliği (kayma bu adla kaydedilir)
	 * @param name düzenleyicide gösterilen ad
	 */
	public static void draw(GuiGraphicsExtractor graphics, String id, String name, int left, int top, int cells, int cellSize, int[] colors,
			double markerX, double markerY) {
		int size = size(cells, cellSize);
		int x = left + HudLayout.clampedX(id, left, size, graphics.guiWidth());
		int y = top + HudLayout.clampedY(id, top, size, graphics.guiHeight());
		HudLayout.report(id, name, x, y, x + size, y + size);
		draw(graphics, x, y, cells, cellSize, colors, markerX, markerY);
	}

	/**
	 * @param colors  satır satır hücre renkleri (ARGB), uzunluğu cells * cells; ilk satır haritanın üstüdür
	 * @param markerX işaretin yatay konumu, hücre biriminde (0 = sol kenar, cells = sağ kenar)
	 * @param markerY işaretin dikey konumu, hücre biriminde (0 = üst kenar)
	 */
	public static void draw(GuiGraphicsExtractor graphics, int left, int top, int cells, int cellSize, int[] colors, double markerX, double markerY) {
		int size = size(cells, cellSize);
		graphics.fill(left, top, left + size, top + size, COLOR_BORDER);

		int originX = left + BORDER + CELL_GAP;
		int originY = top + BORDER + CELL_GAP;
		for (int row = 0; row < cells; row++) {
			for (int column = 0; column < cells; column++) {
				int x = originX + column * cellSize;
				int y = originY + row * cellSize;
				graphics.fill(x, y, x + cellSize - CELL_GAP, y + cellSize - CELL_GAP, colors[row * cells + column]);
			}
		}

		// İşaret: siyah zeminli 2x2 beyaz nokta; her hücre renginin üstünde seçilir
		int x = originX + (int) Math.floor(markerX * cellSize) - 1;
		int y = originY + (int) Math.floor(markerY * cellSize) - 1;
		graphics.fill(x - 1, y - 1, x + 3, y + 3, COLOR_MARKER_SHADOW);
		graphics.fill(x, y, x + 2, y + 2, COLOR_MARKER);
	}
}
