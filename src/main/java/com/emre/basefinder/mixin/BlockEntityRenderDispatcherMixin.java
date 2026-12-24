package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.FarmOptimizerModule;
import com.emre.basefinder.modules.RenderOptimizerModule;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntityRenderDispatcher.class)
public class BlockEntityRenderDispatcherMixin {
	/**
	 * Pistonun ittiği blok, hareket boyunca her karede yeniden çizilen bir blok varlığıdır; yüzlerce pistonlu farmda
	 * pahalıdır. Farm Optimizer açıkken bu ara kareler atlanır: blok hareket bitince yeni yerinde belirir.
	 */
	@Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true)
	private void basefinder$skipPistonAnimation(BlockEntity blockEntity, float partialTicks, ModelFeatureRenderer.CrumblingOverlay breakProgress,
			boolean isGloballyRendered, CallbackInfoReturnable<BlockEntityRenderState> cir) {
		if (blockEntity instanceof PistonMovingBlockEntity && FarmOptimizerModule.hidesPistons()) {
			cir.setReturnValue(null);
			return;
		}
		// Render Optimizer: uzaktaki sandık, tabela, sancak, kafa çizilmez
		if (RenderOptimizerModule.hidesBlockEntity(blockEntity)) {
			cir.setReturnValue(null);
		}
	}
}
