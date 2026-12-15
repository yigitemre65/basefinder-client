package com.emre.basefinder.render;

import com.emre.basefinder.gui.Theme;
import com.emre.basefinder.scan.Site;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * Base Finder'ın HUD parçaları: bulunan yerlerin sıralı listesi (panel) ve nişangahın baktığı yerin
 * "neden işaretlendi" kartı. İkisi de oyunun normal yazısının dörtte üçü boyutunda çizilir; veriyi modül tick'te
 * hazırlar, burada sadece çizilir. Base ESP de aynı kartı ve dünyaya asılı küçük kartı buradan çizer.
 */
public final class SitePanel {
	/** Puanla derecelendirilmeyen yerlerde (spawner, tarla) puan ve çubuk çizilmez. */
	public static final int NO_SCORE = -1;

	/**
	 * @param info    "↗ 34m GD" gibi yön ve mesafe
	 * @param content "7 depo, 1 shulker" gibi içerik özeti; ikinci satırda soluk yazılır
	 * @param score   oyuncu yerleşimi puanı ya da {@link #NO_SCORE}
	 */
	public record Row(String title, String info, String content, int score, int color) {
	}

	/**
	 * @param badge   başlığın sağındaki değer ("34p", "98 puan"); boşsa çizilmez
	 * @param reasons puanın dökümü, en çok katkı yapandan aza doğru
	 * @param tag     alt satırın sağındaki renkli etiket (Base ESP'de "Aktif"); boşsa çizilmez
	 */
	public record Card(String title, String badge, int color, String info, List<Site.Reason> reasons, String footer, String tag, int tagColor) {
		/** Base Finder kartı: başlığın sağında puan ("34p"), etiket yok. */
		public Card(String title, int score, int color, String info, List<Site.Reason> reasons, String footer) {
			this(title, score == NO_SCORE ? "" : score + "p", color, info, reasons, footer, "", 0);
		}
	}

	/**
	 * Dünyaya asılı küçük kart (Base ESP): üstte modül adı ve mesafe, ortada renkli durum ve puan, altında özet ve
	 * gerekçe. Kümenin üstündeki noktaya iliştirilir: kart o noktanın hemen üstünde, yatayda ortalı durur.
	 */
	public record FloatingCard(String header, String distance, String title, int titleColor, String badge, String summary, String footer) {
	}

	private static final float SCALE = 0.75F;
	/** Liste karttan da küçük yazılır: hep ekranda durur, köşede az yer kaplamalı. */
	private static final float LIST_SCALE = 0.65F;
	private static final int LIST_WIDTH = 190;
	private static final int CARD_WIDTH = 190;
	private static final int PADDING = 4;
	private static final int HEADER_HEIGHT = 12;
	/** Satır iki yazı satırı ve altındaki puan çubuğundan oluşur. */
	private static final int ROW_HEIGHT = 20;
	private static final int CONTENT_OFFSET = 9;
	private static final int FOOTER_HEIGHT = 10;
	private static final int RANK_WIDTH = 9;
	private static final int TEXT_GAP = 5;
	private static final int LINE_HEIGHT = 10;
	/** Karttaki puan sütunu: "+120" sığacak kadar. */
	private static final int POINTS_WIDTH = 26;
	private static final int MAX_CARD_REASONS = 8;
	/** Kart nişangahın sağ altında durur: baktığın yeri kapatmaz. */
	private static final int CARD_OFFSET_X = 10;
	private static final int CARD_OFFSET_Y = 8;
	/** Çubuk bu puanda tamamen dolar (büyük base eşiğinin biraz üstü). */
	private static final int FULL_BAR_SCORE = 100;
	/** Dünyaya asılı kartlar küçük çizilir; nişangahın üstündeki biraz büyür. */
	private static final float FLOAT_SCALE = 0.6F;
	private static final float FLOAT_SCALE_FOCUSED = 0.7F;
	private static final int FLOAT_MIN_WIDTH = 150;
	private static final int FLOAT_PADDING = 6;
	/** Kart iliştirildiği noktanın bu kadar üstünde biter. */
	private static final int FLOAT_GAP = 4;
	private static final int COLOR_BACKGROUND = 0xB0101016;
	private static final int COLOR_CARD_BACKGROUND = 0xE0101016;
	private static final int COLOR_FLOAT_BACKGROUND = 0xF00D0E1F;
	private static final int COLOR_FLOAT_BORDER = 0xFF23264A;
	private static final int COLOR_HAIRLINE = 0x20FFFFFF;
	private static final int COLOR_TRACK = 0x30FFFFFF;
	private static final int COLOR_TEXT = 0xFFF2F2F7;
	private static final int COLOR_TEXT_DIM = 0xFFB8B8C8;
	private static final int COLOR_POINTS = 0xFF4ADE80;

	private SitePanel() {
	}

