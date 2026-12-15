package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.donut.DonutLedger;
import com.emre.basefinder.market.MarketApi;
import com.emre.basefinder.market.MarketBuyer;
import com.emre.basefinder.market.MarketListing;
import com.emre.basefinder.market.MarketParser;
import com.emre.basefinder.market.MenuDump;
import com.emre.basefinder.market.PriceBook;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

/**
 * DonutSMP ihale evini (/ah) sunucunun resmi API'sinden izler ve normal fiyatının çok altına konan ilanları haber verir.
 *
 * "Normal fiyat", gerçekleşmiş son satışların tane fiyatı ortancasıdır ({@link PriceBook}); bir eşyanın yeterince
 * satışı görülmeden o eşya için fırsat denmez. İstenirse fırsat, fiyat ve bütçe sınırları içinde kendiliğinden
 * satın alınır ({@link MarketBuyer}); alım varsayılan olarak kapalıdır.
 *
 * Siparişler (/orders) API'de yok; onların menüsü "menüleri kaydet" ayarıyla dosyaya alınabilir.
 */
public class MarketModule extends Module {
	/** Haber verilmiş bir fırsat. */
	public record Deal(MarketListing listing, long reference, long foundAt) {
		/** Normal fiyata göre indirim yüzdesi. */
		public int discount() {
			return (int) Math.round(100.0 - 100.0 * listing.unitPrice() / reference);
		}
	}

	private static final String TITLE = "Market";
	private static final int COLOR_DEAL = 0xFF86EFAC;
	private static final int COLOR_BUY = 0xFFFDE047;
	private static final int COLOR_ERROR = 0xFFFCA5A5;
	private static final int COLOR_HUD_TITLE = 0xFF86EFAC;
	private static final int COLOR_HUD_LINE = 0xFFE5E7EB;
	private static final int TICKS_PER_SECOND = 20;
	private static final long THOUSAND = 1000L;
	private static final int MAX_KEY_LENGTH = 128;
	/** Satışlar bu aralıkla yenilenir; ilanlardan seyrek çünkü normal fiyat yavaş değişir. */
	private static final int SALES_INTERVAL_TICKS = 30 * TICKS_PER_SECOND;
	/** İlk açılışta normal fiyatlar çabuk öğrenilsin diye bir kerede okunan satış sayfası; sonra yalnızca en yeniler. */
	private static final int WARMUP_SALE_PAGES = 8;
	private static final int REFRESH_SALE_PAGES = 2;
	/** Arka arkaya bu kadar istek başarısız olursa haber verilir (her hatada değil: tek tük zaman aşımı olağan). */
	private static final int ERRORS_BEFORE_NOTICE = 5;
	private static final int MAX_DEALS = 6;
	private static final long DEAL_LIFETIME_MS = 90_000L;
	private static final int MAX_SEEN = 2000;
	/** Yeni menü açıldıktan sonra içeriğinin gelmesi için beklenen süre (menü kaydı). */
	private static final int DUMP_SETTLE_TICKS = 10;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP_OFFSET = -50;

