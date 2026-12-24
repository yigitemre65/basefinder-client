package com.emre.basefinder.sell;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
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
 * Elden satış: sunucu yalnızca ANA ELDEKİ eşyayı satıyor. Satılacak her yığın sırayla ana ele alınır, satış komutu
 * gönderilir ve elin boşalması (satıldı) beklenir.
 *
 * Ana el olarak iş başında BOŞ olan bir sıcak çubuk gözü kullanılır; oyuncunun elindeki alet yerinden oynamaz ve
 * yanlışlıkla satılmaz. Envanterdeki (sıcak çubuk hariç) satılabilir yığınlar bu göze SWAP tıklamasıyla gelir; satılmazsa
 * aynı tıklama onu yerine geri koyar ve türü "reddedilenler"e yazılır.
 *
 * Sandıklar: oyuncunun bir blok çevresindeki sandık ve fıçılar. Sandık açılır, satılabilir yığınlar iş başında boş olan
 * envanter gözlerine (taşıma gözleri) tıklamayla alınır, sandık kapanır, alınanlar elden satılır, sandıkta satılacak
 * kalmayana kadar tekrarlanır.
 */
public final class HandSellJob {
	private static final int MOVES_PER_TICK = 4;
	private static final int SETTLE_TICKS = 4;
	private static final int OPEN_TIMEOUT_TICKS = 40;
	private static final int LOOK_TICKS = 2;
	/** Yığın ele geldikten sonra komut göndermeden önce beklenen süre: sunucu el değişimini görmüş olsun. */
	private static final int BEFORE_COMMAND_TICKS = 2;
	/** Komuttan sonra el bu süre içinde boşalmazsa eşya satılmıyor sayılır. */
	private static final int SELL_TIMEOUT_TICKS = 40;
	private static final int MAX_ROUNDS_PER_CHEST = 30;
	/** Oyuncunun bulunduğu bloktan her yöne bu kadar blok: "bir blok çevresi". Dikeyde gövde iki blok olduğu için +1. */
	private static final int AROUND = 1;

	private enum State { IDLE, NEXT, OPEN_CHEST, IN_CHEST, IN_HAND, SELLING }

	private final SellEarnings earnings;
	private Consumer<LocalPlayer> seller;
	private Consumer<ChestSellJob.Result> onFinish = result -> {
	};

	private State state = State.IDLE;
	private final Deque<BlockPos> targets = new ArrayDeque<>();
	@Nullable
	private BlockPos current;
	private SellFilter filter;
	private Set<Item> rejected;
	private final IntList carrySlots = new IntArrayList();
	/** Ana el olarak kullanılan sıcak çubuk gözü (0-8). */
	private int handSlot = -1;
	/** Elde satılmakta olan yığının geldiği envanter gözü; satılmazsa oraya geri döner. */
	private int sourceSlot = -1;
	private ItemStack selling = ItemStack.EMPTY;
	private int delayTicks;
	private int ticks;
	private int cooldown;
	private boolean interactSent;
	private int rounds;
	private int chestsDone;
	private int stacksSold;
	private int itemsSold;
	private float savedYaw;
	private float savedPitch;
	private int savedSlot = -1;
	private boolean rotated;

	public HandSellJob(SellEarnings earnings, Consumer<LocalPlayer> seller) {
		this.earnings = earnings;
		this.seller = seller;
	}

	public void setOnFinish(Consumer<ChestSellJob.Result> onFinish) {
		this.onFinish = onFinish;
	}

	/** Testler satış komutu yerine kendi satıcılarını kullanabilsin diye. */
	public void setSeller(Consumer<LocalPlayer> seller) {
		this.seller = seller;
	}

	public boolean isRunning() {
		return state != State.IDLE;
	}

