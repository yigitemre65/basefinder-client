package com.emre.basefinder.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BeaconBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Blok kırma ve koyma. Her iki işte de önce bloğun hangi yüzüne tıklanacağı seçilir: görüş hattı olan ve göze en yakın
 * yüz. Tıklamalar oyunun kendi yolundan (MultiPlayerGameMode) gider; sunucu bunları elle yapılmış gibi görür.
 */
public final class BlockActions {
	private BlockActions() {
	}

	/** Bir bloğun tıklanacak yüzü ve o yüzdeki nokta. */
	public record Target(BlockPos pos, Direction side, Vec3 hitVec, double distanceSq, boolean lineOfSight) {
		public BlockHitResult hitResult() {
			return new BlockHitResult(hitVec, side, pos, false);
		}
	}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	public static BlockState state(BlockPos pos) {
		return mc().level.getBlockState(pos);
	}

	public static boolean isUnbreakable(BlockPos pos) {
		return state(pos).getBlock().defaultDestroyTime() < 0.0F;
	}

	/** Bloğun tıklanabilir bir şekli var mı (hava, sıvı, ışık bloğu değil)? */
	public static boolean canBeClicked(BlockPos pos) {
		return !state(pos).getShape(mc().level, pos).isEmpty();
	}

	public static boolean hasLineOfSight(Vec3 from, Vec3 to) {
		LocalPlayer player = mc().player;
		ClipContext context = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
		return mc().level.clip(context).getType() == HitResult.Type.MISS;
	}

