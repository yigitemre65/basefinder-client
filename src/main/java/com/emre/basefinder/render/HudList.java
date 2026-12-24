package com.emre.basefinder.render;

import net.minecraft.client.gui.Font;
import com.emre.basefinder.gui.GlassHud;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * Modüllerin HUD'a yazdığı kısa listelerin ortak çizimi: cam kutu içinde menünün yazısı.
 * Satır metinleri her karede değil tick'te (saniyede 20 kez) hazırlanıp burada sadece çizilir;
 * yüksek FPS'te her karede string birleştirmek gereksiz çöp üretir.
 */
public final class HudList {
	/** Cam birimindeki iç boşluk ve satır yüksekliği. */
	private static final int PAD_X = 7;
	private static final int PAD_Y = 5;
	private static final int LINE_HEIGHT = 11;

	public record Line(String text, int color) {
	}

	private HudList() {
	}

	/**
	 * Taşınabilir liste: kullanıcının HUD düzenleyicide verdiği kaymayı uygular ve kapladığı alanı {@link HudLayout}'a
	 * bildirir.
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
			widest = Math.max(widest, GlassHud.width(lines.get(i).text()));
		}
		float ratio = GlassHud.ratio();
		int boxWidth = widest + 2 * PAD_X;
		int boxHeight = lines.size() * LINE_HEIGHT + 2 * PAD_Y;
		int width = (int) Math.ceil(boxWidth * ratio);
		int height = (int) Math.ceil(boxHeight * ratio);
		int left = Math.max(0, rightAligned ? anchorX - width : anchorX);
		// Alçak pencerede kutunun altı ekrandan taşmasın
		top = Math.max(2, Math.min(top, graphics.guiHeight() - height - 2));

		left += HudLayout.clampedX(id, left, width, graphics.guiWidth());
		top += HudLayout.clampedY(id, top, height, graphics.guiHeight());
		HudLayout.report(id, name, left, top, left + width, top + height);
		GlassHud.begin(graphics, left, top);
		try {
			GlassHud.box(graphics, boxWidth, boxHeight);
			for (int i = 0; i < lines.size(); i++) {
				Line line = lines.get(i);
				float x = rightAligned ? boxWidth - PAD_X - GlassHud.inner(line.text()) : PAD_X;
				GlassHud.text(graphics, line.text(), x, PAD_Y + (i + 0.5F) * LINE_HEIGHT, line.color());
			}
		} finally {
			GlassHud.end(graphics);
		}
		return height;
	}
}
