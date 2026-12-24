package com.emre.basefinder.mixin;

import com.emre.basefinder.gui.UiFont;
import com.emre.basefinder.modules.NameHiderModule;
import com.emre.basefinder.modules.StreamerModeModule;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Font.class)
public class FontMixin {
	/** Düz metin yazımı (menüler, HUD): kendi ad takma adla değiştirilir (bkz. NameHiderModule). */
	@ModifyVariable(method = "prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;", at = @At("HEAD"), argsOnly = true)
	private String basefinder$hideNameInString(String text) {
		return StreamerModeModule.maskCoords(NameHiderModule.filter(text));
	}

	/** Biçimli metin yazımı (sohbet, sekme listesi, isim etiketleri, skor tablosu). */
	@ModifyVariable(method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;",
			at = @At("HEAD"), argsOnly = true)
	private FormattedCharSequence basefinder$hideNameInSequence(FormattedCharSequence text) {
		return StreamerModeModule.maskCoords(NameHiderModule.filter(text));
	}

	/** Menü çizilirken genişlik de menü yazı tipiyle ölçülür; yoksa yerleşim piksel yazıya göre hesaplanırdı (bkz. UiFont). */
	@Inject(method = "width(Ljava/lang/String;)I", at = @At("HEAD"), cancellable = true)
	private void basefinder$uiFontWidth(String str, CallbackInfoReturnable<Integer> cir) {
		if (UiFont.active()) {
			cir.setReturnValue(((Font) (Object) this).width(UiFont.apply(str)));
		}
	}

	@ModifyVariable(method = "width(Lnet/minecraft/network/chat/FormattedText;)I", at = @At("HEAD"), argsOnly = true)
	private FormattedText basefinder$uiFontTextWidth(FormattedText text) {
		return UiFont.active() ? UiFont.apply(text) : text;
	}
}
