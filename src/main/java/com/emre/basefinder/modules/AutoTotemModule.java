package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.mixin.MultiPlayerGameModeAccessor;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.DecimalSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Threats;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Sol el boşalınca (totem patladı ya da hiç yoktu) envanterdeki bir totemi sol ele koyar.
 *
 * Envanterdeki totemin slotuna "sol elle değiştir" (F tuşu) girdisi gönderir; oyuncu envanterde F'ye basmışçasına
 * tek bir tıklama paketidir. Sol elde totem dışında bir eşya varsa o eşya totemin eski yerine geçer.
 *
 * Ek davranışlar (hepsi ayarlardan):
 * - Gecikme tick'e ek olarak rastgele bir ms aralığıyla uzatılabilir; tehlikedeyken (ölümcül kristal / çapa, düşük can,
 *   topuzla dalan oyuncu) gecikme atlanır.
 * - Hotbar totem slotu: seçilen hotbar slotunda hep bir yedek totem tutulur (ikinci patlamaya karşı).
 * - SMP modu: sol el yerine, can sınırın altına inince seçili ele (hotbar totem slotuna geçerek) totem alınır.
 * - Envanter modu: tıklama gerçekten açılan envanter ekranında yapılır, totem gelince ekran kapatılır.
 * - Kalkanla savunurken beklenir; kalkan inince değiştirilir.
 */
public class AutoTotemModule extends Module {
	/** Envanter ekranındaki F tuşunun düğme numarası: sol el. */
	private static final int OFFHAND_BUTTON = 40;

	private final IntSetting delay = addSetting(new IntSetting("delay", "Gecikme (tick)", 0, 0, 20, 1));
	private final BooleanSetting replaceItems = addSetting(new BooleanSetting("replace", "Sol eldeki eşyanın yerine koy", true));
	private final BooleanSetting hotbar = addSetting(new BooleanSetting("hotbar", "Hotbar'daki totemleri de kullan", true));
	private final ChoiceSetting mode = addSetting(new ChoiceSetting("mode", "Mod", 0, "Kristal (sol el)", "SMP (canın azalınca ele al)"));
	private final IntSetting randomMin = addSetting(new IntSetting("randmin", "Ek rastgele gecikme en az (ms)", 0, 0, 500, 10));
	private final IntSetting randomMax = addSetting(new IntSetting("randmax", "Ek rastgele gecikme en çok (ms)", 0, 0, 500, 10));
	private final BooleanSetting dangerFast = addSetting(new BooleanSetting("danger", "Tehlikede beklemeden değiştir", true));
	private final IntSetting totemSlot = addSetting(new IntSetting("totemslot", "Hotbar yedek totem slotu (0 = kapalı)", 0, 0, 9, 1));
	private final DecimalSetting smpHealth = addSetting(new DecimalSetting("smphealth", "SMP: ele alma canı (kalp)", 4.0, 0.5, 10.0, 0.5, 1));
	private final BooleanSetting pauseShield = addSetting(new BooleanSetting("shield", "Kalkanla savunurken bekle", false));
	private final BooleanSetting maceDive = addSetting(new BooleanSetting("mace", "Topuzla dalan oyuncuya karşı ele al", true));
	private final BooleanSetting restock = addSetting(new BooleanSetting("restock", "Hotbar'da biten totemleri envanterden yenile", true));
	private final BooleanSetting openInventory = addSetting(new BooleanSetting("openinv", "Envanteri aç, totemi tak, kapat", false));
	private final IntSetting openDelay = addSetting(new IntSetting("openinvdelay", "Envanter açıkken bekleme (tick)", 2, 1, 10, 1));

	/** Dünyaya girdikten sonra bu kadar tick hiç tıklanmaz: envanter henüz sunucuyla eşitlenmemiş olabilir. */
	private static final int JOIN_GRACE_TICKS = 40;
	/**
	 * İki envanter tıklaması arası en az bu kadar tick. Sunucu bir değiştirmeyi reddederse tıklama her tick tekrar
	 * edilmesin: tick başına tıklama yağmuru hile korumalı sunucularda sebepsiz atılmaya yol açabiliyor.
	 */
	private static final int MIN_CLICK_INTERVAL = 3;

	private static AutoTotemModule instance;

