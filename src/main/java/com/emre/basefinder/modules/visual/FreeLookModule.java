package com.emre.basefinder.modules.visual;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.util.Keys;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/**
 * Kamerayı oyuncunun kafasından ayırıp etrafında döndürür: fare kamerayı çevirir, oyuncu baktığı yöne bakmaya ve
 * yürümeye devam eder. Üçüncü şahıs kamerası, oyuncunun bakışı yerine bu modülün açısıyla kurulur (bkz. CameraMixin);
 * kamera uzaklığı ve duvara çarpma oyunun kendi hesabıyla aynıdır. Kapanınca eski kamera görünümüne dönülür.
 */
public class FreeLookModule extends Module {
	/** Oyunun fare hassasiyetiyle aynı ölçek (LocalPlayer.turn'deki 0.15). */
	private static final float TURN_SCALE = 0.15F;

	private static FreeLookModule instance;

	private final BooleanSetting hold = addSetting(new BooleanSetting("hold", "Tuşu bırakınca kapansın", true));

	private float yaw;
	private float pitch;
	private @Nullable CameraType previous;

	public FreeLookModule() {
		super("freelook", "Free Look", "Tuşa basılıyken kamerayı oyuncunun etrafında serbestçe döndürürsün", Category.RENDER, NO_KEY);
		instance = this;
	}

	public static boolean isActive() {
		return instance != null && instance.isEnabled();
	}

	public static float yaw() {
		return instance.yaw;
	}

	public static float pitch() {
		return instance.pitch;
	}

	public static void turn(double deltaX, double deltaY) {
		instance.yaw += (float) deltaX * TURN_SCALE;
		instance.pitch = Mth.clamp(instance.pitch + (float) deltaY * TURN_SCALE, -90.0F, 90.0F);
	}

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			setEnabled(false);
			return;
		}
		yaw = mc.player.getYRot();
		pitch = mc.player.getXRot();
		previous = mc.options.getCameraType();
		mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
	}

	@Override
	protected void onDisable() {
		if (previous != null) {
			Minecraft.getInstance().options.setCameraType(previous);
			previous = null;
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.player == null || (hold.get() && !keyMapping().isUnbound() && !Keys.isPhysicallyDown(keyMapping()))) {
			setEnabled(false);
		}
	}
}
