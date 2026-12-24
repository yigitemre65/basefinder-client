package com.emre.basefinder.render;

import com.emre.basefinder.gui.GlassHud;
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

	private static final int TEXT_GAP = 5;
	/** Karttaki puan sütunu: "+120" sığacak kadar. */
	private static final int POINTS_WIDTH = 18;
	private static final int MAX_CARD_REASONS = 8;
	/** Kart can, açlık ve hızlı erişim çubuğunu kapatmasın. */
	private static final int HOTBAR_SPACE = 54;
	/** Kart nişangahın sağ altında durur: baktığın yeri kapatmaz. */
	private static final int CARD_OFFSET_X = 10;
	private static final int CARD_OFFSET_Y = 8;
	/** Kart iliştirildiği noktanın bu kadar üstünde biter. */
	private static final int FLOAT_GAP = 4;
	private static final int COLOR_POINTS = 0xFF7CE38B;

	/** Kartların cam birimindeki en dar ve en geniş hali. */
	private static final int CARD_MIN = 110;
	private static final int CARD_MAX = 190;
	private static final int FLOAT_MIN = 90;
	private static final int FLOAT_PAD = 7;
	private static final int FLOAT_LINE = 11;

	/** Sol üstteki base listesi: oyunda sürekli durduğu için kartlardan daha sıkışık. */
	private static final int SITES_PAD_X = 7;
	private static final int SITES_PAD_Y = 4;
	private static final int SITES_LINE = 10;
	private static final int SITES_MAX = 125;

	private static final int LIST_PAD_X = 9;
	private static final int LIST_PAD_Y = 7;
	private static final int LIST_TITLE = 12;
	private static final int LIST_LINE = 11;

	private SitePanel() {
	}

	/**
	 * Taşınabilir liste paneli: başlık, sağında sayaç; her yer tek satır (ad, yön, uzaklık, puan). İçeriği yalnızca
	 * ilk sıradaki yer için yazılır: diğerlerininki bakınca açılan kartta. Kullanıcının HUD düzenleyicide verdiği
	 * kaymayı uygular ve alanını {@link HudLayout}'a bildirir.
	 */
	public static void drawList(GuiGraphicsExtractor graphics, Font font, String id, String name, int left, int top,
			String header, String chip, List<Row> rows) {
		int content = GlassHud.width(header) + 12 + GlassHud.smallWidth(chip);
		for (Row row : rows) {
			content = Math.max(content, 7 + GlassHud.smallWidth(row.title()) + 8 + GlassHud.smallWidth(place(row)));
		}
		String detail = rows.isEmpty() ? "" : rows.get(0).content();
		content = Math.max(content, Math.min(SITES_MAX, 7 + GlassHud.smallWidth(detail)));
		int width = content + 2 * SITES_PAD_X;
		int height = 2 * SITES_PAD_Y + (1 + rows.size() + (detail.isEmpty() ? 0 : 1)) * SITES_LINE;
		float ratio = GlassHud.ratio();
		int screenWidth = Mth.ceil(width * ratio);
		int screenHeight = Mth.ceil(height * ratio);
		int x = left + HudLayout.clampedX(id, left, screenWidth, graphics.guiWidth());
		int y = top + HudLayout.clampedY(id, top, screenHeight, graphics.guiHeight());
		HudLayout.report(id, name, x, y, x + screenWidth, y + screenHeight);

		GlassHud.begin(graphics, x, y);
		try {
			GlassHud.box(graphics, width, height);
			int right = width - SITES_PAD_X;
			float middle = SITES_PAD_Y + SITES_LINE / 2.0F;
			GlassHud.bold(graphics, header, SITES_PAD_X, middle, Theme.accent());
			GlassHud.small(graphics, chip, right - GlassHud.smallInner(chip), middle, GlassHud.dimColor());
			for (int i = 0; i < rows.size(); i++) {
				Row row = rows.get(i);
				middle += SITES_LINE;
				GlassHud.dot(graphics, SITES_PAD_X, Math.round(middle - 1.5F), 3, row.color());
				GlassHud.small(graphics, row.title(), SITES_PAD_X + 7, middle, GlassHud.textColor());
				String place = place(row);
				GlassHud.small(graphics, place, right - GlassHud.smallInner(place), middle, GlassHud.dimColor());
				if (i == 0 && !detail.isEmpty()) {
					middle += SITES_LINE;
					GlassHud.small(graphics, GlassHud.cutSmall(detail, right - SITES_PAD_X - 7), SITES_PAD_X + 7, middle, GlassHud.dimColor());
				}
			}
		} finally {
			GlassHud.end(graphics);
		}
	}

	/** "76p · KD · 84 m ↗" */
	private static String place(Row row) {
		return (row.score() == NO_SCORE ? "" : row.score() + "p · ") + row.info();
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
		List<Site.Reason> reasons = card.reasons().subList(0, Math.min(card.reasons().size(), MAX_CARD_REASONS));
		float ratio = GlassHud.ratio();
		// Genişlik içeriğe göre: kısa kart boş yer kaplamaz, uzun satır da kartı ekrana yaymaz
		int content = GlassHud.width(card.title()) + 14 + GlassHud.width(card.badge());
		content = Math.max(content, GlassHud.smallWidth(card.info()));
		content = Math.max(content, GlassHud.smallWidth(card.footer()) + (card.tag().isEmpty() ? 0 : 10 + GlassHud.smallWidth(card.tag())));
		for (Site.Reason reason : reasons) {
			content = Math.max(content, POINTS_WIDTH + TEXT_GAP + GlassHud.smallWidth(reason.text()));
		}
		int width = Mth.clamp(content + 4, CARD_MIN, CARD_MAX) + 2 * LIST_PAD_X;
		int height = 2 * LIST_PAD_Y + LIST_TITLE + LIST_LINE + 5 + reasons.size() * LIST_LINE + 5 + LIST_LINE;
		int screenWidth = Mth.ceil(width * ratio);
		int screenHeight = Mth.ceil(height * ratio);
		int x = leftSide
				? Math.max(2, graphics.guiWidth() / 2 - CARD_OFFSET_X - screenWidth)
				: Math.min(graphics.guiWidth() / 2 + CARD_OFFSET_X, graphics.guiWidth() - screenWidth - 2);
		int y = Math.max(2, Math.min(graphics.guiHeight() / 2 + CARD_OFFSET_Y, graphics.guiHeight() - screenHeight - HOTBAR_SPACE));

		GlassHud.begin(graphics, x, y);
		try {
			int color = EspDraw.legible(card.color());
			int right = width - LIST_PAD_X;
			GlassHud.box(graphics, width, height);
			GlassHud.ring(graphics, width, height, 6.5F, color & 0x00FFFFFF | 0x70000000);
			float middle = LIST_PAD_Y + LIST_TITLE / 2.0F - 1;
			GlassHud.bold(graphics, card.title(), LIST_PAD_X, middle, color);
			GlassHud.bold(graphics, card.badge(), right - GlassHud.boldInner(card.badge()), middle, color);
			int line = LIST_PAD_Y + LIST_TITLE;
			GlassHud.small(graphics, GlassHud.cutSmall(card.info(), right - LIST_PAD_X), LIST_PAD_X, line + LIST_LINE / 2.0F, GlassHud.dimColor());
			line += LIST_LINE + 2;
			GlassHud.line(graphics, LIST_PAD_X, line, right);
			line += 3;
			for (Site.Reason reason : reasons) {
				// Puana katkısı olmayan işaretler (spawner, çan) nokta ile gösterilir
				String points = reason.points() > 0 ? "+" + reason.points() : "·";
				middle = line + LIST_LINE / 2.0F;
				GlassHud.small(graphics, points, LIST_PAD_X + POINTS_WIDTH - GlassHud.smallInner(points), middle, reason.points() > 0 ? COLOR_POINTS : GlassHud.dimColor());
				GlassHud.small(graphics, GlassHud.cutSmall(reason.text(), right - LIST_PAD_X - POINTS_WIDTH - TEXT_GAP),
						LIST_PAD_X + POINTS_WIDTH + TEXT_GAP, middle, GlassHud.textColor());
				line += LIST_LINE;
			}
			line += 2;
			GlassHud.line(graphics, LIST_PAD_X, line, right);
			middle = line + 3 + LIST_LINE / 2.0F;
			int footerRight = right;
			if (!card.tag().isEmpty()) {
				footerRight = right - GlassHud.smallInner(card.tag());
				GlassHud.small(graphics, card.tag(), footerRight, middle, card.tagColor());
				footerRight -= TEXT_GAP;
			}
			GlassHud.small(graphics, GlassHud.cutSmall(card.footer(), footerRight - LIST_PAD_X), LIST_PAD_X, middle, GlassHud.dimColor());
		} finally {
			GlassHud.end(graphics);
		}
	}

	/**
	 * @param anchorX     kartın iliştirildiği noktanın ekran x'i (bkz. Projector)
	 * @param anchorY     aynı noktanın ekran y'si; kart bunun üstünde durur
	 * @param highlighted nişangah bu karttaysa kenarı vurgu rengiyle çizilir
	 */
	public static void drawFloating(GuiGraphicsExtractor graphics, Font font, FloatingCard card, float anchorX, float anchorY, boolean highlighted) {
		float ratio = GlassHud.ratio();
		int content = GlassHud.width(card.title()) + 14 + GlassHud.smallWidth(card.badge());
		content = Math.max(content, Math.max(GlassHud.smallWidth(card.summary()), GlassHud.smallWidth(card.footer())));
		int width = Mth.clamp(content + 4, FLOAT_MIN, CARD_MAX) + 2 * FLOAT_PAD;
		int height = 2 * FLOAT_PAD + 4 * FLOAT_LINE;
		int screenWidth = Mth.ceil(width * ratio);
		int screenHeight = Mth.ceil(height * ratio);
		int x = Mth.clamp(Math.round(anchorX) - screenWidth / 2, 2, Math.max(2, graphics.guiWidth() - screenWidth - 2));
		int y = Mth.clamp(Math.round(anchorY) - screenHeight - FLOAT_GAP, 2, Math.max(2, graphics.guiHeight() - screenHeight - 2));
		if (!highlighted && HudLayout.covers(x, y, x + screenWidth, y + screenHeight)) {
			// Bakılmayan kart HUD kutularının üstüne binmesin
			return;
		}

		GlassHud.begin(graphics, x, y);
		try {
			// Bakılmayan kartlar biraz geride durur
			GlassHud.fade(highlighted ? 1.0F : 0.82F);
			GlassHud.box(graphics, width, height);
			if (highlighted) {
				GlassHud.ring(graphics, width, height, 6.5F, Theme.accent());
			}
			int right = width - FLOAT_PAD;
			float middle = FLOAT_PAD + FLOAT_LINE / 2.0F;
			GlassHud.small(graphics, card.header(), FLOAT_PAD, middle, GlassHud.dimColor());
			GlassHud.small(graphics, card.distance(), right - GlassHud.smallInner(card.distance()), middle, GlassHud.dimColor());
			middle += FLOAT_LINE;
			GlassHud.bold(graphics, card.title(), FLOAT_PAD, middle, card.titleColor());
			GlassHud.small(graphics, card.badge(), right - GlassHud.smallInner(card.badge()), middle, GlassHud.textColor());
			middle += FLOAT_LINE;
			GlassHud.small(graphics, GlassHud.cutSmall(card.summary(), right - FLOAT_PAD), FLOAT_PAD, middle, GlassHud.textColor());
			middle += FLOAT_LINE;
			GlassHud.small(graphics, GlassHud.cutSmall(card.footer(), right - FLOAT_PAD), FLOAT_PAD, middle, GlassHud.dimColor());
		} finally {
			GlassHud.end(graphics);
		}
	}
}