	/**
	 * Taşınabilir liste paneli: başlık, sağında sayaç, altında sıralı satırlar. Her satırda üstte yer ve yönü, altta
	 * içeriği yazar; en alttaki ince çubuk puanı gösterir. Kullanıcının HUD düzenleyicide verdiği kaymayı uygular ve alanını {@link HudLayout}'a bildirir.
	 *
	 * @param footer boş değilse en altta soluk bir bilgi satırı
	 */
	public static void drawList(GuiGraphicsExtractor graphics, Font font, String id, String name, int left, int top,
			String header, String chip, List<Row> rows, String footer) {
		int height = PADDING + HEADER_HEIGHT + rows.size() * ROW_HEIGHT + (footer.isEmpty() ? 0 : FOOTER_HEIGHT) + PADDING;
		int screenWidth = Mth.ceil(LIST_WIDTH * LIST_SCALE);
		int screenHeight = Mth.ceil(height * LIST_SCALE);
		int x = left + HudLayout.clampedX(id, left, screenWidth, graphics.guiWidth());
		int y = top + HudLayout.clampedY(id, top, screenHeight, graphics.guiHeight());
		HudLayout.report(id, name, x, y, x + screenWidth, y + screenHeight);

		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(LIST_SCALE, LIST_SCALE);
		graphics.fill(0, 0, LIST_WIDTH, height, COLOR_BACKGROUND);
		graphics.text(font, header, PADDING, PADDING, Theme.accent(), false);
		graphics.text(font, chip, LIST_WIDTH - PADDING - font.width(chip), PADDING, COLOR_TEXT_DIM, false);
		graphics.fill(PADDING, PADDING + HEADER_HEIGHT - 2, LIST_WIDTH - PADDING, PADDING + HEADER_HEIGHT - 1, COLOR_HAIRLINE);

		for (int i = 0; i < rows.size(); i++) {
			drawRow(graphics, font, rows.get(i), i + 1, PADDING + HEADER_HEIGHT + i * ROW_HEIGHT);
		}
		if (!footer.isEmpty()) {
			graphics.text(font, footer, PADDING, height - PADDING - FOOTER_HEIGHT + 2, COLOR_TEXT_DIM, false);
		}
		graphics.pose().popMatrix();
	}

	private static void drawRow(GuiGraphicsExtractor graphics, Font font, Row row, int rank, int top) {
		int right = LIST_WIDTH - PADDING;
		String score = row.score() == NO_SCORE ? "" : row.score() + "p";
		int scoreLeft = right - font.width(score);
		graphics.text(font, String.valueOf(rank), PADDING, top, COLOR_TEXT_DIM, false);
		int titleLeft = PADDING + RANK_WIDTH;
		graphics.text(font, row.title(), titleLeft, top, row.color(), false);
		// Yön bilgisi başlık ile puan arasında kalan yere sığdığı kadar yazılır
		int infoLeft = titleLeft + font.width(row.title()) + TEXT_GAP;
		graphics.text(font, font.plainSubstrByWidth(row.info(), Math.max(0, scoreLeft - TEXT_GAP - infoLeft)), infoLeft, top, COLOR_TEXT_DIM, false);
		graphics.text(font, score, scoreLeft, top, row.color(), false);
		graphics.text(font, font.plainSubstrByWidth(row.content(), right - titleLeft), titleLeft, top + CONTENT_OFFSET, COLOR_TEXT_DIM, false);

		if (row.score() != NO_SCORE) {
			int barTop = top + ROW_HEIGHT - 2;
			int filled = (right - titleLeft) * Math.min(row.score(), FULL_BAR_SCORE) / FULL_BAR_SCORE;
			graphics.fill(titleLeft, barTop, right, barTop + 1, COLOR_TRACK);
			graphics.fill(titleLeft, barTop, titleLeft + filled, barTop + 1, row.color());
		}
	}

	/** "Neden işaretlendi" kartı: nişangahın sağ altında, ekrandan taşmayacak şekilde çizilir. */
	public static void drawCard(GuiGraphicsExtractor graphics, Font font, Card card) {
		drawCard(graphics, font, card, false);
	}

