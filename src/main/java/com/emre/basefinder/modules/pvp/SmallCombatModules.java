package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.DecimalSetting;
import com.emre.basefinder.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.concurrent.ThreadLocalRandom;

/** Birkaç satırlık savaş ayarları. */
public final class SmallCombatModules {
	private SmallCombatModules() {
	}

	/** Geri tepme alınca hemen zıplar: zıplamanın yukarı itişi geri tepmenin bir kısmını yok eder. */
	static class JumpResetModule extends Module {
		private final IntSetting chance = addSetting(new IntSetting("chance", "Şans (%)", 100, 1, 100, 1));

		JumpResetModule() {
			super("jumpreset", "Jump Reset", "Vurulunca zıplayarak daha az geri tepme alırsın", Category.COMBAT, NO_KEY);
		}

		@Override
		public void onTick(Minecraft mc) {
			LocalPlayer player = mc.player;
			// Vuruş anı: hasar sarsıntısı yeni başladı
			if (player != null && player.hurtTime == player.hurtDuration && player.hurtDuration > 0 && player.onGround()
					&& ThreadLocalRandom.current().nextInt(100) < chance.get()) {
				player.jumpFromGround();
			}
		}
	}

	/** Iska vuruştan sonraki bekleme (vanilla 10 tick) kalkar. */
	static class NoMissDelayModule extends Module {
		NoMissDelayModule() {
			super("nomissdelay", "No Miss Delay", "Boşa sallayınca bekleme olmaz, hemen yeniden vurabilirsin", Category.COMBAT, NO_KEY);
		}

		@Override
		public void onTick(Minecraft mc) {
			mc.missTime = 0;
		}
	}

	/**
	 * Diğer oyuncuların vuruş kutularını büyütür: nişangah biraz ıskalasa da vuruş tutar (bkz. EntityHooksMixin
	 * getPickRadius). Sunucu çok büyük değerleri reddedebilir.
	 */
	public static class HitboxesModule extends Module {
		private static HitboxesModule instance;

		private final DecimalSetting expand = addSetting(new DecimalSetting("expand", "Büyütme (blok)", 0.15, 0.05, 1.0, 0.05, 2));
		private final BooleanSetting playersOnly = addSetting(new BooleanSetting("players", "Yalnızca oyuncular", true));

		HitboxesModule() {
			super("hitboxes", "Hitboxes", "Oyuncuların vuruş kutularını büyütür, vurmak kolaylaşır", Category.COMBAT, NO_KEY);
			instance = this;
		}

		public static float extra(Entity entity) {
			if (instance == null || !instance.isEnabled() || entity == Minecraft.getInstance().player) {
				return 0.0F;
			}
			if (instance.playersOnly.get() && !(entity instanceof Player)) {
				return 0.0F;
			}
			return instance.expand.getFloat();
		}
	}
}
