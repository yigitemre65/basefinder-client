package com.emre.basefinder.sell;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Sandıkların (ya da envanterin) içini satış menüsü üzerinden satan iş.
 *
 * Sunucuda sandıktan satış menüsüne doğrudan aktarım yok, eşyalar envanterden geçmek zorunda. Oyuncunun kendi eşyası
 * yanlışlıkla satılmasın diye iş başladığında BOŞ olan envanter gözleri "taşıma gözleri" olarak ayrılır ve sandıktan
 * alınan her yığın tıklamayla tam olarak bunlardan birine konur (shift-tık oyuncunun yarım yığınlarıyla birleşirdi).
 * Satış menüsüne de yalnızca bu gözler aktarılır. Döngü: sandığı aç, taşıma gözlerini doldur, kapat, /sell, aktar,
 * kapat (sunucu satar), sandıkta satılacak kalmayana kadar tekrarla, sıradaki sandığa geç.
 *
 * Satış menüsünün geri çevirdiği eşya türleri "reddedilenler"e yazılır: bir daha sandıktan alınmaz, envanterde
 * kalanlar sandığa geri konur.
 *
 * Sell Axe kipi: sıcak çubukta adı "Sell Axe" olan alet varsa sandığa onunla vurulur; sunucu içini envantere hiç
 * almadan satar. Vuruş sandığı açarsa (alet sağ tıkı kabul etmiyor) o sandık envanter yoluyla satılır.
 */
public final class ChestSellJob {
	/** Tıklama paketleri tick başına sınırlı: hepsi birden gönderilirse sunucunun paket sınırına takılabilir. */
	private static final int MOVES_PER_TICK = 4;
	/** Menü açıldıktan sonra içeriğin sunucudan gelmesi için beklenen süre. */
	private static final int SETTLE_TICKS = 4;
	private static final int OPEN_TIMEOUT_TICKS = 40;
	private static final int SELL_MENU_TIMEOUT_TICKS = 60;
	/** Satış menüsü kapandıktan sonra sunucunun satıp geri çevirdiklerini envantere koyması için beklenir. */
	private static final int AFTER_SELL_TICKS = 10;
	private static final int LOOK_TICKS = 2;
	private static final int AXE_WAIT_TICKS = 12;
	/** Aynı sandık için en çok bu kadar aç-sat turu: sunucu beklenmedik davranırsa iş sonsuza kadar dönmesin. */
	private static final int MAX_ROUNDS_PER_CHEST = 30;

	public enum AxeMode { OFF, RIGHT_CLICK, LEFT_CLICK }

	private enum State { IDLE, OPEN_CHEST, IN_CHEST, OPEN_SELL, IN_SELL, AFTER_SELL, AXE }

	/** İşin bitişi: kaç sandık, kaç yığın, yarıda kaldıysa nedeni. */
	public record Result(int chests, int stacks, int items, @Nullable String failure) {
	}

	private final SellEarnings earnings;
	private Consumer<LocalPlayer> sellOpener;
	private Consumer<Result> onFinish = result -> {
	};

	private State state = State.IDLE;
	private final Deque<BlockPos> targets = new ArrayDeque<>();
	@Nullable
	private BlockPos current;
	private SellFilter filter;
	private AxeMode axeMode = AxeMode.OFF;
	/** Oturum boyunca satış menüsünün geri çevirdiği türler (modülle paylaşılır). */
	private Set<Item> rejected;
	/** Taşıma gözleri: envanter göz numaraları (0-35). */
	private final IntList carrySlots = new IntArrayList();
	private int ticks;
	private boolean interactSent;
	private int rounds;
	private boolean sellMenuWasFull;
	private int chestsDone;
	private int stacksSold;
	private int itemsSold;
	private float savedYaw;
	private float savedPitch;
	private int savedSlot = -1;
	private boolean rotated;

	public ChestSellJob(SellEarnings earnings, Consumer<LocalPlayer> sellOpener) {
		this.earnings = earnings;
		this.sellOpener = sellOpener;
	}

	public void setOnFinish(Consumer<Result> onFinish) {
		this.onFinish = onFinish;
	}

	/** Testler satış komutu yerine kendi menülerini açabilsin diye. */
	public void setSellOpener(Consumer<LocalPlayer> sellOpener) {
		this.sellOpener = sellOpener;
	}

	public boolean isRunning() {
		return state != State.IDLE;
	}

