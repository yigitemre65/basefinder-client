package com.emre.basefinder.crystal;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * End crystal patlamasının bir canlıya vereceği hasarın client tarafı tahmini.
 *
 * Sunucudaki hesabın birebir kopyası (26.3 kaynağından): ServerExplosion.hurtEntities + getSeenPercent,
 * ExplosionDamageCalculator.getEntityDamageAmount, Player.hurtServer'daki zorluk çarpanı, LivingEntity'deki zırh,
 * Direnç ve koruma büyüsü indirimi. Tek fark koruma büyüsü: sunucu onu EnchantmentHelper.getDamageProtection ile
 * (yalnızca ServerLevel'da) hesaplar, burada vanilla değerleriyle (Koruma 1, Patlama Koruması 2 puan / seviye) sayılır.
 * Veri paketiyle değiştirilmiş büyülerde tahmin sapabilir.
 */
public final class CrystalDamage {
	/** EndCrystal.hurtServer: level.explode(..., 6.0F, ...). */
	public static final float CRYSTAL_POWER = 6.0F;
	private static final float DOUBLE_RADIUS = CRYSTAL_POWER * 2.0F;
	private static final float MAX_ENCHANT_PROTECTION = 20.0F;
	private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private CrystalDamage() {
	}

	/** Patlamanın etkileyebileceği en uzak mesafe (blok); bunun ötesindeki canlı hiç hasar almaz. */
	public static double maxReach() {
		return DOUBLE_RADIUS;
	}

	/**
	 * @param center patlama merkezi: kristalin ayak konumu (blok üstünün ortası)
	 * @return can + emme kalbinden düşecek tahmini hasar; 0 = hasar yok
	 */
	public static float damage(Level level, LivingEntity victim, Vec3 center) {
		if (victim.isInvulnerable() || victim.isSpectator()) {
			return 0.0F;
		}
		double dist = Math.sqrt(victim.distanceToSqr(center)) / DOUBLE_RADIUS;
		if (dist > 1.0) {
			return 0.0F;
		}
		// Görüş 0 olsa da sunucu hasarı uygular: formüldeki +1 taban hasarı duvar arkasında bile gelir
		double exposure = seenPercent(level, center, victim);
		double pow = (1.0 - dist) * exposure;
		float damage = (float) ((pow * pow + pow) / 2.0 * 7.0 * DOUBLE_RADIUS + 1.0);
		return afterReductions(level, victim, damage);
	}

	/** Hasarın canı (emme kalbi dahil) bitirip bitirmediği; totem bu hesaba girmez. */
	public static boolean isLethal(LivingEntity victim, float damage) {
		return damage >= victim.getHealth() + victim.getAbsorptionAmount();
	}

	/** Zorluk, zırh, Direnç ve koruma büyüsü indirimleri; sırası LivingEntity.actuallyHurt ile aynı. */
	static float afterReductions(Level level, LivingEntity victim, float damage) {
		if (victim instanceof Player) {
			damage = scaleForDifficulty(level.getDifficulty(), damage);
		}
		damage = CombatRules.getDamageAfterAbsorb(victim, damage, level.damageSources().explosion(null, null),
				victim.getArmorValue(), (float) victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
		MobEffectInstance resistance = victim.getEffect(MobEffects.RESISTANCE);
		if (resistance != null) {
			int absorb = 25 - (resistance.getAmplifier() + 1) * 5;
			damage = Math.max(damage * absorb / 25.0F, 0.0F);
		}
		if (damage <= 0.0F) {
			return 0.0F;
		}
		float protection = enchantProtection(victim);
		if (protection > 0.0F) {
			damage = CombatRules.getDamageAfterMagicAbsorb(damage, protection);
		}
		return damage;
	}

	/** Player.hurtServer: patlama hasarı zorlukla ölçeklenir. */
	static float scaleForDifficulty(Difficulty difficulty, float damage) {
		return switch (difficulty) {
			case PEACEFUL -> 0.0F;
			case EASY -> Math.min(damage / 2.0F + 1.0F, damage);
			case HARD -> damage * 3.0F / 2.0F;
			default -> damage;
		};
	}

	/** Giyilen zırhlardaki Koruma (1 / seviye) ve Patlama Koruması (2 / seviye) toplamı, en fazla 20. */
	private static float enchantProtection(LivingEntity victim) {
		float total = 0.0F;
		for (EquipmentSlot slot : ARMOR_SLOTS) {
			ItemStack stack = victim.getItemBySlot(slot);
			ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
			for (var entry : enchantments.entrySet()) {
				Holder<Enchantment> enchantment = entry.getKey();
				int levelValue = entry.getIntValue();
				if (enchantment.is(Enchantments.PROTECTION)) {
					total += levelValue;
				} else if (enchantment.is(Enchantments.BLAST_PROTECTION)) {
					total += levelValue * 2;
				}
			}
		}
		return Math.min(total, MAX_ENCHANT_PROTECTION);
	}

	/** ServerExplosion.getSeenPercent: canlının kutusundaki ızgara noktalarından kaçının patlamayı gördüğü (0..1). */
	static double seenPercent(Level level, Vec3 center, LivingEntity entity) {
		AABB bb = entity.getBoundingBox();
		double xs = 1.0 / ((bb.maxX - bb.minX) * 2.0 + 1.0);
		double ys = 1.0 / ((bb.maxY - bb.minY) * 2.0 + 1.0);
		double zs = 1.0 / ((bb.maxZ - bb.minZ) * 2.0 + 1.0);
		if (xs < 0.0 || ys < 0.0 || zs < 0.0) {
			return 0.0;
		}
		double xOffset = (1.0 - Math.floor(1.0 / xs) * xs) / 2.0;
		double zOffset = (1.0 - Math.floor(1.0 / zs) * zs) / 2.0;
		int hits = 0;
		int count = 0;
		for (double xx = 0.0; xx <= 1.0; xx += xs) {
			for (double yy = 0.0; yy <= 1.0; yy += ys) {
				for (double zz = 0.0; zz <= 1.0; zz += zs) {
					Vec3 from = new Vec3(Mth.lerp(xx, bb.minX, bb.maxX) + xOffset, Mth.lerp(yy, bb.minY, bb.maxY), Mth.lerp(zz, bb.minZ, bb.maxZ) + zOffset);
					ClipContext clip = new ClipContext(from, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity);
					if (level.clip(clip).getType() == HitResult.Type.MISS) {
						hits++;
					}
					count++;
				}
			}
		}
		return count == 0 ? 0.0 : (double) hits / count;
	}
}
