package com.emre.basefinder.gui;

import com.emre.basefinder.i18n.Lang;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Cam menü ve bildirimler için kare hızından bağımsız hareketler. */
public final class GlassMotion {
	private static long lastMenuFrame;

	static void menuFrame(long time) {
		lastMenuFrame = time;
	}

	public static float hudEntry() {
		return Theme.animations() && lastMenuFrame != 0 ? ease(now() - lastMenuFrame, 250) : 1;
	}
	private static final int[][] CROWN = {
			{12, 2, 16, 19, 0, -16, 0}, {5, 8, 9, 19, -12, 10, 55}, {9, 11, 12, 19, -12, 10, 55},
			{19, 8, 23, 19, 12, 10, 55}, {16, 11, 19, 19, 12, 10, 55},
			{1, 4, 5, 19, -26, 15, 110}, {23, 4, 27, 19, 26, 15, 110}, {1, 21, 27, 24, 0, 18, 155}
	};
	private GlassMotion() {}

	public static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	public static float fraction(long age, int duration) {
		return Math.clamp(age / (float) duration, 0f, 1f);
	}

	public static float ease(long age, int duration) {
		float t = 1 - fraction(age, duration);
		return 1 - t * t * t;
	}

	static int accent() {
		return Theme.accent();
	}

	static int ink() {
		return Theme.onAccent();
	}

	/** Her yeni hedef bir önceki geçişin o andaki konumundan başlar. */
	static final class Slide {
		private float from, to;
		private long start = -1;

		void reset() { start = -1; }

		float at(float target, long time, int duration) {
			if (start < 0 || !Theme.animations()) {
				from = to = target;
				start = time;
			}
			float value = from + (to - from) * ease(time - start, duration);
			if (target != to) {
				start = time;
				from = value;
				to = target;
			}
			return value;
		}
	}

	public static void cells(GuiGraphicsExtractor g, int x, int y, int size, float fill, int color, int empty) {
		for (int i = 0; i < 9; i++) {
			int col = i % 3, row = i / 3;
			int ring = Math.abs(col - 1) + Math.abs(row - 1);
			float f = Math.clamp((fill * 261 - ring * 48) / 165, 0f, 1f);
			int u = x + col * (size + 1), v = y + row * (size + 1);
			if (f < 1) Smooth.ring(g, u, v, u + size, v + size, 1, empty);
			if (f > 0) Smooth.round(g, u, v, u + size, v + size, 1, Ui.fade(color, f));
		}
	}

	static void crown(GuiGraphicsExtractor g, float x, float y, float scale, long age) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		Quads quads = new Quads();
		for (int[] part : CROWN) {
			float t = ease(age - part[6], 370);
			float dx = part[4] * (1 - t), dy = part[5] * (1 - t);
			int color = Smooth.tint(Ui.fade(accent(), t));
			quads.rect(part[0] + dx, part[1] + dy, part[2] + dx, part[3] + dy, color, color);
		}
		// Parçalar yerine uçarken en fazla bu alana yayılır
		quads.draw(g, -27, -16, 55, 43);
		g.pose().popMatrix();
	}

	/** Halkaların yarıçapı (taslakta 135, 167 ve 195 piksel; burada yarısı). */
	private static final float[] ORBITS = {97.5f, 83.5f, 67.5f};

	/**
	 * Oturumdaki ilk açılış: taç altı parçadan birleşir, ad harf harf gelir, halkalar ve ışık çizgisi söner, taç başlıktaki
	 * yerine uçar. Süreler taslaktaki (09) değerlerdir.
	 */
	static void opening(GuiGraphicsExtractor g, Font font, int w, int h, int endX, int endY, long age) {
		float fade = 1 - ease(age - 640, 420);
		float cx = w / 2f, cy = h / 2f - 19;
		if (fade > 0) {
			Smooth.veil(g, w, h, fade);
			for (int i = 0; i < ORBITS.length; i++) {
				float p = ease(age - i * 70L, 740);
				if (age <= i * 70L || p >= 1) continue;
				float light = p < .23f ? p / .23f : (1 - p) / .77f;
				Smooth.wave(g, cx, cy, ORBITS[i] * (.32f + .82f * p), Ui.fade(0xFFFFE5B6, .34f * light * fade));
			}
			float beam = fraction(age - 275, 480);
			if (beam > 0 && beam < 1) {
				float light = .82f * (beam < .52f ? beam / .52f : (1 - beam) / .48f);
				float reach = 115 * (beam < .52f ? .01f + .74f * beam / .52f : .75f + .25f * (beam - .52f) / .48f);
				g.pose().pushMatrix();
				g.pose().translate(cx, h / 2f + .5f);
				g.pose().scale(reach / 32, .5f);
				Quads quads = new Quads();
				for (int i = -32; i < 32; i++) {
					int color = Ui.fade(0xFFFBD690, light * (1 - Math.abs(i + .5f) / 32));
					quads.rect(i, 0, i + 1, 1, color, color);
				}
				quads.draw(g, -32, 0, 32, 1);
				g.pose().popMatrix();
			}
			String name = "BaseFinder";
			float exit = ease(age - 705, 195), gap = UiFont.glass() ? 1.2f : 0, k = UiFont.glass() ? 1 : 24 / 9f, full = -gap;
			for (int i = 0; i < name.length(); i++) full += font.width(UiFont.word(name.substring(i, i + 1))) * k - gap;
			float x = cx - full / 2;
			for (int i = 0; i < name.length(); i++) {
				float t = ease(age - 145 - i * 19, 290);
				var letter = UiFont.word(name.substring(i, i + 1));
				g.pose().pushMatrix();
				g.pose().translate(x, h / 2f + 19 + (UiFont.glass() ? .414f * 24 - 7 : -4 * k) + (1 - t) * 5 - exit * 4);
				g.pose().scale(k, k);
				g.text(font, letter, 0, 0, Ui.fade(0xFFFFF9F3, t * (1 - exit)), false);
				g.pose().popMatrix();
				x += font.width(letter) * k - gap;
			}
			String skip = Lang.isEnglish() ? "Click to skip" : "Atlamak için tıkla";
			Ui.small(g, font, skip, w - Ui.smallWidth(font, skip) - 11, h - 15, Ui.fade(0xFFEEE4F2, fade));
		}
		float t = fraction(age - 670, 495);
		t = t * t * (3 - 2 * t);
		float scale = 1.464f + (.5f - 1.464f) * t;
		float x = cx + (endX + 7 - cx) * t;
		float y = cy + (endY + 6.5f - cy) * t - 9 * t * (1 - t);
		float built = ease(age, 525);
		Smooth.glow(g, x, y + 2, Math.round(46 * scale / 1.464f), Ui.fade(0x40FFCF73, built * (1 - t)));
		crown(g, x - scale * 14, y - scale * 13, scale, age);
	}
}
