package com.emre.basefinder.mixin;

import com.emre.basefinder.gui.UiFont;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.IOException;
import java.io.InputStream;

/** Cam menünün yazı tipi jar'da yoktur: Windows'ta kurulu Segoe UI okunur, bulunamazsa jar'daki Poppins (bkz. UiFont). */
@Mixin(TrueTypeGlyphProviderDefinition.class)
public class SystemFontMixin {
	@Redirect(method = "load", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/packs/resources/ResourceManager;open(Lnet/minecraft/resources/Identifier;)Ljava/io/InputStream;"))
	private InputStream basefinder$openSystemFont(ResourceManager resources, Identifier id) throws IOException {
		return UiFont.open(resources, id);
	}
}
