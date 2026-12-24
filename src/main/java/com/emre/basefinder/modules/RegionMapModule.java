package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.donut.DonutRegions;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudLayout;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * DonutSMP bölge haritası: dünyanın 81 karesini sunucu bölgelerinin renkleriyle gösterir ve bulunduğun kareyi işaretler.
 * Başlıkta bulunduğun bölge (EU Central, NA East, ...) ve karenin numarası, altta koordinatın ve karenin sınırları yazar.
 * Bölgeler sadece overworld için tanımlıdır; başka boyutta harita işaretsiz çizilir.
 *
 * Panel bilerek küçüktür (ekranın köşesinde durup görüşü kapatmasın); "Boyut" ayarıyla büyütülür. Kare numaraları
 * ancak hücreler okunacak kadar büyüdüğünde çizilir.
 */
public class RegionMapModule extends Module {
	private static final String HUD_ID = "regionmap.panel";
	private static final int MARGIN = 4;
	private static final int PADDING = 4;
	private static final int CELL = 6;
	private static final int CELL_GAP = 1;
	private static final int CELL_PITCH = CELL + CELL_GAP;
	private static final int GRID = DonutRegions.SIZE * CELL_PITCH - CELL_GAP;
	private static final int PANEL_WIDTH = GRID + PADDING * 2;
	private static final float TITLE_SCALE = 0.75F;
	private static final int TITLE_LINE = 8;
	private static final float SMALL_SCALE = 0.5F;
	private static final int SMALL_LINE = 6;
	/** Üç haneli numara 6 piksellik hücreye ancak bu ölçekte sığar. */
	private static final float NUMBER_SCALE = 0.3F;
	/** Numaralar, hücrenin ekrandaki kenarı en az bu kadar piksel olunca çizilir; daha küçüğünde okunmaz, sadece kirletir. */
	private static final float MIN_NUMBERED_CELL = 10.0F;
	private static final int SECTION_GAP = 3;
	private static final int LEGEND_DOT = 3;
	private static final float PERCENT = 100.0F;
	private static final int COLOR_BACKGROUND = 0xB0101016;
	private static final int COLOR_TEXT = 0xFFF2F2F7;
	private static final int COLOR_TEXT_DIM = 0xFFB8B8C8;
	private static final int COLOR_NUMBER = 0xFF101016;
	private static final int COLOR_CURRENT = 0xFFFFFFFF;
	/** Bulunulan kare dışındaki hücreler hafif soluk çizilir ki işaretli kare öne çıksın. */
	private static final int CELL_ALPHA = 0xD0000000;

	private final BooleanSetting numbers = addSetting(new BooleanSetting("numbers", "Kare numaraları (boyut %175 ve üstü)", true));
	private final BooleanSetting coords = addSetting(new BooleanSetting("coords", "Koordinat ve kare sınırları", true));
	private final IntSetting scale = addSetting(new IntSetting("scale", "Boyut (%)", 100, 50, 200, 25));
	private final BooleanSetting legend = addSetting(new BooleanSetting("zonelegend", "Bölge renk açıklaması", false));

