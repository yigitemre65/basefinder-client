package com.emre.basefinder.market;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.donut.DonutLedger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bir ilanı oyuncunun yapacağı yoldan satın alır: {@code /ah <satıcı>} ile satıcının ilanlarını açar, ilana tıklar,
 * açılan onay menüsünde onay düğmesine basar ve sunucunun "satın aldın" mesajını bekler.
 *
 * Yanlış şeyi almamak her şeyden önce gelir: ilan yalnızca eşyası, adedi VE açıklamasındaki fiyatı tutuyorsa tıklanır
 * (aynı satıcı aynı eşyayı hem ucuza hem pahalıya koymuş olabilir). Emin olunamayan her adımda vazgeçilir ve menü
 * {@link MenuDump} ile dosyaya yazılır.
 *
 * Menü düzeni (ilan açıklamasındaki fiyat yazımı, onay düğmesi) sunucuda doğrulanmadı; sohbet mesajları kullanıcının
 * loglarından alındı.
 */
public final class MarketBuyer {
	/** Bir alımın sonucu; modül bildirimi ve bütçeyi bununla günceller. */
	public interface Listener {
		void onBought(MarketListing listing, long paid);

		void onFailed(MarketListing listing, String reason);
	}

	private enum State { IDLE, OPENING, CONFIRMING, WAITING }

	private record Order(MarketListing listing, long queuedAt) {
	}

	private static final Pattern FORMATTING = Pattern.compile("§.");
	private static final Pattern BOUGHT_EN = Pattern.compile("^You bought (\\d+) (.+) for \\$ ?([0-9][0-9.,]* ?[KMBT]?)$");
	private static final Pattern BOUGHT_TR = Pattern.compile("^(\\d+) (.+) eşyasını \\$ ?([0-9][0-9.,]* ?[KMBT]?) karşılığında satın aldınız$");
	private static final String ALREADY_BOUGHT = "This item was already bought";
	private static final Set<String> CONFIRM_ITEMS = Set.of("lime_stained_glass_pane", "green_stained_glass_pane", "lime_dye", "emerald_block");
	private static final String[] CONFIRM_WORDS = {"confirm", "onayla"};
	/** Bu kadar beklemiş fırsat bayattır: büyük olasılıkla çoktan satıldı. */
	private static final long MAX_AGE_MS = 20_000L;
	/** Menü açıldıktan sonra içeriğinin sunucudan gelmesi için beklenen süre. */
	private static final int SETTLE_TICKS = 5;
	/** İçerik geldikten sonra aranan şey (ilan, düğme) bu kadar tick daha bulunamazsa vazgeçilir. */
	private static final int SEARCH_TICKS = 20;
	private static final int STEP_TIMEOUT_TICKS = 60;
	private static final int COOLDOWN_TICKS = 20;
	private static final int MAX_QUEUE = 4;
	private static final int NOT_FOUND = -1;

	private final Listener listener;
	private final Deque<Order> queue = new ArrayDeque<>();
	private State state = State.IDLE;
	private @Nullable MarketListing current;
	private int stepTicks;
	private int menuTicks;
	private int listMenuId;
	private int cooldown;
	private boolean dumpOnFailure;

	public MarketBuyer(Listener listener) {
		this.listener = listener;
	}

	public void enqueue(MarketListing listing) {
		if (queue.size() < MAX_QUEUE) {
			queue.addLast(new Order(listing, System.currentTimeMillis()));
		}
	}

	public boolean isBusy() {
		return state != State.IDLE;
	}

	/** Bekleyen ve süren alımların toplam tutarı: bütçe hesabı bunları da saysın. */
	public long pendingTotal() {
		long total = current == null ? 0L : current.price();
		for (Order order : queue) {
			total += order.listing().price();
		}
		return total;
	}

	/** Sırayı boşaltır ve yarıda kalan alımı bırakır (modül kapanırken). */
	public void cancel(@Nullable LocalPlayer player) {
		queue.clear();
		if (state != State.IDLE && player != null && player.containerMenu != player.inventoryMenu) {
			player.closeContainer();
		}
		state = State.IDLE;
		current = null;
	}

	public void tick(Minecraft mc, LocalPlayer player) {
		AbstractContainerMenu menu = player.containerMenu;
		boolean menuOpen = menu != player.inventoryMenu;
		switch (state) {
			case IDLE -> startNext(mc, player, menuOpen);
			case OPENING -> {
				if (!menuOpen) {
					if (++stepTicks > STEP_TIMEOUT_TICKS) {
						fail(mc, player, Lang.t("ilan menüsü açılmadı"));
					}
				} else if (++menuTicks > SETTLE_TICKS) {
					int slot = findListing(player, menu, current);
					if (slot != NOT_FOUND) {
						listMenuId = menu.containerId;
						click(mc, player, menu, slot);
						next(State.CONFIRMING);
					} else if (menuTicks > SETTLE_TICKS + SEARCH_TICKS) {
						fail(mc, player, Lang.t("ilan menüde bulunamadı (satılmış olabilir)"));
					}
				}
			}
			case CONFIRMING -> {
				if (menuOpen && menu.containerId != listMenuId) {
					if (++menuTicks > SETTLE_TICKS) {
						int slot = findConfirm(player, menu);
						if (slot != NOT_FOUND) {
							click(mc, player, menu, slot);
							next(State.WAITING);
						} else if (menuTicks > SETTLE_TICKS + SEARCH_TICKS) {
							fail(mc, player, Lang.t("onay düğmesi bulunamadı"));
						}
					}
				} else if (++stepTicks > STEP_TIMEOUT_TICKS) {
					fail(mc, player, Lang.t("onay menüsü açılmadı"));
				}
			}
			case WAITING -> {
				if (++stepTicks > STEP_TIMEOUT_TICKS) {
					fail(mc, player, Lang.t("satın alma mesajı gelmedi"));
				}
			}
		}
	}

