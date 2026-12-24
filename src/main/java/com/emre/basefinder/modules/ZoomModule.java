package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Keybinds;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * Tuşa basılı tutulduğu sürece görüşü yakınlaştırır (dürbün gibi, ama eşyasız ve kenar karartması olmadan).
 *
 * Modülün kendi tuşu özelliği açıp kapatır; yakınlaştırmanın ayrı bir "basılı tut" tuşu vardır (varsayılan C).
 * Yakınlaştırma oyunun görüş açısını (FOV) bölerek yapılır (bkz. CameraMixin): 4x, 70 derecelik görüşü 17,5 dereceye
 * indirir. Geçiş yumuşaktır; ani FOV değişimi baş döndürür.
 */
public class ZoomModule extends Module {
	/** Her tick hedefe olan farkın bu kadarı kapanır: geçiş yaklaşık çeyrek saniye sürer. */
	private static final float SMOOTHING = 0.5F;
	private static final float NO_ZOOM = 1.0F;

	/** Görüş açısının bölüneceği sayı, bu ve bir önceki tick için; aradaki kareler ikisinin arasını kullanır. */
	private static float divisor = NO_ZOOM;
	private static float previousDivisor = NO_ZOOM;

	private final IntSetting level = addSetting(new IntSetting("level", "Yakınlaştırma (x)", 4, 2, 10, 1));
	private final BooleanSetting smooth = addSetting(new BooleanSetting("smooth", "Yumuşak geçiş", true));
	private final KeyMapping holdKey = Keybinds.register("zoomhold", InputConstants.KEY_C);

	public ZoomModule() {
		super("zoom", "Zoom", "Tuşa (varsayılan C) basılı tutunca görüşü yakınlaştırır",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
	}

	/** Bu karede görüş açısının bölüneceği sayı; yakınlaştırma yokken 1. */
	public static float divisor(float partialTick) {
		return Mth.lerp(partialTick, previousDivisor, divisor);
	}

	@Override
	protected void onDisable() {
		divisor = NO_ZOOM;
		previousDivisor = NO_ZOOM;
	}

	@Override
	public void onTick(Minecraft mc) {
		// Bir ekran (envanter, sohbet) açıkken tuşa basmak yazı yazmaktır, yakınlaştırmak değil
		float target = holdKey.isDown() && mc.gui.screen() == null ? level.get() : NO_ZOOM;
		previousDivisor = divisor;
		divisor = smooth.get() ? divisor + (target - divisor) * SMOOTHING : target;
		// Hedefe çok yaklaşınca tam değere oturt: sonsuza kadar küçülen bir fark her karede boşuna hesap yaptırır
		if (Math.abs(divisor - target) < 0.01F) {
			divisor = target;
		}
	}
}
