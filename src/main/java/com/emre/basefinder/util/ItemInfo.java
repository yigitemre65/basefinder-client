package com.emre.basefinder.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.equipment.Equippable;
import org.jspecify.annotations.Nullable;

/** Eşyaların özellik (saldırı hasarı, zırh) ve büyü bilgileri. */
public final class ItemInfo {
	private ItemInfo() {
	}

	/** Eşyanın bir özelliğe eklediği değer (ör. kılıcın saldırı hasarı); yoksa NaN. */
	public static double attribute(Item item, Holder<Attribute> attribute) {
		ItemAttributeModifiers modifiers = item.components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
			if (entry.attribute() == attribute) {
				return entry.modifier().amount();
			}
		}
		return Double.NaN;
	}

	/** Giyilince oyuncunun bu özelliğinin alacağı değer (temel değer + eşyanın eklediği). */
	private static double armorAttribute(Item item, Holder<Attribute> attribute) {
		Equippable equippable = item.components().get(DataComponents.EQUIPPABLE);
		double base = Minecraft.getInstance().player.getAttributeBaseValue(attribute);
		if (equippable == null) {
			return base;
		}
		double result = base;
		ItemAttributeModifiers modifiers = item.components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
			if (entry.attribute() == attribute && entry.slot().test(equippable.slot())) {
				double value = entry.modifier().amount();
				result += switch (entry.modifier().operation()) {
					case ADD_VALUE -> value;
					case ADD_MULTIPLIED_BASE -> value * base;
					case ADD_MULTIPLIED_TOTAL -> value * result;
				};
			}
		}
		return result;
	}

	public static double armorPoints(Item item) {
		return armorAttribute(item, Attributes.ARMOR);
	}

	public static double toughness(Item item) {
		return armorAttribute(item, Attributes.ARMOR_TOUGHNESS);
	}

	/** Zırh parçasıysa giyildiği yer; değilse null. */
	public static @Nullable EquipmentSlot armorSlot(Item item) {
		Equippable equippable = item.components().get(DataComponents.EQUIPPABLE);
		if (equippable == null || equippable.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR) {
			return null;
		}
		return equippable.slot();
	}

	public static boolean hasEffect(ItemStack stack, Holder<MobEffect> effect) {
		PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
		for (MobEffectInstance instance : contents.getAllEffects()) {
			if (instance.getEffect() == effect) {
				return true;
			}
		}
		return false;
	}

	public static int enchantLevel(ItemStack stack, ResourceKey<Enchantment> key) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return 0;
		}
		return mc.level.registryAccess().lookup(Registries.ENCHANTMENT)
				.flatMap(registry -> registry.get(key))
				.map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, stack))
				.orElse(0);
	}
}
