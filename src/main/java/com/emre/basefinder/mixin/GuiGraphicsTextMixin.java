package com.emre.basefinder.mixin;

import com.emre.basefinder.gui.Quads;
import com.emre.basefinder.gui.Smooth;
import com.emre.basefinder.gui.UiFont;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Menü çizilirken (bkz. UiFont) düz ve biçimli metinler menü yazı tipiyle yazılır. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsTextMixin implements Quads.GuiState {
	@Shadow
	@Final
	private GuiRenderState guiRenderState;

	@Override
	public void basefinder$addElement(GuiElementRenderState element) {
		guiRenderState.addGuiElement(element);
	}

	@Shadow
	public abstract void text(Font font, Component str, int x, int y, int color, boolean dropShadow);

	@Inject(method = "text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V", at = @At("HEAD"), cancellable = true)
	private void basefinder$uiFontString(Font font, @Nullable String str, int x, int y, int color, boolean dropShadow, CallbackInfo ci) {
		if (str != null && UiFont.active()) {
			text(font, UiFont.apply(str), x, y, color, dropShadow);
			ci.cancel();
		}
	}

	@ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V", at = @At("HEAD"), argsOnly = true)
	private Component basefinder$uiFontComponent(Component str) {
		return UiFont.active() ? UiFont.apply(str) : str;
	}

	/** Cam panel belirirken yazıları da onunla birlikte belirir (bkz. Smooth.fade). */
	@ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
	private int basefinder$fadeText(int color) {
		return Smooth.tint(color);
	}
}
