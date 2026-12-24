package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.FreecamModule;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// ClientInput'u extend etmek, KeyboardInput'un miras aldığı protected moveVector alanına erişmemizi sağlar
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
	/**
	 * Oyun tuşları okuduktan hemen sonra: freecam açıksa basılan tuşları kameraya ver
	 * ve oyuncuya "hiçbir tuşa basılmıyor" de. Böylece oyuncu yerinde kalır.
	 */
	@Inject(method = "tick", at = @At("TAIL"))
	private void basefinder$redirectToFreecam(CallbackInfo ci) {
		if (FreecamModule.isActive()) {
			FreecamModule.captureInput(this.keyPresses);
			this.keyPresses = Input.EMPTY;
			this.moveVector = Vec2.ZERO;
			// Freecam açılırken basılı olan tuşlar oyuncuya verilmeye devam eder (W ile yürüyerek kazmak gibi)
			Input held = FreecamModule.heldInput();
			if (held != Input.EMPTY) {
				this.keyPresses = held;
				this.moveVector = FreecamModule.heldMoveVector();
			}
		}
	}
}
