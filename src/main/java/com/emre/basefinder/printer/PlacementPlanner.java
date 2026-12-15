package com.emre.basefinder.printer;

import com.emre.basefinder.mixin.BlockItemInvoker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.CaveVinesBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Bir bloğun şemadaki haliyle konması için nereye tıklanacağını, eğilerek mi tıklanacağını ve sunucuya hangi
 * bakışın bildirileceğini bulur.
 *
 * Tahmin yok: her aday tıklama oyunun kendi yerleştirme koduyla ({@link BlockItem#updatePlacementContext} +
 * getPlacementState) önceden denenir, sonuç şemadakiyle aynıysa o tıklama seçilir. Böylece merdivenin yönü ve yarısı,
 * pistonun baktığı taraf, çift sandığın eşi gibi bütün kurallar oyunun kendisinden gelir.
 *
 * Oyuncunun o anki bakışına hiç güvenilmez: sunucu bazı blokların yönünü kafa yönünden okur ve kafa yönü bir tick
 * geriden gelir; fare oynarken blok başka yöne döner. Bu yüzden bir tıklamanın sonucu 12 temel bakışın (4 yatay yön ×
 * düz / tam aşağı / tam yukarı) hepsinde aynıysa bakışsız konur, değilse içlerinden doğru sonucu veren bakış sunucuya
 * önceden bildirilir ({@link ServerLook}).
 */
public final class PlacementPlanner {
	private static final float[] YAWS = {0.0F, 90.0F, 180.0F, 270.0F};
	/** Ayaklı tabela, sancak, kafa: 16 yönlü dönüş (22,5 derecede bir). */
	private static final float[] FINE_YAWS = fineYaws();
	private static final float[] PITCHES = {0.0F, 90.0F, -90.0F};
	/** Yan yüzde tıklanan yükseklik: orta, üst yarı, alt yarı (merdiven, basamak, tuzak kapı yarıyı buradan seçer). */
	private static final double[] SIDE_OFFSETS = {0.0, 0.25, -0.25};

	/**
	 * @param hit    gönderilecek tıklama
	 * @param rotate sonuç bakışa bağlı; tıklamadan önce sunucuya {@code yaw}/{@code pitch} bildirilmeli
	 * @param sneak  eğilerek tıklanmalı (tıklanan blok açılmasın / sandık istenen eşle birleşsin)
	 */
	public record Plan(BlockHitResult hit, float yaw, float pitch, boolean rotate, boolean sneak) {
	}

	/** Su kovasının boşaltılacağı bakış. */
	public record BucketPlan(float yaw, float pitch) {
	}

	private record Click(BlockHitResult hit, boolean sneak) {
	}

	private PlacementPlanner() {
	}

	/**
	 * @param visibleFacesOnly yalnızca oyuncunun gözünün gördüğü taraftaki yüzlere tıkla (duvar arkasından koyma)
	 * @return tıklama planı; bu blok şu an hiçbir tıklamayla doğru konamıyorsa null (ör. tutunacak komşu yok)
	 */
	public static @Nullable Plan plan(Level level, Player player, BlockPos pos, BlockState target, ItemStack stack, boolean visibleFacesOnly) {
		if (!(stack.getItem() instanceof BlockItem item)) {
			return null;
		}
		for (Direction side : Direction.values()) {
			// Komşusu yalnızca istemcide var: sunucunun dünyası farklı, sonuç (ör. sandığın eşi) ona göre değişir; onay beklenir
			if (Predictions.isUnconfirmed(level, pos.relative(side))) {
				return null;
			}
		}
		List<Click> clicks = candidateClicks(level, player, pos, target, visibleFacesOnly);
		if (clicks.isEmpty()) {
			return null;
		}
		float[] yaws = target.hasProperty(BlockStateProperties.ROTATION_16) ? FINE_YAWS : YAWS;
		float realYaw = player.getYRot();
		float realPitch = player.getXRot();
		Plan rotated = null;
		try {
			for (Click click : clicks) {
				int producing = 0;
				float firstYaw = 0.0F;
				float firstPitch = 0.0F;
				for (float pitch : PITCHES) {
					for (float yaw : yaws) {
						player.setYRot(yaw);
						player.setXRot(pitch);
						if (produces(item, player, stack, click, pos, target)) {
							if (producing++ == 0) {
								firstYaw = yaw;
								firstPitch = pitch;
							}
						}
					}
				}
				if (producing == PITCHES.length * yaws.length) {
					// Bakış ne olursa olsun aynı sonuç: hemen tıklanabilir
					return new Plan(click.hit(), realYaw, realPitch, false, click.sneak());
				}
				if (producing > 0 && rotated == null) {
					rotated = new Plan(click.hit(), firstYaw, firstPitch, true, click.sneak());
				}
			}
		} finally {
			player.setYRot(realYaw);
			player.setXRot(realPitch);
			ForcedSneak.set(false);
		}
		return rotated;
	}

	/** Bu tıklama, oyuncunun şu anki bakışıyla, hedef konuma şemadaki bloğu (ya da bir ara adımını) koyar mı? */
	private static boolean produces(BlockItem item, Player player, ItemStack stack, Click click, BlockPos pos, BlockState target) {
		ForcedSneak.set(click.sneak());
		try {
			BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, click.hit());
			if (!context.canPlace()) {
				return false;
			}
			BlockPlaceContext updated = item.updatePlacementContext(context);
			if (updated == null || !updated.getClickedPos().equals(pos)) {
				return false;
			}
			BlockState result = ((BlockItemInvoker) item).basefinder$getPlacementState(updated);
			return result != null && StateMatcher.matchesStep(player.level(), pos, result, target);
		} finally {
			ForcedSneak.set(false);
		}
	}

	/**
	 * Denenecek tıklamalar: hedefin her komşusunun hedefe bakan yüzü; hedefte aynı bloktan biri varsa (basamağı
	 * tamamlamak) hedefin kendi yüzleri de. Sağ tıklayınca kendisi bir şey yapan bloklara (sandık, huni, kapı...)
	 * yalnızca eğilerek tıklanır; ötekilere önce eğilmeden, sonra eğilerek (çift sandık eşini buna göre seçer).
	 */
	private static List<Click> candidateClicks(Level level, Player player, BlockPos pos, BlockState target, boolean visibleFacesOnly) {
		Vec3 eye = player.getEyePosition();
		List<Click> plain = new ArrayList<>();
		List<Click> sneaking = new ArrayList<>();
		boolean sameBlockHere = level.getBlockState(pos).is(target.getBlock()) && !Predictions.isUnconfirmed(level, pos);
		for (Direction side : Direction.values()) {
			BlockPos neighbor = pos.relative(side);
			BlockState neighborState = level.getBlockState(neighbor);
			if (isSolidSupport(neighborState) && !Predictions.isUnconfirmed(level, neighbor) && player.isWithinBlockInteractionRange(neighbor, 0.0)) {
				boolean interactive = isInteractive(neighborState.getBlock());
				for (BlockHitResult hit : faceHits(neighbor, side.getOpposite(), eye, visibleFacesOnly)) {
					if (!interactive) {
						plain.add(new Click(hit, false));
					}
					sneaking.add(new Click(hit, true));
				}
			}
			if (sameBlockHere) {
				for (BlockHitResult hit : faceHits(pos, side, eye, visibleFacesOnly)) {
					plain.add(new Click(hit, false));
				}
			}
		}
		plain.addAll(sneaking);
		return plain;
	}

	private static List<BlockHitResult> faceHits(BlockPos block, Direction face, Vec3 eye, boolean visibleFacesOnly) {
		Vec3 faceCenter = faceCenter(block, face);
		if (visibleFacesOnly && !facesEye(faceCenter, face, eye)) {
			return List.of();
		}
		if (face.getAxis().isVertical()) {
			return List.of(new BlockHitResult(faceCenter, face, block, false));
		}
		List<BlockHitResult> hits = new ArrayList<>(SIDE_OFFSETS.length);
		for (double offset : SIDE_OFFSETS) {
			hits.add(new BlockHitResult(faceCenter.add(0.0, offset, 0.0), face, block, false));
		}
		return hits;
	}

	/**
	 * Su kaynağı için kovanın boşaltılacağı bakış. Kova tıklama paketi göndermez; sunucu oyuncunun bakışından ışın
	 * atar ve ilk çarptığı yüzün önüne suyu koyar. Bu yüzden hedefin komşusundaki bir yüze, arada başka blok
	 * olmadan bakılabilmeli. Sandık, basamak gibi su tutabilen bloklara bakılmaz: su onların içine girer.
	 */
	public static @Nullable BucketPlan planBucket(Level level, Player player, BlockPos pos) {
		Vec3 eye = player.getEyePosition();
		double reach = player.blockInteractionRange();
		for (Direction side : Direction.values()) {
			BlockPos neighbor = pos.relative(side);
			BlockState neighborState = level.getBlockState(neighbor);
			if (!isSolidSupport(neighborState) || neighborState.getBlock() instanceof LiquidBlockContainer || Predictions.isUnconfirmed(level, neighbor)) {
				continue;
			}
			Direction face = side.getOpposite();
			Vec3 aim = faceCenter(neighbor, face);
			if (!facesEye(aim, face, eye)) {
				// Kova ışını yüzün arkasından o yüze çarpamaz
				continue;
			}
			Vec3 delta = aim.subtract(eye);
			if (delta.length() > reach) {
				continue;
			}
			float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90.0F;
			float pitch = (float) -(Mth.atan2(delta.y, Math.sqrt(delta.x * delta.x + delta.z * delta.z)) * Mth.RAD_TO_DEG);
			Vec3 end = eye.add(Entity.calculateViewVector(pitch, yaw).scale(reach));
			BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
			if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(neighbor) && hit.getDirection() == face) {
				return new BucketPlan(yaw, pitch);
			}
		}
		return null;
	}

	private static Vec3 faceCenter(BlockPos block, Direction face) {
		return Vec3.atCenterOf(block).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
	}

	/** Göz, yüzün dışa baktığı tarafta mı? (Yüzün arkasındaki göz onu göremez.) */
	private static boolean facesEye(Vec3 faceCenter, Direction face, Vec3 eye) {
		Vec3 toEye = eye.subtract(faceCenter);
		return toEye.x * face.getStepX() + toEye.y * face.getStepY() + toEye.z * face.getStepZ() > 0.0;
	}

	/** Üstüne blok konabilecek blok: hava, sıvı ya da otun üstüne tıklanınca yerine geçilir, onlar sayılmaz. */
	public static boolean isSolidSupport(BlockState state) {
		return !state.isAir() && !state.canBeReplaced() && state.getFluidState().isEmpty();
	}

	/**
	 * Sağ tıklayınca kendisi bir şey yapan blok: sandık, huni, kapı, tekrarlayıcı... Bunlara eğilmeden tıklamak onları
	 * açar ya da ayarlarını değiştirir (sunucu tıklamayı önce bloğa verir).
	 */
	private static boolean isInteractive(Block block) {
		return block instanceof BaseEntityBlock || block instanceof DoorBlock || block instanceof TrapDoorBlock
				|| block instanceof FenceGateBlock || block instanceof ButtonBlock || block instanceof LeverBlock
				|| block instanceof DiodeBlock || block instanceof NoteBlock || block instanceof CraftingTableBlock
				|| block instanceof AnvilBlock || block instanceof GrindstoneBlock || block instanceof StonecutterBlock
				|| block instanceof LoomBlock || block instanceof CartographyTableBlock || block instanceof CakeBlock
				|| block instanceof ComposterBlock || block instanceof AbstractCauldronBlock || block instanceof RespawnAnchorBlock
				|| block instanceof FlowerPotBlock || block instanceof DragonEggBlock || block instanceof CaveVinesBlock
				|| block instanceof SweetBerryBushBlock || block instanceof RedstoneWireBlock;
	}

	private static float[] fineYaws() {
		float[] yaws = new float[16];
		for (int i = 0; i < yaws.length; i++) {
			yaws[i] = i * 22.5F;
		}
		return yaws;
	}
}
