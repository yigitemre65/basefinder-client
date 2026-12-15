package com.emre.basefinder.sell;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.modules.AutoSellModule;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * Oyuncunun açtığı sandık / fıçı / shulker ekranının sağına "Sat" düğmesi koyar; basınca o sandık satılır.
 *
 * Yalnızca nişangah bir kaplı bloğa bakarken eklenir: sunucunun komutla açtığı menülerde (/ah, /sell) düğme çıkmaz.
 */
public final class SellButton {
	private static final int WIDTH = 44;
	private static final int HEIGHT = 20;
	private static final int GAP = 4;
	private static final int IMAGE_WIDTH = 176;
	/** Sandık menüsünün yüksekliği: oyuncu envanteri kısmı 114 + her sıra 18. */
	private static final int CHEST_BASE_HEIGHT = 114;
	private static final int ROW_HEIGHT = 18;
	private static final int DEFAULT_IMAGE_HEIGHT = 166;

	private SellButton() {
	}

	public static void register(AutoSellModule module) {
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof InventoryScreen
					|| !module.showsChestButton() || module.isSelling()) {
				return;
			}
			BlockPos chest = AutoSellModule.lookedContainer(mc);
			if (chest == null) {
				return;
			}
			int imageHeight = container instanceof ContainerScreen chestScreen
					? CHEST_BASE_HEIGHT + chestScreen.getMenu().getRowCount() * ROW_HEIGHT
					: DEFAULT_IMAGE_HEIGHT;
			int x = (width + IMAGE_WIDTH) / 2 + GAP;
			int y = (height - imageHeight) / 2;
			Button button = Button.builder(Component.literal(Lang.t("Sat")), pressed -> {
						if (module.sellOpenChest(mc, chest)) {
							pressed.active = false;
						}
					})
					.bounds(x, y, WIDTH, HEIGHT)
					.tooltip(Tooltip.create(Component.literal(Lang.t("Sandıktaki satılabilir eşyaları satar (Oto Satış ayarlarındaki filtreyle)"))))
					.build();
			Screens.getWidgets(screen).add(button);
		});
	}
}
