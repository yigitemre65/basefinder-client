package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.TargetFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import org.jspecify.annotations.Nullable;

/**
 * Hedef elindeki silahın menzilinin dışında ama mızrağın menzilindeyse hotbar'daki mızrağa geçer; hedef yakına gelince
 * ya da kaybolunca eski silaha döner. Vuruşu oyuncu yapar, modül yalnızca eldeki silahı seçer. Menziller eşyaların
 * kendi saldırı menzili bileşeninden okunur (mızrak 26.x'te kılıçtan uzağa vurur).
 */
public class SpearSwapModule extends Module {
	private final TargetFilter targets = new TargetFilter(this::addSetting, false);
	private final IntSetting fov = addSetting(new IntSetting("fov", "Nişangah açısı (derece)", 20, 5, 90, 5));
	private final BooleanSetting swapBack = addSetting(new BooleanSetting("swapback", "Hedef yakına gelince eski silaha dön", true));

	private int oldSlot = -1;

	public SpearSwapModule() {
		super("spearswap", "Spear Swap", "Hedef kılıç menzilinin dışında ama mızrak menzilindeyse mızrağa geçer", Category.COMBAT, NO_KEY);
	}

	@Override
	protected void onDisable() {
		restore(Minecraft.getInstance().player);
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gui.screen() != null) {
			return;
		}
		Inventory inventory = player.getInventory();
		int spear = Inventories.hotbarIndexOf(stack -> stack.is(ItemTags.SPEARS));
		AttackRange spearRange = spear < 0 ? null : inventory.getItem(spear).get(DataComponents.ATTACK_RANGE);
		if (spearRange == null) {
			restore(player);
			return;
		}
		// Elde zaten mızrak varken (oyuncu kendisi seçtiyse) karışılmaz
		if (oldSlot == -1 && inventory.getItem(inventory.getSelectedSlot()).is(ItemTags.SPEARS)) {
			return;
		}
		ItemStack weapon = inventory.getItem(oldSlot >= 0 ? oldSlot : inventory.getSelectedSlot());
		AttackRange weaponRange = weapon.getOrDefault(DataComponents.ATTACK_RANGE, AttackRange.defaultFor(player));
		Entity target = farTarget(mc, player, spearRange, weaponRange);
		if (target == null) {
			restore(player);
			return;
		}
		if (oldSlot == -1) {
			oldSlot = inventory.getSelectedSlot();
		}
		inventory.setSelectedSlot(spear);
	}

	/** Nişangahın yakınında, yalnızca mızrağın yetiştiği uzaklıktaki en uygun hedef. */
	private @Nullable Entity farTarget(Minecraft mc, LocalPlayer player, AttackRange spearRange, AttackRange weaponRange) {
		Entity best = null;
		double bestAngle = fov.get() / 2.0;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!targets.test(entity)) {
				continue;
			}
			if (!spearRange.isInRange(player, entity.getBoundingBox(), 0.0) || weaponRange.isInRange(player, entity.getBoundingBox(), 0.0)) {
				continue;
			}
			double angle = Rotations.angleToClientLook(entity.getBoundingBox().getCenter());
			if (angle <= bestAngle) {
				bestAngle = angle;
				best = entity;
			}
		}
		return best;
	}

	private void restore(@Nullable LocalPlayer player) {
		if (oldSlot != -1 && player != null && swapBack.get()) {
			player.getInventory().setSelectedSlot(oldSlot);
		}
		oldSlot = -1;
	}
}
