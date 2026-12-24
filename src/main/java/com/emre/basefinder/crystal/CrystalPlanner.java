package com.emre.basefinder.crystal;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Nereye kristal konacağını ve hangi kristalin kırılacağını seçer. Oyunla etkileşime girmez, yalnızca dünyayı okur;
 * paket gönderme işi modülde kalır.
 */
public final class CrystalPlanner {
	/** Kendi hasarı canın bu kadar altında kalmalı (anti-intihar payı). */
	private static final float SUICIDE_MARGIN = 1.0F;

	/** Bir kristali kabul etme sınırları. */
	/**
	 * @param suicideMargin anti-intihar payı: kendi hasarın can + emilim − pay altında kalmalı (totemi patlatacak hasar da
	 *                      intihar sayılır; aynı tick'te rakibin hasarı da gelebilir)
	 * @param minRatio      hedef hasarı kendi hasarının en az bu katı olmalı (0 = kontrol yok)
	 */
	public record Limits(float minDamage, float maxSelfDamage, boolean antiSuicide, boolean lethalOverride, float suicideMargin, float minRatio) {
		public Limits(float minDamage, float maxSelfDamage, boolean antiSuicide, boolean lethalOverride) {
			this(minDamage, maxSelfDamage, antiSuicide, lethalOverride, SUICIDE_MARGIN, 0.0F);
		}
	}

	/** Kristalin hedefe ve oyuncuya vereceği tahmini hasar. */
	public record Outcome(Player target, float targetDamage, float selfDamage) {
	}

	public record Placement(BlockPos base, Outcome outcome) {
		/** Kristalin doğacağı nokta = patlama merkezi. */
		public Vec3 center() {
			return crystalCenter(base);
		}
	}

	public record Break(EndCrystal crystal, Outcome outcome) {
	}

	private CrystalPlanner() {
	}

	public static Vec3 crystalCenter(BlockPos base) {
		return new Vec3(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
	}

	/**
	 * EndCrystalItem.useOn'un sunucu kontrolleri: taban obsidyen ya da bedrock, üstü boş, üstteki 1x2x1 alanda hiç
	 * varlık yok (düşen eşya, ok, başka kristal de engeller).
	 */
	public static boolean canPlace(ClientLevel level, BlockPos base) {
		if (!isCrystalBase(level.getBlockState(base))) {
			return false;
		}
		BlockPos above = base.above();
		if (!level.isEmptyBlock(above) || !level.getWorldBorder().isWithinBounds(above)) {
			return false;
		}
		AABB space = new AABB(above.getX(), above.getY(), above.getZ(), above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0);
		return level.getEntities((Entity) null, space, Entity::isAlive).isEmpty();
	}

	public static boolean isCrystalBase(BlockState state) {
		return state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK);
	}

	/** Menzildeki en çok hasar veren yerleşim; sınırları geçen yoksa null. */
	public static @Nullable Placement bestPlacement(ClientLevel level, LocalPlayer self, List<Player> targets, double range, Limits limits) {
		return bestPlacement(level, self, targets, range, limits, base -> true);
	}

	/** @param allowed tabanı ayrıca eleyen koşul (ör. konacak kristal vurulabilecek mi) */
	public static @Nullable Placement bestPlacement(ClientLevel level, LocalPlayer self, List<Player> targets, double range, Limits limits,
			java.util.function.Predicate<BlockPos> allowed) {
		if (targets.isEmpty()) {
			return null;
		}
		Vec3 eye = self.getEyePosition();
		double rangeSq = range * range;
		int reach = Mth.ceil(range);
		BlockPos origin = BlockPos.containing(eye);
		Placement best = null;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dy = -reach; dy <= reach; dy++) {
				for (int dz = -reach; dz <= reach; dz++) {
					pos.setWithOffset(origin, dx, dy, dz);
					// Ucuz eleme önce: blok tipi, sonra mesafe, en son ışın izleyen hasar hesabı
					if (!isCrystalBase(level.getBlockState(pos))) {
						continue;
					}
					Vec3 center = crystalCenter(pos);
					if (eye.distanceToSqr(center) > rangeSq || !self.isWithinBlockInteractionRange(pos, 0.0) || !canPlace(level, pos)
							|| !allowed.test(pos)) {
						continue;
					}
					Outcome outcome = evaluate(level, self, targets, center, limits);
					if (outcome != null && isBetter(outcome, best == null ? null : best.outcome())) {
						best = new Placement(pos.immutable(), outcome);
					}
				}
			}
		}
		return best;
	}

	/** Kırılmaya değer en iyi kristal; yoksa null. */
	public static @Nullable Break bestBreak(ClientLevel level, LocalPlayer self, List<Player> targets, double range, Limits limits) {
		if (targets.isEmpty()) {
			return null;
		}
		double rangeSq = range * range;
		Break best = null;
		for (EndCrystal crystal : level.getEntitiesOfClass(EndCrystal.class, self.getBoundingBox().inflate(range), Entity::isAlive)) {
			if (self.getEyePosition().distanceToSqr(crystal.position()) > rangeSq || !self.isWithinEntityInteractionRange(crystal, 0.0)) {
				continue;
			}
			Outcome outcome = evaluate(level, self, targets, crystal.position(), limits);
			if (outcome != null && isBetter(outcome, best == null ? null : best.outcome())) {
				best = new Break(crystal, outcome);
			}
		}
		return best;
	}

	/** Bu noktadaki patlamanın sınırları geçip geçmediği; geçiyorsa en çok hasar alan hedefle birlikte sonucu. */
	public static @Nullable Outcome evaluate(ClientLevel level, LocalPlayer self, List<Player> targets, Vec3 center, Limits limits) {
		float selfDamage = CrystalDamage.damage(level, self, center);
		if (selfDamage > limits.maxSelfDamage()) {
			return null;
		}
		if (limits.antiSuicide() && selfDamage > 0.0F && selfDamage >= self.getHealth() + self.getAbsorptionAmount() - limits.suicideMargin()) {
			return null;
		}
		Outcome best = null;
		double reachSq = CrystalDamage.maxReach() * CrystalDamage.maxReach();
		for (Player target : targets) {
			if (target.distanceToSqr(center) > reachSq) {
				continue;
			}
			float damage = CrystalDamage.damage(level, target, center);
			boolean enough = damage >= limits.minDamage() || (limits.lethalOverride() && damage > 0.0F && CrystalDamage.isLethal(target, damage));
			// Oran: rakibi öldürecekse oran aranmaz (yine de anti-intihar ve en fazla kendi hasarı geçerli)
			boolean worthIt = limits.minRatio() <= 0.0F || selfDamage <= 0.0F || damage >= selfDamage * limits.minRatio()
					|| CrystalDamage.isLethal(target, damage);
			if (enough && worthIt &&(best == null || damage > best.targetDamage())) {
				best = new Outcome(target, damage, selfDamage);
			}
		}
		return best;
	}

	/** Daha çok hedef hasarı; eşitse oyuncuya daha az hasar. */
	private static boolean isBetter(Outcome candidate, @Nullable Outcome current) {
		if (current == null) {
			return true;
		}
		if (candidate.targetDamage() != current.targetDamage()) {
			return candidate.targetDamage() > current.targetDamage();
		}
		return candidate.selfDamage() < current.selfDamage();
	}
}
