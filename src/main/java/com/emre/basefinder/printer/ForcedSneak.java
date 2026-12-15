package com.emre.basefinder.printer;

/**
 * Yazıcının istemci tarafındaki "eğiliyor" taklidi. Açıkken LocalPlayer.isShiftKeyDown true döner (bkz.
 * LocalPlayerMixin); yalnızca bir yerleştirmenin hesaplandığı ya da tıklandığı satırlar boyunca açık tutulur, o
 * arada oyuncunun hareketi ya da kamerası işlenmez.
 *
 * Sandık, huni, dağıtıcı gibi bloklara eğilmeden tıklamak onları açar; eğilince tıklama arkadaki bloğu koyar. Çift
 * sandığın hangi komşuyla birleşeceği de eğilmeye bağlıdır.
 */
public final class ForcedSneak {
	private static boolean active;

	private ForcedSneak() {
	}

	public static boolean isActive() {
		return active;
	}

	public static void set(boolean value) {
		active = value;
	}
}
