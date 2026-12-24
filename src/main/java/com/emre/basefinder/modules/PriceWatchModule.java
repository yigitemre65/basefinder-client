package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.donut.DonutLedger;
import com.emre.basefinder.market.MarketListing;
import com.emre.basefinder.market.MenuDump;
import com.emre.basefinder.market.PriceWatch;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/**
 * Bir eşyanın (varsayılan elitra) ihale evindeki en ucuz fiyatını takip eder; hedef fiyatın altında ilan görülünce
 * haber verir.
 *
 * Fiyatlar oyuncunun açtığı /ah menülerinden okunur (açık menü yarım saniyede bir taranır, sayfa değiştirmek de
 * sayılır). İstenirse modül belli aralıklarla kendisi "/ah &lt;eşya&gt;" açıp okur ve kapatır; Market modülü API ile
 * açıksa oradan gelen yeni ilanlar da sayılır. Menü düzeni sunucuda doğrulanmadı; "/fiyat kontrol" menüyü
 * config/basefinder/menu-dump.txt dosyasına da yazar.
 */
public class PriceWatchModule extends Module {
	private enum Check { IDLE, OPENING }

	private static final String TITLE = "Fiyat Takibi";
	private static final int COLOR_TARGET = 0xFF86EFAC;
	private static final int COLOR_LOW = 0xFF93C5FD;
	private static final int COLOR_ERROR = 0xFFFCA5A5;
	private static final int COLOR_HUD_TITLE = 0xFF93C5FD;
	private static final int COLOR_HUD_LINE = 0xFFE5E7EB;
	private static final int COLOR_HUD_DIM = 0xFF9CA3AF;
	private static final long THOUSAND = 1000L;
	private static final int TICKS_PER_SECOND = 20;
	private static final int TICKS_PER_MINUTE = 60 * TICKS_PER_SECOND;
	private static final int SCAN_INTERVAL_TICKS = 10;
	/** Kendi açtığımız menünün içeriğinin sunucudan gelmesi için beklenen süre. */
	private static final int SETTLE_TICKS = 15;
	private static final int OPEN_TIMEOUT_TICKS = 60;
	private static final int PERCENT = 100;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP_OFFSET = 30;
	private static final int MAX_ITEM_LENGTH = 64;

	private final StringSetting item = addSetting(new StringSetting("item", "Takip edilen eşya (kimlik)", "elytra", MAX_ITEM_LENGTH));
	private final IntSetting target = addSetting(new IntSetting("target", "Hedef fiyat (bin $)", 500, 10, 50000, 10));
	private final IntSetting autoCheck = addSetting(new IntSetting("autocheck", "Kendiliğinden kontrol (dk, 0 = kapalı)", 0, 0, 30, 1));
	private final IntSetting minDurability = addSetting(new IntSetting("mindurability", "En az dayanıklılık (%)", 0, 0, 100, 5));
	private final IntSetting hudCount = addSetting(new IntSetting("hudcount", "HUD'da gösterilen ilan", 3, 1, 8, 1));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD listesini göster", true));

	private final PriceWatch watch = new PriceWatch();
	private List<HudList.Line> hudLines = List.of();
	private String watchedId = "";
	private String itemName = "";
	private int scanTicks;
	private int checkTimer;
	private Check check = Check.IDLE;
	private int checkTicks;
	private boolean manualCheck;

	public PriceWatchModule() {
		super("pricewatch", TITLE, "Elitranın (ya da seçilen eşyanın) /ah'taki en ucuz fiyatını takip eder, hedefin altına düşünce haber verir",
				Category.MISC, InputConstants.UNKNOWN.getValue());
	}

	@Override
	protected void onEnable() {
		checkTimer = 0;
		check = Check.IDLE;
	}

	@Override
	protected void onDisable() {
		check = Check.IDLE;
		hudLines = List.of();
	}

