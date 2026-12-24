package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.donut.MenuClicker;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.market.MenuDump;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;

/**
 * DonutSMP "Orders -&gt; Collect Items" menüsünü kendiliğinden boşaltır: sayfada eşya varken drop düğmesine
 * (alt sıradaki dropper / dispenser) basar, sayfa boşalınca ok düğmesiyle sonraki sayfaya geçer, sayfa kalmayınca durur.
 *
 * Düğmeler eşya türüyle (ya da adlarında "drop" / "next" geçmesiyle) bulunur; içerik alt sıra dışındaki slotlardır.
 * Her tıklamadan sonra sunucunun menüyü güncellemesi beklenir. Düğme bulunamazsa ya da drop iki kez sonuç vermezse durur
 * ve menüyü config/basefinder/menu-dump.txt dosyasına yazar.
 */
public class OrderDropModule extends Module {
	private enum State { IDLE, WAIT_DROP, WAIT_PAGE, DONE }

	/** Sunucu bu sürede menüyü güncellemezse tıklama sonuçsuz sayılır. */
	private static final int RESPONSE_TIMEOUT = 40;
	private static final int ROW = 9;

	private final StringSetting title = addSetting(new StringSetting("title", "Menü başlığında geçen", "collect items", 64));
	private final IntSetting delay = addSetting(new IntSetting("delay", "Tıklamalar arası en az (tick)", 4, 1, 40, 1));

	private State state = State.IDLE;
	private int timer;
	private long signature;
	private int failures;
	private int drops;
	private int pages;

	public OrderDropModule() {
		super("orderdrop", "Sipariş Drop", "Orders > Collect Items menüsünde eşyaları sayfa sayfa kendiliğinden yere atar", Category.MISC, NO_KEY);
	}

	@Override
	protected void onEnable() {
		state = State.IDLE;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		Screen screen = mc.gui.screen();
		AbstractContainerMenu menu = player == null ? null : player.containerMenu;
		boolean inMenu = player != null && screen instanceof AbstractContainerScreen<?> && menu != player.inventoryMenu
				&& matchesTitle(screen);
		if (!inMenu) {
			// Sayfa değişirken sunucu menüyü yeniden açabilir: kısa bir kapanış işi bitirmez
			if (state != State.IDLE && state != State.DONE && ++timer <= RESPONSE_TIMEOUT) {
				return;
			}
			if (state == State.WAIT_DROP || state == State.WAIT_PAGE) {
				report(player, Lang.t("menü kapandı"));
			}
			state = State.IDLE;
			return;
		}
		timer++;
		switch (state) {
			case IDLE -> {
				drops = 0;
				pages = 0;
				failures = 0;
				if (hasContent(player, menu)) {
					drop(mc, player, menu);
				}
			}
			case WAIT_DROP, WAIT_PAGE -> {
				boolean changed = signature(player, menu) != signature;
				if (timer < delay.get() || (!changed && timer < RESPONSE_TIMEOUT)) {
					return;
				}
				boolean afterPage = state == State.WAIT_PAGE;
				if (hasContent(player, menu)) {
					if (!changed && !afterPage && ++failures >= 2) {
						fail(mc, player, Lang.t("drop düğmesi sonuç vermedi"));
						return;
					}
					if (changed) {
						failures = 0;
					}
					drop(mc, player, menu);
				} else if (afterPage) {
					report(player, Lang.t("son sayfa"));
					state = State.DONE;
				} else {
					nextPage(mc, player, menu);
				}
			}
			case DONE -> {
			}
		}
	}

	private boolean matchesTitle(Screen screen) {
		String wanted = title.get().trim().toLowerCase(Locale.ROOT);
		return wanted.isEmpty() || screen.getTitle().getString().toLowerCase(Locale.ROOT).contains(wanted);
	}

	private void drop(Minecraft mc, LocalPlayer player, AbstractContainerMenu menu) {
		int slot = findButton(player, menu, true);
		if (slot < 0) {
			fail(mc, player, Lang.t("drop düğmesi bulunamadı"));
			return;
		}
		click(mc, player, menu, slot, State.WAIT_DROP);
		drops++;
	}

	private void nextPage(Minecraft mc, LocalPlayer player, AbstractContainerMenu menu) {
		int slot = findButton(player, menu, false);
		if (slot < 0) {
			report(player, Lang.t("sonraki sayfa yok"));
			state = State.DONE;
			return;
		}
		click(mc, player, menu, slot, State.WAIT_PAGE);
		pages++;
	}

	private void click(Minecraft mc, LocalPlayer player, AbstractContainerMenu menu, int slot, State next) {
		signature = signature(player, menu);
		MenuClicker.click(mc, player, menu, slot);
		state = next;
		timer = 0;
	}

	/** Menünün kendi slot sayısı (oyuncu envanteri hariç). */
	private static int containerSize(LocalPlayer player, AbstractContainerMenu menu) {
		int size = 0;
		for (Slot slot : menu.slots) {
			if (slot.container != player.getInventory()) {
				size++;
			}
		}
		return size;
	}

	/** İçerik: alt sıra (düğmeler) dışındaki menü slotları. */
	private static boolean hasContent(LocalPlayer player, AbstractContainerMenu menu) {
		int content = contentSize(player, menu);
		for (int i = 0; i < content; i++) {
			if (menu.slots.get(i).hasItem()) {
				return true;
			}
		}
		return false;
	}

	private static int contentSize(LocalPlayer player, AbstractContainerMenu menu) {
		return Math.max(0, containerSize(player, menu) - ROW);
	}

	/** @param drop true: drop düğmesi, false: sonraki sayfa oku */
	private static int findButton(LocalPlayer player, AbstractContainerMenu menu, boolean drop) {
		int size = containerSize(player, menu);
		int byItem = -1;
		for (int i = contentSize(player, menu); i < size; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			if (stack.isEmpty()) {
				continue;
			}
			String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
			if (drop ? name.contains("drop") || name.contains("at") && name.contains("yere")
					: name.contains("next") || name.contains("sonraki") || name.contains("ileri")) {
				return i;
			}
			boolean itemMatch = drop ? stack.is(Items.DROPPER) || stack.is(Items.DISPENSER) : stack.is(Items.ARROW);
			if (itemMatch && !(name.contains("previous") || name.contains("back") || name.contains("önceki") || name.contains("geri"))) {
				byItem = i; // ok birden çoksa en sağdaki (sonraki) seçilir
			}
		}
		return byItem;
	}

	private static long signature(LocalPlayer player, AbstractContainerMenu menu) {
		long hash = menu.containerId * 31L + menu.getStateId();
		int content = contentSize(player, menu);
		for (int i = 0; i < content; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			hash = hash * 31 + (stack.isEmpty() ? 0 : BuiltInRegistries.ITEM.getId(stack.getItem()) * 100L + stack.getCount());
		}
		return hash;
	}

	private void fail(Minecraft mc, LocalPlayer player, String reason) {
		MenuDump.write(mc, player, "Sipariş Drop: " + reason);
		report(player, reason + Lang.t(" §7(menü config/basefinder/menu-dump.txt dosyasına yazıldı)"));
		state = State.DONE;
	}

	private void report(LocalPlayer player, String reason) {
		String text = Lang.f("%d kez drop, %d sayfa geçildi", drops, pages) + " (" + reason + ")";
		BaseFinderClient.LOGGER.info("[Sipariş Drop] {}", text);
		if (player != null) {
			player.sendSystemMessage(Component.literal("§d[" + name() + "] §f" + text));
		}
	}
}
