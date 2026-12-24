package com.emre.basefinder.modules.world;

import com.emre.basefinder.mixin.MinecraftAccessor;
import net.minecraft.client.Minecraft;

/** Dünya modüllerinin ortak parçaları. */
public final class WorldModules {
	private WorldModules() {
	}

	static void setRightClickDelay(Minecraft mc, int ticks) {
		((MinecraftAccessor) mc).basefinder$setRightClickDelay(ticks);
	}
}
