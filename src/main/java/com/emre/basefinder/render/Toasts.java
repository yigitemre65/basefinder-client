package com.emre.basefinder.render;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.gui.GlassHud;
import com.emre.basefinder.gui.GlassMotion;
import com.emre.basefinder.gui.Theme;
import com.emre.basefinder.gui.UiFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Genel haberler sohbete, hayatta kalma uyarıları sağ alta, puanlı bulgular alt ortaya gider.
 * İki bildirim grubu /hud ile ayrı taşınır.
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
	private static final long FADE_MS = 180L;
	private static final int COLOR_BACKGROUND = 0xEC211C34;
	private static final int COLOR_BORDER = 0xBE6C617D;
	private static final int COLOR_TEXT = 0xFFF2F2F7;
	private static final int FULL_ALPHA = 255;
	/** Bundan soluk yazıyı oyun hiç çizmez; kart da o noktada kaybolsun. */
	private static final int MIN_ALPHA = 8;

	/** @param boxWidth kartın ekrandaki genişliği; kart yaratılırken bir kez ölçülür */
	private record Toast(String title, String text, int color, long created, long duration, int boxWidth) {
		long expiresAt() { return created + duration; }
	}

	private record Discovery(String title, String detail, int score, long start, long duration, boolean upper) {}
	private static Discovery discovery;
	private static final String DISCOVERY_ID = "basefinder.discovery";

	private static final List<Toast> ACTIVE = new ArrayList<>();
	private static boolean enabled;
	private static long durationMs = 4000L;

	private Toasts() {
	}

	/** Kartlar gösterilsin mi (kapalıyken uyarılar sohbete gider) ve ekranda kaç saniye kalsın. */
	public static void configure(boolean enabled, int seconds) {
		Toasts.enabled = enabled;
		durationMs = seconds * 1000L;
		if (!enabled || Minecraft.getInstance().player == null) {
			ACTIVE.clear();
		}
	}

	/**
	 * Yeni bulunan yerin kartı. Totem ve Zırh Uyarıları'ndan bağımsızdır; süresini ve yerini Base Finder ayarları verir.
	 *
	 * @param score 0 ise puan sütunu çizilmez
	 */
	public static void discovery(String title, String detail, int score, int seconds, boolean upper) {
		discovery = new Discovery(title, detail, score, GlassMotion.now(), seconds * 1000L, upper);
	}

	public static void clearDiscovery() {
		discovery = null;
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
		String fitted;
		int content;
		UiFont.beginGlass(Minecraft.getInstance().getWindow().getGuiScale());
		try {
			fitted = font.plainSubstrByWidth(text, maxContent);
			content = Math.max(font.width(title), font.width(fitted));
		} finally {
			UiFont.endGlass();
		}
		int boxWidth = Mth.ceil(content * TEXT_SCALE) + ACCENT_WIDTH + PADDING * 2;
		ACTIVE.add(new Toast(title, fitted, color, GlassMotion.now(), durationMs, boxWidth));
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
		long now = GlassMotion.now();
		ACTIVE.removeIf(toast -> toast.expiresAt() <= now);
		if (discovery != null && now - discovery.start >= discovery.duration) discovery = null;
		if (ACTIVE.isEmpty()) {
			if (discovery != null) drawDiscovery(graphics, discovery, now - discovery.start, graphics.guiWidth(), graphics.guiHeight(), graphics.guiHeight());
			return;
		}

		int widest = 0;
		for (Toast toast : ACTIVE) {
			widest = Math.max(widest, toast.boxWidth());
		}
		int stackHeight = ACTIVE.size() * (HEIGHT + GAP) - GAP;
		int stackLeft = graphics.guiWidth() - MARGIN - widest;
		// Can, zırh ve hızlı erişim çubuğunun sağ kenarını koru.
		int reserve = stackLeft < graphics.guiWidth() / 2 + 96 ? 56 : MARGIN;
		int stackTop = Math.max(2, graphics.guiHeight() - reserve - stackHeight);
		int offsetX = HudLayout.clampedX(HUD_ID, stackLeft, widest, graphics.guiWidth());
		int offsetY = HudLayout.clampedY(HUD_ID, stackTop, stackHeight, graphics.guiHeight());
		if (discovery != null) drawDiscovery(graphics, discovery, now - discovery.start,
				stackLeft + offsetX, stackTop + offsetY, stackTop + offsetY + stackHeight);
		HudLayout.report(HUD_ID, HUD_NAME, stackLeft + offsetX, stackTop + offsetY, stackLeft + offsetX + widest, stackTop + offsetY + stackHeight);

		Font font = Minecraft.getInstance().font;
		int right = graphics.guiWidth() - MARGIN + offsetX;
		int y = stackTop + offsetY;
		// Kartlar sağa yaslı, eskiden yeniye yukarıdan aşağı: en yeni uyarı en altta, köşede
		for (Toast toast : ACTIVE) {
			long age = now - toast.created();
			float t = Theme.animations() ? GlassMotion.ease(age, 230) : 1;
			int alpha = Theme.animations() ? Math.round(FULL_ALPHA * t * GlassMotion.fraction(toast.expiresAt() - now, (int)FADE_MS)) : FULL_ALPHA;
			if (alpha >= MIN_ALPHA) {
				int x = right - toast.boxWidth() + Math.round((1 - t) * 8);
				drawToast(graphics, font, toast, x, y, alpha);
				if (Theme.animations()) {
					int width = Math.round((toast.boxWidth() - 4) * (1 - age / (float)toast.duration()));
					graphics.fill(x + 2, y + HEIGHT - 2, x + 2 + width, y + HEIGHT - 1, fade(toast.color(), alpha));
				}
			}
			y += HEIGHT + GAP;
		}
	}

	private static void drawDiscovery(GuiGraphicsExtractor g, Discovery d, long age, int stackLeft, int stackTop, int stackBottom) {
		float ratio = GlassHud.ratio();
		int w = (int) Math.ceil(GlassHud.NOTICE_WIDTH * ratio), h = (int) Math.ceil(GlassHud.NOTICE_HEIGHT * ratio);
		if (w > g.guiWidth() - 4) return;
		int l = (g.guiWidth() - w) / 2, t = d.upper ? GlassHud.margin() : Math.max(3, g.guiHeight() - 59 - h);
		// Kutu sayısı yerine gerçek genişliği ve giriş hareketinin kapladığı alanı kullan.
		if (l + w + 5 > stackLeft && t + h + 11 > stackTop && t < stackBottom) {
			if (stackLeft >= w + 2 * MARGIN) l = stackLeft - w - MARGIN;
			else t = Math.max(3, stackTop - h - 15);
		}
		l += HudLayout.clampedX(DISCOVERY_ID, l, w, g.guiWidth());
		t += HudLayout.clampedY(DISCOVERY_ID, t, h, g.guiHeight());
		HudLayout.report(DISCOVERY_ID, Lang.isEnglish() ? "Base discovery" : "Base bildirimi", l, t, l + w, t + h);
		boolean animate = Theme.animations();
		float enter = animate ? GlassMotion.ease(age, 370) : 1;
		float exit = animate ? GlassMotion.fraction(d.duration - age, 180) : 1;
		if (enter * exit * FULL_ALPHA < MIN_ALPHA) return;
		GlassHud.begin(g, l, t + ((1 - enter) * 11.5f + (1 - exit) * 4) * ratio);
		try {
			GlassHud.fade(enter * exit);
			GlassHud.notice(g, d.title, d.detail, d.score, age, 1 - age / (float) d.duration);
		} finally {
			GlassHud.end(g);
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
		UiFont.beginGlass(Minecraft.getInstance().getWindow().getGuiScale());
		try {
			graphics.text(font, toast.title(), 0, 0, fade(toast.color(), alpha), false);
			graphics.text(font, toast.text(), 0, LINE_GAP, fade(COLOR_TEXT, alpha), false);
		} finally {
			UiFont.endGlass();
		}
		graphics.pose().popMatrix();
	}

	/** Rengin saydamlığını kartın o anki solukluğuyla çarpar. */
	private static int fade(int color, int alpha) {
		return color & 0x00FFFFFF | (color >>> 24) * alpha / FULL_ALPHA << 24;
	}
}