	/**
	 * @param leftSide kartı nişangahın sol altına koyar: iki modülün kartı aynı anda açıkken (Base Finder sağda,
	 *                 Base ESP solda) üst üste binmesinler
	 */
	public static void drawCard(GuiGraphicsExtractor graphics, Font font, Card card, boolean leftSide) {
		int reasons = Math.min(card.reasons().size(), MAX_CARD_REASONS);
		int height = PADDING + HEADER_HEIGHT + LINE_HEIGHT + 3 + reasons * LINE_HEIGHT + 3 + FOOTER_HEIGHT + PADDING;
		int screenWidth = Mth.ceil(CARD_WIDTH * SCALE);
		int screenHeight = Mth.ceil(height * SCALE);
		int x = leftSide
				? Math.max(2, graphics.guiWidth() / 2 - CARD_OFFSET_X - screenWidth)
				: Math.min(graphics.guiWidth() / 2 + CARD_OFFSET_X, graphics.guiWidth() - screenWidth - 2);
		int y = Math.min(graphics.guiHeight() / 2 + CARD_OFFSET_Y, graphics.guiHeight() - screenHeight - 2);

		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(SCALE, SCALE);
		graphics.fill(-1, -1, CARD_WIDTH + 1, height + 1, card.color() & 0x00FFFFFF | 0x90000000);
		graphics.fill(0, 0, CARD_WIDTH, height, COLOR_CARD_BACKGROUND);

		int right = CARD_WIDTH - PADDING;
		graphics.text(font, card.title(), PADDING, PADDING, card.color(), false);
		graphics.text(font, card.badge(), right - font.width(card.badge()), PADDING, card.color(), false);
		int line = PADDING + HEADER_HEIGHT;
		graphics.text(font, font.plainSubstrByWidth(card.info(), right - PADDING), PADDING, line, COLOR_TEXT_DIM, false);
		line += LINE_HEIGHT + 1;
		graphics.fill(PADDING, line, right, line + 1, COLOR_HAIRLINE);
		line += 2;

		for (int i = 0; i < reasons; i++) {
			Site.Reason reason = card.reasons().get(i);
			// Puana katkısı olmayan işaretler (spawner, çan) nokta ile gösterilir
			String points = reason.points() > 0 ? "+" + reason.points() : "·";
			graphics.text(font, points, PADDING + POINTS_WIDTH - font.width(points), line, reason.points() > 0 ? COLOR_POINTS : COLOR_TEXT_DIM, false);
			graphics.text(font, font.plainSubstrByWidth(reason.text(), right - PADDING - POINTS_WIDTH - TEXT_GAP),
					PADDING + POINTS_WIDTH + TEXT_GAP, line, COLOR_TEXT, false);
			line += LINE_HEIGHT;
		}

		line += 1;
		graphics.fill(PADDING, line, right, line + 1, COLOR_HAIRLINE);
		int footerRight = right;
		if (!card.tag().isEmpty()) {
			footerRight = right - font.width(card.tag()) - TEXT_GAP;
			graphics.text(font, card.tag(), right - font.width(card.tag()), line + 3, card.tagColor(), false);
		}
		graphics.text(font, font.plainSubstrByWidth(card.footer(), footerRight - PADDING), PADDING, line + 3, COLOR_TEXT_DIM, false);
		graphics.pose().popMatrix();
	}

	/**
	 * @param anchorX     kartın iliştirildiği noktanın ekran x'i (bkz. Projector)
	 * @param anchorY     aynı noktanın ekran y'si; kart bunun üstünde durur
	 * @param highlighted nişangah bu karttaysa kenarı vurgu rengiyle çizilir
	 */
	public static void drawFloating(GuiGraphicsExtractor graphics, Font font, FloatingCard card, float anchorX, float anchorY, boolean highlighted) {
		int width = Math.max(FLOAT_MIN_WIDTH, Math.max(font.width(card.summary()), font.width(card.footer())) + FLOAT_PADDING * 2);
		int height = FLOAT_PADDING + LINE_HEIGHT + LINE_HEIGHT + 4 + LINE_HEIGHT + LINE_HEIGHT + FLOAT_PADDING;
		float scale = highlighted ? FLOAT_SCALE_FOCUSED : FLOAT_SCALE;
		int screenWidth = Mth.ceil(width * scale);
		int screenHeight = Mth.ceil(height * scale);
		int x = Mth.clamp(Math.round(anchorX) - screenWidth / 2, 2, graphics.guiWidth() - screenWidth - 2);
		int y = Mth.clamp(Math.round(anchorY) - screenHeight - FLOAT_GAP, 2, graphics.guiHeight() - screenHeight - 2);

		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		round(graphics, 0, 0, width, height, highlighted ? Theme.accent() : COLOR_FLOAT_BORDER);
		round(graphics, 1, 1, width - 1, height - 1, COLOR_FLOAT_BACKGROUND);
		int right = width - FLOAT_PADDING;
		int line = FLOAT_PADDING;
		graphics.text(font, card.header(), FLOAT_PADDING, line, COLOR_TEXT_DIM, false);
		graphics.text(font, card.distance(), right - font.width(card.distance()), line, COLOR_TEXT_DIM, false);
		line += LINE_HEIGHT + 2;
		graphics.text(font, card.title(), FLOAT_PADDING, line, card.titleColor(), false);
		graphics.text(font, card.badge(), right - font.width(card.badge()), line, COLOR_TEXT_DIM, false);
		line += LINE_HEIGHT + 2;
		graphics.text(font, card.summary(), FLOAT_PADDING, line, COLOR_TEXT, false);
		line += LINE_HEIGHT;
		graphics.text(font, font.plainSubstrByWidth(card.footer(), right - FLOAT_PADDING), FLOAT_PADDING, line, COLOR_TEXT_DIM, false);
		graphics.pose().popMatrix();
	}

	private static void round(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
		graphics.fill(left + 1, top, right - 1, bottom, color);
		graphics.fill(left, top + 1, left + 1, bottom - 1, color);
		graphics.fill(right - 1, top + 1, right, bottom - 1, color);
	}
}
