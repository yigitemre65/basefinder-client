package com.emre.basefinder.modules.world;

import com.emre.basefinder.mixin.MinecraftAccessor;
import com.emre.basefinder.mixin.MultiPlayerGameModeAccessor;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import net.minecraft.client.Minecraft;

/** Dünya modüllerinin ortak parçaları. */
public final class WorldModules {
	private WorldModules() {
	}

	/** Kendi başına blok kıran modüllerin işareti: biri açılınca diğerleri kapanır, yoksa aynı anda başka bloklara vururlar. */
	interface Miner {
	}

	static void disableOtherMiners(Module self) {
		for (Module module : ModuleManager.instance().all()) {
			if (module != self && module instanceof Miner) {
				module.setEnabled(false);
			}
		}
	}

	static int rightClickDelay(Minecraft mc) {
		return ((MinecraftAccessor) mc).basefinder$getRightClickDelay();
	}

	static void setRightClickDelay(Minecraft mc, int ticks) {
		((MinecraftAccessor) mc).basefinder$setRightClickDelay(ticks);
	}

	/** Yarıda kalan kırmayı bırakır (modül kapanırken vurulan bloğun kırılma çatlakları kalmasın). */
	static void stopBreaking(Minecraft mc) {
		if (mc.gameMode != null) {
			((MultiPlayerGameModeAccessor) mc.gameMode).basefinder$setDestroying(true);
			mc.gameMode.stopDestroyBlock();
		}
	}
}
