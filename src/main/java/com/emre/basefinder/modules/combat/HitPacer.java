package com.emre.basefinder.modules.combat;

import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.Setting;
import net.minecraft.client.player.LocalPlayer;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * İki vuruş arasındaki süre. Hız 0 iken silahın dolumu, değilse saniyedeki vuruş sayısı belirler; ikisi de her vuruşta
 * rastgele kaydırılır ki aralıklar hep aynı olmasın. Dolum beklenirken kayma vuruşu yalnızca geciktirebilir: erken
 * vuruş hasarı düşürür.
 */
final class HitPacer {
	private static final double TICK_MS = 50.0;

	private final IntSetting perSecond;
	private final IntSetting spread;
	private boolean struck;
	/** Son vuruşun zamanı; bir tick'ten az gecikmişse planlanan zamanı (bkz. {@link #onHit}). */
	private double lastHit;
	/** Şu anki aralığın kayması; vuruş başına bir kez seçilir, her soruşta değişmez. */
	private double shift;

	HitPacer(Consumer<Setting<?>> register) {
		perSecond = new IntSetting("cps", "Vuruş hızı (vuruş/sn, 0 = dolum bitince)", 0, 0, 20, 1);
		spread = new IntSetting("randms", "Hız sapması (ms)", 100, 0, 1000, 10);
		register.accept(perSecond);
		register.accept(spread);
	}

	/** Geçmişi unutur: ilk vuruş aralık beklemez. */
	void reset() {
		struck = false;
	}

	boolean ready(LocalPlayer player) {
		if (perSecond.get() == 0 && player.getAttackStrengthScale(0.0F) < 1.0F) {
			return false;
		}
		return !struck || now() >= dueAt(player);
	}

	/**
	 * Vuruş yapıldı, yeni aralık başlar. Vuruşlar yalnızca tick'lerde yapılabildiği için her biri biraz gecikir; aralık
	 * planlanan zamandan sayılmazsa bu gecikmeler birikir ve saniyede 15 vuruş 10'a düşer.
	 */
	void onHit(LocalPlayer player) {
		double now = now();
		double due = struck ? dueAt(player) : now;
		lastHit = now >= due && now - due < TICK_MS ? due : now;
		struck = true;
		int range = spread.get();
		shift = ThreadLocalRandom.current().nextInt(-range, range + 1);
	}

	private double dueAt(LocalPlayer player) {
		double interval = perSecond.get() == 0 ? player.getCurrentItemAttackStrengthDelay() * TICK_MS : 1000.0 / perSecond.get();
		return lastHit + Math.max(0.0, interval + shift);
	}

	private static double now() {
		return System.nanoTime() / 1.0E6;
	}
}
