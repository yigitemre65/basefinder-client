package com.emre.basefinder.modules;

import com.emre.basefinder.donut.DonutChat;
import com.emre.basefinder.donut.DonutLedger;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.sell.ChestSellJob;
import com.emre.basefinder.sell.HandSellJob;
import com.emre.basefinder.sell.SellChests;
import com.emre.basefinder.sell.SellEarnings;
import com.emre.basefinder.sell.SellFilter;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Satış: envanter, tek sandık ya da kayıtlı sandıklar (ör. farmın ganimet sandıkları) satış menüsü üzerinden satılır.
 *
 * Modül açıkken (AFK) iki zamanlayıcı çalışır: envanter doldukça satış ve kayıtlı sandıkların belirli aralıkla
 * boşaltılması. Elle satış modül kapalıyken de çalışır: /sat, sandık ekranındaki "Sat" düğmesi. Eşyaların sandıktan
 * menüye nasıl geçtiği ve oyuncunun kendi eşyalarının nasıl korunduğu {@link ChestSellJob} içinde.
 */
public class AutoSellModule extends Module {
	private static final String TITLE = "Oto Satış";
	private static final int COLOR_DONE = 0xFF86EFAC;
	private static final int COLOR_FAIL = 0xFFFCA5A5;
	private static final int TICKS_PER_SECOND = 20;
	private static final int TICKS_PER_MINUTE = 60 * TICKS_PER_SECOND;
	private static final int MAX_COMMAND_LENGTH = 64;
	private static final int MAX_LIST_LENGTH = 256;
	private static final int MAIN_START = Inventory.getSelectionSize();
	private static final int MAIN_END = Inventory.INVENTORY_SIZE;
	private static final int AXE_OFF = 0;
	private static final int AXE_RIGHT = 1;
	private static final int REJECTED_SHOWN = 4;
	private static final int WAY_HAND = 0;

	private final StringSetting command = addSetting(new StringSetting("command", "Satış komutu", "/sell", MAX_COMMAND_LENGTH));
	private final IntSetting interval = addSetting(new IntSetting("interval", "Kontrol aralığı (sn)", 30, 5, 600, 5));
	private final IntSetting minSlots = addSetting(new IntSetting("minslots", "En az dolu göz", 9, 1, MAIN_END - MAIN_START, 1));
	private final BooleanSetting deposit = addSetting(new BooleanSetting("deposit", "Açılan menüye eşyaları aktar", true));
	private final StringSetting keep = addSetting(new StringSetting("keep", "Satılmayacaklar",
			"totem_of_undying,*shulker_box,enchanted_golden_apple,elytra,*spawner,*spawn_egg,netherite_*", MAX_LIST_LENGTH));
	private final StringSetting only = addSetting(new StringSetting("only", "Yalnızca bunları sat (boş = hepsi)", "", MAX_LIST_LENGTH));
	private final BooleanSetting protectEnchanted = addSetting(new BooleanSetting("enchanted", "Büyülü eşyaları koru", true));
	private final BooleanSetting protectNamed = addSetting(new BooleanSetting("named", "İsimli eşyaları koru", true));
	private final BooleanSetting stackableOnly = addSetting(new BooleanSetting("stackable", "Yalnızca yığınlanabilir eşyalar", true));
	private final IntSetting chestInterval = addSetting(new IntSetting("chestinterval", "Kayıtlı sandıkları sat (dk, 0 = kapalı)", 5, 0, 60, 1));
	private final ChoiceSetting sellAxe = addSetting(new ChoiceSetting("axe", "Sell Axe ile sat", AXE_RIGHT, "Kapalı", "Sağ tık", "Sol tık"));
	private final BooleanSetting chestButton = addSetting(new BooleanSetting("button", "Sandık ekranında Sat düğmesi", true));
	/** Elden: sunucu yalnızca ana eldeki eşyayı satar; her yığın ele alınıp komut gönderilir (bkz. HandSellJob). */
	private final ChoiceSetting way = addSetting(new ChoiceSetting("way", "Satış yolu", WAY_HAND, "Elden (ana el)", "Menü"));
	private final StringSetting handCommand = addSetting(new StringSetting("handcmd", "Elden satış komutu", "/sell hand", MAX_COMMAND_LENGTH));
	private final IntSetting handDelay = addSetting(new IntSetting("handdelay", "Elden satışlar arası bekleme (tick)", 10, 0, 40, 2));

	private final SellEarnings earnings = new SellEarnings();
	private final SellChests chests = new SellChests();
	private final ChestSellJob job = new ChestSellJob(earnings, player -> DonutChat.send(player, command.get()));
	private final HandSellJob handJob = new HandSellJob(earnings, player -> DonutChat.send(player, handCommand.get()));
	/** Satış menüsünün bu oturumda geri çevirdiği eşya türleri: bir daha sandıktan alınmaz. */
	private final Set<Item> rejected = new HashSet<>();
	private Set<Item> rejectedBeforeJob = Set.of();

