package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.FarmOptimizerModule;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
public class SoundManagerMixin {
	/** Farm Optimizer'ın ses filtresi: aynı sesin üst üste gelen fazlası hiç başlatılmaz. */
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void basefinder$filterRepeatedSounds(SoundInstance instance, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		if (FarmOptimizerModule.mutes(instance)) {
			cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
		}
	}
}
