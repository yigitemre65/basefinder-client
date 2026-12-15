package com.emre.basefinder.donut;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Sunucu menülerinde (DonutSMP /shop, spawner menüsü) eşyayı slot numarasıyla değil adıyla bulup tıklar; menü düzeni
 * değişse de ad aynı kaldıkça çalışır. Yalnızca menünün kendi slotlarına bakılır, oyuncunun envanterine dokunulmaz.
 */
public final class MenuClicker {
	public static final int NOT_FOUND = -1;
	private static final Pattern FORMATTING = Pattern.compile("§.");
	private static final String[] CONFIRM_WORDS = {"confirm", "onayla", "buy", "purchase", "satın al"};

	private MenuClicker() {
	}

	/** Adında (renk kodları ve büyük/küçük harf yok sayılarak) {@code needle} geçen ilk menü slotu. */
	public static int find(LocalPlayer player, AbstractContainerMenu menu, String needle) {
		String wanted = needle.trim().toLowerCase(Locale.ROOT);
		if (wanted.isEmpty()) {
			return NOT_FOUND;
		}
		for (Slot slot : menu.slots) {
			if (slot.container == player.getInventory() || !slot.hasItem()) {
				continue;
			}
			if (plain(slot.getItem().getHoverName().getString()).contains(wanted)) {
				return slot.index;
			}
		}
		return NOT_FOUND;
	}

	/** Onay düğmesi: adı "confirm / buy / onayla" içeren ilk slot. */
	public static int findConfirm(LocalPlayer player, AbstractContainerMenu menu) {
		for (String word : CONFIRM_WORDS) {
			int slot = find(player, menu, word);
			if (slot != NOT_FOUND) {
				return slot;
			}
		}
		return NOT_FOUND;
	}

	/** Eşyanın adı ve açıklaması tek metin olarak (renk kodsuz, küçük harf); fiyat gibi bilgiler açıklamada durur. */
	public static String text(ItemStack stack) {
		StringBuilder text = new StringBuilder(stack.getHoverName().getString());
		for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
			text.append('\n').append(line.getString());
		}
		return plain(text.toString());
	}

	public static void click(Minecraft mc, LocalPlayer player, AbstractContainerMenu menu, int slot) {
		mc.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, player);
	}

	private static String plain(String text) {
		return FORMATTING.matcher(text).replaceAll("").toLowerCase(Locale.ROOT);
	}
}
