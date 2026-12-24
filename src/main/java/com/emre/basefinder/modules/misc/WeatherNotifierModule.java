package com.emre.basefinder.modules.misc;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.mixin.LevelWeatherAccessor;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;

/**
 * Yağmur ya da fırtına başlayınca ve bitince haber verir. Sunucunun bildirdiği hava okunur; NoWeather yağmuru
 * ekrandan kaldırsa da haber gelir. Dünyaya girildikten sonraki ilk 5 saniyedeki hava haber sayılmaz.
 */
public class WeatherNotifierModule extends Module {
	private static final int COLOR_RAIN = 0xFF5AA0FF;
	private static final int COLOR_THUNDER = 0xFFFFD040;

	private final BooleanSetting rain = addSetting(new BooleanSetting("rain", "Yağmur", true));
	private final BooleanSetting thunder = addSetting(new BooleanSetting("thunder", "Fırtına", true));
	private final BooleanSetting stops = addSetting(new BooleanSetting("stops", "Bitince de haber ver", true));
	private final BooleanSetting sound = addSetting(new BooleanSetting("sound", "Ses çal", true));

	private @Nullable ClientLevel level;
	private boolean wasRaining;
	private boolean wasThundering;
	/** Girişte hava sunucunun paketiyle birkaç tick içinde gelir; bu sürede değişim haber sayılmaz. */
	private int warmup;

	public WeatherNotifierModule() {
		super("weathernotifier", "Weather Notifier", "Yağmur ya da fırtına başlayınca ve bitince haber verir", Category.MISC, NO_KEY);
	}

	@Override
	protected void onEnable() {
		level = null;
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			level = null;
			return;
		}
		// Oyunun kendi eşikleri (Level.isRaining / isThundering), NoWeather'dan etkilenmeyen ham değerlerle
		LevelWeatherAccessor weather = (LevelWeatherAccessor) mc.level;
		boolean raining = weather.basefinder$getRainLevel() > 0.2F;
		boolean thundering = raining && weather.basefinder$getThunderLevel() > 0.9F;
		if (mc.level != level) {
			level = mc.level;
			warmup = 100;
			wasRaining = raining;
			wasThundering = thundering;
			return;
		}
		if (warmup > 0) {
			warmup--;
			wasRaining = raining;
			wasThundering = thundering;
			return;
		}
		if (thunder.get() && thundering != wasThundering && (thundering || stops.get())) {
			notify(mc, thundering ? Lang.t("Fırtına başladı") : Lang.t("Fırtına bitti"), COLOR_THUNDER);
		} else if (rain.get() && raining != wasRaining && (raining || stops.get())) {
			notify(mc, raining ? Lang.t("Yağmur başladı") : Lang.t("Yağmur bitti"), COLOR_RAIN);
		}
		wasRaining = raining;
		wasThundering = thundering;
	}

	private void notify(Minecraft mc, String text, int color) {
		Toasts.show("Weather Notifier", text, color);
		if (sound.get()) {
			mc.player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0F, 1.2F);
		}
	}
}
