package com.emre.basefinder.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * Modüllerin HUD'a yazdığı kısa listelerin ortak çizimi: küçültülmüş yazı ve sıkı satır aralığı.
 * Satır metinleri her karede değil tick'te (saniyede 20 kez) hazırlanıp burada sadece çizilir;
 * yüksek FPS'te her karede string birleştirmek gereksiz çöp üretir.
 */
public final class HudList {
	/** Tüm HUD listelerinin yazı ölçeği: oyunun normal yazısının dörtte üçü. */
	public static final float SCALE = 0.75F;
	private static final int LINE_SPACING = 1;

	public record Line(String text, int color) {
	}

	private HudList() {
	}

	/**
	 * @param anchorX sola yaslı listede sol kenar, sağa yaslı listede sağ kenar (ekran koordinatı)
	 * @param top     listenin üst kenarı (ekran koordinatı)
	 * @return listenin ekranda kapladığı yükseklik
	 */
	public static int draw(GuiGraphicsExtractor graphics, Font font, List<Line> lines, int anchorX, int top, boolean rightAligned) {
		int lineHeight = font.lineHeight + LINE_SPACING;
		// Orijin çapa noktasına taşınıp ölçeklenir: böylece çapa (köşe) sabit kalır, yazı ondan uzaklaşarak küçülür
		graphics.pose().pushMatrix();
		graphics.pose().translate(anchorX, top);
		graphics.pose().scale(SCALE, SCALE);
		for (int i = 0; i < lines.size(); i++) {
			Line line = lines.get(i);
			graphics.text(font, line.text(), rightAligned ? -font.width(line.text()) : 0, i * lineHeight, line.color());
		}
		graphics.pose().popMatrix();
		return Math.round(lines.size() * lineHeight * SCALE);
	}

	/**
	 * Taşınabilir liste: kullanıcının HUD düzenleyicide verdiği kaymayı uygular ve kapladığı alanı {@link HudLayout}'a
	 * bildirir. Kayma sıfırken çizim, kimliksiz {@link #draw} ile birebir aynıdır.
	 *
	 * @param id   parçanın kalıcı kimliği (kayma bu adla kaydedilir)
	 * @param name düzenleyicide gösterilen ad
	 * @return listenin ekranda kapladığı yükseklik
	 */
	public static int draw(GuiGraphicsExtractor graphics, Font font, List<Line> lines, String id, String name, int anchorX, int top, boolean rightAligned) {
		if (lines.isEmpty()) {
			// Boş listenin tutulacak bir alanı yok; bildirilmezse düzenleyicide de görünmez
			return 0;
		}
		int widest = 0;
		for (int i = 0; i < lines.size(); i++) {
			widest = Math.max(widest, font.width(lines.get(i).text()));
		}
		// Yukarı yuvarlanır: bildirilen alan yazının son pikselini de kapsasın
		int width = (int) Math.ceil(widest * SCALE);
		int height = (int) Math.ceil(lines.size() * (font.lineHeight + LINE_SPACING) * SCALE);
		int left = rightAligned ? anchorX - width : anchorX;

		int offsetX = HudLayout.clampedX(id, left, width, graphics.guiWidth());
		int offsetY = HudLayout.clampedY(id, top, height, graphics.guiHeight());
		HudLayout.report(id, name, left + offsetX, top + offsetY, left + offsetX + width, top + offsetY + height);
		return draw(graphics, font, lines, anchorX + offsetX, top + offsetY, rightAligned);
	}
}
