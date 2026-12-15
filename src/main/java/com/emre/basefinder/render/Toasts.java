package com.emre.basefinder.render;

import com.emre.basefinder.i18n.Lang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Modüllerin haberleri. Genel haberler ({@link #show}) sohbete yazılır, ekranda kutu çıkarmaz. Yalnızca hayatta kalmayla
 * ilgili uyarılar (totem, zırh) sağ altta birkaç saniye görünen iki satırlı kartlarla gösterilir ({@link #showCorner});
 * kart /hud ile taşınır.
 *
 * Bildirimler modülü kapalıysa kartlı uyarılar da sohbete yazılır: hiçbir haber kaybolmaz.
 * Hepsi ana thread'de çalışır.
 */
public final class Toasts {
	private static final String HUD_ID = "toasts.corner";
	private static final String HUD_NAME = "Totem ve Zırh Uyarıları";
	/** Aynı anda en fazla bu kadar kart görünür; yenisi gelince en eskisi düşer. */
	private static final int MAX_VISIBLE = 4;
	private static final int MARGIN = 6;
	private static final int MAX_WIDTH = 200;
	private static final int HEIGHT = 21;
	private static final int GAP = 2;
	private static final int PADDING = 4;
	private static final int ACCENT_WIDTH = 2;
	private static final float TEXT_SCALE = 0.75F;
	/** İkinci satırın birinciye uzaklığı (ölçeklenmemiş piksel). */
	private static final int LINE_GAP = 10;
	/** Kart son bu kadar milisaniyede solarak kaybolur. */
	private static final long FADE_MS = 400L;
	private static final int COLOR_BACKGROUND = 0xE00D0E1F;
	private static final int COLOR_BORDER = 0xFF23264A;
	private static final int COLOR_TEXT = 0xFFF2F2F7;
	private static final int FULL_ALPHA = 255;
	/** Bundan soluk yazıyı oyun hiç çizmez; kart da o noktada kaybolsun. */
	private static final int MIN_ALPHA = 8;

	/** @param boxWidth kartın ekrandaki genişliği; kart yaratılırken bir kez ölçülür */
	private record Toast(String title, String text, int color, long expiresAt, int boxWidth) {
	}

	private static final List<Toast> ACTIVE = new ArrayList<>();
	private static boolean enabled;
	private static long durationMs = 4000L;

	private Toasts() {
	}

	/** Kartlar gösterilsin mi (kapalıyken uyarılar sohbete gider) ve ekranda kaç saniye kalsın. */
	public static void configure(boolean enabled, int seconds) {
		Toasts.enabled = enabled;
		durationMs = seconds * 1000L;
		if (!enabled) {
			ACTIVE.clear();
		}
	}

	/**
	 * Genel haber: sohbete yazılır, ekranda kutu çıkmaz.
	 *
	 * @param title haberi veren modülün adı
	 * @param text  haberin kendisi, kısa tutulmalı; renk kodları (paragraf işaretli) kullanılabilir
	 * @param color kullanılmaz; çağıranlar rengi vermeye devam edebilsin diye duruyor
	 */
	public static void show(String rawTitle, String text, int color) {
		String title = Lang.t(rawTitle);
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			chat(player, title, text);
		}
	}

	/** Hayatta kalma uyarısı (totem, zırh): sağ altta iki satırlı kart; color kartın vurgu rengidir. */
	public static void showCorner(String rawTitle, String text, int color) {
		String title = Lang.t(rawTitle);
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		if (!enabled) {
			chat(player, title, text);
			return;
		}
		if (ACTIVE.size() >= MAX_VISIBLE) {
			ACTIVE.remove(0);
		}
		// Genişlik burada bir kez ölçülür: çizim her karede yeniden ölçmez
		Font font = mc.font;
		int maxContent = Math.round((MAX_WIDTH - ACCENT_WIDTH - PADDING * 2) / TEXT_SCALE);
		String fitted = font.plainSubstrByWidth(text, maxContent);
		int content = Math.max(font.width(title), font.width(fitted));
		int boxWidth = Mth.ceil(content * TEXT_SCALE) + ACCENT_WIDTH + PADDING * 2;
		ACTIVE.add(new Toast(title, fitted, color, System.currentTimeMillis() + durationMs, boxWidth));
	}

	private static void chat(LocalPlayer player, String title, String text) {
		player.sendSystemMessage(Component.literal("§d[" + title + "] §f" + text));
	}

	/** Ekrandaki kartların metinleri, eskiden yeniye (testler hangi uyarının çıktığına buradan bakar). */
	public static List<String> visibleTexts() {
		List<String> texts = new ArrayList<>(ACTIVE.size());
		for (Toast toast : ACTIVE) {
			texts.add(toast.text());
		}
		return texts;
	}

	/** Her karede HUD'un sonunda çağrılır: süresi dolanları atar, kalanları sağ alttan yukarı doğru dizer (en yenisi altta). */
	public static void draw(GuiGraphicsExtractor graphics) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		ACTIVE.removeIf(toast -> toast.expiresAt() <= now);
		if (ACTIVE.isEmpty()) {
			return;
		}

		int widest = 0;
		for (Toast toast : ACTIVE) {
			widest = Math.max(widest, toast.boxWidth());
		}
		int stackHeight = ACTIVE.size() * (HEIGHT + GAP) - GAP;
		int stackLeft = graphics.guiWidth() - MARGIN - widest;
		int stackTop = graphics.guiHeight() - MARGIN - stackHeight;
		int offsetX = HudLayout.clampedX(HUD_ID, stackLeft, widest, graphics.guiWidth());
		int offsetY = HudLayout.clampedY(HUD_ID, stackTop, stackHeight, graphics.guiHeight());
		HudLayout.report(HUD_ID, HUD_NAME, stackLeft + offsetX, stackTop + offsetY, stackLeft + offsetX + widest, stackTop + offsetY + stackHeight);

		Font font = Minecraft.getInstance().font;
		int right = graphics.guiWidth() - MARGIN + offsetX;
		int y = stackTop + offsetY;
		// Kartlar sağa yaslı, eskiden yeniye yukarıdan aşağı: en yeni uyarı en altta, köşede
		for (Toast toast : ACTIVE) {
			int alpha = Mth.clamp((int) ((toast.expiresAt() - now) * FULL_ALPHA / FADE_MS), 0, FULL_ALPHA);
			if (alpha >= MIN_ALPHA) {
				drawToast(graphics, font, toast, right - toast.boxWidth(), y, alpha);
			}
			y += HEIGHT + GAP;
		}
	}

	private static void drawToast(GuiGraphicsExtractor graphics, Font font, Toast toast, int left, int top, int alpha) {
		int right = left + toast.boxWidth();
		HudDraw.round(graphics, left, top, right, top + HEIGHT, fade(COLOR_BORDER, alpha));
		HudDraw.round(graphics, left + 1, top + 1, right - 1, top + HEIGHT - 1, fade(COLOR_BACKGROUND, alpha));
		graphics.fill(left + 1, top + 3, left + 1 + ACCENT_WIDTH, top + HEIGHT - 3, fade(toast.color(), alpha));

		graphics.pose().pushMatrix();
		graphics.pose().translate(left + ACCENT_WIDTH + PADDING, top + 3);
		graphics.pose().scale(TEXT_SCALE, TEXT_SCALE);
		graphics.text(font, toast.title(), 0, 0, fade(toast.color(), alpha), false);
		graphics.text(font, toast.text(), 0, LINE_GAP, fade(COLOR_TEXT, alpha), false);
		graphics.pose().popMatrix();
	}

	/** Rengin saydamlığını kartın o anki solukluğuyla çarpar. */
	private static int fade(int color, int alpha) {
		return color & 0x00FFFFFF | (color >>> 24) * alpha / FULL_ALPHA << 24;
	}
}