	private final StringSetting apiKey = addSetting(new StringSetting("apikey", "API anahtarı (/api)", "", MAX_KEY_LENGTH) {
		/** Anahtar ekranda açık yazılmaz: ekran görüntüsüyle ya da yayında sızmasın. */
		@Override
		public String display() {
			return get().isBlank() ? Lang.t("(yok)") : Lang.t("(ayarlı)");
		}
	});
	private final IntSetting discount = addSetting(new IntSetting("discount", "En az indirim (%)", 40, 10, 95, 5));
	private final IntSetting minProfit = addSetting(new IntSetting("minprofit", "En az kâr (bin $)", 50, 0, 5000, 10));
	private final IntSetting minSamples = addSetting(new IntSetting("minsamples", "Normal fiyat için en az satış", 5, 3, 20, 1));
	private final IntSetting interval = addSetting(new IntSetting("interval", "İlan kontrol aralığı (sn)", 10, 3, 120, 1));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "Fırsat listesini göster", true));
	private final BooleanSetting autoBuy = addSetting(new BooleanSetting("autobuy", "Fırsatları otomatik satın al", false));
	private final IntSetting maxPrice = addSetting(new IntSetting("maxprice", "Oto alım: ilan başına en çok (bin $)", 100, 10, 5000, 10));
	private final IntSetting budget = addSetting(new IntSetting("budget", "Oto alım: oturum bütçesi (bin $)", 500, 50, 50000, 50));
	private final BooleanSetting dumpMenus = addSetting(new BooleanSetting("dumpmenus", "Açılan menüleri dosyaya kaydet", false));

	private final MarketApi api = new MarketApi();
	private final PriceBook prices = new PriceBook();
	private final List<Deal> deals = new ArrayList<>();
	private final Set<String> seen = Collections.newSetFromMap(new LinkedHashMap<>() {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
			return size() > MAX_SEEN;
		}
	});
	private final MarketBuyer buyer = new MarketBuyer(new MarketBuyer.Listener() {
		@Override
		public void onBought(MarketListing listing, long paid) {
			spent += paid;
			Toasts.show(TITLE, Lang.t("Alındı: §f") + listing.count() + " " + listing.name() + " §e" + DonutLedger.formatMoney(paid)
					+ Lang.t(" §7(bütçe ") + DonutLedger.formatMoney(spent) + "/" + DonutLedger.formatMoney(budget.get() * THOUSAND) + ")", COLOR_BUY);
		}

		@Override
		public void onFailed(MarketListing listing, String reason) {
			Toasts.show(TITLE, Lang.t("Alınamadı: ") + listing.name() + " §7(" + reason + ")", COLOR_ERROR);
		}
	});

	/** Görülen her yeni ilan buraya da verilir (Fiyat Takibi). */
	private Consumer<MarketListing> listingSink = listing -> { };
	private List<HudList.Line> hudLines = List.of();
	private int listingTicks;
	private int salesTicks;
	private boolean listingsInFlight;
	private boolean salesInFlight;
	private boolean warmedUp;
	private int errors;
	private long spent;
	private int dumpMenuId;
	private int dumpTicks;
	/** Açılıp kapanınca eski oturumun geç gelen yanıtları yok sayılsın. */
	private int session;

	public MarketModule() {
		super("market", TITLE, "DonutSMP ihale evini izler: normalin çok altındaki ilanları haber verir, istenirse satın alır",
				Category.MISC, InputConstants.UNKNOWN.getValue());
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay && isEnabled()) {
				buyer.onChat(message.getString());
			}
		});
	}

	/** /market key: anahtar sohbete yapıştırılarak verilir (ayar kutusuna yazmak zor). */
	public void setApiKey(String key) {
		apiKey.set(key.trim());
	}

	public void setListingSink(Consumer<MarketListing> sink) {
		listingSink = sink;
	}

	public List<Deal> deals() {
		return Collections.unmodifiableList(deals);
	}

	/** /market komutu için durum satırı. */
	public String status() {
		return prices.itemCount() + Lang.t(" eşyanın fiyatı biliniyor, ") + deals.size() + Lang.t(" fırsat, oto alım ")
				+ (autoBuy.get() ? Lang.t("açık (") + DonutLedger.formatMoney(spent) + "/" + DonutLedger.formatMoney(budget.get() * THOUSAND) + ")" : Lang.t("kapalı"));
	}

	/** Oyuna girer girmez kendi kendine alım yapmasın: her oturumda elle açılır. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		session++;
		listingTicks = 0;
		salesTicks = 0;
		listingsInFlight = false;
		salesInFlight = false;
		warmedUp = false;
		errors = 0;
		spent = 0;
		dumpMenuId = 0;
	}

	@Override
	protected void onDisable() {
		session++;
		buyer.cancel(Minecraft.getInstance().player);
		deals.clear();
		hudLines = List.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null) {
			return;
		}
		if (dumpMenus.get()) {
			dumpNewMenu(mc, player);
		}
		if (apiKey.get().isBlank()) {
			Toasts.show(TITLE, Lang.t("API anahtarı yok: oyunda /api yaz, sonra /market key <anahtar>"), COLOR_ERROR);
			setEnabled(false);
			return;
		}
		buyer.tick(mc, player);

		if (--salesTicks <= 0 && !salesInFlight) {
			salesTicks = SALES_INTERVAL_TICKS;
			fetchSales(mc);
		}
		if (--listingTicks <= 0 && !listingsInFlight) {
			listingTicks = interval.get() * TICKS_PER_SECOND;
			listingsInFlight = true;
			deliver(mc, api.newestListings(apiKey.get(), 1), json -> onListings(mc, MarketParser.listings(json)), () -> listingsInFlight = false);
		}

		long now = System.currentTimeMillis();
		if (deals.removeIf(deal -> now - deal.foundAt() > DEAL_LIFETIME_MS) || mc.level.getGameTime() % TICKS_PER_SECOND == 0) {
			rebuildHud();
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get() && !hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "market.list", Lang.t("Market Fırsatları"),
					HUD_LEFT, graphics.guiHeight() / 2 + HUD_TOP_OFFSET, false);
		}
	}

	/**
	 * Bu ilan fırsat mı? Fırsatsa toplam kâr (normal fiyata göre), değilse 0.
	 *
	 * @param reference       eşyanın tane başına normal fiyatı (0 = bilinmiyor)
	 * @param discountPercent tane fiyatı normalin en az bu yüzde kadar altında olmalı
	 */
	public static long dealProfit(MarketListing listing, long reference, int discountPercent) {
		if (reference <= 0 || listing.container()) {
			return 0L;
		}
		long unit = listing.unitPrice();
		if (unit * 100 > reference * (100 - discountPercent)) {
			return 0L;
		}
		return (reference - unit) * listing.count();
	}

	private void fetchSales(Minecraft mc) {
		int pages = warmedUp ? REFRESH_SALE_PAGES : WARMUP_SALE_PAGES;
		warmedUp = true;
		salesInFlight = true;
		int[] remaining = {pages};
		for (int page = 1; page <= pages; page++) {
			deliver(mc, api.recentSales(apiKey.get(), page), json -> MarketParser.sales(json).forEach(prices::add), () -> {
				if (--remaining[0] == 0) {
					salesInFlight = false;
				}
			});
		}
	}

	/** Yanıtı ana thread'e taşır; modül bu arada kapanıp açıldıysa yok sayar. */
	private void deliver(Minecraft mc, CompletableFuture<String> request, Consumer<String> onSuccess, Runnable always) {
		int startedIn = session;
		request.whenComplete((json, error) -> mc.execute(() -> {
			if (startedIn != session) {
				return;
			}
			always.run();
			if (error == null) {
				errors = 0;
				onSuccess.accept(json);
				return;
			}
			Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
			if (cause instanceof MarketApi.UnauthorizedException) {
				Toasts.show(TITLE, Lang.t("API anahtarı geçersiz: /api ile yenisini al, /market key <anahtar>"), COLOR_ERROR);
				setEnabled(false);
			} else if (++errors == ERRORS_BEFORE_NOTICE) {
				BaseFinderClient.LOGGER.warn("Market API'sine ulaşılamıyor", cause);
				Toasts.show(TITLE, Lang.t("API'ye ulaşılamıyor: ") + cause.getMessage(), COLOR_ERROR);
			}
		}));
	}

	private void onListings(Minecraft mc, List<MarketListing> listings) {
		String self = mc.getUser().getName();
		for (MarketListing listing : listings) {
			if (!seen.add(listing.identity())) {
				continue;
			}
			listingSink.accept(listing);
			if (listing.seller().equalsIgnoreCase(self)) {
				continue;
			}
			long reference = prices.reference(listing.key(), minSamples.get());
			long profit = dealProfit(listing, reference, discount.get());
			if (profit <= 0 || profit < minProfit.get() * THOUSAND) {
				continue;
			}
			Deal deal = new Deal(listing, reference, System.currentTimeMillis());
			deals.add(0, deal);
			if (deals.size() > MAX_DEALS) {
				deals.remove(deals.size() - 1);
			}
			Toasts.show(TITLE, describe(deal), COLOR_DEAL);
			if (autoBuy.get() && listing.price() <= maxPrice.get() * THOUSAND
					&& spent + buyer.pendingTotal() + listing.price() <= budget.get() * THOUSAND) {
				buyer.enqueue(listing);
			}
		}
		rebuildHud();
	}

	private static String describe(Deal deal) {
		MarketListing listing = deal.listing();
		return "§f" + listing.count() + " " + listing.name() + " §a" + DonutLedger.formatMoney(listing.price())
				+ " §7(-%" + deal.discount() + ", normal " + DonutLedger.formatMoney(deal.reference() * listing.count()) + ") §f/ah " + listing.seller();
	}

	private void rebuildHud() {
		if (deals.isEmpty()) {
			hudLines = List.of();
			return;
		}
		List<HudList.Line> lines = new ArrayList<>();
		lines.add(new HudList.Line(Lang.t("Market fırsatları"), COLOR_HUD_TITLE));
		for (Deal deal : deals) {
			lines.add(new HudList.Line(describe(deal), COLOR_HUD_LINE));
		}
		hudLines = lines;
	}

	/** Yeni açılan her sunucu menüsünü, içeriği gelince bir kez dosyaya yazar. */
	private void dumpNewMenu(Minecraft mc, LocalPlayer player) {
		int id = player.containerMenu.containerId;
		if (player.containerMenu == player.inventoryMenu || id == dumpMenuId) {
			dumpTicks = 0;
			return;
		}
		if (++dumpTicks >= DUMP_SETTLE_TICKS) {
			dumpMenuId = id;
			dumpTicks = 0;
			MenuDump.write(mc, player, "menü kaydı");
		}
	}
}
