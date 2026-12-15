package com.emre.basefinder.modules.world;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.BlockActions;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.ItemInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

/**
 * Kazmaya başladığın bloğa en hızlı aleti hotbar'dan seçer (Verimlilik büyüsü dahil). Onarma sınırı açıkken
 * dayanıklılığı azalan aleti kullanmaz, ana envantere kaldırır. İstenirse kazma bitince eski slota döner.
 */
public class AutoToolModule extends Module {
	private static AutoToolModule instance;

	private final BooleanSetting useSwords = addSetting(new BooleanSetting("swords", "Kılıç da kullan (yaprak, ağ)", false));
	private final BooleanSetting useHands = addSetting(new BooleanSetting("hands", "Uygun alet yoksa boş el", true));
	private final IntSetting repairMode = addSetting(new IntSetting("repair", "Onarma sınırı (kalan kullanım, 0 = kapalı)", 0, 0, 100, 1));
	private final BooleanSetting switchBack = addSetting(new BooleanSetting("switchback", "Eski slota dön", false));

	private int previousSlot = -1;

	public AutoToolModule() {
		super("autotool", "AutoTool", "Kazdığın bloğa en uygun aleti kendiliğinden seçer", Category.MISC, NO_KEY);
		instance = this;
	}

	/** Blok kıran diğer modüller kırmadan önce çağırır; AutoTool kapalıysa bir şey yapmaz. */
	public static void equipIfEnabled(BlockPos pos) {
		if (instance != null && instance.isEnabled()) {
			instance.equipBestTool(pos, instance.useSwords.get(), instance.useHands.get(), instance.repairMode.get());
		}
	}

	@Override
	protected void onEnable() {
		previousSlot = -1;
	}

	@Override
	public void onBlockBreakingProgress(Minecraft mc, BlockPos pos, Direction direction) {
		if (!BlockActions.canBeClicked(pos)) {
			return;
		}
		if (previousSlot == -1) {
			previousSlot = mc.player.getInventory().getSelectedSlot();
		}
		equipBestTool(pos, useSwords.get(), useHands.get(), repairMode.get());
	}

	@Override
	public void onTick(Minecraft mc) {
		if (previousSlot == -1 || mc.player == null || mc.gameMode.isDestroying()) {
			return;
		}
		HitResult hit = mc.hitResult;
		if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
			if (switchBack.get()) {
				mc.player.getInventory().setSelectedSlot(previousSlot);
			}
			previousSlot = -1;
		}
	}

	public void equipBestTool(BlockPos pos, boolean swords, boolean hands, int repair) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player.getAbilities().instabuild) {
			return;
		}
		ItemStack held = player.getMainHandItem();
		boolean heldDamageable = !held.isEmpty() && held.isDamageableItem();
		if (heldDamageable && tooDamaged(held, repair)) {
			putAwayDamagedTool(player, repair);
		}
		BlockState state = BlockActions.state(pos);
		int best = bestSlot(player, state, swords, repair);
		if (best != -1) {
			player.getInventory().setSelectedSlot(best);
		} else if (hands && heldDamageable && speed(held, state) <= 1.0F) {
			selectFallbackSlot(player);
		}
	}

	private int bestSlot(LocalPlayer player, BlockState state, boolean swords, int repair) {
		Inventory inventory = player.getInventory();
		ItemStack held = player.getMainHandItem();
		float bestSpeed = tooDamaged(held, repair) ? 1.0F : speed(held, state);
		int bestSlot = -1;
		for (int slot = 0; slot < 9; slot++) {
			if (slot == inventory.getSelectedSlot()) {
				continue;
			}
			ItemStack stack = inventory.getItem(slot);
			float speed = speed(stack, state);
			if (speed > bestSpeed && (swords || !stack.is(ItemTags.SWORDS)) && !tooDamaged(stack, repair)) {
				bestSpeed = speed;
				bestSlot = slot;
			}
		}
		return bestSlot;
	}

	private static float speed(ItemStack stack, BlockState state) {
		float speed = stack.getDestroySpeed(state);
		if (speed > 1.0F && !stack.isEmpty()) {
			int efficiency = ItemInfo.enchantLevel(stack, Enchantments.EFFICIENCY);
			if (efficiency > 0) {
				speed += efficiency * efficiency + 1;
			}
		}
		return speed;
	}

	private static boolean tooDamaged(ItemStack stack, int repair) {
		return stack.isDamageableItem() && stack.getMaxDamage() - stack.getDamageValue() <= repair;
	}

	private static void putAwayDamagedTool(LocalPlayer player, int repair) {
		Inventory inventory = player.getInventory();
		int selected = inventory.getSelectedSlot();
		for (int i = 9; i < 36; i++) {
			if (inventory.getItem(i).isEmpty()) {
				Inventories.click(Inventories.toMenuSlot(selected), 0, ContainerInput.QUICK_MOVE);
				return;
			}
		}
		for (int i = 9; i < 36; i++) {
			ItemStack stack = inventory.getItem(i);
			if (!stack.isDamageableItem() || !tooDamaged(stack, repair)) {
				Inventories.click(i, selected, ContainerInput.SWAP);
				return;
			}
		}
	}

	private static void selectFallbackSlot(LocalPlayer player) {
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (slot != inventory.getSelectedSlot() && (stack.isEmpty() || !stack.isDamageableItem())) {
				inventory.setSelectedSlot(slot);
				return;
			}
		}
		inventory.setSelectedSlot((inventory.getSelectedSlot() + 1) % 9);
	}
}
