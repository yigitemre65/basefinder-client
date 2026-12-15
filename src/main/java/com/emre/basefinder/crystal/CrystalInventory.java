package com.emre.basefinder.crystal;

import com.emre.basefinder.util.Inventories;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Auto Crystal'ın kristali tutacağı eli hazırlar ve iş bitince oyuncunun seçili yuvasını geri verir.
 *
 * Sıra: sol eldeki kristal, seçili yuvadaki kristal, (ayar açıksa) boş sol ele envanterden kristal, hotbar'daki
 * kristale geçiş, (ayar açıksa) ana envanterden hotbar'a kristal getirme. Envanter işleri oyuncunun envanter
 * ekranında yapacağı tıklamanın aynısıdır (sayı tuşu / F ile değiştirme); seçili yuva MultiPlayerGameMode her tick
 * sunucuya bildirir.
 */
public final class CrystalInventory {
	/** Envanter ekranındaki F tuşunun düğme numarası: sol el. */
	private static final int OFFHAND_BUTTON = 40;

	/**
	 * @param hotbarSwitch hotbar'daki kristal yuvasına geç
	 * @param fromInventory hotbar'da kristal yoksa ana envanterden getir
	 * @param refillSlot boş hotbar yuvası yoksa kristalin getirileceği yuva (0-8; içindeki eşya envantere gider)
	 * @param offhand sol el boşsa envanterdeki kristali sol ele koy; sol eldeki totem vb. asla yerinden oynatılmaz
	 */
	public record Options(boolean hotbarSwitch, boolean fromInventory, int refillSlot, boolean offhand) {
	}

	/** Modül kristale geçmeden önce seçili olan yuva; -1 = geri verilecek yuva yok. */
	private int restoreSlot = -1;
	/** Modülün geçtiği yuva: oyuncu başka yuvaya geçerse geri dönüş iptal olur. */
	private int switchedSlot = -1;

	/** Kristal tutan el; kristale ulaşılamıyorsa null. */
	public @Nullable InteractionHand prepare(Minecraft mc, LocalPlayer player, Options options) {
		Inventory inventory = player.getInventory();
		if (switchedSlot >= 0 && inventory.getSelectedSlot() != switchedSlot) {
			// Oyuncu kendisi yuva değiştirdi: onun seçimini ezme
			forget();
		}
		if (player.getOffhandItem().is(Items.END_CRYSTAL)) {
			return InteractionHand.OFF_HAND;
		}
		if (inventory.getSelectedItem().is(Items.END_CRYSTAL)) {
			return InteractionHand.MAIN_HAND;
		}
		// Elde sürüklenen yığın varken tıklama onu bırakır; oyuncunun işini bozma
		boolean canClick = mc.gameMode != null && player.containerMenu == player.inventoryMenu
				&& player.containerMenu.getCarried().isEmpty();
		if (options.offhand() && canClick && player.getOffhandItem().isEmpty()) {
			int slot = find(inventory, 0, Inventory.INVENTORY_SIZE);
			if (slot >= 0) {
				Inventories.swapUnopenedUnpredicted(menuSlot(slot), OFFHAND_BUTTON);
				if (player.getOffhandItem().is(Items.END_CRYSTAL)) {
					return InteractionHand.OFF_HAND;
				}
			}
		}
		if (!options.hotbarSwitch()) {
			return null;
		}
		int hotbar = find(inventory, 0, Inventory.getSelectionSize());
		if (hotbar < 0 && options.fromInventory() && canClick) {
			int stored = find(inventory, Inventory.getSelectionSize(), Inventory.INVENTORY_SIZE);
			if (stored >= 0) {
				int target = freeHotbarSlot(inventory, options.refillSlot());
				// Envanter menüsünde ana envanter yuvaları (9-35) envanterdeki numaralarıyla aynıdır
				Inventories.swapUnopenedUnpredicted(stored, target);
				if (inventory.getItem(target).is(Items.END_CRYSTAL)) {
					hotbar = target;
				}
			}
		}
		if (hotbar < 0) {
			return null;
		}
		if (restoreSlot < 0) {
			restoreSlot = inventory.getSelectedSlot();
		}
		inventory.setSelectedSlot(hotbar);
		switchedSlot = hotbar;
		return InteractionHand.MAIN_HAND;
	}

	/** Modülün kristale geçmeden önceki yuvaya döner; oyuncu bu arada yuva değiştirdiyse dokunmaz. */
	public void restore(@Nullable LocalPlayer player) {
		if (player != null && restoreSlot >= 0 && player.getInventory().getSelectedSlot() == switchedSlot) {
			player.getInventory().setSelectedSlot(restoreSlot);
		}
		forget();
	}

	public void forget() {
		restoreSlot = -1;
		switchedSlot = -1;
	}

	/** Ayarlarla kristale ulaşılabiliyor mu (HUD uyarısı için; envanteri değiştirmez). */
	public static boolean canReach(LocalPlayer player, Options options) {
		Inventory inventory = player.getInventory();
		if (player.getOffhandItem().is(Items.END_CRYSTAL) || inventory.getSelectedItem().is(Items.END_CRYSTAL)) {
			return true;
		}
		if (options.hotbarSwitch() && find(inventory, 0, Inventory.getSelectionSize()) >= 0) {
			return true;
		}
		boolean fromStorage = (options.hotbarSwitch() && options.fromInventory()) || (options.offhand() && player.getOffhandItem().isEmpty());
		return fromStorage && find(inventory, 0, Inventory.INVENTORY_SIZE) >= 0;
	}

	private static int find(Inventory inventory, int from, int to) {
		for (int slot = from; slot < to; slot++) {
			if (inventory.getItem(slot).is(Items.END_CRYSTAL)) {
				return slot;
			}
		}
		return -1;
	}

	/** Envanter numarasının envanter menüsündeki karşılığı: hotbar (0-8) menüde 36'dan başlar. */
	private static int menuSlot(int inventorySlot) {
		return inventorySlot < Inventory.getSelectionSize() ? InventoryMenu.USE_ROW_SLOT_START + inventorySlot : inventorySlot;
	}

	private static int freeHotbarSlot(Inventory inventory, int fallback) {
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (inventory.getItem(slot).isEmpty()) {
				return slot;
			}
		}
		return fallback;
	}
}
