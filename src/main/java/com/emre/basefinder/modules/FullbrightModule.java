package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import net.minecraft.client.Minecraft;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Karanlık yerleri tam aydınlık gösterir. Gerçek ışık seviyelerine dokunmaz;
 * sadece ışık haritası (lightmap) hesaplanırken LightmapMixin araya girer.
 */
public class FullbrightModule extends Module {
	private static final float PERCENT = 100.0F;
	private static volatile boolean active;
	/** Karanlığın ne kadarının giderileceği (0-1); 1 tam aydınlık. Çizim thread'i okur. */
	private static volatile float intensity = 1.0F;

	private final IntSetting strength = addSetting(new IntSetting("strength", "Parlaklık (%)", 100, 20, 100, 10));

	public FullbrightModule() {
		super("fullbright", "Fullbright", "Her yeri tam aydınlık gösterir", Category.RENDER, InputConstants.KEY_G);
	}

	public static boolean isActive() {
		return active;
	}

	public static float intensity() {
		return intensity;
	}

	@Override
	public void onTick(Minecraft mc) {
		intensity = strength.get() / PERCENT;
	}

	@Override
	protected void onEnable() {
		active = true;
	}

	@Override
	protected void onDisable() {
		active = false;
	}
}
