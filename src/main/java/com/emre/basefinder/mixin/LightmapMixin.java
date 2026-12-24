package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.FullbrightModule;
import com.emre.basefinder.modules.XRayModule;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public class LightmapMixin {
	/**
	 * Lightmap shader'ı ortam ışığını max(AmbientColor, NightVisionColor * NightVisionFactor) olarak hesaplar.
	 * Gece görüşünü beyaz ve tam şiddette vermek, ışık seviyesi 0 olan blokları bile tam parlak yapar.
	 */
	@Inject(method = "extract", at = @At("TAIL"))
	private void basefinder$applyFullbright(LightmapRenderState renderState, float partialTicks, CallbackInfo ci) {
		if (FullbrightModule.isActive() || XRayModule.isActive()) {
			// X-Ray tam parlaklık ister (kafesler karanlık yer altında da seçilsin); tek başına Fullbright ayarındaki kadar
			renderState.nightVisionEffectIntensity = XRayModule.isActive() ? 1.0F : FullbrightModule.intensity();
			renderState.nightVisionColor = LightmapRenderStateExtractor.WHITE;
		}
	}
}
