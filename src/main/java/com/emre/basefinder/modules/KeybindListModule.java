package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.gui.Theme;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.render.HudDraw;
import com.emre.basefinder.render.HudLayout;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Tuş atanmış modüllerin küçük listesi: adı, tuşu ve açık olup olmadığı (açıksa vurgu renginde). Hangi tuşun neyi
 * açtığını hatırlamak gerekmez. Liste tuş atamaları değiştikçe tick'te yenilenir.
 */
public class KeybindListModule extends Module {
	private static final String HUD_ID = "keybinds.panel";
	private static final int TOP = 22;
	private static final int WIDTH = 120;
	private static final int ROW_HEIGHT = 9;
	private static final int PADDING = 4;
	private static final int TITLE_HEIGHT = 11;

	private record Row(String name, String key, boolean enabled) {
	}

	private final ModuleManager modules;
	private List<Row> rows = List.of();

	public KeybindListModule(ModuleManager modules) {
		super("keybindlist", "Tuş Listesi", "Tuş atanmış modülleri ve tuşlarını küçük bir panelde gösterir",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
		this.modules = modules;
	}

	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	public void onTick(Minecraft mc) {
		List<Row> next = new ArrayList<>();
		for (Module module : modules.all()) {
			if (!module.keyMapping().isUnbound()) {
				next.add(new Row(module.name(), module.keyMapping().getTranslatedKeyMessage().getString(), module.isEnabled()));
			}
		}
		rows = next;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (rows.isEmpty()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		int height = PADDING + TITLE_HEIGHT + rows.size() * ROW_HEIGHT + PADDING;
		int baseLeft = (graphics.guiWidth() - WIDTH) / 2;
		int left = baseLeft + HudLayout.clampedX(HUD_ID, baseLeft, WIDTH, graphics.guiWidth());
		int top = TOP + HudLayout.clampedY(HUD_ID, TOP, height, graphics.guiHeight());
		HudLayout.report(HUD_ID, name(), left, top, left + WIDTH, top + height);
		HudDraw.panel(graphics, left, top, left + WIDTH, top + height);
		HudDraw.small(graphics, font, Lang.t("Tuşlar"), left + PADDING + 2, top + PADDING, Theme.accent());
		String count = Integer.toString(rows.size());
		HudDraw.small(graphics, font, count, left + WIDTH - PADDING - 2 - HudDraw.smallWidth(font, count), top + PADDING, HudDraw.COLOR_TEXT_DIM);
		int y = top + PADDING + TITLE_HEIGHT;
		for (Row row : rows) {
			HudDraw.small(graphics, font, row.name(), left + PADDING + 2, y, row.enabled() ? HudDraw.COLOR_TEXT : HudDraw.COLOR_TEXT_DIM);
			String key = "[" + row.key() + "]";
			HudDraw.small(graphics, font, key, left + WIDTH - PADDING - 2 - HudDraw.smallWidth(font, key), y, row.enabled() ? Theme.accent() : HudDraw.COLOR_TEXT_DIM);
			y += ROW_HEIGHT;
		}
	}
}
