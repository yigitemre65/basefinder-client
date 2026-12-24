package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudDraw;
import com.emre.basefinder.render.HudLayout;
import com.emre.basefinder.render.TpsTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Sol üstte üç küçük kutu: FPS, ping (ms) ve sunucunun TPS'i. Değerler tick'te hazırlanır (saniyede 20 kez); her
 * karede yalnızca hazır metin çizilir. Renk değerin iyi/kötü olduğunu gösterir (yeşil, sarı, kırmızı).
 */
public class StatsHudModule extends Module {
	private static final String HUD_ID = "stats.boxes";
	private static final int MARGIN = 4;
	private static final int BOX_HEIGHT = 16;
	private static final int BOX_GAP = 4;
	private static final int BOX_PADDING = 6;
	private static final int ICON_SIZE = 6;
	private static final int COLOR_GOOD = 0xFF4ADE80;
	private static final int COLOR_WARN = 0xFFFACC15;
	private static final int COLOR_BAD = 0xFFF87171;

	/** Kutunun içeriği: simge rengi, değer ve birim. */
	private record Box(String value, String unit, int color) {
	}

	private final BooleanSetting fps = addSetting(new BooleanSetting("fps", "FPS", true));
	private final BooleanSetting ping = addSetting(new BooleanSetting("ping", "Ping", true));
	private final BooleanSetting tps = addSetting(new BooleanSetting("tps", "TPS", true));

	private List<Box> boxes = List.of();

	public StatsHudModule() {
		super("statshud", "Performans Göstergesi", "Sol üstte FPS, ping ve sunucu TPS kutuları",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
	}

	@Override
	public void onTick(Minecraft mc) {
		List<Box> next = new ArrayList<>(3);
		if (fps.get()) {
			int value = mc.getFps();
			next.add(new Box(Integer.toString(value), "FPS", value >= 60 ? COLOR_GOOD : value >= 30 ? COLOR_WARN : COLOR_BAD));
		}
		if (ping.get()) {
			int value = latency(mc);
			next.add(new Box(value < 0 ? "-" : Integer.toString(value), "ms", value < 0 || value <= 80 ? COLOR_GOOD : value <= 200 ? COLOR_WARN : COLOR_BAD));
		}
		if (tps.get()) {
			double value = TpsTracker.tps();
			String text = Double.isNaN(value) ? "-" : String.format(java.util.Locale.ROOT, "%.1f", value);
			next.add(new Box(text, "TPS", Double.isNaN(value) || value >= 18.0 ? COLOR_GOOD : value >= 12.0 ? COLOR_WARN : COLOR_BAD));
		}
		boxes = next;
	}

	/** Sunucunun bu oyuncu için bildirdiği gecikme; bilinmiyorsa -1. */
	private static int latency(Minecraft mc) {
		ClientPacketListener connection = mc.getConnection();
		if (connection == null || mc.player == null) {
			return -1;
		}
		PlayerInfo info = connection.getPlayerInfo(mc.player.getUUID());
		return info == null ? -1 : info.getLatency();
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (boxes.isEmpty()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		int[] widths = new int[boxes.size()];
		int total = 0;
		for (int i = 0; i < boxes.size(); i++) {
			Box box = boxes.get(i);
			widths[i] = BOX_PADDING + ICON_SIZE + 5 + HudDraw.boldWidth(font, box.value()) + 3 + HudDraw.smallWidth(font, box.unit()) + BOX_PADDING;
			total += widths[i] + (i > 0 ? BOX_GAP : 0);
		}
		int x = MARGIN + HudLayout.clampedX(HUD_ID, MARGIN, total, graphics.guiWidth());
		int y = MARGIN + HudLayout.clampedY(HUD_ID, MARGIN, BOX_HEIGHT, graphics.guiHeight());
		HudLayout.report(HUD_ID, name(), x, y, x + total, y + BOX_HEIGHT);

		for (int i = 0; i < boxes.size(); i++) {
			Box box = boxes.get(i);
			HudDraw.panel(graphics, x, y, x + widths[i], y + BOX_HEIGHT);
			int iconTop = y + (BOX_HEIGHT - ICON_SIZE) / 2;
			HudDraw.round(graphics, x + BOX_PADDING, iconTop, x + BOX_PADDING + ICON_SIZE, iconTop + ICON_SIZE, box.color());
			int textX = x + BOX_PADDING + ICON_SIZE + 5;
			HudDraw.bold(graphics, font, box.value(), textX, y + BOX_HEIGHT / 2 - 3, HudDraw.COLOR_TEXT);
			HudDraw.small(graphics, font, box.unit(), textX + HudDraw.boldWidth(font, box.value()) + 3, y + BOX_HEIGHT / 2 - 3, HudDraw.COLOR_TEXT_DIM);
			x += widths[i] + BOX_GAP;
		}
	}
}
