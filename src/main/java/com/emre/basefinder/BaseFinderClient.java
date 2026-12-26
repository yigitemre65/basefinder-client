package com.emre.basefinder;

import com.emre.basefinder.command.BlockEspCommand;
import com.emre.basefinder.command.DonutCommand;
import com.emre.basefinder.command.EnchantCommand;
import com.emre.basefinder.command.HudCommand;
import com.emre.basefinder.command.MarketCommand;
import com.emre.basefinder.command.PriceWatchCommand;
import com.emre.basefinder.command.SellCommand;
import com.emre.basefinder.command.ModuleCommand;
import com.emre.basefinder.command.WaypointCommand;
import com.emre.basefinder.command.WheelCommand;
import com.emre.basefinder.config.ConfigManager;
import com.emre.basefinder.gui.BlockPickerScreen;
import com.emre.basefinder.gui.ClickGuiScreen;
import com.emre.basefinder.gui.GlassMenu;
import com.emre.basefinder.gui.PanelGuiScreen;
import com.emre.basefinder.gui.TextInputScreen;
import com.emre.basefinder.module.Keybinds;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.modules.AfkGuardModule;
import com.emre.basefinder.modules.HomeMarkerModule;
import com.emre.basefinder.modules.SpecialChunksModule;
import com.emre.basefinder.modules.AutoAttackModule;
import com.emre.basefinder.modules.AutoTotemModule;
import com.emre.basefinder.modules.AutoCrystalModule;
import com.emre.basefinder.modules.CrystalMacroModule;
import com.emre.basefinder.modules.PvpModule;
import com.emre.basefinder.modules.AutoCommandModule;
import com.emre.basefinder.modules.AutoDigModule;
import com.emre.basefinder.modules.AutoEnchantModule;
import com.emre.basefinder.modules.AutoRaidModule;
import com.emre.basefinder.modules.AutoRtpModule;
import com.emre.basefinder.modules.AutoSellModule;
import com.emre.basefinder.sell.SellButton;
import com.emre.basefinder.modules.BaseEspModule;
import com.emre.basefinder.modules.NameHiderModule;
import com.emre.basefinder.modules.RenderOptimizerModule;
import com.emre.basefinder.modules.StatsHudModule;
import com.emre.basefinder.modules.StatusBarsModule;
import com.emre.basefinder.modules.SignalsModule;
import com.emre.basefinder.modules.StorageEspModule;
import com.emre.basefinder.modules.WatermarkModule;
import com.emre.basefinder.modules.KeybindListModule;
import com.emre.basefinder.render.TpsTracker;
import com.emre.basefinder.render.WorldTags;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import com.emre.basefinder.modules.BaseFinderModule;
import com.emre.basefinder.modules.BaseMapModule;
import com.emre.basefinder.modules.BastionFinderModule;
import com.emre.basefinder.modules.BlockEspModule;
import com.emre.basefinder.modules.CoordsModule;
import com.emre.basefinder.modules.DebrisFinderModule;
import com.emre.basefinder.modules.DonutModule;
import com.emre.basefinder.modules.DonutWheelModule;
import com.emre.basefinder.modules.DurabilityModule;
import com.emre.basefinder.modules.EntityEspModule;
import com.emre.basefinder.modules.EspStyleModule;
import com.emre.basefinder.modules.FarmOptimizerModule;
import com.emre.basefinder.modules.FarmStatsModule;
import com.emre.basefinder.modules.FreecamModule;
import com.emre.basefinder.modules.FullbrightModule;
import com.emre.basefinder.modules.HomeResetModule;
import com.emre.basefinder.modules.PrinterModule;
import com.emre.basefinder.modules.ItemEspModule;
import com.emre.basefinder.modules.MarketModule;
import com.emre.basefinder.modules.PriceWatchModule;
import com.emre.basefinder.modules.ModuleListModule;
import com.emre.basefinder.modules.NoFogModule;
import com.emre.basefinder.modules.NotificationsModule;
import com.emre.basefinder.modules.PlayerAlertModule;
import com.emre.basefinder.modules.ProfilerModule;
import com.emre.basefinder.modules.RegionMapModule;
import com.emre.basefinder.modules.ThemeModule;
import com.emre.basefinder.modules.TrajectoriesModule;
import com.emre.basefinder.modules.TunnelEspModule;
import com.emre.basefinder.modules.WaypointsModule;
import com.emre.basefinder.modules.pvp.KryptonFeatures;
import com.emre.basefinder.modules.pvp.PrestigeFeatures;
import com.emre.basefinder.util.AimControl;
import com.emre.basefinder.util.CombatLog;
import com.emre.basefinder.util.DiscordInvite;
import com.emre.basefinder.util.LagWatch;
import com.emre.basefinder.modules.XRayModule;
import com.emre.basefinder.modules.ZoomModule;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.ChunkCoverage;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.scan.DiscoveredSites;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Modun giriş noktası (fabric.mod.json'daki "client" entrypoint).
 * Burada sadece parçalar birbirine bağlanır: modüller kaydedilir, config yüklenir
 * ve Fabric event'leri ModuleManager'a yönlendirilir.
 */
public class BaseFinderClient implements ClientModInitializer {
	public static final String MOD_ID = "basefinder";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Yüklü mod sürümü, ör. "1.0.6-beta" (fabric.mod.json'dan; sürüm yalnızca gradle.properties'te yazılır). */
	public static String version() {
		return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(MOD_ID)
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
	}

	/** Tek örnek yeniden kullanılır ki pencere konumu ve seçili sekme kapatıp açınca korunsun. */
	private @Nullable ClickGuiScreen clickGui;
	private @Nullable PanelGuiScreen panelGui;

	@Override
	public void onInitializeClient() {
		// Tarama yapan modüllerin paylaştığı durum: yüklü chunk'lar ve bulunan yerler
		ChunkTracker tracker = new ChunkTracker();
		DiscoveredSites sites = new DiscoveredSites(tracker);
		// Taranan alan haritası: her zaman kaydeder (Base Haritası ve öneriler okur)
		ChunkCoverage coverage = new ChunkCoverage(tracker);

		ModuleManager modules = new ModuleManager();
		BlockEspModule blockEsp = new BlockEspModule(tracker);
		BaseFinderModule baseFinder = new BaseFinderModule(tracker, sites);
		modules.register(baseFinder);
		modules.register(blockEsp);
		modules.register(new AutoRtpModule(tracker, sites, baseFinder));
		modules.register(new EntityEspModule());
		modules.register(new ItemEspModule());
		modules.register(new XRayModule(tracker));
		modules.register(new FullbrightModule());
		modules.register(new FreecamModule());
		modules.register(new ModuleListModule(modules));
		modules.register(new CoordsModule());
		modules.register(new AutoCommandModule());
		modules.register(new TrajectoriesModule());
		modules.register(new ProfilerModule(modules.timings()));
		WaypointsModule waypoints = new WaypointsModule(tracker);
		modules.register(waypoints);
		modules.register(new PlayerAlertModule());
		modules.register(new DurabilityModule());
		modules.register(new ZoomModule());
		modules.register(new EspStyleModule());
		modules.register(new NoFogModule());
		modules.register(new TunnelEspModule(tracker));
		modules.register(new ThemeModule());
		DonutModule donut = new DonutModule();
		modules.register(donut);
		modules.register(new RegionMapModule());
		modules.register(new FarmOptimizerModule());
		DonutWheelModule donutWheel = new DonutWheelModule(modules);
		modules.register(donutWheel);
		AutoSellModule autoSell = new AutoSellModule();
		modules.register(autoSell);
		modules.register(new AutoDigModule());
		modules.register(new NotificationsModule());
		modules.register(new AutoAttackModule());
		modules.register(new AutoRaidModule());
		MarketModule market = new MarketModule();
		modules.register(market);
		modules.register(new AfkGuardModule());
		modules.register(new AutoTotemModule());
		modules.register(new AutoCrystalModule());
		modules.register(new CrystalMacroModule());
		modules.register(new PvpModule());
		modules.register(new FarmStatsModule());
		PriceWatchModule priceWatch = new PriceWatchModule();
		modules.register(priceWatch);
		market.setListingSink(priceWatch::offerListing);
		AutoEnchantModule autoEnchant = new AutoEnchantModule();
		modules.register(autoEnchant);
		BastionFinderModule bastionFinder = new BastionFinderModule(tracker);
		modules.register(bastionFinder);
		modules.register(new BaseEspModule(tracker));
		modules.register(new StatsHudModule());
		modules.register(new StatusBarsModule());
		modules.register(new NameHiderModule());
		modules.register(new StorageEspModule(tracker));
		modules.register(new RenderOptimizerModule());
		modules.register(new WatermarkModule());
		modules.register(new KeybindListModule(modules));
		modules.register(new SignalsModule(tracker));
		modules.register(new DebrisFinderModule(tracker));
		modules.register(new HomeResetModule());
		modules.register(new PrinterModule());
		modules.register(new HomeMarkerModule(tracker));
		SpecialChunksModule specialChunks = new SpecialChunksModule(tracker);
		modules.register(specialChunks);
		PrestigeFeatures.register(modules);
		// Bulucu kategorisinin sonunda: Base Finder ile aynı yerde ama mevcut kart sırasını bozmadan
		modules.register(new BaseMapModule(baseFinder));
		// KryptonPlus karşılıkları en sonda: her kategoride mevcut kartların arkasına eklenir
		KryptonFeatures.register(modules, tracker);

		ConfigManager config = new ConfigManager(modules);
		config.load();
		// Listener load'dan sonra bağlanır ki yükleme sırasında dosya tekrar tekrar yazılmasın
		modules.setChangeListener(config::save);

		BlockEspCommand.register(blockEsp, config::save);
		WaypointCommand.register(waypoints);
		ModuleCommand.register(modules);
		HudCommand.register();
		DonutCommand.register(donut);
		WheelCommand.register(donutWheel);
		MarketCommand.register(market, config::save);
		PriceWatchCommand.register(priceWatch);
		EnchantCommand.register(autoEnchant, config::save);
		SellCommand.register(autoSell);
		SellButton.register(autoSell);
		DiscordInvite.register();

		KeyMapping guiKey = Keybinds.register("clickgui", InputConstants.KEY_RSHIFT);

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			tracker.tick(mc);
			coverage.tick();
			if (mc.level == null) {
				TpsTracker.reset();
			}
			while (guiKey.consumeClick()) {
				if (mc.gui.screen() == null) {
					// İlk açılışta oluşturulur: mod yüklenirken oyunun yazı tipi henüz hazır değildir
					if (clickGui == null) {
						clickGui = new ClickGuiScreen(modules, guiKey, config);
						panelGui = new PanelGuiScreen(modules, guiKey, config);
						clickGui.setAlternate(panelGui);
						panelGui.setAlternate(clickGui);
					}
					// Ayarlardaki tercihe göre tek pencere ya da paneller
					mc.gui.setScreen(ThemeModule.prefersPanels() ? panelGui : clickGui);
				}
			}
			GlassMenu.prepare(mc);
			LagWatch.onClientTick();
			CombatLog.tick();
			DiscordInvite.tick(mc);
			modules.onTick(mc);
			AimControl.tick();
			waypoints.trackDeaths(mc);
			specialChunks.trackExposure(mc);
			autoSell.tickJob(mc);
		});

		// END_EXTRACTION, oyun bu karenin gizmo'larını renderer'a teslim ettikten SONRA tetiklenir. Çizimler oyunun
		// kendi toplayıcısına eklenirse bir sonraki karede (eski kamera ve eski entity konumlarıyla) görünür ve
		// kamera döndürülünce geride kalıp "kayar". Bu yüzden kendi toplayıcımıza alıp bu kareye elle teslim ediyoruz.
		SimpleGizmoCollector frameGizmos = new SimpleGizmoCollector();
		LevelExtractionEvents.END_EXTRACTION.register(context -> {
			EspDraw.beginFrame(context.camera());
			try (Gizmos.TemporaryCollection ignored = Gizmos.withCollector(frameGizmos)) {
				modules.onWorldRender(context);
			}
			context.levelRenderer().addMainThreadGizmos(frameGizmos.drainGizmos());
		});

		// Durum Çubukları açıkken oyunun kendi kalp, açlık, zırh, hava ve XP göstergeleri çizilmez; yerlerine modülün paneli geçer
		for (Identifier vanilla : new Identifier[] {VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.ARMOR_BAR,
				VanillaHudElements.AIR_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.INFO_BAR}) {
			HudElementRegistry.replaceElement(vanilla, original -> (graphics, deltaTracker) -> {
				if (!StatusBarsModule.replacesVanilla()) {
					original.extractRenderState(graphics, deltaTracker);
				}
			});
		}

		HudElementRegistry.addLast(
				Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
				(graphics, deltaTracker) -> {
					// ClickGUI ya da blok seçici açıkken HUD'u gizle; pencereyle üst üste binmesin
					Screen screen = Minecraft.getInstance().gui.screen();
					if (!(screen instanceof ClickGuiScreen || screen instanceof PanelGuiScreen || screen instanceof BlockPickerScreen || screen instanceof TextInputScreen)) {
						// Dünyadaki etiketler altta, HUD kutuları üstte
						WorldTags.draw(graphics);
						modules.onHud(graphics);
					}
					// Bildirim kutuları ekran açıkken de görünür: haber, menüdeyken de kaçmasın
					Toasts.draw(graphics);
				});

		LOGGER.info("BaseFinder yüklendi: {} modül", modules.all().size());
	}
}