	private int ticksWaited;
	/** Hotbar yedek slotu tıklamasının beklemesi; sol el bundan etkilenmez (patlama anında hotbar işi yüzünden beklenmesin). */
	private int clickCooldown;
	private int offhandCooldown;
	private long readyAt;
	private int previousSlot = -1;
	private String lastOffhand;
	private String lastBlocked;
	/**
	 * Sol ele değiştirme gönderildi, sunucu henüz sol eli totem olarak bildirmedi. İki yol da (F, tahminsiz tıklama)
	 * istemcide sol eli kendisi değiştirmez, sunucunun haberini bekler: araya giren başka bir envanter haberi sol eli hâlâ
	 * boş gösterir, cevap sayılmaz. Cevap gelmezse (sunucu reddetti) ölçülen gidiş-dönüşün iki katı sonra yeniden
	 * denenir. Daha erken denemek olmaz: değiştirme takastır, ilki geç uygulanırsa ikincisi totemi sol elden geri alır
	 * (DonutSMP'de 2026-10-28 böyle ölündü).
	 */
	private boolean awaitingAck;
	private long clickedAt;
	private static final long ACK_TIMEOUT_MS = 1000;
	/** Son başarılı değiştirmenin gidiş-dönüş süresi (ms); DonutSMP sekme listesindeki ping'e güvenilmiyor (1 ms). */
	private long roundTripMs = 300;
	/** Totem patladı, sol el henüz yeniden doldurulmadı: sol el boşalır boşalmaz (sıradaki tick) beklemesiz değiştirilir. */
	private boolean popped;
	/** Totemi F ile sol ele verilen, envanterden yeniden doldurulacak hotbar slotları (0-8). */
	private final Set<Integer> restockSlots = new LinkedHashSet<>();
	/**
	 * Ana elde totem varken patlama: sunucu önce ana eldekini harcar, boşalan seçili hotbar slotu (0-8, -1 = yok). Slot
	 * sunucunun haberiyle boşalınca restockSlots'a geçer (2026-12-21: 35 patlamanın 32'si ana eldeydi, hiçbiri yenilenmedi).
	 */
	private int handPopSlot = -1;
	private long handPopAt;
	private static final long HAND_POP_TIMEOUT_MS = 2000;
	private static final long RESTOCK_CALM_MS = 2000;
	private static final long RESTOCK_INTERVAL_MS = 1000;
	/** Son hasar alınan ya da totemin patladığı an. */
	private long lastHurtAt;
	private long restockNextAt;
	/** Son getirme tıklamasının hotbar slotu (-1: yok) ve o slot için üst üste reddedilen tıklama sayısı. */
	private int restockLastSlot = -1;
	private int restockFails;
	private long restockFirstAt;
	/**
	 * Hotbar slotu başına, o slottan gönderilen ve sunucunun henüz onaylamadığı F'nin zamanı (0 = yok). F takastır: ilki
	 * sunucuda geç uygulanırsa slot boşalır, aynı slottan ikinci F totemi sol elden geri alır (2026-10-29 00:31:58: sunucu
	 * gecikirken aynı slottan 6 F gitti). Yeniden deneme bu yüzden başka bir totem slotundan yapılır; başka totemli
	 * slottan F, ilki uygulanmış olsa bile sol ele yine totem koyar.
	 */
	private final long[] unconfirmedSwapAt = new long[9];
	/** Envanter modunda modülün kendi açtığı ekran (null = yok); oyuncunun açtığı envanter hiç kapatılmaz. */
	private Screen ownScreen;
	private int ownScreenTicks;
	private int filledTicks;
	private boolean ownScreenClicked;
	private long reopenAt;
	/** Kendi açtığı ekran tıklanmadan en çok bu kadar tick açık kalır. */
	private static final int OWN_SCREEN_MAX_TICKS = 40;
	/** Reddedilen denemeden sonra ekran bu kadar süre yeniden açılmaz: aç-kapa döngüsü oyuncuyu kilitlemesin. */
	private static final long REOPEN_DELAY_MS = 500;
	private static final long SLOT_REUSE_MS = 2000;

	public AutoTotemModule() {
		super("autototem", "Otomatik Totem", "Sol eldeki totem patlayınca envanterden yenisini sol ele koyar",
				Category.MISC, InputConstants.UNKNOWN.getValue());
		instance = this;
	}

