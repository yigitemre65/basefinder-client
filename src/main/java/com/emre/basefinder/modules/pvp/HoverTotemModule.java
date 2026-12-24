package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.mixin.AbstractContainerScreenAccessor;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Inventories;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;

/**
 * Envanter açıkken fareyi bir totemin üstüne getirmek yeter: totem sol ele (boşsa ya da totem değilse), istenirse
 * ayrıca seçilen hotbar slotuna geçer. Tıklama yoktur; F tuşuna (ya da sayı tuşuna) basılmış gibi SWAP gönderilir.
 */
public class HoverTotemModule extends Module {
	/** SWAP'ta sol eli gösteren düğme numarası. */
	private static final int OFFHAND_BUTTON = 40;

	private final BooleanSetting offhand = addSetting(new BooleanSetting("offhand", "Sol ele koy", true));
	private final IntSetting hotbarSlot = addSetting(new IntSetting("hotbar", "Hotbar slotuna da koy (0 = koyma)", 0, 0, 9, 1));
	private final IntSetting delay = addSetting(new IntSetting("delay", "İki taşıma arası (tick)", 2, 0, 10, 1));

	private int wait;

	public HoverTotemModule() {
		super("hovertotem", "Hover Totem", "Envanterde fareyi totemin üstüne getirince totemi sol ele ve hotbar'a taşır", Category.COMBAT, NO_KEY);
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			wait = 0;
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		Slot slot = ((AbstractContainerScreenAccessor) screen).basefinder$getHoveredSlot();
		if (slot == null || !(slot.container instanceof Inventory) || !slot.getItem().is(Items.TOTEM_OF_UNDYING)) {
			return;
		}
		if (offhand.get() && !player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && slot.getContainerSlot() != Inventories.OFFHAND) {
			Inventories.clickOpen(slot.index, OFFHAND_BUTTON, ContainerInput.SWAP);
			wait = delay.get();
			return;
		}
		int hotbar = hotbarSlot.get() - 1;
		if (hotbar >= 0 && slot.getContainerSlot() != hotbar && !player.getInventory().getItem(hotbar).is(Items.TOTEM_OF_UNDYING)) {
			Inventories.clickOpen(slot.index, hotbar, ContainerInput.SWAP);
			wait = delay.get();
		}
	}
}
