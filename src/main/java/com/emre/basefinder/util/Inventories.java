package com.emre.basefinder.util;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;

/**
 * Oyuncu envanteri işleri. Slot numaraları envanterin kendi sırasıdır: 0-8 hotbar, 9-35 ana envanter, 36-39 zırh,
 * 40 sol el. Tıklama paketleri ise envanter ekranının (InventoryMenu) numarasını ister: {@link #toMenuSlot}.
 */
public final class Inventories {
	public static final int OFFHAND = Inventory.SLOT_OFFHAND;

	private Inventories() {
	}

	private static LocalPlayer player() {
		return Minecraft.getInstance().player;
	}

	/** İlk eşleşen slot (0..maxSlot-1); yoksa -1. */
	public static int indexOf(Predicate<ItemStack> predicate, int maxSlot) {
		Inventory inventory = player().getInventory();
		for (int i = 0; i < maxSlot; i++) {
			if (predicate.test(inventory.getItem(i))) {
				return i;
			}
		}
		return -1;
	}

	public static int indexOf(Item item) {
		return indexOf(stack -> stack.is(item), 36);
	}

	public static int hotbarIndexOf(Predicate<ItemStack> predicate) {
		return indexOf(predicate, 9);
	}

	public static int count(Predicate<ItemStack> predicate) {
		Inventory inventory = player().getInventory();
		int total = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack stack = inventory.getItem(i);
			if (predicate.test(stack)) {
				total += stack.getCount();
			}
		}
		return total;
	}

	/** Envanter slotunu InventoryMenu slot numarasına çevirir. */
	public static int toMenuSlot(int slot) {
		if (slot >= 0 && slot < 9) {
			return slot + 36;
		}
		if (slot >= 36 && slot < 40) {
			return 44 - slot;
		}
		return slot == OFFHAND ? 45 : slot;
	}

	/**
	 * Eşleşen eşyayı ele alır: hotbar'daysa o slota geçer, ana envanterdeyse hotbar'a taşır (boş yer varsa) ya da
	 * seçili slotla yer değiştirir.
	 */
	public static boolean select(Predicate<ItemStack> predicate, int maxSlot) {
		return select(indexOf(predicate, maxSlot));
	}

	public static boolean select(int slot) {
		if (slot < 0) {
			return false;
		}
		Inventory inventory = player().getInventory();
		if (slot < 9) {
			inventory.setSelectedSlot(slot);
			return true;
		}
		// Başka bir ekran açıkken envanter menüsüne tıklanamaz
		if (player().containerMenu != player().inventoryMenu) {
			return false;
		}
		int free = inventory.getFreeSlot();
		if (free >= 0 && free < 9) {
			click(toMenuSlot(slot), 0, ContainerInput.QUICK_MOVE);
		} else {
			click(toMenuSlot(slot), inventory.getSelectedSlot(), ContainerInput.SWAP);
		}
		return true;
	}

	/** Oyuncu envanteri menüsünde (containerId 0) bir tıklama. */
	public static void click(int menuSlot, int button, ContainerInput input) {
		Minecraft mc = Minecraft.getInstance();
		mc.gameMode.handleContainerInput(player().inventoryMenu.containerId, menuSlot, button, input, player());
	}

	/**
	 * Envanter ekranı açılmadan oyuncu envanterinde sayı tuşu / F değiştirmesi (otomatik totem, kristal getirme).
	 * Ekran açık değilse ardından "envanter kapandı" paketi de gider: hile korumaları (Grim vb.) bir envanter tıklamasından
	 * sonra envanteri kapanana kadar açık sayar ve açık envanterle yürümeyi geri çekerek (setback) engeller; kapatma
	 * paketi gitmezse oyuncu saniyelerce yerinden kıpırdayamaz. Gerçek oyuncu envanteri kapatınca da aynı paket gider.
	 */
	public static void swapUnopened(int menuSlot, int button) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = player();
		mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, menuSlot, button, ContainerInput.SWAP, player);
		if (mc.gui.screen() == null) {
			player.connection.send(new ServerboundContainerClosePacket(player.inventoryMenu.containerId));
		}
	}

	/**
	 * swapUnopened gibi, ama istemci sonucu tahmin etmez: pakette "değişen slot yok" yazar, envanter olduğu gibi kalır.
	 * Sunucu tıklamayı uygularsa kendi bildiği slotlarla çeliştiği için gerçek sonucu geri gönderir; reddederse hiçbir şey
	 * değişmez ve istemci yine doğruyu gösterir. Tahminli tıklamada sunucu sessizce reddedince istemci sol elde totem
	 * görüp sunucuda boş kalabiliyordu (DonutSMP 2026-10-28: totemsiz ölüm, patlama olmadan).
	 */
	public static boolean swapUnopenedUnpredicted(int menuSlot, int button) {
		if (swapPending()) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = player();
		InventoryMenu menu = player.inventoryMenu;
		pendingSlotA = menuSlot;
		pendingSlotB = button == OFFHAND ? InventoryMenu.SHIELD_SLOT : InventoryMenu.USE_ROW_SLOT_START + button;
		pendingA = menu.getSlot(pendingSlotA).getItem().copy();
		pendingB = menu.getSlot(pendingSlotB).getItem().copy();
		pendingSince = System.currentTimeMillis();
		player.connection.send(new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), (short) menuSlot,
				(byte) button, ContainerInput.SWAP, new Int2ObjectOpenHashMap<>(), HashedStack.EMPTY));
		if (mc.gui.screen() == null) {
			player.connection.send(new ServerboundContainerClosePacket(menu.containerId));
		}
		return true;
	}

	/** Tahminsiz takasın sonucu en çok bu kadar beklenir; gelmezse sunucu reddetmiş sayılır. */
	private static final long PENDING_TIMEOUT_MS = 500;
	private static int pendingSlotA = -1;
	private static int pendingSlotB = -1;
	private static ItemStack pendingA = ItemStack.EMPTY;
	private static ItemStack pendingB = ItemStack.EMPTY;
	private static long pendingSince;

	/**
	 * Son tahminsiz takasın sonucu henüz görünmedi mi (iki slottan biri değişmedi ve süre dolmadı)? Bu arada ikinci bir
	 * takas gönderilmez: takas iki yönlüdür, ilki geç uygulanırsa ikincisi onu geri alır.
	 */
	public static boolean swapPending() {
		if (pendingSlotA < 0) {
			return false;
		}
		LocalPlayer player = player();
		boolean changed = player == null
				|| !ItemStack.matches(pendingA, player.inventoryMenu.getSlot(pendingSlotA).getItem())
				|| !ItemStack.matches(pendingB, player.inventoryMenu.getSlot(pendingSlotB).getItem());
		if (changed || System.currentTimeMillis() - pendingSince > PENDING_TIMEOUT_MS) {
			pendingSlotA = -1;
			return false;
		}
		return true;
	}

	/** Açık olan herhangi bir menüde tıklama. */
	public static void clickOpen(int menuSlot, int button, ContainerInput input) {
		Minecraft mc = Minecraft.getInstance();
		mc.gameMode.handleContainerInput(player().containerMenu.containerId, menuSlot, button, input, player());
	}
}