	/**
	 * Önce envanterdeki satılabilirleri, sonra verilen sandıkları elden satar.
	 *
	 * @param delayTicks iki satış arasında beklenen süre (komut yağmuru sunucudan atılmaya yol açmasın)
	 * @return başladıysa true; iş sürüyorsa false
	 */
	public boolean start(Minecraft mc, LocalPlayer player, Collection<BlockPos> chests, SellFilter filter, Set<Item> rejected, int delayTicks) {
		if (isRunning()) {
			return false;
		}
		this.filter = filter;
		this.rejected = rejected;
		this.delayTicks = delayTicks;
		targets.clear();
		targets.addAll(chests);
		current = null;
		chestsDone = 0;
		stacksSold = 0;
		itemsSold = 0;
		rounds = 0;
		cooldown = 0;
		interactSent = false;
		savedYaw = player.getYRot();
		savedPitch = player.getXRot();
		rotated = false;
		if (menuOpen(player)) {
			player.closeContainer();
		}
		Inventory inventory = player.getInventory();
		savedSlot = inventory.getSelectedSlot();
		handSlot = -1;
		// Önce şu an seçili göz (boşsa el değişmez), sonra soldan sağa ilk boş göz
		if (inventory.getItem(savedSlot).isEmpty()) {
			handSlot = savedSlot;
		} else {
			for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
				if (inventory.getItem(slot).isEmpty()) {
					handSlot = slot;
					break;
				}
			}
		}
		carrySlots.clear();
		for (int slot = Inventory.getSelectionSize(); slot < Inventory.INVENTORY_SIZE; slot++) {
			if (inventory.getItem(slot).isEmpty()) {
				carrySlots.add(slot);
			}
		}
		earnings.startJob();
		state = State.NEXT;
		ticks = 0;
		if (handSlot < 0) {
			finish(mc, "sıcak çubukta boş göz yok");
			return true;
		}
		inventory.setSelectedSlot(handSlot);
		return true;
	}

	public void cancel(Minecraft mc) {
		if (isRunning()) {
			finish(mc, "durduruldu");
		}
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
			case NEXT -> tickNext(mc, player);
			case OPEN_CHEST -> tickOpenChest(mc, player);
			case IN_CHEST -> tickInChest(mc, player);
			case IN_HAND -> tickInHand(mc, player);
			case SELLING -> tickSelling(mc, player);
			default -> {
			}
		}
	}

	/** Sıradaki iş: envanterde satılacak yığın varsa onu ele al; yoksa sandığa git; o da yoksa bitir. */
	private void tickNext(Minecraft mc, LocalPlayer player) {
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (player.getInventory().getSelectedSlot() != handSlot) {
			player.getInventory().setSelectedSlot(handSlot); // oyuncu tekerlekle değiştirdiyse geri al
		}
		int source = nextSellable(player);
		if (source >= 0) {
			Slot slot = inventorySlot(player, player.inventoryMenu, source);
			if (slot == null) {
				finish(mc, "envanter gözü bulunamadı");
				return;
			}
			selling = player.getInventory().getItem(source).copy();
			sourceSlot = source;
			mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, slot.index, handSlot, ContainerInput.SWAP, player);
			enter(State.IN_HAND);
			return;
		}
		if (current == null) {
			current = targets.poll();
			rounds = 0;
			if (current == null) {
				finish(mc, null);
				return;
			}
		}
		interactSent = false;
		enter(State.OPEN_CHEST);
	}

	private void tickInHand(Minecraft mc, LocalPlayer player) {
		if (ticks < BEFORE_COMMAND_TICKS) {
			return;
		}
		ItemStack hand = player.getInventory().getItem(handSlot);
		if (!ItemStack.isSameItemSameComponents(hand, selling)) {
			finish(mc, "yığın ele gelmedi");
			return;
		}
		earnings.expect();
		seller.accept(player);
		enter(State.SELLING);
	}

	private void tickSelling(Minecraft mc, LocalPlayer player) {
		if (menuOpen(player)) {
			// Komut eli satmak yerine menü açtı: komut yanlış. Eşya yerine dönsün, iş dursun
			player.closeContainer();
			swapBack(mc, player);
			finish(mc, "satış komutu menü açtı, elden satış komutunu ayarlardan düzelt");
			return;
		}
		ItemStack hand = player.getInventory().getItem(handSlot);
		int left = ItemStack.isSameItemSameComponents(hand, selling) ? hand.getCount() : 0;
		if (left == 0) {
			stacksSold++;
			itemsSold += selling.getCount();
			afterStack();
			return;
		}
		if (ticks < SELL_TIMEOUT_TICKS) {
			return;
		}
		if (left < selling.getCount()) {
			itemsSold += selling.getCount() - left; // bir kısmı satıldı
		}
		rejected.add(selling.getItem());
		swapBack(mc, player);
		afterStack();
	}

	private void afterStack() {
		selling = ItemStack.EMPTY;
		sourceSlot = -1;
		cooldown = delayTicks;
		enter(State.NEXT);
	}

	/** Elde kalan (satılmayan) yığını geldiği göze geri koyar. */
	private void swapBack(Minecraft mc, LocalPlayer player) {
		if (sourceSlot < 0 || player.getInventory().getItem(handSlot).isEmpty()) {
			return;
		}
		Slot slot = inventorySlot(player, player.inventoryMenu, sourceSlot);
		if (slot != null && !slot.hasItem()) {
			mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, slot.index, handSlot, ContainerInput.SWAP, player);
		}
	}

	private void tickOpenChest(Minecraft mc, LocalPlayer player) {
		if (!isSellChest(mc.level, current)) {
			nextChest();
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
		boolean taken = false;
		for (Slot slot : menu.slots) {
			if (slot.container == player.getInventory() || !wanted(slot.getItem())) {
				continue;
			}
			Slot target = emptyCarrySlot(player, menu);
			if (target == null) {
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
			return; // tıklama henüz oturmadı
		}
		player.closeContainer();
		if (!taken || ++rounds > MAX_ROUNDS_PER_CHEST) {
			chestsDone += taken ? 0 : 1;
			nextChest();
			return;
		}
		// Alınanlar envanter yoluyla elden satılır; sonra aynı sandığa dönülür (current korunur)
		enter(State.NEXT);
	}

	private void nextChest() {
		current = null;
		interactSent = false;
		enter(State.NEXT);
	}

	private void enter(State next) {
		state = next;
		ticks = 0;
	}

	private void finish(Minecraft mc, @Nullable String failure) {
		LocalPlayer player = mc.player;
		if (player != null) {
			if (menuOpen(player)) {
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
		state = State.IDLE;
		targets.clear();
		current = null;
		onFinish.accept(new ChestSellJob.Result(chestsDone, stacksSold, itemsSold, failure));
	}

	/** Ana envanterde (sıcak çubuk hariç) satılacak ilk yığının göz numarası, yoksa -1. */
	private int nextSellable(LocalPlayer player) {
		Inventory inventory = player.getInventory();
		for (int slot = Inventory.getSelectionSize(); slot < Inventory.INVENTORY_SIZE; slot++) {
			if (wanted(inventory.getItem(slot))) {
				return slot;
			}
		}
		return -1;
	}

	private boolean wanted(ItemStack stack) {
		return !stack.isEmpty() && filter.sellable(stack) && !rejected.contains(stack.getItem());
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

	private static boolean menuOpen(LocalPlayer player) {
		return player.containerMenu != player.inventoryMenu;
	}

	private static boolean isSellChest(Level level, @Nullable BlockPos pos) {
		return pos != null && (level.getBlockEntity(pos) instanceof ChestBlockEntity || level.getBlockEntity(pos) instanceof BarrelBlockEntity);
	}

	/** Oyuncunun bir blok çevresindeki sandık ve fıçılar, yakından uzağa. */
	public static List<BlockPos> chestsAround(LocalPlayer player) {
		BlockPos feet = player.blockPosition();
		List<BlockPos> result = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-AROUND, -AROUND, -AROUND), feet.offset(AROUND, AROUND + 1, AROUND))) {
			if (isSellChest(player.level(), pos)) {
				result.add(pos.immutable());
			}
		}
		result.sort((a, b) -> Double.compare(player.distanceToSqr(Vec3.atCenterOf(a)), player.distanceToSqr(Vec3.atCenterOf(b))));
		return result;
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
}
