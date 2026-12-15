package com.emre.basefinder.modules.movement;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Yürürken kendiliğinden koşar. "Her yöne koş" açıkken yana ve geriye giderken de koşar (bkz. LocalPlayerHooksMixin:
 * oyun koşmayı yalnızca ileri basılıyken sürdürür), "Açken de koş" açlık çubuğu azken bile koşturur.
 */
public class AutoSprintModule extends Module {
	private static AutoSprintModule instance;

	private final BooleanSetting omni = addSetting(new BooleanSetting("omni", "Her yöne koş", false));
	private final BooleanSetting hungry = addSetting(new BooleanSetting("hungry", "Açken de koş", false));

	public AutoSprintModule() {
		super("autosprint", "AutoSprint", "Yürürken kendiliğinden koşar", Category.MISC, NO_KEY);
		instance = this;
	}

	public static boolean omniSprint() {
		return instance != null && instance.isEnabled() && instance.omni.get();
	}

	public static boolean hungrySprint() {
		return instance != null && instance.isEnabled() && instance.hungry.get();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || player.horizontalCollision || player.isShiftKeyDown() || player.isSwimming()) {
			return;
		}
		if (player.isUnderWater() && !player.getAbilities().flying) {
			return;
		}
		if (!omni.get() && player.zza <= 0.0F) {
			return;
		}
		if (player.input.getMoveVector().length() > 1.0E-5F) {
			player.setSprinting(true);
		}
	}
}
