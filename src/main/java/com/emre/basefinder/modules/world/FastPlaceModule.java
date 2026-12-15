package com.emre.basefinder.modules.world;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import net.minecraft.client.Minecraft;

/** Sağ tık basılıyken blokları beklemeden art arda koyarsın (oyun normalde her koyuşta 4 tick bekler). */
public class FastPlaceModule extends Module {
	public FastPlaceModule() {
		super("fastplace", "FastPlace", "Blokları beklemeden art arda koyarsın", Category.MISC, NO_KEY);
	}

	@Override
	public void onTick(Minecraft mc) {
		WorldModules.setRightClickDelay(mc, 0);
	}
}