	/**
	 * Sunucu "totemin kullanıldı" dedi (LocalPlayerMixin.displayItemActivation). Burada tıklanmaz, yalnızca işaretlenir;
	 * sol el sunucunun "sol el boş" haberiyle boşalınca sıradaki tick'te beklemesiz değiştirilir.
	 * - Patlama anında tıklanınca sol el henüz eski totemi gösteriyordu; arkadan gelen haber sol eli boş gösterince ikinci
	 *   bir değiştirme gidip yeni totemi sunucuda geri alıyordu.
	 * - Paket işlenirken (envanter haberi gelir gelmez) tıklanınca da DonutSMP tıklamayı uygulamadı, yarım saniye sonra
	 *   "sol el boş" düzeltmesi geldi; tick'te gönderilen tıklamalar ise geçti. Büyük ihtimalle hile koruması, istemci
	 *   envanter değişikliğinin arkasındaki onay paketine cevap vermeden yapılan tıklamayı eski duruma göre sayıyor.
	 */
	public static void onTotemPopped() {
		AutoTotemModule module = instance;
		LocalPlayer player = Minecraft.getInstance().player;
		if (module == null || !module.isEnabled() || player == null) {
			return;
		}
		BaseFinderClient.LOGGER.info("[Otomatik Totem] patladı: can {}, sol el {}, envanterde {} totem",
				player.getHealth(), describe(player.getOffhandItem()), countTotems(player));
		module.popped = true;
		if (player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)) {
			module.handPopSlot = player.getInventory().getSelectedSlot();
			module.handPopAt = System.currentTimeMillis();
		}
	}

	/**
	 * Sunucu envanterden bir slot bildirdi (ClientPacketListenerMixin). Burada tıklanmaz (bkz. onTotemPopped); yalnızca
	 * son değiştirme tıklamasına sunucunun cevap verdiği not edilir.
	 */
	public static void onInventoryPacket() {
		AutoTotemModule module = instance;
		LocalPlayer player = Minecraft.getInstance().player;
		if (module == null || !module.awaitingAck || player == null) {
			return;
		}
		long elapsed = System.currentTimeMillis() - module.clickedAt;
		boolean totem = player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
		if (!totem && elapsed <= ACK_TIMEOUT_MS) {
			return;
		}
		module.awaitingAck = false;
		if (elapsed > ACK_TIMEOUT_MS) {
			return;
		}
		if (totem) {
			module.roundTripMs = Math.max(50, elapsed);
			Arrays.fill(module.unconfirmedSwapAt, 0);
		}
		module.offhandCooldown = 0;
		BaseFinderClient.LOGGER.info("[Otomatik Totem] sunucu envanter bildirdi (tıklamadan {} ms sonra): sol el {}",
				elapsed, describe(player.getOffhandItem()));
	}

	@Override
	protected void onEnable() {
		ticksWaited = 0;
		readyAt = 0;
		previousSlot = -1;
		awaitingAck = false;
		popped = false;
		handPopSlot = -1;
		restockSlots.clear();
		restockLastSlot = -1;
		restockFails = 0;
		Arrays.fill(unconfirmedSwapAt, 0);
		ownScreen = null;
		reopenAt = 0;
	}

	@Override
	protected void onDisable() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && ownScreen != null && Minecraft.getInstance().gui.screen() == ownScreen) {
			player.closeContainer();
		}
		ownScreen = null;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null || player.isSpectator()) {
			return;
		}
		logOffhandChange(player);
		trackHandPop(player);
		if (player.hurtTime > 0 || popped) {
			lastHurtAt = System.currentTimeMillis();
		}
		if (tickOwnScreen(mc, player)) {
			return;
		}
		if (player.tickCount < JOIN_GRACE_TICKS) {
			return;
		}
		if (clickCooldown > 0) {
			clickCooldown--;
		}
		if (offhandCooldown > 0 && !popped) {
			offhandCooldown--;
			return;
		}
		if (awaitingAck && !popped && System.currentTimeMillis() - clickedAt < retryAfterMs()) {
			return;
		}
		if (pauseShield.get() && player.isBlocking()) {
			return;
		}
		// Elde tutulan eşya (sürüklenen yığın) varken tıklama onu bırakır; oyuncunun işini bozma
		if (!player.containerMenu.getCarried().isEmpty() || player.containerMenu != player.inventoryMenu) {
			if (mode.get() == 0 && !player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
				logBlocked(player.containerMenu != player.inventoryMenu ? "başka bir menü açık" : "imleçte eşya var");
			}
			return;
		}
		boolean danger = popped || (dangerFast.get() && inDanger(player));
		if (mode.get() == 1) {
			tickSmp(player, danger);
		} else if (refillOffhand(mc, player, danger)) {
			return;
		}
		refillHotbarSlot(mc, player);
		restockHotbar(player);
	}

	/** Ana elde patlayan totemin slotu boşaldıysa envanterden yenilenecekler arasına alır. */
	private void trackHandPop(LocalPlayer player) {
		if (handPopSlot < 0) {
			return;
		}
		if (player.getInventory().getItem(handPopSlot).isEmpty()) {
			if (restock.get()) {
				restockSlots.add(handPopSlot);
			}
			handPopSlot = -1;
			// Sol eldeki totem harcanmadı: doldurulacak sol el yok, "patladı" durumu açık kalırsa sakin anda yenileme hiç başlamaz
			if (player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
				popped = false;
			}
		} else if (System.currentTimeMillis() - handPopAt > HAND_POP_TIMEOUT_MS) {
			handPopSlot = -1;
		}
	}

	/** Kristal modu: sol el. Bu tick bir tıklama yapıldıysa true. */
	private boolean refillOffhand(Minecraft mc, LocalPlayer player, boolean danger) {
		if (player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
				|| (!player.getOffhandItem().isEmpty() && !replaceItems.get())) {
			ticksWaited = 0;
			readyAt = 0;
			return false;
		}
		if (!danger && !delayPassed()) {
			return false;
		}
		if (openInventory.get() && !player.hasInfiniteMaterials()) {
			return refillThroughScreen(mc, player);
		}
		long now = System.currentTimeMillis();
		int hotbarTotem = hotbar.get() ? freeHotbarTotem(player, now) : -1;
		// Onay bekleyen slot sunucuda boşalmış olabilir: envanter tıklaması da o slottan değil ana envanterden yapılır
		boolean hotbarBusy = hotbarTotem < 0 && hotbar.get() && Inventories.hotbarIndexOf(stack -> stack.is(Items.TOTEM_OF_UNDYING)) >= 0;
		int slot = hotbarTotem >= 0 ? InventoryMenu.USE_ROW_SLOT_START + hotbarTotem
				: findTotem(player.inventoryMenu, hotbar.get() && !hotbarBusy);
		if (slot < 0) {
			logBlocked(hotbarBusy ? "hotbar totemi onay bekliyor, başka totem yok" : "envanterde totem yok");
			return false;
		}
		if (hotbarTotem < 0 && Inventories.swapPending()) {
			return false;
		}
		BaseFinderClient.LOGGER.info("[Otomatik Totem] sol ele alınıyor (slot {}, {}, can {}, sol elde {}, {}, ping {})",
				slot, hotbarTotem >= 0 ? "F tuşuyla" : "envanter tıklamasıyla", player.getHealth(),
				describe(player.getOffhandItem()), popped ? "patlamadan sonra" : "tick", latency(mc));
		lastBlocked = null;
		popped = false;
		if (hotbarTotem >= 0) {
			swapThroughHotbar(mc, player, hotbarTotem);
			unconfirmedSwapAt[hotbarTotem] = now;
			if (restock.get()) {
				restockSlots.add(hotbarTotem);
			}
		} else {
			Inventories.swapUnopenedUnpredicted(slot, OFFHAND_BUTTON);
		}
		offhandCooldown = MIN_CLICK_INTERVAL;
		awaitingAck = true;
		clickedAt = System.currentTimeMillis();
		ticksWaited = 0;
		readyAt = 0;
		return true;
	}

	/**
	 * Envanter modu: ekran kapalıysa açar, openDelay kadar bekler, totemi sol ele takar. Kapatmayı tickOwnScreen yapar.
	 * Başka bir ekran (sohbet, menü) açıksa oyuncunun işi bölünmez, kapanması beklenir.
	 */
	private boolean refillThroughScreen(Minecraft mc, LocalPlayer player) {
		int slot = findTotem(player.inventoryMenu, hotbar.get());
		if (slot < 0) {
			logBlocked("envanterde totem yok");
			return false;
		}
		Screen screen = mc.gui.screen();
		if (screen == null) {
			if (System.currentTimeMillis() < reopenAt) {
				return false;
			}
			ownScreen = new InventoryScreen(player);
			ownScreenTicks = 0;
			filledTicks = 0;
			ownScreenClicked = false;
			mc.gui.setScreen(ownScreen);
			return true;
		}
		if (!(screen instanceof InventoryScreen)) {
			logBlocked("başka bir ekran açık");
			return false;
		}
		if (screen == ownScreen && ownScreenTicks < openDelay.get()) {
			return true;
		}
		if (!Inventories.swapUnopenedUnpredicted(slot, OFFHAND_BUTTON)) {
			return false;
		}
		BaseFinderClient.LOGGER.info("[Otomatik Totem] sol ele alınıyor (slot {}, açık envanterde, can {}, sol elde {}, ping {})",
				slot, player.getHealth(), describe(player.getOffhandItem()), latency(mc));
		ownScreenClicked = true;
		lastBlocked = null;
		popped = false;
		offhandCooldown = MIN_CLICK_INTERVAL;
		awaitingAck = true;
		clickedAt = System.currentTimeMillis();
		ticksWaited = 0;
		readyAt = 0;
		return true;
	}

	/** Modülün açtığı envanteri, totem gelince ya da sunucu cevap vermeyince kapatır. Bu tick başka iş yapılmayacaksa true. */
	private boolean tickOwnScreen(Minecraft mc, LocalPlayer player) {
		if (ownScreen == null) {
			return false;
		}
		// Oyuncu ekranı kapattı ya da imlecine eşya aldı: ekran artık onun
		if (mc.gui.screen() != ownScreen || !player.containerMenu.getCarried().isEmpty()) {
			ownScreen = null;
			return false;
		}
		ownScreenTicks++;
		if (player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
			if (++filledTicks >= openDelay.get()) {
				closeOwnScreen(player);
			}
			return true;
		}
		filledTicks = 0;
		boolean rejected = ownScreenClicked && System.currentTimeMillis() - clickedAt >= retryAfterMs();
		if (rejected || (!ownScreenClicked && ownScreenTicks > OWN_SCREEN_MAX_TICKS)) {
			BaseFinderClient.LOGGER.info("[Otomatik Totem] envanter totem takılamadan kapatıldı ({})", rejected ? "sunucu cevap vermedi" : "tıklanamadı");
			reopenAt = System.currentTimeMillis() + REOPEN_DELAY_MS;
			closeOwnScreen(player);
			return true;
		}
		return false;
	}

	private void closeOwnScreen(LocalPlayer player) {
		ownScreen = null;
		player.closeContainer();
	}

	/** Totemli ve onay bekleyen F'si olmayan ilk hotbar slotu (0-8), yoksa -1. */
	private int freeHotbarTotem(LocalPlayer player, long now) {
		for (int i = 0; i < 9; i++) {
			if (player.getInventory().getItem(i).is(Items.TOTEM_OF_UNDYING)
					&& (unconfirmedSwapAt[i] == 0 || now - unconfirmedSwapAt[i] >= SLOT_REUSE_MS)) {
				return i;
			}
		}
		return -1;
	}

	/** Cevapsız kalan değiştirmenin yeniden denenmesi için beklenen süre. */
	private long retryAfterMs() {
		return Math.min(ACK_TIMEOUT_MS, Math.max(250, roundTripMs * 2));
	}

	/**
	 * Hotbar'daki totemi oyunun kendi "sol elle değiştir" (F) eylemiyle sol ele alır: o slota geçilir, F paketi gönderilir,
	 * eski slota dönülür. Envanter tıklaması değildir: DonutSMP savaş sırasında envanter kapalıyken yapılan tıklamaları
	 * reddediyor (2026-10-28: patlamadan sonraki tıklamaya 195 ms sonra "sol el boş" düzeltmesi geldi), F ise koşarken
	 * de basılabilen sıradan bir eylem.
	 */
	private static void swapThroughHotbar(Minecraft mc, LocalPlayer player, int hotbarSlot) {
		MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor) mc.gameMode;
		int previous = player.getInventory().getSelectedSlot();
		player.getInventory().setSelectedSlot(hotbarSlot);
		gameMode.basefinder$syncSelectedSlot();
		player.connection.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
				BlockPos.ZERO, Direction.DOWN));
		player.getInventory().setSelectedSlot(previous);
		gameMode.basefinder$syncSelectedSlot();
	}

	/** Tick ve rastgele ms gecikmesi doldu mu? İlk çağrıda ms beklemesi kurulur. */
	private boolean delayPassed() {
		if (ticksWaited++ < delay.get()) {
			return false;
		}
		long now = System.currentTimeMillis();
		if (readyAt == 0) {
			int min = Math.min(randomMin.get(), randomMax.get());
			int max = Math.max(randomMin.get(), randomMax.get());
			readyAt = now + (max > 0 ? ThreadLocalRandom.current().nextInt(min, max + 1) : 0);
		}
		return now >= readyAt;
	}

	/** SMP modu: tehlikede ya da can azken ele totem al; tehlike geçince eski slota dön. */
	private void tickSmp(LocalPlayer player, boolean danger) {
		boolean low = player.getHealth() <= smpHealth.getFloat() * 2.0F;
		if (!low && !danger) {
			if (previousSlot != -1) {
				player.getInventory().setSelectedSlot(previousSlot);
				previousSlot = -1;
			}
			return;
		}
		if (player.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
			return;
		}
		int hotbarTotem = Inventories.hotbarIndexOf(stack -> stack.is(Items.TOTEM_OF_UNDYING));
		if (hotbarTotem >= 0) {
			if (previousSlot == -1) {
				previousSlot = player.getInventory().getSelectedSlot();
			}
			player.getInventory().setSelectedSlot(hotbarTotem);
		}
	}

	/** Seçilen hotbar slotunda totem yoksa envanterden bir totem getirir. */
	private void refillHotbarSlot(Minecraft mc, LocalPlayer player) {
		int slot = totemSlot.get() - 1;
		if (clickCooldown > 0 || slot < 0 || player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
			return;
		}
		for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.INV_SLOT_END; i++) {
			if (player.inventoryMenu.getSlot(i).getItem().is(Items.TOTEM_OF_UNDYING)) {
				if (Inventories.swapUnopenedUnpredicted(i, slot)) {
					clickCooldown = MIN_CLICK_INTERVAL;
				}
				return;
			}
		}
	}

	/**
	 * Totemi F ile sol ele verilip boşalan hotbar slotlarına ana envanterdeki totemleri getirir: sıradaki patlama da
	 * savaşta reddedilmeyen F ile karşılansın (2026-10-28: hotbar'daki 6 totem 8 saniyede bitti, sonrası envanter
	 * tıklamasına kaldı). Slota bu arada başka bir eşya konduysa o slot bırakılır. Envanter ekranı açıkken beklenmez.
	 * Yalnızca RESTOCK_CALM_MS boyunca hasar alınmadıysa ve en çok RESTOCK_INTERVAL_MS'de bir tıklanır: DonutSMP savaş
	 * sırasındaki envanter tıklamalarını reddediyor, savaşta denemek yedi saniyede 16 reddedilen tıklama demekti.
	 */
	private void restockHotbar(LocalPlayer player) {
		long now = System.currentTimeMillis();
		// Her tick bakılır: totem gelip hemen F ile yine sol ele giderse slot sonraki denemede boş görünür, ret sanılmasın
		if (restockLastSlot >= 0 && !player.getInventory().getItem(restockLastSlot).isEmpty()) {
			BaseFinderClient.LOGGER.info(player.getInventory().getItem(restockLastSlot).is(Items.TOTEM_OF_UNDYING)
					? "[Otomatik Totem] hotbar {}. slota totem geldi ({} reddedilen denemeden sonra, ilk tıklamadan {} ms sonra)"
					: "[Otomatik Totem] hotbar {}. slota başka bir eşya geldi, totem getirilmedi ({} reddedilen deneme, {} ms)",
					restockLastSlot + 1, restockFails, now - restockFirstAt);
			restockLastSlot = -1;
			restockFails = 0;
		}
		// Envanter ekranı (E) açıkken tıklama meşrudur, hile koruması reddetmez: beklemeden doldurulur
		boolean inventoryOpen = Minecraft.getInstance().gui.screen() instanceof InventoryScreen;
		if (restockSlots.isEmpty() || clickCooldown > 0
				|| (!inventoryOpen && (now - lastHurtAt < RESTOCK_CALM_MS || now < restockNextAt))) {
			return;
		}
		if (!restock.get() || player.isDeadOrDying()) {
			restockSlots.clear();
			return;
		}
		Iterator<Integer> iterator = restockSlots.iterator();
		while (iterator.hasNext()) {
			int slot = iterator.next();
			if (!player.getInventory().getItem(slot).isEmpty()) {
				iterator.remove();
				continue;
			}
			int stored = findTotem(player.inventoryMenu, false);
			if (stored >= 0 && Inventories.swapUnopenedUnpredicted(stored, slot)) {
				if (slot == restockLastSlot) {
					// Önceki tıklamadan sonra slot hâlâ boş: sunucu reddetti. Neden reddettiğini anlamak için o anki durum
					restockFails++;
					Vec3 moved = player.position().subtract(player.xo, player.yo, player.zo);
					BaseFinderClient.LOGGER.info("[Otomatik Totem] hotbar {}. slota getirme reddedildi ({}. kez; hareket {}, koşma {}, yerde {}, son vuruşun {} ms önce, son hasar {} ms önce)",
							slot + 1, restockFails, String.format("%.2f", moved.horizontalDistance()), player.isSprinting(), player.onGround(),
							(player.tickCount - player.getLastHurtMobTimestamp()) * 50L, now - lastHurtAt);
				} else {
					BaseFinderClient.LOGGER.info("[Otomatik Totem] hotbar {}. slota envanterden totem getiriliyor (slot {})", slot + 1, stored);
					restockLastSlot = slot;
					restockFails = 0;
					restockFirstAt = now;
				}
				clickCooldown = MIN_CLICK_INTERVAL;
				// Reddedildikçe aralık katlanır (1, 2, 4, 8 sn): reddedilen tıklama yağmuru hile korumasına takılmasın
				restockNextAt = now + (RESTOCK_INTERVAL_MS << Math.min(restockFails, 3));
			}
			return;
		}
	}

	private boolean inDanger(LocalPlayer player) {
		if (player.getHealth() <= 8.0F) {
			return true;
		}
		if (maceDive.get() && Threats.maceDive(8.0)) {
			return true;
		}
		return Threats.lethal(Threats.worstExplosion(8.0, true, true));
	}

	/** Sol eldeki eşya değişince (cinsi ya da sayısı) loga yazar: totemle ölünce o anki sol el ve can görülsün. */
	private void logOffhandChange(LocalPlayer player) {
		String now = describe(player.getOffhandItem());
		if (!now.equals(lastOffhand)) {
			if (lastOffhand != null) {
				BaseFinderClient.LOGGER.info("[Otomatik Totem] sol el: {} -> {} (can {}, envanterde {} totem)",
						lastOffhand, now, player.getHealth(), countTotems(player));
			}
			lastOffhand = now;
		}
		if (player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
			lastBlocked = null;
		}
	}

	/** Totem sol ele konamadıysa sebebini, değiştikçe bir kez yazar. */
	private void logBlocked(String reason) {
		if (!reason.equals(lastBlocked)) {
			lastBlocked = reason;
			BaseFinderClient.LOGGER.info("[Otomatik Totem] sol el boş kaldı: {}", reason);
		}
	}

	/** Sunucunun bu oyuncu için bildirdiği gecikme; bilinmiyorsa -1. */
	private static int latency(Minecraft mc) {
		ClientPacketListener connection = mc.getConnection();
		if (connection == null || mc.player == null) {
			return -1;
		}
		PlayerInfo info = connection.getPlayerInfo(mc.player.getUUID());
		return info == null ? -1 : info.getLatency();
	}

	private static String describe(ItemStack stack) {
		return stack.isEmpty() ? "boş" : stack.getCount() + "x " + BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
	}

	private static int countTotems(LocalPlayer player) {
		int count = 0;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(Items.TOTEM_OF_UNDYING)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	/** Totem bulunan ilk envanter slotunun menüdeki numarası (önce ana envanter, sonra hotbar); yoksa -1. */
	private static int findTotem(InventoryMenu menu, boolean includeHotbar) {
		int end = includeHotbar ? InventoryMenu.USE_ROW_SLOT_END : InventoryMenu.INV_SLOT_END;
		for (int i = InventoryMenu.INV_SLOT_START; i < end; i++) {
			if (menu.getSlot(i).getItem().is(Items.TOTEM_OF_UNDYING)) {
				return i;
			}
		}
		return -1;
	}
}
