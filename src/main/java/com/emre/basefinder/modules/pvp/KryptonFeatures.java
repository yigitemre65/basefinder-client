package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.modules.AutoShopModule;
import com.emre.basefinder.modules.AutoSpawnerSellModule;
import com.emre.basefinder.modules.AutoTpaModule;
import com.emre.basefinder.modules.OrderDropModule;
import com.emre.basefinder.modules.F3RadarModule;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.modules.combat.AimAssistModule;
import com.emre.basefinder.modules.combat.TriggerBotModule;
import com.emre.basefinder.modules.misc.ChatMacroModule;
import com.emre.basefinder.modules.misc.CoordSnapperModule;
import com.emre.basefinder.modules.misc.WeatherNotifierModule;
import com.emre.basefinder.modules.visual.FreeLookModule;
import com.emre.basefinder.modules.visual.HoleEspModule;
import com.emre.basefinder.modules.visual.LightFinderModule;
import com.emre.basefinder.modules.visual.OreSimModule;
import com.emre.basefinder.modules.visual.PlayerChunksModule;
import com.emre.basefinder.modules.visual.SuspiciousEspModule;
import com.emre.basefinder.modules.visual.TargetHudModule;
import com.emre.basefinder.modules.world.FastPlaceModule;

/**
 * KryptonPlus'ın modül listesindeki özelliklerin BaseFinder karşılıkları. Krypton'un kodu kullanılmadı (şifreli; zaten
 * okunamaz): bir kısmı BaseFinder'ın daha önce yazılıp kaldırılan modülleri, kalanı modül adlarından ve yaptıkları
 * işten yola çıkılarak sıfırdan yazıldı. Diğer bütün modüllerden sonra kaydedilir ki ClickGUI'deki mevcut kart sırası
 * bozulmasın; her kategoride bunlar sona eklenir.
 */
public final class KryptonFeatures {
	private KryptonFeatures() {
	}

	public static void register(ModuleManager modules, ChunkTracker tracker) {
		// Savaş
		modules.register(new AimAssistModule());
		modules.register(new TriggerBotModule());
		modules.register(new SmallCombatModules.HitboxesModule());
		modules.register(new SmallCombatModules.NoMissDelayModule());
		modules.register(new SmallCombatModules.JumpResetModule());
		modules.register(new AnchorMacroModule());
		modules.register(new AnchorMacroModule.DoubleAnchorModule());
		modules.register(new AnchorMacroModule.SafeAnchorModule());
		modules.register(new AutoShieldBreakerModule());
		modules.register(new AutoMaceModule());
		modules.register(new SpearSwapModule());
		modules.register(new ThrowMacros.KeyPearlModule());
		modules.register(new ThrowMacros.KeyWindChargeModule());
		modules.register(new PredictDoubleHandModule());
		modules.register(new HoverTotemModule());
		modules.register(new HoleEspModule());
		modules.register(new FriendsModule());
		modules.register(new FriendsModule.TeamsModule());
		modules.register(new PearlChaseModule());
		modules.register(new ProPvpModule());

		// Bulucu
		modules.register(new SuspiciousEspModule(tracker));
		modules.register(new LightFinderModule(tracker));
		modules.register(new PlayerChunksModule());
		modules.register(new OreSimModule());

		// Görüntü
		modules.register(new FreeLookModule());
		modules.register(new TargetHudModule());

		// Diğer
		modules.register(new FastPlaceModule());
		modules.register(new ChatMacroModule());
		modules.register(new CoordSnapperModule());
		modules.register(new WeatherNotifierModule());

		// DonutSMP ekonomi (Diğer)
		modules.register(new AutoShopModule());
		modules.register(new AutoShopModule.AutoShulkerBuyModule());
		modules.register(new AutoSpawnerSellModule());
		modules.register(new AutoTpaModule());
		modules.register(new OrderDropModule());
		modules.register(new F3RadarModule(tracker));
		modules.register(new com.emre.basefinder.modules.LiveCountModule());
		modules.register(new com.emre.basefinder.modules.StaffWatchModule());
		modules.register(new com.emre.basefinder.modules.NaturalChunksModule(tracker));
		modules.register(new com.emre.basefinder.modules.RenderProbeModule(tracker));
		modules.register(new com.emre.basefinder.modules.StreamerModeModule());
		modules.register(new com.emre.basefinder.modules.misc.UserCountModule());
		modules.register(new com.emre.basefinder.modules.misc.AlertSoundsModule());
		modules.register(new com.emre.basefinder.modules.misc.UpdateNotifierModule());
	}
}
