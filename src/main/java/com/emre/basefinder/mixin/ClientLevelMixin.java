package com.emre.basefinder.mixin;

import com.emre.basefinder.scan.ChunkTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
public class ClientLevelMixin {
	/**
	 * Sunucunun tekli ve toplu blok güncelleme paketlerinin ikisi de bu metottan geçer (chunk'ın ilk yüklenişi geçmez).
	 * Tarama yapan modüller değişen chunk'ı hemen yeniden tarar.
	 */
	@Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
	private void basefinder$onServerBlockUpdate(BlockPos pos, BlockState blockState, int updateFlag, CallbackInfo ci) {
		ClientLevel level = (ClientLevel) (Object) this;
		ChunkTracker.onServerBlockUpdate(level, pos, blockState);
	}
}
