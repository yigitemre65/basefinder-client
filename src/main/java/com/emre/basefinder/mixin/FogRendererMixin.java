package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.NoFogModule;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
	/**
	 * setupFog bu karenin sis mesafelerini hesaplar. Ortam sisi (Nether, lav, su) "environmental" alanlarındadır;
	 * başlangıcı ve bitişi sonsuza itilince hiç devreye girmez. Çizim mesafesi sisi ayrı alanlardadır ve dokunulmaz.
	 */
	@Inject(method = "setupFog", at = @At("RETURN"))
	private void basefinder$removeFog(Camera camera, int renderDistanceInChunks, DeltaTracker deltaTracker, float darkenWorldAmount,
			ClientLevel level, CallbackInfoReturnable<FogData> cir) {
		// Körlük ve karanlık bir etkidir, ortam değil: onları kaldırmak bu modülün işi değil
		if (camera.entity() instanceof LivingEntity living && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) {
			return;
		}
		if (NoFogModule.removes(camera.getFluidInCamera())) {
			FogData fog = cir.getReturnValue();
			fog.environmentalStart = Float.MAX_VALUE;
			fog.environmentalEnd = Float.MAX_VALUE;
		}
	}
}