	/** Market modülünün API'den okuduğu her yeni ilan buraya da gelir. */
	public void offerListing(MarketListing listing) {
		if (!isEnabled() || listing.container() || !listing.itemId().equals(watchedId())) {
			return;
		}
		if (minDurability.get() > 0) {
			// API ilanında dayanıklılık yok: sınır konduysa bilinmeyeni sayma
			return;
		}
		if (itemName.isEmpty()) {
			itemName = listing.name();
		}
		report(List.of(new PriceWatch.Sighting(listing.unitPrice(), listing.seller(), -1, !listing.variant().isEmpty(), System.currentTimeMillis())));
	}

	/** /fiyat kontrol: menüyü hemen açıp okur; sonucu ve menü düzenini dosyaya da yazar. */
	public boolean checkNow() {
		Minecraft mc = Minecraft.getInstance();
		if (!isEnabled() || mc.player == null || check != Check.IDLE) {
			return false;
		}
		manualCheck = true;
		// Komut sohbet ekranından yazıldı: ekran o tick kapanırken araya girilmesin diye bir sonraki tick'te açılır
		mc.execute(() -> openSearch(mc));
		return true;
	}

	public List<PriceWatch.Sighting> cheapest(int limit) {
		return watch.cheapest(limit);
	}

	public String itemName() {
		return itemName.isEmpty() ? watchedId() : itemName;
	}

	public long targetPrice() {
		return target.get() * THOUSAND;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null) {
			return;
		}
		if (!watchedId().equals(watchedId)) {
			// Takip edilen eşya değişti: eskinin fiyatları yeni eşyaya karışmasın
			watchedId = watchedId();
			itemName = "";
			watch.clear();
		}
		AbstractContainerMenu menu = player.containerMenu;
		boolean menuOpen = menu != player.inventoryMenu;

		if (check == Check.OPENING) {
			tickCheck(mc, player, menuOpen);
		} else if (menuOpen && ++scanTicks >= SCAN_INTERVAL_TICKS) {
			scanTicks = 0;
			report(scan(player, menu));
		}

