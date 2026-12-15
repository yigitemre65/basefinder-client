package com.emre.basefinder.util;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Kamerayı her karede hedefe doğru yumuşakça çevirir (AimAssist, KillauraLegit). Modüller her tick hedef bakışı ve
 * dönüş hızını bildirir; fare dönüşü (bkz. MouseHandlerMixin) her karede bu hıza göre biraz daha yaklaştırır.
 * Hedef bildirilmeyen tick'te dönüş durur.
 */
public final class AimControl {
	private static boolean active;
	private static float targetYaw;
	private static float targetPitch;
	private static float degreesPerSecond;
	/** Fare girişinin ne kadarı geçsin (1 = tamamı, 0 = hiç). */
	private static float mouseFactor = 1.0F;
	/** Dikey dönüşün yatay dönüşe oranı (insan nişanı yukarı aşağı daha az oynar). */
	private static float pitchFactor = 1.0F;
	private static int ticksLeft;
	private static long lastFrame;
	/** Kalan açının saniyede ne kadar hızla kapandığı (üstel yaklaşma katsayısı). */
	private static final double EASE_PER_SECOND = 10.0;
	private static final double MIN_SPEED = 30.0;

	private AimControl() {
	}

	/** Bu tick (ve bir sonraki) hedef bakış. */
	public static void aim(float yaw, float pitch, float speedDegPerSec, float mouseInputFactor) {
		aim(yaw, pitch, speedDegPerSec, mouseInputFactor, 1.0F);
	}

	/** @param verticalFactor dikey dönüşün hızı, yatayın bu oranı (0-1) */
	public static void aim(float yaw, float pitch, float speedDegPerSec, float mouseInputFactor, float verticalFactor) {
		pitchFactor = verticalFactor;
		active = true;
		targetYaw = yaw;
		targetPitch = pitch;
		degreesPerSecond = speedDegPerSec;
		mouseFactor = mouseInputFactor;
		ticksLeft = 2;
	}

	/** Her client tick'in sonunda: hedef yenilenmezse iki tick sonra dönüş biter. */
	public static void tick() {
		if (ticksLeft > 0 && --ticksLeft == 0) {
			active = false;
		}
	}

	public static boolean isActive() {
		return active;
	}

	public static double mouseFactor() {
		return active ? mouseFactor : 1.0;
	}

	/** Fare oyuncuyu döndürdükten sonra her karede çağrılır. */
	public static void onFrame(LocalPlayer player) {
		long now = System.nanoTime();
		double seconds = lastFrame == 0 ? 0.0 : Math.min(0.1, (now - lastFrame) / 1.0E9);
		lastFrame = now;
		if (!active) {
			return;
		}
		// Uzaktayken hızlı, yaklaştıkça yavaşlayarak döner (sabit hızla gidip hedefte aniden durmak yapay görünür);
		// "degreesPerSecond" üst sınırdır, en az saniyede MIN_SPEED derece gidilir ki son birkaç derece sürünmesin
		double remaining = Rotations.angle(player.getYRot(), player.getXRot(), targetYaw, targetPitch);
		double eased = Math.max(remaining * (1.0 - Math.exp(-EASE_PER_SECOND * seconds)), MIN_SPEED * seconds);
		float maxStep = (float) Math.min(degreesPerSecond * seconds, eased);
		float[] next = Rotations.turnTowards(player.getYRot(), player.getXRot(), targetYaw, targetPitch, maxStep);
		float pitchStep = Mth.clamp(next[1] - player.getXRot(), -maxStep * pitchFactor, maxStep * pitchFactor);
		player.setYRot(next[0]);
		player.setXRot(Mth.clamp(player.getXRot() + pitchStep, -90.0F, 90.0F));
	}
}