	/** Verilen sandıkları sırayla satar. @return başladıysa true (iş zaten sürüyorsa ya da sandık yoksa false) */
	public boolean startChests(LocalPlayer player, Collection<BlockPos> chests, SellFilter filter, AxeMode axeMode, Set<Item> rejected) {
		if (isRunning() || chests.isEmpty()) {
			return false;
		}
		begin(player, filter, axeMode, rejected);
		targets.addAll(chests);
		enter(State.OPEN_CHEST);
		return true;
	}

	/** Oyuncunun şu an açık tuttuğu sandığı satar (sandık ekranındaki düğme). */
	public boolean startOpenChest(LocalPlayer player, BlockPos chest, SellFilter filter, Set<Item> rejected) {
		if (isRunning() || player.containerMenu == player.inventoryMenu) {
			return false;
		}
		begin(player, filter, AxeMode.OFF, rejected);
		current = chest.immutable();
		interactSent = true;
		enter(State.IN_CHEST);
		ticks = SETTLE_TICKS; // içerik zaten gelmiş
		return true;
	}

	/** Sandıksız: ana envanterdeki (hotbar hariç) satılabilir eşyaları satış menüsüne aktarır. */
	public boolean startInventory(LocalPlayer player, SellFilter filter, Set<Item> rejected) {
		if (isRunning()) {
			return false;
		}
		begin(player, filter, AxeMode.OFF, rejected);
		carrySlots.clear();
		for (int slot = Inventory.getSelectionSize(); slot < Inventory.INVENTORY_SIZE; slot++) {
			carrySlots.add(slot);
		}
		openSellMenu(player);
		return true;
	}

	public void cancel(Minecraft mc) {
		if (isRunning()) {
			finish(mc, "durduruldu");
		}
	}

