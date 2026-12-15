package com.emre.basefinder.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tuşu atanmamış bütün tuş atamaları oyunda "bilinmeyen tuş"a (kod -1) bağlı durur. Bazı dizüstülerde Fn gibi
 * tuşlar da bu kodla gelir; oyun o zaman bu basışı tuşsuz her atamaya iletir ve tuşu olmayan bütün modüller birden
 * açılıp kapanırdı. Bilinmeyen tuşa basmak hiçbir atamayı tetiklemez.
 */
@Mixin(KeyMapping.class)
public class KeyMappingMixin {
	@Inject(method = "click", at = @At("HEAD"), cancellable = true)
	private static void basefinder$ignoreUnknownClick(InputConstants.Key key, CallbackInfo ci) {
		if (key.equals(InputConstants.UNKNOWN)) {
			ci.cancel();
		}
	}

	@Inject(method = "set", at = @At("HEAD"), cancellable = true)
	private static void basefinder$ignoreUnknownSet(InputConstants.Key key, boolean state, CallbackInfo ci) {
		if (key.equals(InputConstants.UNKNOWN)) {
			ci.cancel();
		}
	}
}