	private int ticksUntilCheck;
	private int ticksUntilChests;

	public AutoSellModule() {
		super("autosell", "Oto Satış", "Envanteri ve sandıkları satış menüsüyle satar; kendi eşyalarına ve korunanlara dokunmaz",
				Category.MISC, InputConstants.UNKNOWN.getValue());
		job.setOnFinish(this::report);
		handJob.setOnFinish(this::report);
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> earnings.accept(message.getString()));
	}

	/** Oyuna girer girmez kendi kendine satış yapmasın: her oturumda elle açılır. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		ticksUntilCheck = 0;
		ticksUntilChests = 0;
	}

	@Override
	protected void onDisable() {
		job.cancel(Minecraft.getInstance());
		handJob.cancel(Minecraft.getInstance());
	}

	/** Her tick, modül kapalıyken de: elle başlatılan satışlar da yürüsün. */
	public void tickJob(Minecraft mc) {
		job.tick(mc);
		handJob.tick(mc);
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null || isSelling()) {
			return;
		}
		if (handMode()) {
			tickHandMode(mc, player);
			return;
		}
		ticksUntilCheck--;
		ticksUntilChests--;
		// Oyuncu bir ekranla meşgulken (sohbet, envanter, sandık) araya girme; sıradaki kontrolde yeniden bakılır
		if (mc.gui.screen() != null || player.containerMenu != player.inventoryMenu) {
			return;
		}
		if (chestInterval.get() > 0 && ticksUntilChests <= 0) {
			ticksUntilChests = chestInterval.get() * TICKS_PER_MINUTE;
			List<BlockPos> reachable = ChestSellJob.reachable(player, chests.all(mc, mc.level));
			if (!reachable.isEmpty() && startJob(() -> job.startChests(player, reachable, filter(), axeMode(), rejected))) {
				return;
			}
		}
		if (ticksUntilCheck > 0) {
			return;
		}
		ticksUntilCheck = interval.get() * TICKS_PER_SECOND;
		if (sellableSlots(player) < minSlots.get()) {
			return;
		}
		if (deposit.get()) {
			startJob(() -> job.startInventory(player, filter(), rejected));
		} else {
			DonutChat.send(player, command.get());
		}
	}

	/**
	 * Elden satış zamanlayıcıları: kontrol aralığında envanter dolduysa ya da yanında (1 blok) sandık varsa satış; kayıtlı
	 * sandık aralığı geldiyse erişilebilen kayıtlı sandıklar da eklenir.
	 */
	private void tickHandMode(Minecraft mc, LocalPlayer player) {
		ticksUntilCheck--;
		ticksUntilChests--;
		if (mc.gui.screen() != null || player.containerMenu != player.inventoryMenu || ticksUntilCheck > 0) {
			return;
		}
		ticksUntilCheck = interval.get() * TICKS_PER_SECOND;
		Set<BlockPos> targets = new LinkedHashSet<>(HandSellJob.chestsAround(player));
		if (chestInterval.get() > 0 && ticksUntilChests <= 0) {
			ticksUntilChests = chestInterval.get() * TICKS_PER_MINUTE;
			targets.addAll(ChestSellJob.reachable(player, chests.all(mc, mc.level)));
		}
		if (!targets.isEmpty() || sellableSlots(player) >= minSlots.get()) {
			startJob(() -> handJob.start(mc, player, targets, filter(), rejected, handDelay.get()));
		}
	}

	private boolean handMode() {
		return way.get() == WAY_HAND;
	}

	/** /sat: bakılan sandık, yoksa erişilebilen kayıtlı sandıklar. @return kullanıcıya yazılacak sonuç */
	public String sellNow(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			return Lang.t("Dünyada değilsin");
		}
		if (isSelling()) {
			return Lang.t("Satış zaten sürüyor (/sat dur)");
		}
		if (handMode()) {
			// Elden: envanter, bakılan sandık, 1 blok çevredeki sandıklar ve erişilebilen kayıtlılar
			Set<BlockPos> targets = new LinkedHashSet<>();
			BlockPos lookedChest = lookedContainer(mc);
			if (lookedChest != null) {
				targets.add(lookedChest);
			}
			targets.addAll(HandSellJob.chestsAround(player));
			targets.addAll(ChestSellJob.reachable(player, chests.all(mc, mc.level)));
			startJob(() -> handJob.start(mc, player, targets, filter(), rejected, handDelay.get()));
			return Lang.f("Elden satılıyor: envanter + %d sandık...", targets.size());
		}
		BlockPos looked = lookedContainer(mc);
		List<BlockPos> targets = looked != null ? List.of(looked) : ChestSellJob.reachable(player, chests.all(mc, mc.level));
		if (targets.isEmpty()) {
			return Lang.t("Bir sandığa bak ya da yakına sandık kaydet (/sat ekle)");
		}
		startJob(() -> job.startChests(player, targets, filter(), axeMode(), rejected));
		return Lang.f("%d sandık satılıyor...", targets.size());
	}

	/** Sandık ekranındaki düğme: açık sandığı satar. */
	public boolean sellOpenChest(Minecraft mc, BlockPos chest) {
		LocalPlayer player = mc.player;
		if (player == null) {
			return false;
		}
		if (handMode()) {
			return startJob(() -> handJob.start(mc, player, List.of(chest.immutable()), filter(), rejected, handDelay.get()));
		}
		return startJob(() -> job.startOpenChest(player, chest, filter(), rejected));
	}

	public boolean cancel(Minecraft mc) {
		boolean running = isSelling();
		job.cancel(mc);
		handJob.cancel(mc);
		return running;
	}

	public boolean isSelling() {
		return job.isRunning() || handJob.isRunning();
	}

	/** Testler: "0" elden, "1" menü. */
	public void setWay(boolean hand) {
		way.deserialize(hand ? "0" : "1");
	}

	/** Testler satış komutu yerine kendi satıcılarını kullanabilsin diye (elden satış). */
	public void setHandSeller(Consumer<LocalPlayer> seller) {
		handJob.setSeller(seller);
	}

	public boolean showsChestButton() {
		return chestButton.get();
	}

	public SellChests chests() {
		return chests;
	}

	public SellEarnings earnings() {
		return earnings;
	}

	public Set<Item> rejected() {
		return rejected;
	}

	/** Testler satış komutu yerine kendi menülerini açabilsin diye. */
	public void setSellOpener(Consumer<LocalPlayer> opener) {
		job.setSellOpener(opener);
	}

	/** Nişangahın gösterdiği sandık / fıçı (içi olan blok), yoksa null. */
	@Nullable
	public static BlockPos lookedContainer(Minecraft mc) {
		if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return null;
		}
		return mc.level.getBlockEntity(hit.getBlockPos()) instanceof Container ? hit.getBlockPos().immutable() : null;
	}

	private boolean startJob(BooleanSupplier starter) {
		rejectedBeforeJob = Set.copyOf(rejected);
		return starter.getAsBoolean();
	}

	private SellFilter filter() {
		return new SellFilter(keep.get(), only.get(), protectEnchanted.get(), protectNamed.get(), stackableOnly.get());
	}

	private ChestSellJob.AxeMode axeMode() {
		return switch (sellAxe.get()) {
			case AXE_OFF -> ChestSellJob.AxeMode.OFF;
			case AXE_RIGHT -> ChestSellJob.AxeMode.RIGHT_CLICK;
			default -> ChestSellJob.AxeMode.LEFT_CLICK;
		};
	}

	private void report(ChestSellJob.Result result) {
		StringBuilder text = new StringBuilder();
		if (result.chests() > 0) {
			text.append(Lang.f("%d sandık, ", result.chests()));
		}
		text.append(Lang.f("%d yığın (%d eşya) satıldı", result.stacks(), result.items()));
		long money = earnings.lastJobTotal();
		if (money > 0) {
			text.append(": §a").append(DonutLedger.formatMoney(money)).append("§f");
		}
		Set<Item> newlyRejected = new HashSet<>(rejected);
		newlyRejected.removeAll(rejectedBeforeJob);
		if (!newlyRejected.isEmpty()) {
			text.append(Lang.t(" §7Satılmayan: ")).append(names(newlyRejected));
		}
		if (result.failure() != null) {
			text.append(Lang.t(" §c(")).append(Lang.t(result.failure())).append(")");
		}
		boolean empty = result.stacks() == 0 && result.chests() == 0;
		Toasts.show(TITLE, text.toString(), result.failure() != null || empty ? COLOR_FAIL : COLOR_DONE);
	}

	private static String names(Set<Item> items) {
		StringBuilder names = new StringBuilder();
		int shown = 0;
		for (Item item : items) {
			if (shown == REJECTED_SHOWN) {
				names.append(", +").append(items.size() - shown);
				break;
			}
			if (shown++ > 0) {
				names.append(", ");
			}
			names.append(BuiltInRegistries.ITEM.getKey(item).getPath());
		}
		return names.toString();
	}

	private int sellableSlots(LocalPlayer player) {
		SellFilter filter = filter();
		Inventory inventory = player.getInventory();
		int count = 0;
		for (int slot = MAIN_START; slot < MAIN_END; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (filter.sellable(stack) && !rejected.contains(stack.getItem())) {
				count++;
			}
		}
		return count;
	}
}
