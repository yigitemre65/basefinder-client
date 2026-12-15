package com.emre.basefinder.module;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** Modun tüm tuşları Ayarlar > Kontroller ekranında tek bir kategori altında görünür. */
public final class Keybinds {
	public static final KeyMapping.Category CATEGORY =
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath("basefinder", "main"));

	private Keybinds() {
	}

	/** @param id çeviri anahtarının son parçası: key.basefinder.&lt;id&gt; */
	public static KeyMapping register(String id, int defaultKey) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.basefinder." + id, defaultKey, CATEGORY));
	}
}
