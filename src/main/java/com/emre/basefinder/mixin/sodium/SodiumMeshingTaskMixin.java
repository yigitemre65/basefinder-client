package com.emre.basefinder.mixin.sodium;

import com.emre.basefinder.modules.FarmOptimizerModule;
import com.emre.basefinder.modules.XRayModule;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * SectionCompilerMixin'in Sodium karşılığı (Farm Optimizer ve X-Ray kafesi). Sodium chunk mesh'lerini kendi sınıfıyla derlediği için
 * vanilla mixin'i orada etkisizdir.
 *
 * - @Pseudo + targets: Sodium'a derleme zamanında bağımlı değiliz; Sodium kurulu değilse mixin sessizce atlanır.
 * - require = 0: Sodium güncellenip bu metot değişirse oyun çökmez, sadece Farm Optimizer ve X-Ray Sodium'da çalışmaz.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask")
public class SodiumMeshingTaskMixin {
	@WrapOperation(
			method = "execute",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getRenderShape()Lnet/minecraft/world/level/block/RenderShape;"),
			require = 0)
	private RenderShape basefinder$hideBlocks(BlockState state, Operation<RenderShape> original) {
		return FarmOptimizerModule.hidesBlock(state) ? RenderShape.INVISIBLE : original.call(state);
	}

	/** X-Ray: dolu bloklar kafes modeliyle çizilir. */
	@WrapOperation(
			method = "execute",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockStateModelSet;get(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;"),
			require = 0)
	private BlockStateModel basefinder$cageModel(BlockStateModelSet models, BlockState state, Operation<BlockStateModel> original) {
		return XRayModule.model(state, original.call(models, state));
	}

	/**
	 * X-Ray: kafes blokları opak sayılmaz; yoksa oyun kayayla kapalı section'ların arkasını hiç çizmez (occlusion culling)
	 * ve yer altındaki boşluklar görünmez.
	 */
	@WrapOperation(
			method = "execute",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isSolidRender()Z"),
			require = 0)
	private boolean basefinder$seeThroughCages(BlockState state, Operation<Boolean> original) {
		return !XRayModule.isCage(state) && original.call(state);
	}
}