	private void begin(LocalPlayer player, SellFilter filter, AxeMode axeMode, Set<Item> rejected) {
		this.filter = filter;
		this.axeMode = axeMode;
		this.rejected = rejected;
		targets.clear();
		current = null;
		chestsDone = 0;
		stacksSold = 0;
		itemsSold = 0;
		rounds = 0;
		interactSent = false;
		savedYaw = player.getYRot();
		savedPitch = player.getXRot();
		savedSlot = -1;
		rotated = false;
		Inventory inventory = player.getInventory();
		carrySlots.clear();
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			if (inventory.getItem(slot).isEmpty()) {
				carrySlots.add(slot);
			}
		}
		earnings.startJob();
	}

	public void tick(Minecraft mc) {
		if (state == State.IDLE) {
			return;
		}
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null) {
			state = State.IDLE;
			return;
		}
		ticks++;
		switch (state) {
			case OPEN_CHEST -> tickOpenChest(mc, player);
			case IN_CHEST -> tickInChest(mc, player);
			case OPEN_SELL -> {
				if (menuOpen(player)) {
					enter(State.IN_SELL);
				} else if (ticks > SELL_MENU_TIMEOUT_TICKS) {
					finish(mc, "satış menüsü açılmadı");
				}
			}
			case IN_SELL -> tickInSell(mc, player);
			case AFTER_SELL -> tickAfterSell(mc, player);
			case AXE -> tickAxe(mc, player);
			default -> {
			}
		}
	}

	private void tickOpenChest(Minecraft mc, LocalPlayer player) {
		if (current == null) {
			current = targets.poll();
			rounds = 0;
			interactSent = false;
			if (current == null) {
				finish(mc, null);
				return;
			}
		}
		if (!(mc.level.getBlockEntity(current) instanceof Container)) {
			nextChest(); // kırılmış ya da sandık olmayan kayıt: atlanır
			return;
		}
		if (menuOpen(player)) {
			if (interactSent) {
				enter(State.IN_CHEST);
			} else {
				player.closeContainer();
			}
			return;
		}
		if (interactSent) {
			if (ticks > OPEN_TIMEOUT_TICKS) {
				nextChest();
			}
			return;
		}
		if (!player.isWithinBlockInteractionRange(current, 0.0)) {
			nextChest();
			return;
		}
		if (axeMode != AxeMode.OFF && selectSellTool(player)) {
			enter(State.AXE);
			return;
		}
		lookAt(player, Vec3.atCenterOf(current));
		if (ticks < LOOK_TICKS) {
			return;
		}
		mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hitOn(player, current));
		interactSent = true;
		ticks = 0;
	}

	private void tickInChest(Minecraft mc, LocalPlayer player) {
		if (!menuOpen(player)) {
			finish(mc, "sandık kapandı");
			return;
		}
		if (ticks < SETTLE_TICKS) {
			return;
		}
		AbstractContainerMenu menu = player.containerMenu;
		int moves = 0;
		// Önce reddedilen türler sandığa geri konur
		for (int carry : carrySlots) {
			Slot slot = inventorySlot(player, menu, carry);
			if (slot != null && slot.hasItem() && rejected.contains(slot.getItem().getItem())) {
				mc.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.QUICK_MOVE, player);
				if (++moves >= MOVES_PER_TICK) {
					return;
				}
			}
		}
		boolean taken = carryingAny(player);
		boolean chestHasMore = false;
		for (Slot slot : menu.slots) {
			if (slot.container == player.getInventory() || !slot.hasItem() || !wanted(slot.getItem())) {
				continue;
			}
			Slot target = emptyCarrySlot(player, menu);
			if (target == null) {
				chestHasMore = true;
				break;
			}
			// Tam yığın boş göze tıklamayla taşınır: oyuncunun aynı türden yarım yığınıyla birleşmez
			mc.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.PICKUP, player);
			mc.gameMode.handleContainerInput(menu.containerId, target.index, 0, ContainerInput.PICKUP, player);
			taken = true;
			if (++moves >= MOVES_PER_TICK) {
				return;
			}
		}
		if (!menu.getCarried().isEmpty()) {
			return; // tıklama henüz oturmadı; sonraki tick yeniden bakılır
		}
		player.closeContainer();
		if (!taken) {
			if (!chestHasMore) {
				chestsDone++;
			}
			nextChest();
			return;
		}
		openSellMenu(player);
	}

	private void tickInSell(Minecraft mc, LocalPlayer player) {
		if (!menuOpen(player)) {
			enter(State.AFTER_SELL);
			return;
		}
		if (ticks < SETTLE_TICKS) {
			return;
		}
		AbstractContainerMenu menu = player.containerMenu;
		int moves = 0;
		boolean room = hasEmptyMenuSlot(player, menu);
		for (int carry : carrySlots) {
			Slot slot = inventorySlot(player, menu, carry);
			if (slot == null || !slot.hasItem() || !wanted(slot.getItem())) {
				continue;
			}
			if (!room) {
				break;
			}
			ItemStack before = slot.getItem().copy();
			mc.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.QUICK_MOVE, player);
			int moved = before.getCount() - (slot.hasItem() && ItemStack.isSameItemSameComponents(before, slot.getItem()) ? slot.getItem().getCount() : 0);
			if (moved > 0) {
				stacksSold++;
				itemsSold += moved;
			} else {
				// Menü bu eşyayı almadı (satılamaz): bir daha denenmez
				rejected.add(before.getItem());
			}
			room = hasEmptyMenuSlot(player, menu);
			if (++moves >= MOVES_PER_TICK) {
				return;
			}
		}
		sellMenuWasFull = !room;
		earnings.expect();
		player.closeContainer();
		enter(State.AFTER_SELL);
	}

	private void tickAfterSell(Minecraft mc, LocalPlayer player) {
		if (ticks < AFTER_SELL_TICKS) {
			return;
		}
		if (menuOpen(player)) {
			player.closeContainer();
		}
		boolean leftovers = carryingAny(player);
		if (leftovers && !sellMenuWasFull) {
			// Menüde yer vardı ama geri geldi: sunucu satmadı
			for (int carry : carrySlots) {
				ItemStack stack = player.getInventory().getItem(carry);
				if (wanted(stack)) {
					rejected.add(stack.getItem());
				}
			}
			leftovers = false;
		}
		if (++rounds > MAX_ROUNDS_PER_CHEST) {
			finish(mc, "çok fazla tur");
			return;
		}
		if (leftovers) {
			openSellMenu(player); // menü doldu: kalanlar için yeniden
			return;
		}
		// Aynı sandığa dönülür: kalanlar alınır, reddedilenler geri konur; sandıksız işte current null, iş biter
		interactSent = false;
		enter(State.OPEN_CHEST);
	}

	private void tickAxe(Minecraft mc, LocalPlayer player) {
		if (menuOpen(player)) {
			// Alet sağ tıkı kabul etmedi, sandık açıldı: bu sandık envanter yoluyla satılır
			interactSent = true;
			axeMode = AxeMode.OFF;
			enter(State.IN_CHEST);
			return;
		}
		if (ticks == 1) {
			lookAt(player, Vec3.atCenterOf(current));
			return;
		}
		if (ticks == 1 + LOOK_TICKS) {
			BlockHitResult hit = hitOn(player, current);
			if (axeMode == AxeMode.LEFT_CLICK) {
				mc.gameMode.startDestroyBlock(current, hit.getDirection());
				mc.gameMode.stopDestroyBlock();
			} else {
				mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
			}
			earnings.expect();
			return;
		}
		if (ticks >= 1 + LOOK_TICKS + AXE_WAIT_TICKS) {
			chestsDone++;
			nextChest();
		}
	}

	private void openSellMenu(LocalPlayer player) {
		sellMenuWasFull = false;
		sellOpener.accept(player);
		enter(State.OPEN_SELL);
	}

	private void enter(State next) {
		state = next;
		ticks = 0;
	}

	private void nextChest() {
		current = null;
		interactSent = false;
		enter(State.OPEN_CHEST);
	}

	private void finish(Minecraft mc, @Nullable String failure) {
		LocalPlayer player = mc.player;
		if (player != null) {
			if (menuOpen(player) && (state == State.IN_CHEST || state == State.IN_SELL)) {
				player.closeContainer();
			}
			if (rotated) {
				player.setYRot(savedYaw);
				player.setXRot(savedPitch);
				player.setYHeadRot(savedYaw);
			}
			if (savedSlot >= 0) {
				player.getInventory().setSelectedSlot(savedSlot);
			}
		}
		if (failure == null && stacksSold == 0 && chestsDone == 0 && carrySlots.isEmpty()) {
			failure = "envanterde boş göz yok";
		}
		state = State.IDLE;
		targets.clear();
		current = null;
		onFinish.accept(new Result(chestsDone, stacksSold, itemsSold, failure));
	}

	/** Satış aleti sıcak çubuktaysa onu eline alır. */
	private boolean selectSellTool(LocalPlayer player) {
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (SellFilter.isSellTool(inventory.getItem(slot))) {
				if (savedSlot < 0) {
					savedSlot = inventory.getSelectedSlot();
				}
				inventory.setSelectedSlot(slot);
				return true;
			}
		}
		return false;
	}

	private boolean wanted(ItemStack stack) {
		return !stack.isEmpty() && filter.sellable(stack) && !rejected.contains(stack.getItem());
	}

	private boolean carryingAny(LocalPlayer player) {
		for (int carry : carrySlots) {
			if (wanted(player.getInventory().getItem(carry))) {
				return true;
			}
		}
		return false;
	}

	@Nullable
	private Slot emptyCarrySlot(LocalPlayer player, AbstractContainerMenu menu) {
		for (int carry : carrySlots) {
			Slot slot = inventorySlot(player, menu, carry);
			if (slot != null && !slot.hasItem()) {
				return slot;
			}
		}
		return null;
	}

	@Nullable
	private static Slot inventorySlot(LocalPlayer player, AbstractContainerMenu menu, int inventoryIndex) {
		for (Slot slot : menu.slots) {
			if (slot.container == player.getInventory() && slot.getContainerSlot() == inventoryIndex) {
				return slot;
			}
		}
		return null;
	}

	private static boolean hasEmptyMenuSlot(LocalPlayer player, AbstractContainerMenu menu) {
		for (Slot slot : menu.slots) {
			if (slot.container != player.getInventory() && !slot.hasItem()) {
				return true;
			}
		}
		return false;
	}

	private static boolean menuOpen(LocalPlayer player) {
		return player.containerMenu != player.inventoryMenu;
	}

	private void lookAt(LocalPlayer player, Vec3 target) {
		Vec3 delta = target.subtract(player.getEyePosition());
		double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
		float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90.0F;
		float pitch = (float) -(Mth.atan2(delta.y, horizontal) * Mth.RAD_TO_DEG);
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.setYHeadRot(yaw);
		rotated = true;
	}

	private static BlockHitResult hitOn(LocalPlayer player, BlockPos pos) {
		Vec3 center = Vec3.atCenterOf(pos);
		Direction face = Direction.getApproximateNearest(player.getEyePosition().subtract(center));
		Vec3 hit = center.add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
		return new BlockHitResult(hit, face, pos, false);
	}

	/** Kayıtlı sandıklardan oyuncunun erişebildikleri, yakından uzağa. */
	public static List<BlockPos> reachable(LocalPlayer player, Collection<BlockPos> chests) {
		List<BlockPos> result = new ArrayList<>();
		for (BlockPos pos : chests) {
			if (player.isWithinBlockInteractionRange(pos, 0.0)) {
				result.add(pos);
			}
		}
		result.sort((a, b) -> Double.compare(player.distanceToSqr(Vec3.atCenterOf(a)), player.distanceToSqr(Vec3.atCenterOf(b))));
		return result;
	}
}