	/** Sohbet mesajı: süren alımın sonucu olabilir. */
	public void onChat(String rawMessage) {
		if (state == State.IDLE || current == null) {
			return;
		}
		String message = FORMATTING.matcher(rawMessage).replaceAll("").trim();
		Minecraft mc = Minecraft.getInstance();
		Matcher bought = BOUGHT_EN.matcher(message);
		if (!bought.matches()) {
			bought = BOUGHT_TR.matcher(message);
		}
		if (bought.matches()) {
			MarketListing done = current;
			long paid = DonutLedger.parseMoney(bought.group(3));
			finish(mc.player);
			listener.onBought(done, paid > 0 ? paid : done.price());
		} else if (message.equals(ALREADY_BOUGHT)) {
			MarketListing missed = current;
			dumpOnFailure = false;
			finish(mc.player);
			listener.onFailed(missed, Lang.t("başkası aldı"));
		}
	}

	private void startNext(Minecraft mc, LocalPlayer player, boolean menuOpen) {
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		// Oyuncu bir ekranla meşgulken (sohbet, envanter, sandık) araya girilmez
		if (queue.isEmpty() || menuOpen || mc.gui.screen() != null) {
			return;
		}
		Order order = queue.pollFirst();
		if (System.currentTimeMillis() - order.queuedAt() > MAX_AGE_MS || order.listing().seller().isBlank()) {
			return;
		}
		current = order.listing();
		dumpOnFailure = true;
		player.connection.sendCommand("ah " + current.seller());
		next(State.OPENING);
	}

	private void next(State newState) {
		state = newState;
		stepTicks = 0;
		menuTicks = 0;
	}

	private void fail(Minecraft mc, LocalPlayer player, String reason) {
		MarketListing failed = current;
		if (dumpOnFailure && player.containerMenu != player.inventoryMenu) {
			MenuDump.write(mc, player, "oto alım: " + reason + " | aranan: " + failed.count() + " " + failed.itemId() + " " + failed.price());
		}
		finish(player);
		listener.onFailed(failed, reason);
	}

	private void finish(@Nullable LocalPlayer player) {
		if (player != null && player.containerMenu != player.inventoryMenu) {
			player.closeContainer();
		}
		state = State.IDLE;
		current = null;
		cooldown = COOLDOWN_TICKS;
	}

	private static void click(Minecraft mc, LocalPlayer player, AbstractContainerMenu menu, int slot) {
		mc.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, player);
	}

	/** Menüde bu ilanın gözü: eşya, adet ve açıklamadaki fiyat tutmalı; yoksa NOT_FOUND. */
	private static int findListing(LocalPlayer player, AbstractContainerMenu menu, MarketListing listing) {
		for (Slot slot : menu.slots) {
			if (slot.container == player.getInventory() || !slot.hasItem()) {
				continue;
			}
			ItemStack stack = slot.getItem();
			if (stack.getCount() == listing.count()
					&& MarketListing.normalizeId(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()).equals(listing.itemId())
					&& loreHasPrice(stack, listing.price())) {
				return slot.index;
			}
		}
		return NOT_FOUND;
	}

	private static boolean loreHasPrice(ItemStack stack, long price) {
		for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
			if (mentionsPrice(line.getString(), price)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Metinde tam bu fiyat geçiyor mu? Kısa ("$48K", "$ 39.8K") ve açık ("$48,000") yazımların ikisi de tanınır;
	 * "$480K" içinde "$48" gibi yarım eşleşmeler sayılmaz.
	 */
	public static boolean mentionsPrice(String text, long price) {
		String cleaned = FORMATTING.matcher(text).replaceAll("").replace(" ", "").replace(",", "").toUpperCase(Locale.ROOT);
		return containsWhole(cleaned, DonutLedger.formatMoney(price)) || containsWhole(cleaned, "$" + price);
	}

	private static boolean containsWhole(String text, String needle) {
		for (int at = text.indexOf(needle); at >= 0; at = text.indexOf(needle, at + 1)) {
			int end = at + needle.length();
			if (end >= text.length() || !isPriceCharacter(text.charAt(end))) {
				return true;
			}
		}
		return false;
	}

	private static boolean isPriceCharacter(char character) {
		return Character.isDigit(character) || character == '.' || "KMBT".indexOf(character) >= 0;
	}

	/** Onay düğmesi: önce adı "confirm"/"onayla" içeren göz, yoksa onay için kullanılan yeşil eşyalardan biri. */
	private static int findConfirm(LocalPlayer player, AbstractContainerMenu menu) {
		int byItem = NOT_FOUND;
		for (Slot slot : menu.slots) {
			if (slot.container == player.getInventory() || !slot.hasItem()) {
				continue;
			}
			ItemStack stack = slot.getItem();
			String name = FORMATTING.matcher(stack.getHoverName().getString()).replaceAll("").toLowerCase(Locale.ROOT);
			for (String word : CONFIRM_WORDS) {
				if (name.contains(word)) {
					return slot.index;
				}
			}
			if (byItem == NOT_FOUND && CONFIRM_ITEMS.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())) {
				byItem = slot.index;
			}
		}
		return byItem;
	}
}
