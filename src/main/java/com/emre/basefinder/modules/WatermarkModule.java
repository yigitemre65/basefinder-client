package com.emre.basefinder.modules;

import com.emre.basefinder.gui.Theme;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudDraw;
import com.emre.basefinder.render.HudLayout;
import com.emre.basefinder.setting.BooleanSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Üst ortada ince bir şerit: modun adı, FPS, ping ve saat. Metin tick'te hazırlanır (saniyede 20 kez); her karede
 * yalnızca çizilir.
 */
public class WatermarkModule extends Module {
	private static final String HUD_ID = "watermark.bar";
	private static final int TOP = 4;
	private static final int HEIGHT = 14;
	private static final int PADDING = 6;
	private static final String SEPARATOR = "  |  ";
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

	private final BooleanSetting fps = addSetting(new BooleanSetting("fps", "FPS", true));
	private final BooleanSetting ping = addSetting(new BooleanSetting("ping", "Ping", true));
	private final BooleanSetting clock = addSetting(new BooleanSetting("clock", "Saat", true));

	private String details = "";

	public WatermarkModule() {
		super("watermark", "Filigran", "Üst ortada mod adı, FPS, ping ve saat şeridi",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
	}

	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	public void onTick(Minecraft mc) {
		StringBuilder builder = new StringBuilder();
		if (fps.get()) {
			builder.append(SEPARATOR).append(mc.getFps()).append(" fps");
		}
		if (ping.get()) {
			PlayerInfo info = mc.getConnection() == null || mc.player == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
			builder.append(SEPARATOR).append(info == null ? "-" : Integer.toString(info.getLatency())).append(" ms");
		}
		if (clock.get()) {
			builder.append(SEPARATOR).append(LocalTime.now().format(CLOCK));
		}
		details = builder.toString();
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		Font font = Minecraft.getInstance().font;
		Component brand = Component.literal("BaseFinder").withStyle(ChatFormatting.BOLD);
		int width = PADDING + font.width(brand) + HudDraw.smallWidth(font, details) + PADDING;
		int baseLeft = (graphics.guiWidth() - width) / 2;
		int left = baseLeft + HudLayout.clampedX(HUD_ID, baseLeft, width, graphics.guiWidth());
		int top = TOP + HudLayout.clampedY(HUD_ID, TOP, HEIGHT, graphics.guiHeight());
		HudLayout.report(HUD_ID, name(), left, top, left + width, top + HEIGHT);
		HudDraw.panel(graphics, left, top, left + width, top + HEIGHT);
		graphics.fillGradient(left + 1, top + HEIGHT - 2, left + width - 1, top + HEIGHT - 1, Theme.accent(), Theme.accent2());
		graphics.text(font, brand, left + PADDING, top + 3, Theme.accent(), false);
		HudDraw.small(graphics, font, details, left + PADDING + font.width(brand), top + 5, HudDraw.COLOR_TEXT_DIM);
	}
}
