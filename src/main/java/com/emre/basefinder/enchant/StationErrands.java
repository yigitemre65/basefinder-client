package com.emre.basefinder.enchant;

import com.emre.basefinder.i18n.Lang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Oto Büyü'nün büyü masası dışındaki işleri, sırayla:
 * <ol>
 * <li>Taş: yenilemeden kalan değersiz kitapları ({@link JunkBooks}) öğütme taşında söker. Her kitap düz kitaba
 * döner (yenilemede yeniden kullanılır) ve biraz XP verir.</li>
 * <li>Farm: kayıtlı kesim noktasında, kayıtlı yöne bakıp nişangahın önüne gelen düşman moba (enderman farmında
 * düşen endermanlara) saldırı dolunca vurur; hedef seviyeye ulaşınca biter.</li>
 * <li>Dönüş: büyü masasına bakıp açar; masa ekranı açılınca iş Oto Büyü'ye geri geçer.</li>
 * </ol>
 *
 * Çizgi Oto Vuruş'la aynı: hedef aranmaz, nişan moba çevrilmez (yalnızca oyuncunun kaydettiği sabit yöne dönülür),
 * menzil uzatılmaz, oyunculara ve evcil hayvanlara vurulmaz. Bloklarla etkileşimden önce oyuncu bloğa döndürülür ve
 * birkaç tick beklenir: sunucu, oyuncunun baktığı yönle tıkladığı bloğu tutarlı görür.
 */
public final class StationErrands {
	public enum Task {
		NONE, GRIND, FARM, RETURN
	}

	/** Bloğa döndükten sonra tıklamadan önce beklenen süre. */
	private static final int LOOK_TICKS = 3;
	private static final int OPEN_TIMEOUT_TICKS = 60;
	private static final int STEP_TICKS = 2;
	/** Taşa konan kitabın sonucu bu kadar sürede gelmezse kitap geri alınır. */
	private static final int GRIND_RESULT_TIMEOUT_TICKS = 20;
	/** Oyuncu kesim noktasından bu kadar uzaklaşırsa (itildi, düştü, elle yürüdü) farm bırakılır. */
	private static final double MAX_FARM_DRIFT = 1.5;
	/** Taşın menüsünde envanter gözleri sonuç gözünden sonra başlar. */
	private static final int GRIND_FIRST_INVENTORY_SLOT = GrindstoneMenu.RESULT_SLOT + 1;
	private static final float FULL_CHARGE = 1.0F;

	private final EnchantStations stations;
	private final JunkBooks junk;

	private Task task = Task.NONE;
	private int farmToLevel;
	private int farmTimeoutTicks;
	private boolean returnToTable;
	private @Nullable String failure;

	/** -1 = bloğa henüz dönülmedi. */
	private int lookTicks = -1;
	private boolean interactSent;
	private int openTicks;
	private int stepTicks;
	private int grindWaitTicks;
	private int idleTicks;
	private int lastTotalExperience;

	private int booksGround;
	private int attacks;

	public StationErrands(EnchantStations stations, JunkBooks junk) {
		this.stations = stations;
		this.junk = junk;
	}

	/**
	 * @param grind         önce taşta kitap sökülsün mü
	 * @param farmToLevel   farmda bu seviyeye kadar kesilir; 0 = farma gidilmez
	 * @param timeoutTicks  farmda bu kadar süre XP gelmezse bırakılır
	 * @param returnToTable bitince büyü masası yeniden açılsın mı
	 */
	public void start(boolean grind, int farmToLevel, int timeoutTicks, boolean returnToTable) {
		this.farmToLevel = farmToLevel;
		this.farmTimeoutTicks = timeoutTicks;
		this.returnToTable = returnToTable;
		failure = null;
		task = grind ? Task.GRIND : farmToLevel > 0 ? Task.FARM : returnToTable ? Task.RETURN : Task.NONE;
		resetStep();
	}

	public boolean active() {
		return task != Task.NONE;
	}

	public Task task() {
		return task;
	}

	public void cancel() {
		task = Task.NONE;
	}

	/** Son iş neden yarıda kaldı; başarıyla bittiyse null. */
	public @Nullable String failure() {
		return failure;
	}

	public int booksGround() {
		return booksGround;
	}

	public int attacks() {
		return attacks;
	}

	public void resetStats() {
		booksGround = 0;
		attacks = 0;
	}

