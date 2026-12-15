package com.emre.basefinder.mixin;

import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.modules.FreecamModule;
import com.emre.basefinder.scan.StorageMemory;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Oyuncunun vuruş ve kazma anları modüllere haber verilir. */
@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
	/** Pro PvP elma yerken sağ tık basılı değil; oyun "bırakıldı" deyip yemeyi kesmesin (bkz. ProPvpModule.keepsEating). */
	@Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
	private void basefinder$keepEating(Player player, CallbackInfo ci) {
		if (com.emre.basefinder.modules.pvp.ProPvpModule.keepsEating()) {
			ci.cancel();
		}
	}

	/** Bloğa vurmaya devam edilirken (her tick). */
	@Inject(method = "continueDestroyBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getId()I", ordinal = 0))
	private void basefinder$breakingProgress(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
		ModuleManager modules = ModuleManager.instance();
		if (modules != null) {
			modules.onBlockBreakingProgress(Minecraft.getInstance(), pos, direction);
		}
	}

	/** Oyuncu bir bloğu kırdı (istemcideki tahmin): kırılan depo hafızadan da silinir, hayalet kutusu kalmaz. */
	@Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"))
	private void basefinder$destroyBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		StorageMemory.forget(pos);
		FreecamModule.onBlockDestroyed(pos);
	}

	/** Saldırı paketinden hemen önce. */
	@Inject(method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
	private void basefinder$beforeAttack(Player player, Entity target, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		ModuleManager modules = ModuleManager.instance();
		if (player == mc.player && modules != null) {
			modules.onAttackEntity(mc, target);
		}
	}
}
