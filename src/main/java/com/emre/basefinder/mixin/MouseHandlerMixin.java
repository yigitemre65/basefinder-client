package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.FreecamModule;
import com.emre.basefinder.modules.visual.FreeLookModule;
import com.emre.basefinder.util.AimControl;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	/**
	 * Freecam ve Free Look açıkken fare oyuncunun kafasını değil kamerayı döndürür. AimAssist / KillauraLegit nişan alırken fare
	 * girişi (istenirse azaltılarak) uygulanır, ardından kamera hedefe doğru bu karenin payı kadar döndürülür; oyun bu
	 * metodu fare kıpırdamasa da her karede çağırır.
	 */
	@WrapOperation(
			method = "turnPlayer",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void basefinder$turnFreecam(LocalPlayer player, double deltaX, double deltaY, Operation<Void> original) {
		if (FreecamModule.isActive()) {
			FreecamModule.turn(deltaX, deltaY);
			return;
		}
		if (FreeLookModule.isActive()) {
			FreeLookModule.turn(deltaX, deltaY);
			return;
		}
		double factor = AimControl.mouseFactor();
		original.call(player, deltaX * factor, deltaY * factor);
		AimControl.onFrame(player);
	}
}
