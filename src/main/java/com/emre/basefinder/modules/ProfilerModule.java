package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleTimings;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hangi modülün ne kadar süre harcadığını HUD'da listeler: "oyun neden kasıyor" sorusunun cevabı.
 * Her satırda modülün tick başına ve kare başına ortalama süresi yazar; en pahalı modül en üsttedir.
 * Kare süresi FPS'i belirler: 60 FPS'te bir karenin tamamı 16,7 ms'dir, yani 1 ms harcayan modül karenin
 * yüzde altısını alır.
 */
public class ProfilerModule extends Module {
	private static final int TOP = 4;
	/** Liste ekranın ortasına yakın durur: sol üst Base Finder'ın, sağ üst koordinatların. */
	private static final int HALF_WIDTH = 70;
	private static final double CHEAP_MILLIS = 0.2;
	private static final double COSTLY_MILLIS = 1.0;
	private static final int COLOR_TITLE = 0xFFFFFFFF;
	private static final int COLOR_CHEAP = 0xFF4ADE80;
	private static final int COLOR_MODERATE = 0xFFFFD166;
	private static final int COLOR_COSTLY = 0xFFFF5C5C;

	private final IntSetting rows = addSetting(new IntSetting("rows", "Gösterilen modül", 6, 3, 12, 1));

	private final ModuleTimings timings;

	public ProfilerModule(ModuleTimings timings) {
		super("profiler", "Profiler", "Hangi modülün ne kadar süre (FPS) harcadığını gösterir",
				Category.MISC, InputConstants.KEY_I);
		this.timings = timings;
	}

	@Override
	protected void onEnable() {
		timings.setEnabled(true);
	}

	@Override
	protected void onDisable() {
		timings.setEnabled(false);
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		List<ModuleTimings.Entry> entries = timings.latest();
		double tickTotal = 0.0;
		double frameTotal = 0.0;
		for (ModuleTimings.Entry entry : entries) {
			tickTotal += entry.tickMillis();
			frameTotal += entry.frameMillis();
		}

		List<HudList.Line> lines = new ArrayList<>(rows.get() + 1);
		lines.add(new HudList.Line(Lang.t("Modüller: tick ") + format(tickTotal) + Lang.t("  kare ") + format(frameTotal) + " ms", COLOR_TITLE));
		for (int i = 0; i < Math.min(entries.size(), rows.get()); i++) {
			ModuleTimings.Entry entry = entries.get(i);
			double cost = entry.tickMillis() + entry.frameMillis();
			int color = cost < CHEAP_MILLIS ? COLOR_CHEAP : cost < COSTLY_MILLIS ? COLOR_MODERATE : COLOR_COSTLY;
			lines.add(new HudList.Line(entry.module().name() + " §7tick " + format(entry.tickMillis()) + Lang.t("  kare ") + format(entry.frameMillis()), color));
		}
		HudList.draw(graphics, Minecraft.getInstance().font, lines, "profiler.list", "Profiler",
				graphics.guiWidth() / 2 - HALF_WIDTH, TOP, false);
	}

	private static String format(double millis) {
		return String.format(Locale.ROOT, "%.2f", millis);
	}
}
