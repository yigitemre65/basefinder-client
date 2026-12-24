package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.FarmOptimizerModule;
import com.emre.basefinder.modules.XRayModule;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla chunk mesh derleyicisinde Farm Optimizer'ın gizlediği bloklar ve X-Ray kafes modelleri. (Sodium kuruluysa bu sınıf kullanılmaz,
 * aynı mantık sodium paketindeki mixin'le uygulanır.)
 */
@Mixin(SectionCompiler.class)
public class SectionCompilerMixin {
	/** Gizlenecek blokları "modeli yok" gibi göster; derleyici bunları mesh'e hiç eklemez. */
	@WrapOperation(
			method = "compile",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getRenderShape()Lnet/minecraft/world/level/block/RenderShape;"))
	private RenderShape basefinder$hideBlocks(BlockState state, Operation<RenderShape> original) {
		return FarmOptimizerModule.hidesBlock(state) ? RenderShape.INVISIBLE : original.call(state);
	}

	/** X-Ray: dolu bloklar kafes modeliyle çizilir. */
	@WrapOperation(
			method = "compile",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockStateModelSet;get(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;"))
	private BlockStateModel basefinder$cageModel(BlockStateModelSet models, BlockState state, Operation<BlockStateModel> original) {
		return XRayModule.model(state, original.call(models, state));
	}

	/**
	 * X-Ray: kafes blokları opak sayılmaz; yoksa oyun kayayla kapalı section'ların arkasını hiç çizmez (occlusion culling)
	 * ve yer altındaki boşluklar görünmez.
	 */
	@WrapOperation(
			method = "compile",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isSolidRender()Z"))
	private boolean basefinder$seeThroughCages(BlockState state, Operation<Boolean> original) {
		return !XRayModule.isCage(state) && original.call(state);
	}
}