	/** HUD için kısa durum metni. */
	public String status(LocalPlayer player) {
		return switch (task) {
			case GRIND -> Lang.t("Taşta kitap sökülüyor · ") + booksGround + Lang.t(" söküldü, ") + junk.size() + Lang.t(" kaldı");
			case FARM -> Lang.t("Farm: seviye ") + player.experienceLevel + "/" + farmToLevel + " · " + Lang.count(attacks, " vuruş");
			case RETURN -> Lang.t("Masaya dönülüyor");
			case NONE -> "";
		};
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null || mc.level == null) {
			return;
		}
		switch (task) {
			case GRIND -> tickGrind(mc, player);
			case FARM -> tickFarm(mc, player);
			case RETURN -> {
				BlockPos table = stations.table(mc);
				if (table == null) {
					fail(Lang.t("büyü masasının yeri bilinmiyor"));
				} else if (openBlock(mc, player, table, EnchantmentScreen.class)) {
					task = Task.NONE;
				}
			}
			case NONE -> {
			}
		}
	}

	private void tickGrind(Minecraft mc, LocalPlayer player) {
		BlockPos grindstone = stations.grindstone(mc);
		if (grindstone == null) {
			fail(Lang.t("öğütme taşının yeri bilinmiyor (/buyu tas)"));
			return;
		}
		if (!openBlock(mc, player, grindstone, GrindstoneScreen.class) || !(player.containerMenu instanceof GrindstoneMenu menu)) {
			return;
		}
		if (stepTicks > 0) {
			stepTicks--;
			return;
		}
		stepTicks = STEP_TICKS;
		if (!menu.getCarried().isEmpty()) {
			return;
		}
		if (menu.getSlot(GrindstoneMenu.RESULT_SLOT).hasItem()) {
			// Sonucu almak XP'yi verir (sunucu taşın yanında XP küresi doğurur) ve kitabı kitap yığınına katar
			quickMove(mc, player, menu.containerId, GrindstoneMenu.RESULT_SLOT);
			booksGround++;
			grindWaitTicks = 0;
			return;
		}
		boolean inputUsed = menu.getSlot(GrindstoneMenu.INPUT_SLOT).hasItem() || menu.getSlot(GrindstoneMenu.ADDITIONAL_SLOT).hasItem();
		if (inputUsed) {
			if (++grindWaitTicks > GRIND_RESULT_TIMEOUT_TICKS) {
				quickMove(mc, player, menu.containerId,
						menu.getSlot(GrindstoneMenu.INPUT_SLOT).hasItem() ? GrindstoneMenu.INPUT_SLOT : GrindstoneMenu.ADDITIONAL_SLOT);
				grindWaitTicks = 0;
			}
			return;
		}
		for (int i = GRIND_FIRST_INVENTORY_SLOT; i < menu.slots.size(); i++) {
			ItemStack stack = menu.getSlot(i).getItem();
			if (!stack.isEmpty() && menu.getSlot(i).container == player.getInventory() && junk.contains(stack)) {
				junk.consume(stack);
				quickMove(mc, player, menu.containerId, i);
				return;
			}
		}
		// Envanterde kayıtlı kitap kalmadı (oyuncu atmış ya da taşımış olabilir): kayıt temizlenir
		junk.clear();
		player.closeContainer();
		advanceAfterGrind(player);
	}

	private void advanceAfterGrind(LocalPlayer player) {
		resetStep();
		if (farmToLevel > player.experienceLevel) {
			task = Task.FARM;
			lastTotalExperience = player.totalExperience;
		} else {
			task = returnToTable ? Task.RETURN : Task.NONE;
		}
	}

	private void tickFarm(Minecraft mc, LocalPlayer player) {
		EnchantStations.FarmSpot spot = stations.farm(mc);
		if (spot == null) {
			fail(Lang.t("farm noktası kayıtlı değil (/buyu farm)"));
			return;
		}
		if (player.containerMenu != player.inventoryMenu) {
			player.closeContainer();
			return;
		}
		if (mc.gui.screen() != null) {
			// Oyuncu sohbet ya da envanter açtı: o kapanana kadar vurulmaz
			return;
		}
		if (player.position().distanceTo(spot.position()) > MAX_FARM_DRIFT) {
			fail(Lang.t("farm noktasından uzaklaşıldı"));
			return;
		}
		if (player.experienceLevel >= farmToLevel) {
			resetStep();
			task = returnToTable ? Task.RETURN : Task.NONE;
			return;
		}
		if (player.totalExperience != lastTotalExperience) {
			lastTotalExperience = player.totalExperience;
			idleTicks = 0;
		} else if (++idleTicks > farmTimeoutTicks) {
			fail(Lang.t("farmda XP gelmiyor"));
			return;
		}
		player.setYRot(spot.yaw());
		player.setXRot(spot.pitch());
		player.setYHeadRot(spot.yaw());
		selectSword(player);
		attackInFront(mc, player);
	}

	/**
	 * Eldeki kılıç değilse hotbar'daki ilk kılıca geçer. Kılıç yoksa boş bir göze (yumrukla vurulur) geçilir: eldeki
	 * kazma ya da büyülenecek alet vurdukça dayanıklılık kaybetmesin. Boş göz de yoksa eldekiyle vurulur.
	 */
	private static void selectSword(LocalPlayer player) {
		Inventory inventory = player.getInventory();
		if (inventory.getSelectedItem().is(ItemTags.SWORDS)) {
			return;
		}
		int empty = -1;
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (inventory.getItem(slot).is(ItemTags.SWORDS)) {
				inventory.setSelectedSlot(slot);
				return;
			}
			if (empty < 0 && inventory.getItem(slot).isEmpty()) {
				empty = slot;
			}
		}
		if (empty >= 0 && inventory.getSelectedItem().isDamageableItem()) {
			inventory.setSelectedSlot(empty);
		}
	}

	/** Oto Vuruş'un koşullarıyla: saldırı dolu, nişangahın önünde, menzil içinde bir düşman mob varsa vurur. */
	private void attackInFront(Minecraft mc, LocalPlayer player) {
		if (mc.gameMode.isSpectator() || player.isHandsBusy() || player.isUsingItem()) {
			return;
		}
		ItemStack held = player.getMainHandItem();
		if (!held.isItemEnabled(mc.level.enabledFeatures()) || player.cannotAttackWithItem(held, 0)
				|| player.getAttackStrengthScale(0.0F) < FULL_CHARGE) {
			return;
		}
		if (!(player.raycastHitResult(1.0F, player) instanceof EntityHitResult hit) || !isTarget(hit.getEntity())) {
			return;
		}
		AttackRange range = held.get(DataComponents.ATTACK_RANGE);
		if (range != null && !range.isInRange(player, hit.getLocation())) {
			return;
		}
		mc.gameMode.attack(player, hit.getEntity());
		player.swing(InteractionHand.MAIN_HAND, held.getAttackAnimation(), false);
		player.connection.send(ServerboundPunchPacket.INSTANCE);
		attacks++;
	}

	private static boolean isTarget(Entity entity) {
		return entity instanceof Mob mob && mob.isAlive() && mob instanceof Enemy
				&& !(mob instanceof TamableAnimal pet && pet.isTame());
	}

	/**
	 * Bloğa döner, kısa bir beklemeden sonra sağ tıklar ve istenen ekranın açılmasını bekler.
	 *
	 * @return ekran açık
	 */
	private boolean openBlock(Minecraft mc, LocalPlayer player, BlockPos pos, Class<? extends Screen> screenType) {
		Screen screen = mc.gui.screen();
		if (screenType.isInstance(screen)) {
			return true;
		}
		if (interactSent) {
			if (++openTicks > OPEN_TIMEOUT_TICKS) {
				fail(mc.level.getBlockState(pos).getBlock().getName().getString() + Lang.t(" açılmadı"));
			}
			return false;
		}
		if (player.containerMenu != player.inventoryMenu) {
			// Başka bir menü (ör. büyü masası) açık: önce kapatılır
			player.closeContainer();
			return false;
		}
		if (screen != null) {
			return false;
		}
		Vec3 center = Vec3.atCenterOf(pos);
		lookAt(player, center);
		if (lookTicks < 0) {
			lookTicks = LOOK_TICKS;
			return false;
		}
		if (lookTicks > 0) {
			lookTicks--;
			return false;
		}
		if (!player.isWithinBlockInteractionRange(pos, 0.0)) {
			fail(mc.level.getBlockState(pos).getBlock().getName().getString() + Lang.t(" erişim mesafesinin dışında"));
			return false;
		}
		Direction face = Direction.getApproximateNearest(player.getEyePosition().subtract(center));
		Vec3 hit = center.add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
		mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, pos, false));
		interactSent = true;
		openTicks = 0;
		return false;
	}

	private static void lookAt(LocalPlayer player, Vec3 target) {
		Vec3 delta = target.subtract(player.getEyePosition());
		double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
		float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90.0F;
		float pitch = (float) -(Mth.atan2(delta.y, horizontal) * Mth.RAD_TO_DEG);
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.setYHeadRot(yaw);
	}

	private static void quickMove(Minecraft mc, LocalPlayer player, int containerId, int slot) {
		mc.gameMode.handleContainerInput(containerId, slot, 0, ContainerInput.QUICK_MOVE, player);
	}

	private void fail(String reason) {
		failure = reason;
		task = Task.NONE;
	}

	private void resetStep() {
		lookTicks = -1;
		interactSent = false;
		openTicks = 0;
		stepTicks = 0;
		grindWaitTicks = 0;
		idleTicks = 0;
	}
}