		if (autoCheck.get() > 0 && check == Check.IDLE && ++checkTimer >= autoCheck.get() * TICKS_PER_MINUTE) {
			// Oyuncu bir ekranla meşgulken (sohbet, envanter, sandık) araya girilmez; boşalınca denenir
			if (!menuOpen && mc.gui.screen() == null) {
				checkTimer = 0;
				manualCheck = false;
				openSearch(mc);
			}
		}
		if (mc.level.getGameTime() % TICKS_PER_SECOND == 0) {
			watch.expire(System.currentTimeMillis());
			rebuildHud();
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get() && !hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "pricewatch.list", TITLE,
					HUD_LEFT, graphics.guiHeight() / 2 + HUD_TOP_OFFSET, false);
		}
	}

	private String watchedId() {
		return MarketListing.normalizeId(item.get());
	}

	private void openSearch(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || player.containerMenu != player.inventoryMenu) {
			if (manualCheck) {
				Toasts.show(TITLE, Lang.t("Önce açık menüyü kapat"), COLOR_ERROR);
			}
			return;
		}
		player.connection.sendCommand("ah " + watchedId().replace('_', ' '));
		check = Check.OPENING;
		checkTicks = 0;
	}

	private void tickCheck(Minecraft mc, LocalPlayer player, boolean menuOpen) {
		checkTicks++;
		if (!menuOpen) {
			if (checkTicks > OPEN_TIMEOUT_TICKS) {
				check = Check.IDLE;
				if (manualCheck) {
					Toasts.show(TITLE, Lang.t("/ah menüsü açılmadı"), COLOR_ERROR);
				}
			}
			return;
		}
		if (checkTicks < SETTLE_TICKS) {
			return;
		}
		List<PriceWatch.Sighting> found = scan(player, player.containerMenu);
		if (manualCheck) {
			MenuDump.write(mc, player, "fiyat kontrolü: " + watchedId() + ", " + found.size() + " ilan okundu");
			if (found.isEmpty()) {
				Toasts.show(TITLE, Lang.t("Menüde fiyatlı ") + itemName() + Lang.t(" bulunamadı"), COLOR_ERROR);
			}
		}
		report(found);
		player.closeContainer();
		check = Check.IDLE;
	}

	/** Menüdeki takip edilen eşyalardan açıklamasında fiyat olanlar (oyuncunun kendi envanteri hariç). */
	private List<PriceWatch.Sighting> scan(LocalPlayer player, AbstractContainerMenu menu) {
		List<PriceWatch.Sighting> found = new ArrayList<>();
		long now = System.currentTimeMillis();
		for (Slot slot : menu.slots) {
			if (slot.container == player.getInventory() || !slot.hasItem()) {
				continue;
			}
			ItemStack stack = slot.getItem();
			if (!MarketListing.normalizeId(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()).equals(watchedId())) {
				continue;
			}
			List<String> lore = new ArrayList<>();
			for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
				lore.add(line.getString());
			}
			long price = PriceWatch.lorePrice(lore);
			int durability = durability(stack);
			if (price <= 0 || (durability >= 0 && durability < minDurability.get())) {
				continue;
			}
			if (itemName.isEmpty()) {
				itemName = stack.getItem().getName(stack).getString();
			}
			found.add(new PriceWatch.Sighting(price / Math.max(1, stack.getCount()), PriceWatch.loreSeller(lore), durability, stack.isEnchanted(), now));
		}
		return found;
	}

	private static int durability(ItemStack stack) {
		if (!stack.isDamageableItem()) {
			return -1;
		}
		return (stack.getMaxDamage() - stack.getDamageValue()) * PERCENT / stack.getMaxDamage();
	}

	/** Yeni ilanları ekler; en iyisi hedefin altındaysa ya da yeni en ucuzsa tek kutuyla haber verir. */
	private void report(List<PriceWatch.Sighting> found) {
		if (found.isEmpty()) {
			return;
		}
		PriceWatch.Sighting previousLow = watch.cheapest();
		PriceWatch.Sighting bestNew = null;
		for (PriceWatch.Sighting sighting : found) {
			if (watch.add(sighting) && (bestNew == null || sighting.price() < bestNew.price())) {
				bestNew = sighting;
			}
		}
		if (bestNew != null) {
			if (bestNew.price() <= targetPrice()) {
				Toasts.show(TITLE, itemName() + Lang.t(" hedefin altında: §a") + describe(bestNew), COLOR_TARGET);
			} else if (previousLow != null && bestNew.price() < previousLow.price()) {
				Toasts.show(TITLE, Lang.t("Yeni en ucuz ") + itemName() + ": §f" + describe(bestNew), COLOR_LOW);
			}
		}
		rebuildHud();
	}

	/** "$420K §7/ah Ali %87" biçiminde kısa satır. */
	public static String describe(PriceWatch.Sighting sighting) {
		StringBuilder text = new StringBuilder(DonutLedger.formatMoney(sighting.price()));
		if (!sighting.seller().isEmpty()) {
			text.append(" §7/ah ").append(sighting.seller());
		}
		if (sighting.durability() >= 0 && sighting.durability() < PERCENT) {
			text.append(" §7%").append(sighting.durability());
		}
		if (sighting.enchanted()) {
			text.append(" §d✦");
		}
		return text.toString();
	}

	private void rebuildHud() {
		PriceWatch.Sighting low = watch.cheapest();
		if (low == null) {
			hudLines = List.of();
			return;
		}
		List<HudList.Line> lines = new ArrayList<>();
		lines.add(new HudList.Line(itemName() + Lang.t(" · hedef ") + DonutLedger.formatMoney(targetPrice()), COLOR_HUD_TITLE));
		long now = System.currentTimeMillis();
		for (PriceWatch.Sighting sighting : watch.cheapest(hudCount.get())) {
			int color = sighting.price() <= targetPrice() ? COLOR_TARGET : COLOR_HUD_LINE;
			lines.add(new HudList.Line(describe(sighting) + " §8" + (now - sighting.seenAt()) / 60_000L + Lang.t("dk"), color));
		}
		if (watch.size() > hudCount.get()) {
			lines.add(new HudList.Line("+" + Lang.count(watch.size() - hudCount.get(), " ilan daha (/fiyat)"), COLOR_HUD_DIM));
		}
		hudLines = lines;
	}
}
