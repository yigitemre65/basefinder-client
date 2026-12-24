package com.emre.basefinder.pvp;

import net.minecraft.util.RandomSource;

/**
 * PvP eylemlerinin temposu: sunucuya giden paketler oyuncunun tıklayınca göndereceklerinin aynısı kalsın diye
 * tick başına en fazla bir etkileşim (totem değişimi, kristal koy/kır, kılıç vuruşu) yapılır; isteğe bağlı rastgele
 * bekleme de eklenir.
 *
 * Bu, belirli bir anti-cheat'i aşmak için paket hilesi değildir. Menzil ve vuruş dolumu oyunun kendi sınırındadır.
 */
public final class PvpTiming {
	public static final int VANILLA = 0;
	public static final int UNEVEN = 1;
	public static final int SLOW = 2;
	public static final String[] NAMES = {"Vanilla paket", "Düzensiz aralık", "Yavaş"};

	private int wait;
	private boolean usedThisTick;

	public void beginTick() {
		usedThisTick = false;
		if (wait > 0) {
			wait--;
		}
	}

	public boolean busy() {
		return wait > 0 || usedThisTick;
	}

	public void mark(int tempo, RandomSource random) {
		usedThisTick = true;
		wait = switch (tempo) {
			case SLOW -> 2 + random.nextInt(3);
			case UNEVEN -> random.nextInt(3);
			default -> 0;
		};
	}

	public void reset() {
		wait = 0;
		usedThisTick = false;
	}
}