	/** Gözün çevresindeki küp içindeki bütün konumlar. */
	public static List<BlockPos> around(BlockPos center, int range) {
		List<BlockPos> list = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-range, -range, -range), center.offset(range, range, range))) {
			list.add(pos.immutable());
		}
		return list;
	}

	/** Kırmak için en iyi yüz; blok şekilsizse null. */
	public static @Nullable Target breakTarget(BlockPos pos) {
		Vec3 eyes = Rotations.eyes();
		VoxelShape shape = state(pos).getShape(mc().level, pos);
		if (shape.isEmpty()) {
			return null;
		}
		AABB box = shape.bounds();
		Vec3 half = new Vec3(box.maxX - box.minX, box.maxY - box.minY, box.maxZ - box.minZ).scale(0.5);
		Vec3 center = Vec3.atLowerCornerOf(pos).add(box.getCenter());
		double centerDist = eyes.distanceToSqr(center);
		Target best = null;
		for (Direction side : Direction.values()) {
			Vec3i dir = side.getUnitVec3i();
			Vec3 hit = center.add(half.x * dir.getX(), half.y * dir.getY(), half.z * dir.getZ());
			double dist = eyes.distanceToSqr(hit);
			// Arka yüzler (gözden merkezden daha uzak) görülemez
			boolean sight = dist < centerDist && hasLineOfSight(eyes, hit);
			Target candidate = new Target(pos, side, hit, dist, sight);
			if (best == null || (sight && !best.lineOfSight) || (sight == best.lineOfSight && dist < best.distanceSq)) {
				best = candidate;
			}
		}
		return best;
	}

	/**
	 * Bloğa bir tick vurur (kırma sürer). Kırılmaya başlanmamışsa başlatır. Sunucuya bildirilen bakış bloğa çevrilir.
	 * @return vuruş yapıldıysa true
	 */
	public static boolean breakOneBlock(BlockPos pos) {
		Target target = breakTarget(pos);
		if (target == null) {
			return false;
		}
		Rotations.faceServer(target.hitVec);
		if (!mc().gameMode.continueDestroyBlock(target.pos, target.side)) {
			return false;
		}
		Swing.attack(mc().player);
		return true;
	}

	/**
	 * Blokları paketle anında kırar (kırma süresini beklemeden START + STOP). Yaratıcı modda ve anında kırılan bloklarda
	 * işe yarar; diğerlerinde sunucu reddeder.
	 */
	public static void breakWithPackets(Iterable<BlockPos> blocks) {
		Vec3 eyes = Rotations.eyes();
		LocalPlayer player = mc().player;
		for (BlockPos pos : blocks) {
			Vec3 center = Vec3.atCenterOf(pos);
			double centerDist = eyes.distanceToSqr(center);
			for (Direction side : Direction.values()) {
				Vec3 hit = center.add(Vec3.atLowerCornerOf(side.getUnitVec3i()).scale(0.5));
				if (eyes.distanceToSqr(hit) < centerDist) {
					player.connection.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, pos, side));
					player.connection.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, pos, side));
					break;
				}
			}
		}
	}

	/** Sağ tıklayınca menü açan / durum değiştiren blok mu? Böyle bir bloğa blok koymak için eğilmek gerekir. */
	public static boolean isInteractive(BlockState state) {
		Block block = state.getBlock();
		return block instanceof AbstractChestBlock || block instanceof BarrelBlock || block instanceof ShulkerBoxBlock
				|| block instanceof AnvilBlock || block instanceof CraftingTableBlock || block instanceof EnchantingTableBlock
				|| block instanceof AbstractFurnaceBlock || block instanceof BrewingStandBlock || block instanceof DispenserBlock
				|| block instanceof HopperBlock || block instanceof BeaconBlock || block instanceof SignBlock
				|| block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock
				|| block instanceof ButtonBlock || block instanceof LeverBlock
				// Dolu çapaya tıklamak onu patlatır; yanına blok koyarken çapanın yüzü hiç seçilmemeli
				|| block instanceof RespawnAnchorBlock;
	}

	/**
	 * pos'a blok koymak için tıklanacak komşu yüz. Konum zaten tıklanabilir ve değiştirilebilir (çimen, kar) ise
	 * kendisine tıklanır. Uygun komşu yoksa null.
	 */
	public static @Nullable Target placeTarget(BlockPos pos) {
		if (canBeClicked(pos) && state(pos).canBeReplaced()) {
			return breakTarget(pos);
		}
		Vec3 eyes = Rotations.eyes();
		double posDist = eyes.distanceToSqr(Vec3.atCenterOf(pos));
		Target best = null;
		boolean bestInteractive = true;
		for (Direction side : Direction.values()) {
			BlockPos neighbor = pos.relative(side);
			BlockState state = state(neighbor);
			VoxelShape shape = state.getShape(mc().level, neighbor);
			if (shape.isEmpty() || state.canBeReplaced()) {
				continue;
			}
			AABB box = shape.bounds();
			Vec3 half = new Vec3(box.maxX - box.minX, box.maxY - box.minY, box.maxZ - box.minZ).scale(0.5);
			Vec3 center = Vec3.atLowerCornerOf(neighbor).add(box.getCenter());
			Vec3i dir = side.getOpposite().getUnitVec3i();
			Vec3 hit = center.add(half.x * dir.getX(), half.y * dir.getY(), half.z * dir.getZ());
			double dist = eyes.distanceToSqr(hit);
			boolean sight = dist > posDist || hasLineOfSight(eyes, hit);
			boolean interactive = isInteractive(state);
			Target candidate = new Target(neighbor, side.getOpposite(), hit, dist, sight);
			boolean better;
			if (best == null) {
				better = true;
			} else if (bestInteractive != interactive) {
				better = !interactive;
			} else if (sight != best.lineOfSight) {
				better = sight;
			} else {
				better = dist < best.distanceSq;
			}
			if (better) {
				best = candidate;
				bestInteractive = interactive;
			}
		}
		if (best != null && bestInteractive) {
			// Menü açan bloğa tıklamak blok koymaz, menüyü açar
			return null;
		}
		return best;
	}

	/** Eldeki bloğu pos'a koyar; sunucuya bildirilen bakış tıklanan yüze çevrilir. */
	public static boolean placeBlock(BlockPos pos) {
		Target target = placeTarget(pos);
		if (target == null) {
			return false;
		}
		Rotations.faceServer(target.hitVec);
		return rightClick(target.hitResult());
	}

	/** Bloğa sağ tıklar (eldeki eşyayla). */
	public static boolean rightClick(BlockHitResult hit) {
		InteractionResult result = mc().gameMode.useItemOn(mc().player, InteractionHand.MAIN_HAND, hit);
		if (result.consumesAction()) {
			Swing.interact(mc().player, InteractionHand.MAIN_HAND);
			return true;
		}
		return false;
	}

	/** Gözden blok merkezine uzaklığın karesi. */
	public static double distanceSq(BlockPos pos) {
		return Rotations.eyes().distanceToSqr(Vec3.atCenterOf(pos));
	}
}
