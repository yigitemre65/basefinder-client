package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.FreecamModule;
import com.emre.basefinder.modules.ZoomModule;
import com.emre.basefinder.modules.visual.FreeLookModule;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Camera;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	/**
	 * alignWithEntity her karede kamerayı oyuncunun gözüne (veya üçüncü şahıs konumuna) yerleştirir.
	 * Sonuna eklenerek, oyun işini bitirdikten sonra konumu ve açıyı freecam'inkiyle değiştiriyoruz.
	 */
	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void basefinder$applyFreecam(float partialTicks, CallbackInfo ci) {
		if (FreecamModule.isActive()) {
			Vec3 position = FreecamModule.position(partialTicks);
			setPosition(position.x, position.y, position.z);
			setRotation(FreecamModule.yaw(), FreecamModule.pitch());
		}
	}

	/**
	 * Oyunun hesapladığı görüş açısı (ayar, koşma, iksir etkileri dahil) Zoom'un böleniyle küçültülür.
	 * En sonda yapılır ki oyunun kendi etkileri yakınlaştırmayla çarpışmasın, üstüne binsin.
	 */
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void basefinder$applyZoom(float partialTicks, CallbackInfoReturnable<Float> cir) {
		float divisor = ZoomModule.divisor(partialTicks);
		if (divisor != 1.0F) {
			cir.setReturnValue(cir.getReturnValue() / divisor);
		}
	}

	/** Free Look: kamera oyuncunun bakışı yerine modülün açısıyla kurulur; üçüncü şahıs uzaklığı da bu açıyla hesaplanır. */
	@ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	private float basefinder$freeLookYaw(float original) {
		return FreeLookModule.isActive() ? FreeLookModule.yaw() : original;
	}

	@ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	private float basefinder$freeLookPitch(float original) {
		return FreeLookModule.isActive() ? FreeLookModule.pitch() : original;
	}

}
