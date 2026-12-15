package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Compass;
import com.emre.basefinder.render.HudLayout;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** Sağ üstte küçük bir panelde oyuncunun koordinatları; istenirse diğer boyuttaki (Nether/Overworld) karşılığı. */
public class CoordsModule extends Module {
	private static final int MARGIN = 3;
	private static final int PADDING = 2;
	/** Nether'da 1 blok = Overworld'de 8 blok. */
	private static final int NETHER_SCALE = 8;
	private static final float PERCENT = 100.0F;
	private static final int COLOR_BACKGROUND = 0x90101016;
	private static final int COLOR_TEXT = 0xFFF2F2F7;
	private static final int COLOR_TEXT_DIM = 0xFFB8B8C8;
	/** Panelin HUD düzenleyicideki kimliği: kullanıcının verdiği konum bu adla kaydedilir. */
	private static final String HUD_ID = "coords.panel";

	private final BooleanSetting otherDimension = addSetting(new BooleanSetting("nether", "Nether/Overworld karşılığı", false));
	private final IntSetting scale = addSetting(new IntSetting("scale", "Boyut (%)", 75, 50, 100, 25));
	private final BooleanSetting facing = addSetting(new BooleanSetting("facing", "Baktığın yön", false));
	private final BooleanSetting fps = addSetting(new BooleanSetting("fps", "FPS", false));

	public CoordsModule() {
		super("coords", "Koordinat", "Koordinatlarını sağ üstte küçük bir panelde gösterir",
				Category.RENDER, InputConstants.KEY_M);
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}

		int x = player.getBlockX();
		int z = player.getBlockZ();
		List<String> lines = new ArrayList<>(2);
		lines.add(x + " " + player.getBlockY() + " " + z);
		if (otherDimension.get()) {
			ResourceKey<Level> dimension = player.level().dimension();
			if (dimension == Level.OVERWORLD) {
				lines.add("N " + Math.floorDiv(x, NETHER_SCALE) + " " + Math.floorDiv(z, NETHER_SCALE));
			} else if (dimension == Level.NETHER) {
				lines.add("O " + x * NETHER_SCALE + " " + z * NETHER_SCALE);
			}
		}

		if (facing.get()) {
			lines.add(Lang.t("Yön ") + Compass.name(player.getYRot()));
		}
		if (fps.get()) {
			lines.add(mc.getFps() + " FPS");
		}

		Font font = mc.font;
		int width = 0;
		for (String line : lines) {
			width = Math.max(width, font.width(line));
		}
		int rowHeight = font.lineHeight + 1;
		int panelWidth = width + PADDING * 2;
		int panelHeight = lines.size() * rowHeight + PADDING * 2 - 1;

		// Panel, sağ üst köşesi sabit kalacak şekilde ölçeklenir: orijin köşeye taşınır, çizim sola doğru yapılır
		float factor = scale.get() / PERCENT;
		// Kullanıcının HUD düzenleyicide verdiği kayma, panelin ekrandaki (ölçeklenmiş) boyutuna göre uygulanır
		int screenWidth = (int) Math.ceil(panelWidth * factor);
		int screenHeight = (int) Math.ceil(panelHeight * factor);
		int right = graphics.guiWidth() - MARGIN;
		right += HudLayout.clampedX(HUD_ID, right - screenWidth, screenWidth, graphics.guiWidth());
		int top = MARGIN + HudLayout.clampedY(HUD_ID, MARGIN, screenHeight, graphics.guiHeight());
		HudLayout.report(HUD_ID, name(), right - screenWidth, top, right, top + screenHeight);

		graphics.pose().pushMatrix();
		graphics.pose().translate(right, top);
		graphics.pose().scale(factor, factor);
		graphics.fill(-panelWidth, 0, 0, panelHeight, COLOR_BACKGROUND);
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			graphics.text(font, line, -PADDING - font.width(line), PADDING + i * rowHeight, i == 0 ? COLOR_TEXT : COLOR_TEXT_DIM);
		}
		graphics.pose().popMatrix();
	}
}
