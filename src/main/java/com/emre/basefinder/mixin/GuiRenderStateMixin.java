package com.emre.basefinder.mixin;

import com.emre.basefinder.gui.Quads;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dörtgen gruplarının örnek parçasını yakalar (bkz. {@link Quads}). */
@Mixin(GuiRenderState.class)
public abstract class GuiRenderStateMixin {
	@Inject(method = "addGuiElement", at = @At("HEAD"), cancellable = true)
	private void basefinder$capture(GuiElementRenderState element, CallbackInfo ci) {
		if (Quads.capture(element)) {
			ci.cancel();
		}
	}
}
