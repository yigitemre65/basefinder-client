package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.FarmOptimizerModule;
import com.emre.basefinder.modules.RenderOptimizerModule;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
	/** Farm Optimizer'ın gizlediği parçacıklar (patlama) hiç oluşturulmaz: çizilmedikleri gibi tick maliyetleri de olmaz. */
	@Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
	private void basefinder$skipFarmParticles(ParticleOptions options, double x, double y, double z, double xa, double ya, double za,
			CallbackInfoReturnable<Particle> cir) {
		if (FarmOptimizerModule.hidesParticle(options) || RenderOptimizerModule.hidesParticles()) {
			cir.setReturnValue(null);
		}
	}
}
