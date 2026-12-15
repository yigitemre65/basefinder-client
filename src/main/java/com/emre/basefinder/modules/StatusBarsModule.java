package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudDraw;
import com.emre.basefinder.render.HudLayout;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;

/**
 * Oyunun kalp, açlık, zırh, hava ve XP göstergelerinin yerine, hotbar'ın hemen üstünde tek bir panel: her değer
 * adı ve sayısıyla yazılır, altında bir çubuk durur (can çubuğu kalp kalp parçalı). Kalpleri saymak yerine sayıyı
 * okumak hızlıdır; emilen can (altın elma) "+4" olarak yanına yazılır. Hava çubuğu yalnızca su altında görünür.
 *
 * Oyunun kendi göstergeleri bu modül açıkken çizilmez (BaseFinderClient bunları {@link #replacesVanilla()} ile
 * değiştirir). Yaratıcı ve izleyici modunda oyunun da göstergesi yoktur; panel de çizilmez.
 */
public class StatusBarsModule extends Module {
	private static final String HUD_ID = "statusbars.panel";
	private static final int WIDTH = 182;
	private static final int ROW_HEIGHT = 13;
	private static final int PADDING = 4;
	private static final int COLUMN_GAP = 8;
	/** Hotbar'ın yüksekliği ve panelin onunla arasındaki boşluk. */
	private static final int HOTBAR_HEIGHT = 22;
	private static final int HOTBAR_GAP = 3;
	private static final int HEART_SEGMENTS = 10;
	private static final float MAX_FOOD = 20.0F;
	private static final float MAX_ARMOR = 20.0F;
	private static final int COLOR_HEALTH = 0xFF7C6CF6;
	private static final int COLOR_ABSORPTION = 0xFFFACC15;
	private static final int COLOR_FOOD = 0xFF9A8CF8;
	private static final int COLOR_ARMOR = 0xFF8B93C9;
	private static final int COLOR_XP = 0xFFA78BFA;
	private static final int COLOR_AIR = 0xFF60A5FA;

	private static StatusBarsModule instance;

	public StatusBarsModule() {
		super("statusbars", "Durum Çubukları", "Kalp, açlık, zırh, XP ve hava yerine hotbar üstünde sayılı çubuklar",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
		instance = this;
	}

	/**
	 * Oyunun kendi göstergeleri gizlensin mi? Binekteyken XP çubuğunun yerinde zıplama göstergesi durur; o zaman
	 * oyununki kalır.
	 */
	public static boolean replacesVanilla() {
		StatusBarsModule module = instance;
		LocalPlayer player = Minecraft.getInstance().player;
		return module != null && module.isEnabled() && player != null && !player.isPassenger();
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || player.isCreative() || player.isSpectator() || player.isPassenger()) {
			return;
		}
		Font font = mc.font;
		boolean underwater = player.getAirSupply() < player.getMaxAirSupply();
		int rows = underwater ? 3 : 2;
		int height = PADDING * 2 + rows * ROW_HEIGHT;
		int baseLeft = (graphics.guiWidth() - WIDTH) / 2;
		int baseTop = graphics.guiHeight() - HOTBAR_HEIGHT - HOTBAR_GAP - height;
		int left = baseLeft + HudLayout.clampedX(HUD_ID, baseLeft, WIDTH, graphics.guiWidth());
		int top = baseTop + HudLayout.clampedY(HUD_ID, baseTop, height, graphics.guiHeight());
		HudLayout.report(HUD_ID, name(), left, top, left + WIDTH, top + height);
		HudDraw.panel(graphics, left, top, left + WIDTH, top + height);

		int column = (WIDTH - PADDING * 2 - COLUMN_GAP) / 2;
		int leftX = left + PADDING;
		int rightX = leftX + column + COLUMN_GAP;
		int y = top + PADDING;

		float health = player.getHealth();
		float absorption = player.getAbsorptionAmount();
		String healthText = Math.round(health) + (absorption > 0.0F ? " +" + Math.round(absorption) : "");
		drawLabel(graphics, font, Lang.t("Can"), healthText, leftX, y, column, absorption > 0.0F ? COLOR_ABSORPTION : HudDraw.COLOR_TEXT);
		HudDraw.segmentedBar(graphics, leftX, y + 9, leftX + column, 2, health / player.getMaxHealth(),
				HEART_SEGMENTS, COLOR_HEALTH);
		int food = player.getFoodData().getFoodLevel();
		drawLabel(graphics, font, Lang.t("Açlık"), Integer.toString(food), rightX, y, column, HudDraw.COLOR_TEXT);
		HudDraw.bar(graphics, rightX, y + 9, rightX + column, 2, food / MAX_FOOD, COLOR_FOOD);
		y += ROW_HEIGHT;

		int armor = player.getArmorValue();
		drawLabel(graphics, font, Lang.t("Zırh"), Integer.toString(armor), leftX, y, column, HudDraw.COLOR_TEXT);
		HudDraw.bar(graphics, leftX, y + 9, leftX + column, 2, armor / MAX_ARMOR, COLOR_ARMOR);
		drawLabel(graphics, font, "XP", Lang.t("Sv ") + player.experienceLevel, rightX, y, column, HudDraw.COLOR_TEXT);
		HudDraw.bar(graphics, rightX, y + 9, rightX + column, 2, player.experienceProgress, COLOR_XP);
		y += ROW_HEIGHT;

		if (underwater) {
			int percent = Math.max(0, Math.round(player.getAirSupply() * 100.0F / player.getMaxAirSupply()));
			int full = WIDTH - PADDING * 2;
			drawLabel(graphics, font, Lang.t("Hava"), percent + "%", leftX, y, full, HudDraw.COLOR_TEXT);
			HudDraw.bar(graphics, leftX, y + 9, leftX + full, 2, percent / 100.0F, COLOR_AIR);
		}
	}

	/** Solda soluk ad, sağda değer; ikisi de küçük yazı. */
	private static void drawLabel(GuiGraphicsExtractor graphics, Font font, String name, String value, int left, int top, int width, int valueColor) {
		HudDraw.small(graphics, font, name, left, top + 1, HudDraw.COLOR_TEXT_DIM);
		HudDraw.small(graphics, font, value, left + width - HudDraw.smallWidth(font, value), top + 1, valueColor);
	}
}
