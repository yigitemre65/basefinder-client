package com.emre.basefinder.modules.combat;

import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.TargetFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Comparator;

/** Savaş modüllerinin ortak parçaları. */
final class CombatModules {
	/** Hedef önceliği seçenekleri; sırası {@link #priority} ile aynı. */
	static final String[] PRIORITIES = {"Mesafe", "Açı", "Can"};

	private CombatModules() {
	}

	static Comparator<Entity> priority(int index) {
		return switch (index) {
			case 0 -> Comparator.comparingDouble(TargetFilter::distanceSq);
			case 1 -> Comparator.comparingDouble(e -> Rotations.angleToClientLook(e.getBoundingBox().getCenter()));
			default -> Comparator.comparingDouble(e -> e instanceof LivingEntity living ? living.getHealth() : Float.MAX_VALUE);
		};
	}

	/** Sandık / envanter gibi bir menü açıkken vurmak menü işini bozar. */
	static boolean containerOpen() {
		return Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen;
	}

	/** Elde savaş silahı var mı (kılıç, balta, mace, mızrak, trident)? Blok / kristal koyarken nişan çekilmesin diye. */
	static boolean holdsWeapon(LocalPlayer player) {
		ItemStack held = player.getMainHandItem();
		return held.is(ItemTags.SWORDS) || held.is(ItemTags.AXES) || held.is(ItemTags.SPEARS) || held.is(Items.MACE) || held.is(Items.TRIDENT);
	}
}
