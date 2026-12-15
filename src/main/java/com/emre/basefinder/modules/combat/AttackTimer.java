package com.emre.basefinder.modules.combat;

import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.Setting;
import net.minecraft.client.player.LocalPlayer;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * Savaş modüllerinin vuruş zamanlaması. Hız 0 iken oyunun saldırı dolumu tamamlanınca vurulur (en çok hasar);
 * 1-20 arası saniyedeki vuruş sayısıdır. Sapma, vuruş aralığını rastgele uzatıp kısaltarak düzenli tıklamayı arayan
 * hile korumalarını şaşırtır.
 */
final class AttackTimer {
	private final IntSetting cps;
	private final IntSetting randomMs;
	private long nextAttack;

	AttackTimer(Consumer<Setting<?>> register) {
		cps = new IntSetting("cps", "Vuruş hızı (0 = dolum bitince)", 0, 0, 20, 1);
		randomMs = new IntSetting("randms", "Hız sapması (ms)", 100, 0, 1000, 50);
		register.accept(cps);
		register.accept(randomMs);
	}

	boolean ready(LocalPlayer player) {
		if (System.currentTimeMillis() < nextAttack) {
			return false;
		}
		return cps.get() > 0 || player.getAttackStrengthScale(0.0F) >= 1.0F;
	}

	void reset() {
		int spread = randomMs.get();
		long offset = spread == 0 ? 0 : ThreadLocalRandom.current().nextLong(-spread, spread + 1);
		long base = cps.get() > 0 ? 1000L / cps.get() : 0L;
		nextAttack = System.currentTimeMillis() + Math.max(0L, base + offset);
	}
}
