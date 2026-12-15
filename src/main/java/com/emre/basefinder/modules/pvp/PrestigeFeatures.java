package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.module.ModuleManager;

/**
 * Prestige Client'ın modül listesindeki açıklamalardan yola çıkılarak sıfırdan yazılan görüntü özellikleri (Prestige'in
 * kodu ya da arayüzü kullanılmadı).
 */
public final class PrestigeFeatures {
	private PrestigeFeatures() {
	}

	public static void register(ModuleManager modules) {
		modules.register(new CombatVisuals.TargetRendererModule());
		modules.register(new CombatVisuals.JumpCirclesModule());
		modules.register(new CombatVisuals.HitEffectModule());
		modules.register(new CombatVisuals.TrailsModule());
	}
}