	public RegionMapModule() {
		super("regionmap", "Bölge Haritası", "DonutSMP bölge haritasında bulunduğun kareyi ve sunucu bölgesini gösterir",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		Font font = mc.font;

		boolean overworld = player.level().dimension() == Level.OVERWORLD;
		int column = overworld ? DonutRegions.index(player.getX()) : -1;
		int row = overworld ? DonutRegions.index(player.getZ()) : -1;
		boolean inside = column >= 0 && row >= 0;

		int legendHeight = legend.get() ? SECTION_GAP + DonutRegions.Zone.values().length * SMALL_LINE : 0;
		int coordsHeight = coords.get() ? SECTION_GAP + 2 * SMALL_LINE : 0;
		int panelHeight = PADDING + TITLE_LINE + GRID + legendHeight + coordsHeight + PADDING;

		// Panel sol kenarda, dikeyde ortada durur: üst köşeler listelerin, sağ orta Base Finder haritasının
		float factor = scale.get() / PERCENT;
		int screenWidth = Mth.ceil(PANEL_WIDTH * factor);
		int screenHeight = Mth.ceil(panelHeight * factor);
		int defaultTop = (graphics.guiHeight() - screenHeight) / 2;
		int left = MARGIN + HudLayout.clampedX(HUD_ID, MARGIN, screenWidth, graphics.guiWidth());
		int top = defaultTop + HudLayout.clampedY(HUD_ID, defaultTop, screenHeight, graphics.guiHeight());
		HudLayout.report(HUD_ID, name(), left, top, left + screenWidth, top + screenHeight);

		graphics.pose().pushMatrix();
		graphics.pose().translate(left, top);
		graphics.pose().scale(factor, factor);
		graphics.fill(0, 0, PANEL_WIDTH, panelHeight, COLOR_BACKGROUND);

		// Başlık: solda bulunulan bölge (kendi renginde), sağda karenin numarası
		if (inside) {
			DonutRegions.Zone zone = DonutRegions.zone(column, row);
			String number = String.valueOf(DonutRegions.number(column, row));
			text(graphics, font, zone.label(), PADDING, PADDING, zone.color(), TITLE_SCALE);
			text(graphics, font, number, PANEL_WIDTH - PADDING - font.width(number) * TITLE_SCALE, PADDING, COLOR_TEXT, TITLE_SCALE);
		} else {
			text(graphics, font, overworld ? Lang.t("Harita dışı") : Lang.t("Overworld değil"), PADDING, PADDING, COLOR_TEXT_DIM, TITLE_SCALE);
		}

		int gridTop = PADDING + TITLE_LINE;
		drawGrid(graphics, font, PADDING, gridTop, column, row, numbers.get() && CELL * factor >= MIN_NUMBERED_CELL);

		int y = gridTop + GRID;
		if (legend.get()) {
			y += SECTION_GAP;
			for (DonutRegions.Zone zone : DonutRegions.Zone.values()) {
				graphics.fill(PADDING, y + 1, PADDING + LEGEND_DOT, y + 1 + LEGEND_DOT, zone.color());
				text(graphics, font, zone.label(), PADDING + LEGEND_DOT + 2, y, COLOR_TEXT_DIM, SMALL_SCALE);
				y += SMALL_LINE;
			}
		}
		if (coords.get()) {
			y += SECTION_GAP;
			text(graphics, font, "X " + player.getBlockX() + "  Z " + player.getBlockZ(), PADDING, y, COLOR_TEXT, SMALL_SCALE);
			if (inside) {
				text(graphics, font, DonutRegions.range(column) + "  " + DonutRegions.range(row), PADDING, y + SMALL_LINE, COLOR_TEXT_DIM, SMALL_SCALE);
			}
		}
		graphics.pose().popMatrix();
	}

	private static void drawGrid(GuiGraphicsExtractor graphics, Font font, int left, int top, int currentColumn, int currentRow, boolean numbered) {
		for (int row = 0; row < DonutRegions.SIZE; row++) {
			for (int column = 0; column < DonutRegions.SIZE; column++) {
				int x = left + column * CELL_PITCH;
				int y = top + row * CELL_PITCH;
				boolean current = column == currentColumn && row == currentRow;
				int color = DonutRegions.zone(column, row).color();
				graphics.fill(x, y, x + CELL, y + CELL, current ? color : color & 0x00FFFFFF | CELL_ALPHA);
				if (current) {
					graphics.outline(x - 1, y - 1, CELL + 2, CELL + 2, COLOR_CURRENT);
				}
				if (numbered) {
					String number = String.valueOf(DonutRegions.number(column, row));
					// Yazı hücrenin ortasına gelsin: genişlik ve yükseklik ölçeklenmiş haliyle hesaplanır
					float textX = x + (CELL - font.width(number) * NUMBER_SCALE) / 2.0F;
					float textY = y + (CELL - (font.lineHeight - 2) * NUMBER_SCALE) / 2.0F;
					text(graphics, font, number, textX, textY, COLOR_NUMBER, NUMBER_SCALE);
				}
			}
		}
	}

	/** Küçültülmüş yazı: orijin yazının sol üst köşesine taşınıp ölçeklenir, böylece konum ölçekten etkilenmez. */
	private static void text(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, int color, float scale) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		graphics.text(font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}
}
