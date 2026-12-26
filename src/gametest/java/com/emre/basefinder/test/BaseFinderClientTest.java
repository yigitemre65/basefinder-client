package com.emre.basefinder.test;

import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import com.emre.basefinder.util.AlertSounds;
import com.emre.basefinder.modules.AutoRtpModule;
import com.emre.basefinder.modules.pvp.PearlChaseModule;
import com.emre.basefinder.gui.SiteMapScreen;
import com.emre.basefinder.scan.Site;
import com.emre.basefinder.scan.SiteMemory;
import com.emre.basefinder.scan.ChunkCoverage;
import com.emre.basefinder.scan.HuntPlanner;
import com.emre.basefinder.scan.HuntTarget;
import com.emre.basefinder.modules.BaseFinderModule;
import java.util.Arrays;
import java.util.TreeMap;
import com.emre.basefinder.module.ModuleTimings;
import net.minecraft.world.level.ChunkPos;
import com.emre.basefinder.special.SpecialChunkScanner;
import com.emre.basefinder.special.GrowthSignal;
import com.emre.basefinder.special.ChunkEvidence;
import com.emre.basefinder.modules.SpecialChunksModule;
import com.emre.basefinder.modules.XRayModule;
import com.emre.basefinder.scan.CavityScanner;
import com.emre.basefinder.modules.F3RadarModule;
import com.emre.basefinder.modules.LiveCountModule;
import com.emre.basefinder.scan.SiteType;
import com.emre.basefinder.modules.DebrisFinderModule;
import com.emre.basefinder.debris.DebrisLanes;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.i18n.ModuleInfo;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.modules.FreecamModule;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.modules.visual.OreSimModule;
import com.emre.basefinder.modules.visual.FreeLookModule;
import com.emre.basefinder.modules.visual.LightFinderModule;
import com.emre.basefinder.modules.visual.SuspiciousEspModule;
import com.emre.basefinder.modules.visual.HoleEspModule;
import com.emre.basefinder.mixin.ChatComponentAccessor;
import com.emre.basefinder.util.BlockClicks;
import com.emre.basefinder.util.CombatLog;
import com.emre.basefinder.util.Inventories;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.client.CameraType;
import com.emre.basefinder.oresim.OreSimulator;
import com.emre.basefinder.modules.HomeMarkerModule;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.Setting;
import com.emre.basefinder.waypoint.DeathLog;
import com.emre.basefinder.waypoint.WaypointFile;
import net.minecraft.world.level.Level;
import net.minecraft.core.GlobalPos;
import com.emre.basefinder.donut.DonutChat;
import com.emre.basefinder.modules.AutoSellModule;
import com.emre.basefinder.sell.SellEarnings;
import com.emre.basefinder.sell.SellFilter;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.crystal.CrystalDamage;
import com.emre.basefinder.modules.AutoCrystalModule;
import com.emre.basefinder.modules.CrystalMacroModule;
import com.emre.basefinder.modules.PvpModule;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.player.RemotePlayer;
import java.util.UUID;
import com.emre.basefinder.donut.DonutLedger;
import com.emre.basefinder.donut.DonutRegions;
import com.emre.basefinder.donut.DonutWheel;
import com.emre.basefinder.enchant.EnchantPlanner;
import com.emre.basefinder.enchant.EnchantTargets;
import com.emre.basefinder.gui.WheelScreen;
import com.emre.basefinder.market.MarketBuyer;
import com.emre.basefinder.market.MarketListing;
import com.emre.basefinder.market.MarketParser;
import com.emre.basefinder.market.PriceBook;
import com.emre.basefinder.market.PriceWatch;
import com.emre.basefinder.modules.AfkGuardModule;
import com.emre.basefinder.modules.AutoDigModule;
import com.emre.basefinder.modules.AutoEnchantModule;
import com.emre.basefinder.modules.MarketModule;
import com.emre.basefinder.modules.AutoRaidModule;
import com.emre.basefinder.baseesp.StorageClusters;
import com.emre.basefinder.modules.BaseEspModule;
import com.emre.basefinder.modules.SignalsModule;
import com.emre.basefinder.signal.EntitySignals;
import com.emre.basefinder.signal.SoundTrail;
import com.emre.basefinder.modules.NameHiderModule;
import com.emre.basefinder.modules.BastionFinderModule;
import com.emre.basefinder.bastion.BastionScanner;
import com.emre.basefinder.bastion.BastionSites;
import com.emre.basefinder.modules.FarmOptimizerModule;
import com.emre.basefinder.modules.FarmStatsModule;
import com.emre.basefinder.modules.DonutModule;
import com.emre.basefinder.gui.BlockPickerScreen;
import com.emre.basefinder.gui.ClickGuiScreen;
import com.emre.basefinder.gui.HudEditorScreen;
import com.emre.basefinder.gui.PanelGuiScreen;
import com.emre.basefinder.gui.TextInputScreen;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudLayout;
import com.emre.basefinder.scan.BlockCategory;
import com.emre.basefinder.scan.ChunkScanResult;
import com.emre.basefinder.scan.ChunkScanner;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.TunnelScanner;
import com.emre.basefinder.modules.ZoomModule;
import com.emre.basefinder.waypoint.ProximityAlerts;
import com.emre.basefinder.waypoint.Waypoint;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import org.joml.Vector3fc;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import com.emre.basefinder.modules.PrinterModule;
import com.emre.basefinder.printer.SchematicSource;
import com.emre.basefinder.printer.SchematicSources;
import com.emre.basefinder.printer.StateMatcher;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.ArrayList;
import java.util.HashMap;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Map;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Düz bir test dünyasında küçük bir "base" kurar, modülleri gerçek tuş basışlarıyla açar
 * ve her adımda ekran görüntüsü alır (build/run/clientGameTest/screenshots).
 * Amaç: mixin'lerin uygulandığını ve hiçbir modülün oyunu çökertmediğini doğrulamak.
 */
public class BaseFinderClientTest implements FabricClientGameTest {
	private static final int SETTLE_TICKS = 60;
	private static final String AUTO_COMMAND_MARKER = "otokomut-test";
	/** Palet izi testinin küpü bu yükseklikte kurulur: arazinin çok üstünde, etrafı kesin hava. */
	/** Büyüme izi testinin ametisti bu yükseklikte kurulur: etrafı kesin hava, palet testinin küpünden ayrı bölümde. */
	private static final int GROWTH_TEST_Y = 230;
	/** Nether testinde oyuncunun çevresinde bu yarıçaptaki (chunk) kalıntılar gizlenir. */
	/** Oto Kazı testinin sütunu bu yükseklikten başlar: modülün varsayılan hedef Y değerinin üstünde olmalı. */
	private static final int DIG_TEST_Y = 100;
	// Gerçek farenin gönderdiği numaralar: 26.x'te sol = 1, sağ = 3 (GLFW'deki 0 / 1 değil)
	private static final int LEFT_BUTTON = InputConstants.MOUSE_BUTTON_LEFT;
	private static final int RIGHT_BUTTON = InputConstants.MOUSE_BUTTON_RIGHT;

	@Override
	public void runTest(ClientGameTestContext context) {
		WorldCloseGuard.start(context.computeOnClient(mc -> Thread.currentThread()));
		// gradlew runClientGameTest -PonlyTest=izler: sadece o bölüm çalışır (tam test ~4 dk sürüyor)
		String only = System.getProperty("basefinder.onlyTest");
		// Test istemcisi en_us açılıyor; metin kontrolleri Türkçe yazıldı, İngilizce ayrı bölümde denenir
		Lang.force(Lang.MODE_TURKISH);
		if ("lang".equals(only)) {
			context.runOnClient(mc -> testLanguage());
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testLanguageScreens(context);
				testDiscordInvite(context);
			}
			return;
		}
		if ("sayim".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testUserCount(context);
			}
			return;
		}
		if ("guncelleme".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testUpdateNotifier(context);
			}
			return;
		}
		// Uyarı ezgilerini kulakla dinlemek için: her birini adı ve ne zaman çıktığıyla sırayla çalar
		if ("sesgoster".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				showAlertSounds(context, singleplayer.getServer());
			}
			return;
		}
		if ("ses".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testAlertSounds(context);
			}
			return;
		}
		if ("hiz".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				buildScene(singleplayer.getServer());
				context.waitTicks(SETTLE_TICKS);
				for (int key : new int[] {InputConstants.KEY_B, InputConstants.KEY_N, InputConstants.KEY_H, InputConstants.KEY_J}) {
					context.getInput().pressKey(key);
				}
				context.getInput().resizeWindow(1920, 1200);
				context.runOnClient(mc -> {
					mc.options.guiScale().set(4);
					mc.resizeGui();
				});
				context.waitTicks(SETTLE_TICKS * 3);
				context.takeScreenshot("hiz_sahne");
				measureSpeed(context);
			}
			return;
		}
		if ("cam".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testGlassMenu(context);
			}
			return;
		}
		if ("vitrin".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				Showcase.run(context, singleplayer);
			}
			return;
		}
		if ("izler".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testPlayerTraces(context, singleplayer.getServer());
			}
			return;
		}
		if ("duman".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testModuleSmoke(context, singleplayer.getServer());
			}
			return;
		}
		if ("crystal".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testAutoCrystal(context, singleplayer.getServer());
			}
			return;
		}
		if ("pvp".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testPvp(context, singleplayer.getServer());
				testAimAssist(context, singleplayer.getServer());
				testTriggerBot(context, singleplayer.getServer());
			}
			return;
		}
		if ("waypoint".equals(only)) {
			testProximityAlerts();
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testWaypoints(context);
			}
			return;
		}
		if ("derin".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testXRayCavities(context, singleplayer.getServer());
				testXRayEnclosedOre(context, singleplayer.getServer());
			}
			return;
		}
		if ("av".equals(only)) {
			testHuntRules();
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testHuntMap(context);
			}
			return;
		}
		if ("bastion".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				testBastionFinder(context, singleplayer);
			}
			return;
		}
		if ("signals".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				testSignals(context, singleplayer);
			}
			return;
		}
		if ("baseesp".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				testBaseEsp(context, singleplayer);
			}
			return;
		}
		if ("pearl".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testPearlChase(context, singleplayer.getServer());
			}
			return;
		}
		if ("duello".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				Duel.testDuels(context, singleplayer.getServer());
			}
			return;
		}
		if ("propvp".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testProPvp(context, singleplayer.getServer());
			}
			return;
		}
		if ("totem".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testTotemNotifications(context, singleplayer);
				testAutoTotemRefill(context, singleplayer);
				testAutoTotemInventoryMode(context, singleplayer);
			}
			return;
		}
		if ("savas".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testCombatLog(context, singleplayer);
			}
			return;
		}
		if ("esp".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testEspCulling(context);
			}
			return;
		}
		if ("sellhand".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testHandSell(context, singleplayer.getServer());
			}
			return;
		}
		if ("sell".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testAutoSell(context, singleplayer.getServer());
			}
			return;
		}
		if ("krypton".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testKryptonFeatures(context, singleplayer.getServer());
			}
			return;
		}
		if ("rtp".equals(only)) {
			autoRtpWorld(context);
			return;
		}
		if ("dogal".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().setUseConsistentSettings(false)
					.adjustSettings(settings -> settings.setSeed(ORESIM_SEED)).create()) {
				singleplayer.getConnection().waitForChunksRender();
				testNaturalChunks(context, singleplayer.getServer());
			}
			return;
		}
		if ("oresim".equals(only)) {
			// Gerçek arazi ve bilinen seed: simülasyon sunucunun ürettiği cevherlerle karşılaştırılır
			try (TestSingleplayerContext singleplayer = context.worldBuilder().setUseConsistentSettings(false)
					.adjustSettings(settings -> settings.setSeed(ORESIM_SEED)).create()) {
				singleplayer.getConnection().waitForChunksRender();
				testOreSim(context, singleplayer.getServer());
			}
			return;
		}
		if ("perf".equals(only)) {
			// Gerçek arazi: düz dünya taramaları gerçekçi göstermez (kelp, sandık, cevher yok)
			try (TestSingleplayerContext singleplayer = context.worldBuilder().setUseConsistentSettings(false)
					.adjustSettings(settings -> settings.setSeed("basefinder-perf")).create()) {
				singleplayer.getConnection().waitForChunksRender();
				testPerformance(context, singleplayer.getServer());
			}
			return;
		}
		if ("specialchunk".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testSpecialChunks(context, singleplayer.getServer());
			}
			return;
		}
		if ("homemarker".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testHomeMarker(context, singleplayer.getServer());
			}
			return;
		}
		if ("home".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testHomeReset(context, singleplayer.getServer());
			}
			return;
		}
		if ("printerlit".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testPrinterWithLitematica(context, singleplayer.getServer());
			}
			return;
		}
		if ("printer".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testPrinter(context, singleplayer.getServer());
			}
			return;
		}
		if ("debris".equals(only)) {
			testDebrisLanes();
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testVineGrowth(context, singleplayer.getServer());
				testDebrisFinder(context, singleplayer.getServer());
				testFreecamMining(context, singleplayer.getServer());
				testFreecamHeldKeys(context, singleplayer.getServer());
			}
			return;
		}
		if ("gui".equals(only)) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				singleplayer.getConnection().waitForChunksRender();
				testDiscordInvite(context);
				testClickGui(context);
				closeModuleListFromGui(context);
			}
			return;
		}
		context.runOnClient(mc -> testLanguage());
		testDonutLedger();
		testMarket();
		testAfkGuard();
		testProximityAlerts();
		testPriceWatch();
		testEnchantPlanner();
		testDebrisLanes();
		if (!"kutu".equals(only)) {
			autoRtpWorld(context);
		}
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			buildScene(server);
			// Sahne, chunk'lar zaten yüklüyken kuruldu. Uzaklaşıp geri gelerek chunk'ların yeniden gönderilmesini sağla:
			// gerçek sunucudaki gibi, bloklar ve blok varlığı listeleri chunk paketiyle gelsin
			server.runCommand("execute as @a at @s run tp @s ~1000 ~ ~");
			context.waitTicks(SETTLE_TICKS);
			server.runCommand("execute as @a at @s run tp @s ~-1000 ~ ~");
			context.waitTicks(SETTLE_TICKS);
			singleplayer.getConnection().waitForChunksRender();
			context.waitTicks(SETTLE_TICKS);
			testEspCulling(context);
			context.takeScreenshot("0_plain");

			context.getInput().pressKey(InputConstants.KEY_B);
			// Tarama kuyruğunun boşalması ve HUD listesinin sıralanması için bekle
			context.waitTicks(SETTLE_TICKS * 3);
			context.takeScreenshot("1_basefinder");

			// Sunucu sonradan blok koyarsa (ör. sandıkları yaklaşınca gönderen sunucular) kutu periyodik taramayı
			// (5 sn) beklemeden, yarım saniye içinde görünmeli
			server.runCommand("execute as @a at @s run setblock ~-2 ~2 ~8 yellow_shulker_box");
			context.waitTicks(10);
			context.takeScreenshot("1b_block_update");

			// Blok gizleyen sunucu taklidi: uzaktaki 9 fıçıyı sadece client'ta taşa çevir (sunucunun chunk paketinde
			// blokları taş gösterip blok varlığı listesini olduğu gibi bırakması gibi). Kamp yine bulunmalı.
			context.runOnClient(mc -> {
				BlockPos feet = mc.player.blockPosition();
				for (int dx = 30; dx <= 32; dx++) {
					for (int dz = 40; dz <= 42; dz++) {
						mc.level.setBlock(feet.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
					}
				}
			});
			// Bu değişiklik sunucudan gelmediği için acil tarama tetiklenmez; periyodik taramayı (5 sn) bekle
			context.waitTicks(SETTLE_TICKS * 3);
			context.takeScreenshot("1c_hidden_blocks");

			context.getInput().pressKey(InputConstants.KEY_N);
			context.runOnClient(mc -> mc.player.connection.sendCommand("blockesp add minecraft:observer"));
			context.waitTicks(SETTLE_TICKS * 3);
			context.takeScreenshot("2_blockesp");

			context.getInput().pressKey(InputConstants.KEY_H);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitTicks(SETTLE_TICKS);
			context.takeScreenshot("2b_entity_item_esp");
			espShots(context);
			if ("kutu".equals(only)) {
				return;
			}
			context.getInput().pressKey(InputConstants.KEY_H);
			context.getInput().pressKey(InputConstants.KEY_J);

			testTrajectories(context, singleplayer);
			testWaypoints(context);
			testDurability(context, singleplayer);
			testViewModules(context, singleplayer);
			testTunnelEsp(context, singleplayer);
			testHudEditor(context);

			context.getInput().pressKey(InputConstants.KEY_M);
			context.getInput().pressKey(InputConstants.KEY_G);
			context.waitTicks(SETTLE_TICKS);
			context.takeScreenshot("3_coords_fullbright");

			context.getInput().pressKey(InputConstants.KEY_X);
			context.waitTicks(SETTLE_TICKS);
			singleplayer.getConnection().waitForChunksRender();
			context.takeScreenshot("4_xray");
			context.getInput().pressKey(InputConstants.KEY_X);
			context.waitTicks(SETTLE_TICKS);
			singleplayer.getConnection().waitForChunksRender();

			testFreecam(context);
			testDiscordInvite(context);
			testClickGui(context);
			context.waitTicks(5);
			context.takeScreenshot("9_module_list");

			// Modül durumu config'e kaydediliyor; sonraki test çalıştırması da "hepsi kapalı" başlasın.
			context.getInput().pressKey(InputConstants.KEY_B);
			context.getInput().pressKey(InputConstants.KEY_N);
			context.getInput().pressKey(InputConstants.KEY_G);
			context.getInput().pressKey(InputConstants.KEY_M);
			context.runOnClient(mc -> mc.player.connection.sendCommand("blockesp remove minecraft:observer"));
			context.waitTicks(SETTLE_TICKS);
			context.takeScreenshot("9b_all_off");

			closeModuleListFromGui(context);

			testDonutModules(context, singleplayer);
			// Menüyü açık bir kartla bırakır; menü testinden sonra çalışmalı
			testAlertSounds(context);
		}
	}

	/**
	 * EspDraw'ın görüş konisi elemesi: son karenin kamerasına göre öndeki kutu görünür, arkadaki ve tam yandaki
	 * elenir. Görüş mesafesinin çok ötesindeki kutu da görünür kalmalı (uzaktakiler kameraya çekilerek çizilir).
	 * Koni yanlış kurulursa bütün ESP'ler sessizce kaybolur; ekran görüntüsü bunu yakalamaz, bu test yakalar.
	 */
	/**
	 * Modüllerin duman testi: her biri sırayla birkaç tick açık tutulur. Mixin'ler oyun açılırken
	 * uygulandığı için hatalı bir hedef testi hiç başlatmaz; bir modül tick'inde, çiziminde ya da paket kancasında hata
	 * atarsa istemci çöker ve test hangi modülde kaldığını yazar.
	 */
	private static void testModuleSmoke(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		server.runCommand("give @a cobblestone 64");
		server.runCommand("give @a bread 16");
		server.runCommand("give @a fishing_rod");
		server.runCommand("give @a bow");
		server.runCommand("give @a arrow 16");
		server.runCommand("give @a diamond_pickaxe");
		server.runCommand("give @a iron_chestplate");
		// Savaş modüllerinin kullandığı eşyalar
		for (String item : List.of("totem_of_undying", "ender_pearl 4", "wind_charge 4", "shield", "mace", "diamond_axe", "iron_spear",
				"glowstone 4", "respawn_anchor 2")) {
			server.runCommand("give @a " + item);
		}
		server.runCommand("summon zombie ~4 ~ ~4 {NoAI:1b}");
		server.runCommand("summon cow ~-4 ~ ~4 {NoAI:1b}");
		server.runCommand("summon villager ~4 ~ ~-4 {NoAI:1b,VillagerData:{profession:\"minecraft:librarian\",level:1}}");
		context.waitTicks(10);
		List<String> ids = context.computeOnClient(mc -> ModuleManager.instance().all().stream()
				.filter(m -> m.getClass().getName().matches("com\\.emre\\.basefinder\\.modules\\.((movement|combat|visual|world|misc|pvp)\\..*"
						+ "|Auto(Shop|SpawnerSell|Tpa)Module.*)"))
				.map(Module::id)
				.toList());
		if (ids.size() < 20) {
			throw new AssertionError("Modullerin cogu kayitli degil: " + ids.size());
		}
		for (String id : ids) {
			BaseFinderClient.LOGGER.info("Duman testi: {}", id);
			context.runOnClient(mc -> find(id).setEnabled(true));
			context.waitTicks(4);
			context.runOnClient(mc -> find(id).setEnabled(false));
			context.waitTicks(1);
			// Sunucu bir paketi reddedip oyuncuyu attıysa hangi modülün yüzünden olduğu hemen anlaşılsın
			if (context.computeOnClient(mc -> mc.player == null)) {
				throw new AssertionError("Sunucu baglantiyi kesti, son acilan modul: " + id);
			}
		}
		// Bilinmeyen tuş (dizüstülerde Fn): tuşu atanmamış modüllerin hiçbiri açılmamalı
		long before = context.computeOnClient(mc -> ModuleManager.instance().all().stream().filter(Module::isEnabled).count());
		context.runOnClient(mc -> {
			KeyMapping.set(InputConstants.UNKNOWN, true);
			KeyMapping.click(InputConstants.UNKNOWN);
			KeyMapping.set(InputConstants.UNKNOWN, false);
		});
		context.waitTicks(2);
		long after = context.computeOnClient(mc -> ModuleManager.instance().all().stream().filter(Module::isEnabled).count());
		if (after != before) {
			throw new AssertionError("Bilinmeyen tus (Fn) tussuz modulleri acti: " + before + " -> " + after);
		}
		// Ondalık ayar kaydırıcıda virgülden sonraki basamaklarla görünmeli ve config'den geri okunabilmeli
		String decimal = context.computeOnClient(mc -> {
			Setting<?> speed = find("triggerbot").settings().stream().filter(s -> s.id().equals("reach")).findFirst().orElseThrow();
			speed.deserialize("325");
			String shown = speed.display();
			speed.reset();
			return shown;
		});
		if (!decimal.equals("3.25")) {
			throw new AssertionError("Ondalik ayar yanlis gorunuyor: " + decimal);
		}
		context.takeScreenshot("module_smoke");
		server.runCommand("gamemode creative @a");
	}

	/**
	 * Pearl Takip: uçan bir pearl'ün düşeceği yer doğru hesaplanmalı ve oyuncu kendi pearl'üyle oraya varmalı. Sunucuda
	 * ikinci oyuncu olmadığı için pearl'ü atan ve dövüş şartı sınanamaz.
	 */
	private static void testPearlChase(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a hotbar.0 with ender_pearl 16");
		server.runCommand("item replace entity @a hotbar.1 with stick");
		server.runCommand("tp @a 0.5 -60 0.5 0 0");
		context.waitTicks(10);
		server.runCommand("effect give @a instant_health 1 5");
		server.runCommand("summon ender_pearl 0.5 -55 2.5 {Motion:[0.0,0.2,1.2]}");
		Vec3[] predicted = new Vec3[1];
		Vec3[] lastSeen = new Vec3[1];
		for (int tick = 0; tick < 80; tick++) {
			context.waitTicks(1);
			context.runOnClient(mc -> {
				for (Entity entity : mc.level.entitiesForRendering()) {
					if (entity instanceof ThrownEnderpearl pearl) {
						if (predicted[0] == null && pearl.getDeltaMovement().lengthSqr() > 0.01) {
							predicted[0] = PearlChaseModule.predictLanding(pearl);
						}
						lastSeen[0] = pearl.position();
					}
				}
			});
		}
		if (predicted[0] == null || lastSeen[0] == null || predicted[0].distanceTo(lastSeen[0]) > 2.5) {
			throw new AssertionError("Pearl Takip dusecegi yeri bilemedi: tahmin " + predicted[0] + ", gercek " + lastSeen[0]);
		}
		Vec3 target = new Vec3(0.5, -60.0, 20.5);
		context.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(1);
			find("pearlchase").setEnabled(true);
			((PearlChaseModule) find("pearlchase")).chaseTo(target);
		});
		context.waitTicks(60);
		double[] result = context.computeOnClient(mc -> new double[] {mc.player.position().distanceTo(target),
				Inventories.count(stack -> stack.is(Items.ENDER_PEARL)), mc.player.getInventory().getSelectedSlot()});
		context.runOnClient(mc -> find("pearlchase").setEnabled(false));
		server.runCommand("clear @a");
		server.runCommand("gamemode creative @a");
		if (result[0] > 4.0 || result[1] != 15 || result[2] != 1) {
			throw new AssertionError("Pearl Takip hedefe varmadi: sapma " + result[0] + ", pearl " + result[1] + ", slot " + result[2]);
		}
		BaseFinderClient.LOGGER.info("Pearl Takip testi gecti: tahmin farki {}, varis sapmasi {}", predicted[0].distanceTo(lastSeen[0]), result[0]);
	}

	/**
	 * X-Ray (boşluk): deepslate bloğun içine oyulan oda ve 1x2 tünel "kazılmış gibi" kipinde bulunmalı; basamaklı ve
	 * yüksekliği değişen doğal boşluk bulunmamalı, ama "bütün boşluklar" kipinde görünmeli.
	 */
	private static void testXRayCavities(ClientGameTestContext context, TestServerContext server) {
		XRayModule module = (XRayModule) find("xray");
		int[] chunk = context.computeOnClient(mc -> new int[] {mc.player.chunkPosition().x() + 4, mc.player.chunkPosition().z()});
		int x = chunk[0] * 16;
		int z = chunk[1] * 16;
		int y = -40;
		server.runCommand("fill " + x + " " + (y - 2) + " " + z + " " + (x + 15) + " " + (y + 8) + " " + (z + 15) + " deepslate");
		// Oda 5x4, tavan 3
		server.runCommand("fill " + (x + 1) + " " + y + " " + (z + 1) + " " + (x + 5) + " " + (y + 2) + " " + (z + 4) + " air");
		// Tünel 12 blok, 1 geniş, 2 yüksek
		server.runCommand("fill " + (x + 1) + " " + y + " " + (z + 13) + " " + (x + 12) + " " + (y + 1) + " " + (z + 13) + " air");
		// Doğal gibi: her şerit bir basamak yukarıda, yüksekliği 3/4 değişiyor
		for (int i = 0; i < 4; i++) {
			server.runCommand("fill " + (x + 8 + i) + " " + (y + i) + " " + (z + 1) + " " + (x + 8 + i) + " " + (y + i + 2 + (i % 2)) + " " + (z + 10) + " air");
		}
		AABB natural = new AABB(x + 8, y, z + 1, x + 12, y + 8, z + 11);
		context.runOnClient(mc -> module.settings().stream().filter(s -> s.id().equals("boxes")).findFirst().orElseThrow().deserialize("true"));
		server.runCommand("gamemode spectator @a");
		server.runCommand("tp @a " + (x + 7) + " " + (y + 14) + " " + (z - 6) + " 0 50");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> module.setEnabled(true));
		context.waitTicks(40);
		List<CavityScanner.Group> dug = context.computeOnClient(mc -> module.all());
		boolean stoneCage = context.computeOnClient(mc -> XRayModule.isCage(net.minecraft.world.level.block.Blocks.DEEPSLATE.defaultBlockState()));
		boolean oreNormal = context.computeOnClient(mc -> !XRayModule.isCage(net.minecraft.world.level.block.Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState()));
		context.waitTicks(20);
		context.takeScreenshot("xray_kafes");
		System.out.println("[xray] kazilmis " + dug.stream().map(CavityScanner.Group::bounds).toList());
		context.runOnClient(mc -> module.settings().stream().filter(s -> s.id().equals("mode")).findFirst().orElseThrow().deserialize("1"));
		context.waitTicks(40);
		List<CavityScanner.Group> all = context.computeOnClient(mc -> module.all());
		context.runOnClient(mc -> {
			module.settings().stream().filter(s -> s.id().equals("mode")).findFirst().orElseThrow().deserialize("0");
			module.setEnabled(false);
		});
		server.runCommand("fill " + x + " " + (y - 2) + " " + z + " " + (x + 15) + " " + (y + 8) + " " + (z + 15) + " air");
		boolean room = dug.stream().anyMatch(g -> g.bounds().equals(new AABB(x + 1, y, z + 1, x + 6, y + 3, z + 5)));
		boolean tunnel = dug.stream().anyMatch(g -> g.bounds().equals(new AABB(x + 1, y, z + 13, x + 13, y + 2, z + 14)));
		boolean naturalHidden = dug.stream().noneMatch(g -> g.bounds().intersects(natural));
		boolean naturalInAll = all.stream().anyMatch(g -> g.bounds().intersects(natural));
		check(stoneCage, "X-Ray deepslate'i kafes yapmadi");
		check(oreNormal, "X-Ray cevheri kafes yapti");
		check(room, "X-Ray oyulmus odayi bulmadi");
		check(tunnel, "X-Ray 1x2 tuneli bulmadi");
		check(naturalHidden, "X-Ray dogal boslugu kazilmis saydi");
		check(naturalInAll, "X-Ray butun bosluklar kipinde dogal boslugu gostermedi");
	}

	/**
	 * X-Ray (gömülü cevher): altı yanı deepslate ile kapalı elmas cevheri kafeslerin arasından görünmeli. Aynı sahne cevhersiz
	 * de çekilir; ekranın ortasındaki elmas renkli pikseller karşılaştırılır.
	 */
	private static void testXRayEnclosedOre(ClientGameTestContext context, TestServerContext server) {
		XRayModule module = (XRayModule) find("xray");
		int[] chunk = context.computeOnClient(mc -> new int[] {mc.player.chunkPosition().x() + 2, mc.player.chunkPosition().z() + 2});
		int x = chunk[0] * 16;
		int z = chunk[1] * 16;
		int y = -40;
		String fill = "fill " + x + " " + y + " " + z + " " + (x + 14) + " " + (y + 10) + " " + (z + 10) + " ";
		String ore = "setblock " + (x + 7) + " " + (y + 5) + " " + (z + 5) + " ";
		server.runCommand(fill + "deepslate");
		server.runCommand("gamemode spectator @a");
		// Göz hizası (1.62) cevherin ortasına denk gelir
		server.runCommand("tp @a " + (x + 7.5) + " " + (y + 5.5 - 1.62) + " " + (z - 4) + " 0 0");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> module.setEnabled(true));
		context.waitTicks(40);
		int without = diamondPixels(context.takeScreenshot("xray_gomulu_yok"));
		server.runCommand(ore + "deepslate_diamond_ore");
		context.waitTicks(40);
		int with = diamondPixels(context.takeScreenshot("xray_gomulu_elmas"));
		context.runOnClient(mc -> module.setEnabled(false));
		server.runCommand(fill + "air");
		System.out.println("[xray] gomulu cevher: elmas pikseli " + without + " -> " + with);
		check(with > without + 20, "X-Ray dort yani kapali cevheri cizmedi: " + without + " -> " + with);
	}

	/** Ekranın ortasındaki (yüksekliğin üçte biri kadar kare) camgöbeği pikseller. */
	private static int diamondPixels(java.nio.file.Path screenshot) {
		try {
			java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(screenshot.toFile());
			int half = image.getHeight() / 6;
			int count = 0;
			for (int py = image.getHeight() / 2 - half; py < image.getHeight() / 2 + half; py++) {
				for (int px = image.getWidth() / 2 - half; px < image.getWidth() / 2 + half; px++) {
					int rgb = image.getRGB(px, py);
					int r = rgb >> 16 & 255;
					if ((rgb >> 8 & 255) > r + 40 && (rgb & 255) > r + 40) {
						count++;
					}
				}
			}
			return count;
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	/** Tekil iz kuralı ve öneri sıralaması: dünya gerektirmeyen kısımlar. */
	private static void testHuntRules() {
		Map<String, Boolean> summaries = new java.util.LinkedHashMap<>();
		summaries.put("1 ender sandığı", true);
		summaries.put("1 ender sandığı, 1 tabela", true);
		summaries.put("2 depo, 1 tabela", true);
		summaries.put("3 ender sandığı", false);
		summaries.put("1 shulker", false);
		summaries.put("5 depo", false);
		summaries.put("1 depo, 1 yatak", false);
		for (Map.Entry<String, Boolean> entry : summaries.entrySet()) {
			boolean stray = SiteType.isStraySummary(entry.getKey());
			if (stray != entry.getValue()) {
				throw new AssertionError("Tekil iz karari yanlis: '" + entry.getKey() + "' -> " + stray);
			}
		}
		int[] counts = new int[com.emre.basefinder.scan.BlockCategory.values().length];
		counts[com.emre.basefinder.scan.BlockCategory.ENDER_CHEST.ordinal()] = 1;
		SiteType lone = SiteType.classify(counts, 0, SiteType.score(counts));
		if (lone != SiteType.STRAY) {
			throw new AssertionError("Tek ender sandigi tekil iz olmali: " + lone);
		}
		counts[com.emre.basefinder.scan.BlockCategory.SHULKER.ordinal()] = 1;
		SiteType withShulker = SiteType.classify(counts, 0, SiteType.score(counts));
		if (withShulker == SiteType.STRAY || withShulker == null) {
			throw new AssertionError("Shulker'li kume tekil iz olmamali: " + withShulker);
		}
		System.out.println("[av] tekil iz kurallari gecti");
	}

	/**
	 * Base Haritası: kapsama katmanı, öneriler ve Av listesi. Sahte kayıtlarla (hafızaya eklenip sonra silinir)
	 * önerinin base yoğun hücreyi seçtiği, durum işaretinin diske yazıldığı ve iki görünümün çizildiği denenir.
	 */
	private static void testHuntMap(ClientGameTestContext context) {
		List<HuntPlanner.Suggestion> suggestions = context.computeOnClient(mc -> {
			SiteMemory memory = ((BaseFinderModule) find("basefinder")).memory();
			memory.open(mc, mc.level);
			long now = System.currentTimeMillis();
			List<SiteMemory.Entry> fake = List.of(
					new SiteMemory.Entry(SiteType.LARGE_BASE, 120, 50_100, -40, 50_200, now, now, "100 depo"),
					new SiteMemory.Entry(SiteType.LARGE_BASE, 90, 50_400, -40, 50_500, now, now, "60 depo"),
					new SiteMemory.Entry(SiteType.BASE, 30, -70_000, 60, 10_000, now, now, "10 depo"));
			return HuntPlanner.suggest(fake, ChunkCoverage.instance(), 5);
		});
		System.out.println("[av] oneriler " + suggestions);
		int expectedCell = HuntPlanner.cellOf(50_100);
		if (suggestions.isEmpty() || suggestions.get(0).cellX() != expectedCell || suggestions.get(0).cellZ() != HuntPlanner.cellOf(50_200)) {
			throw new AssertionError("Ilk oneri iki buyuk base'in hucresi olmaliydi: " + suggestions);
		}
		// Taranmış hücre önerilmemeli: oyuncunun bulunduğu hücre (yukarıda tarandı) önerilerde olmamalı
		double playerCoverage = context.computeOnClient(mc -> HuntPlanner.coverage(ChunkCoverage.instance(),
				HuntPlanner.cellOf(mc.player.getX()), HuntPlanner.cellOf(mc.player.getZ())));
		System.out.println("[av] oyuncu hucresi tarama orani=" + playerCoverage);
		if (playerCoverage <= 0.0) {
			throw new AssertionError("Oyuncunun hucresi taranmis gorunmeliydi");
		}

		// Durum işareti: kaydedilir, geri okunur, temizlenir
		boolean statusOk = context.computeOnClient(mc -> {
			SiteMemory memory = ((BaseFinderModule) find("basefinder")).memory();
			long now = System.currentTimeMillis();
			SiteMemory.Entry entry = new SiteMemory.Entry(SiteType.BASE, 40, 12_345, 20, -6_789, now, now, "12 depo");
			memory.setStatus(entry, SiteMemory.Status.RAIDED);
			boolean saved = java.nio.file.Files.exists(com.emre.basefinder.config.WorldFiles.sibling(memory.file(), ".durum"));
			boolean near = memory.statusAt(12_350, -6_780) == SiteMemory.Status.RAIDED;
			boolean far = memory.statusAt(13_000, -6_789) == SiteMemory.Status.NONE;
			memory.setStatus(entry, SiteMemory.Status.NONE);
			return saved && near && far && memory.status(entry) == SiteMemory.Status.NONE;
		});
		if (!statusOk) {
			throw new AssertionError("Av durumu kaydedilmedi ya da yanlis okundu");
		}

		// Hedef: bölge hedefi verilince Base Finder HUD'unda yön satırı ve yön noktası olmalı
		context.runOnClient(mc -> {
			find("basefinder").setEnabled(true);
			HuntTarget.set(new HuntTarget.Target(HuntTarget.Kind.SITE, "Test hedefi", (int) mc.player.getX() + 300, 60, (int) mc.player.getZ(),
					0xFFFF2E93, mc.level.dimension().identifier().toString(), 0, 0));
		});
		context.waitTicks(30);
		context.takeScreenshot("hunt_target");
		context.runOnClient(mc -> {
			SiteMemory memory = ((BaseFinderModule) find("basefinder")).memory();
			mc.gui.setScreen(new SiteMapScreen(null, memory));
		});
		context.waitTicks(10);
		context.takeScreenshot("hunt_map");
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.waitTicks(10);
		context.takeScreenshot("hunt_list");
		context.getInput().pressKey(InputConstants.KEY_C);
		context.waitTicks(2);
		boolean cleared = context.computeOnClient(mc -> HuntTarget.get() == null);
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.runOnClient(mc -> {
			mc.gui.setScreen(null);
			find("basefinder").setEnabled(false);
		});
		if (!cleared) {
			throw new AssertionError("C tusu hedefi kaldirmaliydi");
		}
	}

	private static Module find(String id) {
		return ModuleManager.instance().all().stream().filter(m -> m.id().equals(id)).findFirst().orElseThrow();
	}

	private static void testEspCulling(ClientGameTestContext context) {
		context.waitTicks(5);
		String failure = context.computeOnClient(mc -> {
			Camera camera = mc.gameRenderer.mainCamera();
			Vec3 eye = camera.position();
			Vector3fc f = camera.forwardVector();
			Vec3 forward = new Vec3(f.x(), f.y(), f.z());
			// Bakış yönüne dik, yatay sağ yön (bakış dik değilse tanımlı)
			Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
			StringBuilder errors = new StringBuilder();
			check(errors, "on", eye.add(forward.scale(10.0)), true);
			check(errors, "on-sag", eye.add(forward.scale(10.0)).add(right.scale(2.0)), true);
			check(errors, "cok-uzak", eye.add(forward.scale(3000.0)), true);
			check(errors, "arka", eye.add(forward.scale(-10.0)), false);
			check(errors, "tam-yan", eye.add(right.scale(30.0)), false);
			check(errors, "tam-diger-yan", eye.add(right.scale(-30.0)), false);
			return errors.toString();
		});
		if (!failure.isEmpty()) {
			throw new AssertionError("ESP gorus konisi hatali:" + failure);
		}
	}

	/**
	 * Totem bildirimleri: elde totem varken uyarı yok; totem patlayınca kalan sayısı; elden çıkınca "elinde totem yok".
	 * Patlama sunucudaki gerçek hasarla tetiklenir (totemi /kill değil /damage kullanır).
	 */
	/** AutoTotem: art arda patlamalarda sol el her seferinde yeniden totemle dolar ve ikinci vuruştan da sağ çıkılır. */
	private static void testAutoTotemRefill(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a weapon.offhand with totem_of_undying");
		server.runCommand("item replace entity @a hotbar.3 with totem_of_undying");
		server.runCommand("item replace entity @a hotbar.5 with totem_of_undying");
		server.runCommand("item replace entity @a inventory.2 with totem_of_undying");
		context.runOnClient(mc -> find("autototem").setEnabled(true));
		context.waitTicks(50);
		for (int pop = 1; pop <= 3; pop++) {
			server.runCommand("effect clear @a");
			server.runCommand("damage @p 100 minecraft:generic");
			context.waitTicks(25);
			final int round = pop;
			String failure = context.computeOnClient(mc -> {
				var player = mc.player;
				if (player.isDeadOrDying()) {
					return round + ". vuruşta ölündü";
				}
				if (!player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
					return round + ". patlamadan sonra sol el totem değil: " + player.getOffhandItem();
				}
				if (player.getInventory().getSelectedSlot() != 0) {
					return round + ". patlamadan sonra seçili hotbar slotu geri dönmedi: " + player.getInventory().getSelectedSlot();
				}
				// Hotbar 4. slotun totemi F ile sol ele gitti; envanterdeki totem o slota gelmeli
				if (round == 1 && (!player.getInventory().getItem(3).is(Items.TOTEM_OF_UNDYING) || !player.getInventory().getItem(11).isEmpty())) {
					return "hotbar slotu envanterden yenilenmedi: " + player.getInventory().getItem(3) + " / " + player.getInventory().getItem(11);
				}
				return null;
			});
			if (failure != null) {
				throw new AssertionError("AutoTotem: " + failure);
			}
		}
		// Savaş bitti: hasar almadan 2 sn geçince F ile boşalan hotbar slotuna envanterdeki totem gelmeli; savaş
		// sırasında (patlamalar arası 1,25 sn) gelmemeliydi
		server.runCommand("item replace entity @a inventory.10 with totem_of_undying");
		context.waitTicks(80);
		String restock = context.computeOnClient(mc -> {
			var inventory = mc.player.getInventory();
			int hotbarTotems = 0;
			for (int i = 0; i < 9; i++) {
				hotbarTotems += inventory.getItem(i).is(Items.TOTEM_OF_UNDYING) ? 1 : 0;
			}
			return inventory.getItem(19).isEmpty() && hotbarTotems >= 1 ? null : "envanter 19: " + inventory.getItem(19) + ", hotbar'da " + hotbarTotems + " totem";
		});
		if (restock != null) {
			throw new AssertionError("AutoTotem sakin anda hotbar'ı envanterden yenilemeliydi: " + restock);
		}
		// Ana elde patlayan totem (sunucu önce onu harcar): slotu E ile envanter açılınca savaş sürerken bile hemen,
		// ekran kapalıyken 2 sn sakin kalınca envanterden dolmalı
		// Kapatıp aç: önceki turlardan kalan yenilenecek slotlar bu turun yedeklerini almasın
		context.runOnClient(mc -> {
			find("autototem").setEnabled(false);
			find("autototem").setEnabled(true);
		});
		server.runCommand("clear @a");
		server.runCommand("effect clear @a");
		server.runCommand("item replace entity @a weapon.offhand with totem_of_undying");
		server.runCommand("item replace entity @a hotbar.0 with totem_of_undying");
		server.runCommand("item replace entity @a inventory.2 with totem_of_undying");
		server.runCommand("item replace entity @a inventory.3 with totem_of_undying");
		context.waitTicks(20);
		for (boolean open : new boolean[] {true, false}) {
			server.runCommand("effect clear @a");
			server.runCommand("damage @p 100 minecraft:generic");
			context.waitTicks(8);
			String before = context.computeOnClient(mc -> mc.player.getInventory().getItem(0).isEmpty() ? null : mc.player.getInventory().getItem(0).toString());
			if (before != null) {
				throw new AssertionError("Ana eldeki totem patlamalı ve savaşta hemen yenilenmemeliydi: " + before);
			}
			if (open) {
				context.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			}
			context.waitTicks(open ? 12 : 70);
			String hand = context.computeOnClient(mc -> mc.player.getInventory().getItem(0).is(Items.TOTEM_OF_UNDYING)
					&& mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) ? null
					: "hotbar 1: " + mc.player.getInventory().getItem(0) + ", sol el: " + mc.player.getOffhandItem());
			if (open) {
				context.runOnClient(mc -> mc.gui.setScreen(null));
			}
			if (hand != null) {
				throw new AssertionError("Ana elde patlayan totemin slotu yenilenmedi (envanter " + (open ? "açık" : "kapalı") + "): " + hand);
			}
		}
		context.runOnClient(mc -> find("autototem").setEnabled(false));
		server.runCommand("clear @a");
		server.runCommand("effect clear @a");
		server.runCommand("gamemode creative @a");
	}

	/**
	 * AutoTotem envanter modu: patlamadan sonra envanter ekranı gerçekten açılır, totem sol ele gelir, ekran kapanır.
	 * Oyuncunun kendi açtığı envanter kapatılmaz; totem yoksa ekran hiç açılmaz.
	 */
	private static void testAutoTotemInventoryMode(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("effect clear @a");
		server.runCommand("item replace entity @a weapon.offhand with totem_of_undying");
		server.runCommand("item replace entity @a inventory.2 with totem_of_undying");
		server.runCommand("item replace entity @a inventory.3 with totem_of_undying");
		context.runOnClient(mc -> {
			find("autototem").settings().stream().filter(s -> s.id().equals("openinv")).findFirst().orElseThrow().deserialize("true");
			find("autototem").setEnabled(true);
		});
		context.waitTicks(50);
		try {
			for (boolean own : new boolean[] {false, true}) {
				if (own) {
					context.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
				}
				server.runCommand("effect clear @a");
				server.runCommand("damage @p 100 minecraft:generic");
				boolean opened = false;
				for (int i = 0; i < 40; i++) {
					context.waitTicks(1);
					opened |= context.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
				}
				String state = context.computeOnClient(mc -> mc.player.getOffhandItem() + ", ekran " + mc.gui.screen());
				boolean totem = context.computeOnClient(mc -> mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING));
				boolean open = context.computeOnClient(mc -> mc.gui.screen() != null);
				if (!opened || !totem || open != own) {
					throw new AssertionError("AutoTotem envanter modu (oyuncu açtı: " + own + "): açıldı " + opened + ", sol el " + state);
				}
			}
			context.runOnClient(mc -> mc.gui.setScreen(null));
			// Son totem de patlar: envanterde totem yokken ekran açılmamalı
			server.runCommand("effect clear @a");
			server.runCommand("damage @p 100 minecraft:generic");
			for (int i = 0; i < 20; i++) {
				context.waitTicks(1);
				if (context.computeOnClient(mc -> mc.gui.screen() != null)) {
					throw new AssertionError("AutoTotem totem yokken envanteri açmamalıydı");
				}
			}
		} finally {
			context.runOnClient(mc -> {
				find("autototem").settings().stream().filter(s -> s.id().equals("openinv")).findFirst().orElseThrow().deserialize("false");
				find("autototem").setEnabled(false);
			});
		}
		server.runCommand("clear @a");
		server.runCommand("effect clear @a");
		server.runCommand("gamemode creative @a");
	}

	/**
	 * Dövüş kaydı: büyülü kılıçlı bir husk'un adına verilen 4 hasar "[Hasar] 4.0 (yaratık vuruşu..., elinde
	 * netherite_sword (Keskinlik V...))" diye yazılmalı; totemi patlatan hasar "en az ... (totem patladı)" olmalı.
	 * Rakip totemi ve zırh satırları ikinci oyuncu gerektirir, burada denenmez.
	 */
	private static void testCombatLog(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("effect clear @a");
		server.runCommand("tp @a 0 -60 0");
		server.runCommand("summon husk 2 -60 0 {NoAI:1b,PersistenceRequired:1b,Tags:[\"savas\"]}");
		server.runCommand("item replace entity @e[tag=savas] weapon.mainhand with netherite_sword[enchantments={sharpness:5}]");
		context.waitTicks(40);
		int before = context.computeOnClient(mc -> CombatLog.recentLines().size());

		server.runCommand("damage @p 4 minecraft:mob_attack by @e[tag=savas,limit=1]");
		context.waitTicks(10);
		List<String> lines = context.computeOnClient(mc -> CombatLog.recentLines());
		List<String> fresh = lines.subList(Math.min(before, lines.size()), lines.size());
		String hit = fresh.stream().filter(line -> line.startsWith("[Hasar]")).findFirst().orElse(null);
		if (hit == null || !hit.matches("\\[Hasar\\] 4[.,]0 \\(yaratık vuruşu.*") || !hit.contains("netherite_sword (")
				|| !hit.contains("V")) {
			throw new AssertionError("Hasar satırı beklenen gibi değil: " + fresh);
		}

		// Totemi patlatan hasar: önceki can 16 (20 - 4, emilim yok; doğal iyileşmeyle biraz artabilir) -> "en az 16-20 (totem patladı)"
		server.runCommand("item replace entity @a weapon.offhand with totem_of_undying");
		context.waitTicks(10);
		before = context.computeOnClient(mc -> CombatLog.recentLines().size());
		server.runCommand("damage @p 100 minecraft:generic");
		context.waitTicks(10);
		lines = context.computeOnClient(mc -> CombatLog.recentLines());
		fresh = lines.subList(Math.min(before, lines.size()), lines.size());
		List<String> hits = fresh.stream().filter(line -> line.startsWith("[Hasar]")).toList();
		if (hits.size() != 1 || !hits.get(0).matches("\\[Hasar\\] en az (1[6-9]|20)[.,]\\d \\(totem patladı\\) \\(generic.*")) {
			throw new AssertionError("Totem patlaması tek satır ve 'en az 16.0 (totem patladı)' olmalıydı: " + fresh);
		}
		BaseFinderClient.LOGGER.info("savas testi: {} / {}", hit, hits.get(0));

		server.runCommand("kill @e[tag=savas]");
		server.runCommand("clear @a");
		server.runCommand("effect clear @a");
		server.runCommand("gamemode creative @a");
	}

	/**
	 * Oto RTP: boş yerde yeniden ışınlanmalı, seçilen blokta ve base puanında durmalı; kalkış noktasındaki bloğu
	 * saymamalı; can azalınca ve komut ışınlamayınca kendini kapatmalı. "/tp" burada sunucunun /rtp'sinin yerini tutar.
	 */
	private static void testAutoRtp(ClientGameTestContext context, TestServerContext server) {
		Vec3 here = new Vec3(1000, 0, 0);
		assertEquals("true", String.valueOf(AutoRtpModule.leftBehind(Vec3.ZERO, here, 100, 0)), "kalkış noktasına yakın yer");
		assertEquals("false", String.valueOf(AutoRtpModule.leftBehind(Vec3.ZERO, here, 900, 0)), "varış noktasına yakın yer");
		assertEquals("false", String.valueOf(AutoRtpModule.leftBehind(null, here, 100, 0)), "boyut değişince kalkış noktası yok");
		assertEquals("false", String.valueOf(AutoRtpModule.worthStopping(SiteType.VILLAGE, 90, 30)), "köyde durulmaz");
		assertEquals("false", String.valueOf(AutoRtpModule.worthStopping(SiteType.BASE, 90, 0)), "puan kapalı");

		Module rtp = find("autortp");
		server.runCommand("gamemode creative @a");
		server.runCommand("tp @a 0.5 -60 0.5 0 0");
		context.waitTicks(SETTLE_TICKS);
		// Kalkış yerinde de var: burada durursa eski chunk'ları sayıyor demektir
		server.runCommand("setblock 5 -60 5 beacon");
		server.runCommand("forceload add 3000 0");
		server.runCommand("forceload add 5000 0");
		context.waitTicks(20);
		server.runCommand("setblock 3005 -60 5 beacon");
		server.runCommand("fill 5000 -60 5 5007 -60 7 barrel");
		context.runOnClient(mc -> {
			setSetting(rtp, "command", "/tp @s ~1000 ~ ~");
			setSetting(rtp, "scanseconds", "5");
			setSetting(rtp, "timeout", "10");
			rtp.setEnabled(true);
		});
		waitForRtpStop(context, rtp, 900);
		assertRtp(context, 3000, "Bulundu: Beacon");
		context.takeScreenshot("autortp_block");

		context.runOnClient(mc -> rtp.setEnabled(true));
		waitForRtpStop(context, rtp, 900);
		assertRtp(context, 5000, "Bulundu: ");

		server.runCommand("gamemode survival @a");
		context.runOnClient(mc -> rtp.setEnabled(true));
		context.waitTicks(50);
		server.runCommand("damage @p 15 minecraft:generic");
		waitForRtpStop(context, rtp, 40);
		assertRtp(context, 6000, "can azaldı");
		server.runCommand("gamemode creative @a");

		context.runOnClient(mc -> {
			setSetting(rtp, "command", "/list");
			rtp.setEnabled(true);
		});
		waitForRtpStop(context, rtp, 700);
		assertRtp(context, 6000, "komut ışınlamadı: /list");

		context.runOnClient(mc -> {
			rtp.settings().forEach(Setting::reset);
			// Oto RTP puan için açtı; sonraki bölümler kapalı bekliyor
			find("basefinder").setEnabled(false);
		});
		server.runCommand("setblock 5 -60 5 air");
		server.runCommand("setblock 3005 -60 5 air");
		server.runCommand("fill 5000 -60 5 5007 -60 7 air");
		server.runCommand("forceload remove all");
		server.runCommand("tp @a 0.5 -60 0.5 0 0");
		context.waitTicks(SETTLE_TICKS);
		System.out.println("Oto RTP: blok, base, can ve bos komut durumlari dogru");
	}

	/** Oyuncunun /tp yazabilmesi için komutlara izin veren ayrı bir dünya. */
	private static void autoRtpWorld(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder()
				.adjustSettings(settings -> settings.setAllowCommands(true)).create()) {
			singleplayer.getConnection().waitForChunksRender();
			testAutoRtp(context, singleplayer.getServer());
		}
	}

	private static void waitForRtpStop(ClientGameTestContext context, Module rtp, int maxTicks) {
		for (int waited = 0; waited < maxTicks; waited += 10) {
			context.waitTicks(10);
			if (!context.computeOnClient(mc -> rtp.isEnabled())) {
				return;
			}
		}
		throw new AssertionError("Oto RTP " + maxTicks + " tick icinde durmadi, x=" + context.computeOnClient(mc -> mc.player.getX()));
	}

	private static void assertRtp(ClientGameTestContext context, double expectedX, String expectedText) {
		double x = context.computeOnClient(mc -> mc.player.getX());
		String shown = context.computeOnClient(mc -> ((AutoRtpModule) find("autortp")).lastResult());
		if (Math.abs(x - expectedX) > 50 || !shown.contains(expectedText)) {
			throw new AssertionError("Oto RTP x=" + expectedX + " yerinde '" + expectedText + "' ile durmaliydi: x=" + x + " " + shown);
		}
	}

	private static void testTotemNotifications(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		// Yaratıcı modda hasar alınmaz: totem ancak hayatta kalma modunda patlar
		server.runCommand("gamemode survival @a");
		server.runCommand("item replace entity @a weapon.offhand with totem_of_undying");
		server.runCommand("give @a totem_of_undying 2");
		context.waitTicks(10);
		context.runOnClient(mc -> Toasts.configure(false, 4));
		context.runOnClient(mc -> Toasts.configure(true, 4));
		context.waitTicks(10);
		List<String> shown = context.computeOnClient(mc -> Toasts.visibleTexts());
		if (shown.stream().anyMatch(text -> text.contains("totem yok"))) {
			throw new AssertionError("Elde totem varken uyari cikmamaliydi: " + shown);
		}

		server.runCommand("damage @p 100 minecraft:generic");
		context.waitTicks(15);
		shown = context.computeOnClient(mc -> Toasts.visibleTexts());
		if (!shown.contains("Totem patladı! Envanterde 2 totem kaldı") || shown.stream().anyMatch(text -> text.startsWith("Elinde totem yok"))) {
			throw new AssertionError("Patlama haberi kalan 2 totemi yazmali, ayrica 'elinde yok' cikmamaliydi: " + shown);
		}
		context.takeScreenshot("totem_pop");

		context.runOnClient(mc -> Toasts.configure(false, 4));
		context.runOnClient(mc -> Toasts.configure(true, 4));
		server.runCommand("item replace entity @a weapon.offhand with totem_of_undying");
		context.waitTicks(5);
		server.runCommand("item replace entity @a weapon.offhand with air");
		context.waitTicks(5);
		shown = context.computeOnClient(mc -> Toasts.visibleTexts());
		// Sunucu önce ana eldeki totemi kullanır: give ile gelen ilk totem ana el yuvasındaydı ve patladı, sol eldeki kaldı.
		// Sol el boşaltılınca envanterde bir totem kalır
		if (!shown.contains("Elinde totem yok! Envanterde 1 totem var")) {
			throw new AssertionError("Totem elden cikinca uyari gelmeliydi: " + shown);
		}
		context.takeScreenshot("totem_hand");
		server.runCommand("clear @a totem_of_undying");
		server.runCommand("gamemode creative @a");
	}

	private static void check(StringBuilder errors, String name, Vec3 center, boolean expected) {
		if (EspDraw.isVisible(AABB.ofSize(center, 1.0, 1.0, 1.0)) != expected) {
			errors.append(' ').append(name).append(expected ? " gorunmedi" : " elenmedi");
		}
	}

	/** Modül Listesi'nin tuşu yok: GUI'den "Görüntü" sekmesine geçip kapat. */
	private static void closeModuleListFromGui(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(ClickGuiScreen.class);
		context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).useGlass(false));
		context.waitTicks(2);
		clickGui(context, screen -> screen.categoryPoint(1), LEFT_BUTTON);
		context.waitTicks(2);
		clickGui(context, screen -> screen.cardPoint(3), LEFT_BUTTON);
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(null);
	}

	/**
	 * Base ESP: düz dünyanın dibine (Y -59..-57) 14 fıçı, 7 huni ve yanan bir fırın kurulur; tek küme olarak bulunmalı.
	 * Y 0'ın üstündeki fıçılar (varsayılan sınır) ve en az blok sayısının altındaki küçük küme sayılmamalı.
		 */
	/**
	 * Yer Altı İzleri: Y 0 altındaki iki köylü + zırh askılığı tek varlık izi olmalı (yanlarındaki sandıklı vagon
	 * madenlerde doğal olduğu için sayılmaz, Y 0 üstündeki köylüler de sayılmaz). Piston ve sandık sesi ile kırılan blok
	 * tek ses izi olmalı; doğal sculk sesi sayılmamalı.
	 */
	private static void testSignals(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		server.runCommand("tp @a 8 -60 8 facing 20 -59 20");
		context.waitTicks(SETTLE_TICKS);
		server.runCommand("summon villager 20 -60 20 {NoAI:1b}");
		server.runCommand("summon villager 21 -60 20 {NoAI:1b}");
		server.runCommand("summon armor_stand 22 -60 21");
		server.runCommand("summon chest_minecart 20 -60 22");
		server.runCommand("summon villager 20 20 20 {NoAI:1b,NoGravity:1b}");
		server.runCommand("summon villager 21 20 20 {NoAI:1b,NoGravity:1b}");
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf signals"));
		context.waitTicks(30);

		// Ses menzili ~16 blok: hepsi oyuncudan 10-11 blok uzakta (6 bloktan yakını kendi sesi sayılıp atlanır)
		server.runCommand("playsound minecraft:block.piston.extend block @a 18 -59 8");
		context.waitTicks(15);
		server.runCommand("playsound minecraft:block.piston.contract block @a 18 -59 8");
		context.waitTicks(15);
		server.runCommand("playsound minecraft:block.chest.open block @a 18 -59 10");
		server.runCommand("playsound minecraft:block.sculk_sensor.clicking block @a 18 -59 9");
		server.runCommand("setblock 18 -60 12 stone");
		server.runCommand("setblock 18 -60 12 air destroy");
		context.waitTicks(25);
		context.takeScreenshot("signals");

		List<EntitySignals.Signal> signals = context.computeOnClient(mc -> SignalsModule.entitySignals());
		List<SoundTrail.Spot> spots = context.computeOnClient(mc -> SignalsModule.soundSpots());
		String focusedLabel = context.computeOnClient(mc -> SignalsModule.focusedLabel());
		System.out.println("[signals] nisangah yazisi=" + focusedLabel);
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf signals"));
		context.waitTicks(2);
		System.out.println("[signals] varlik=" + signals.size() + " ses=" + spots.size());
		if (signals.size() != 1) {
			throw new AssertionError("Tek varlik izi bulunmaliydi: " + signals.size());
		}
		EntitySignals.Signal signal = signals.getFirst();
		System.out.println("[signals] varlik ozeti=" + signal.summary() + " puan=" + signal.score());
		if (signal.count(EntitySignals.Kind.VILLAGER) != 2 || signal.count(EntitySignals.Kind.ARMOR_STAND) != 1
				|| signal.count(EntitySignals.Kind.MINECART) != 0 || signal.score() != 7) {
			throw new AssertionError("Varlik izi 2 koylu + 1 zirh askiligi (puan 7) olmaliydi: " + signal.summary());
		}
		if (spots.size() != 1) {
			throw new AssertionError("Tek ses izi bulunmaliydi: " + spots.size());
		}
		SoundTrail.Spot spot = spots.getFirst();
		System.out.println("[signals] ses ozeti=" + spot.summary() + " toplam=" + spot.total());
		if (spot.count(SoundTrail.Kind.PISTON) != 2 || spot.count(SoundTrail.Kind.STORAGE) != 1
				|| spot.count(SoundTrail.Kind.BREAK) != 1 || spot.total() != 4) {
			throw new AssertionError("Ses izi 2 piston + 1 sandik + 1 kirma olmaliydi: " + spot.summary());
		}
	}

	private static void testBaseEsp(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		server.runCommand("tp @a 8 -60 8 0 0");
		context.waitTicks(SETTLE_TICKS);
		server.runCommand("fill 12 -59 14 18 -58 14 barrel");
		server.runCommand("fill 12 -57 14 18 -57 14 hopper");
		// Fırın yakıt ve eritilecek bir şey varsa yanar ve uzun süre yanık kalır (64 kömür)
		server.runCommand("setblock 15 -59 12 furnace");
		server.runCommand("item replace block 15 -59 12 container.0 with minecraft:raw_iron 64");
		server.runCommand("item replace block 15 -59 12 container.1 with minecraft:coal 64");
		server.runCommand("fill 12 10 14 19 10 14 barrel");
		server.runCommand("fill 40 -59 40 41 -59 40 barrel");

		context.waitTicks(SETTLE_TICKS);
		singleplayer.getConnection().waitForChunksRender();

		context.runOnClient(mc -> mc.player.connection.sendCommand("bf baseesp"));
		// Base Finder da açık: sol üstteki listede depo görünmeli (ekran görüntüsünde)
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf basefinder"));
		server.runCommand("tp @a 8 -60 8 facing 15 -58 14");
		context.waitTicks(SETTLE_TICKS * 2);
		context.takeScreenshot("baseesp");
		List<StorageClusters.Cluster> clusters = context.computeOnClient(mc -> BaseEspModule.clusters());
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf baseesp"));
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf basefinder"));
		context.waitTicks(2);
		System.out.println("[baseesp] kumeler=" + clusters.size());
		if (clusters.size() != 1) {
			throw new AssertionError("Tek kume bulunmaliydi (Y 0 ustu ve kucuk kume sayilmamali): " + clusters.size());
		}
		StorageClusters.Cluster cluster = clusters.getFirst();
		System.out.println("[baseesp] sandik=" + cluster.containerCount() + " huni=" + cluster.hoppers() + " yanan=" + cluster.litFurnaces());
		if (cluster.containerCount() != 14 || cluster.hoppers() != 7 || cluster.litFurnaces() != 1) {
			throw new AssertionError("Kume 14 fici, 7 huni ve 1 yanan firin icermeliydi: " + cluster);
		}

		testHiddenStorage(context, singleplayer);
		testNameHider(context);
		testHudModules(context, singleplayer);
	}

	/**
	 * Yaklaşan oyuncudan depoları gizleyen sunucu: fıçılar taşa çevrilince (anti-ESP eklentisinin yaptığı gibi) Base ESP
	 * onları hatırlayıp saymaya devam etmeli; oyuncu uzaklaşıp dönünce hafıza silinmiş ve fıçılar gitmiş olmalı.
	 */
	private static void testHiddenStorage(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf baseesp"));
		context.waitTicks(SETTLE_TICKS);
		server.runCommand("fill 12 -59 14 18 -58 14 stone");
		context.waitTicks(SETTLE_TICKS);
		List<StorageClusters.Cluster> hidden = context.computeOnClient(mc -> BaseEspModule.clusters());
		System.out.println("[baseesp] gizlenince kumeler=" + hidden.size()
				+ (hidden.isEmpty() ? "" : " sandik=" + hidden.getFirst().containerCount()));
		if (hidden.size() != 1 || hidden.getFirst().containerCount() != 14) {
			throw new AssertionError("Gizlenen ficilar hatirlanmaliydi: " + hidden);
		}

		server.runCommand("tp @a 600 -60 600");
		context.waitTicks(SETTLE_TICKS);
		server.runCommand("tp @a 8 -60 8");
		context.waitTicks(SETTLE_TICKS * 2);
		singleplayer.getConnection().waitForChunksRender();
		List<StorageClusters.Cluster> after = context.computeOnClient(mc -> BaseEspModule.clusters());
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf baseesp"));
		context.waitTicks(2);
		System.out.println("[baseesp] uzaklasip donunce kumeler=" + after.size());
		if (!after.isEmpty()) {
			throw new AssertionError("Uzaklasinca hafiza silinmeliydi: " + after);
		}
	}

	/** Name Hider: kendi ad düz metinde ve biçimli metinde (stil korunarak) takma adla değişmeli; kapalıyken değişmemeli. */
	private static void testNameHider(ClientGameTestContext context) {
		String name = context.computeOnClient(mc -> mc.getUser().getName());
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf namehider"));
		context.waitTicks(2);
		String plain = context.computeOnClient(mc -> NameHiderModule.filter("Merhaba " + name + "!"));
		String formatted = context.computeOnClient(mc -> {
			StringBuilder builder = new StringBuilder();
			NameHiderModule.filter(Component.literal("<" + name + "> selam").getVisualOrderText()).accept((position, style, codepoint) -> {
				builder.appendCodePoint(codepoint);
				return true;
			});
			return builder.toString();
		});
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf namehider"));
		context.waitTicks(2);
		String disabled = context.computeOnClient(mc -> NameHiderModule.filter("Merhaba " + name));
		System.out.println("[baseesp] namehider duz=" + plain + " bicimli=" + formatted);
		if (!"Merhaba Ben!".equals(plain) || !"<Ben> selam".equals(formatted) || !disabled.contains(name)) {
			throw new AssertionError("Name Hider adi degistirmedi ya da kapaliyken degistirdi: " + plain + " / " + formatted + " / " + disabled);
		}
	}

	/** Performans kutuları, durum çubukları, Storage ESP ve Render Optimizer: açılınca çökmemeli (ekran görüntüsü). */
	private static void testHudModules(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		// Durum çubukları yaratıcı modda çizilmez (oyununki gibi)
		singleplayer.getServer().runCommand("gamemode survival @a");
		context.runOnClient(mc -> {
			for (String id : new String[] {"statshud", "statusbars", "storageesp", "renderoptimizer", "modulelist"}) {
				mc.player.connection.sendCommand("bf " + id);
			}
		});
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("hud_modules");
		context.runOnClient(mc -> {
			for (String id : new String[] {"statshud", "statusbars", "storageesp", "renderoptimizer", "modulelist"}) {
				mc.player.connection.sendCommand("bf " + id);
			}
		});
		context.waitTicks(2);
	}

	/**
	 * Bastion Bulucu: Nether'a yerleştirilen bastion bulunup kaydedilmeli; Nether yıkık portalı (taş tuğlaları
	 * karataş tuğlaya dönüşür) eşiği geçmemeli.
	 */
	private static void testBastionFinder(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		server.runCommand("gamemode spectator @a");
		// Yapı yalnızca yüklü chunk'lara yerleştirilebilir: önce ışınlan, sonra yerleştir
		server.runCommand("execute in minecraft:the_nether run tp @a 600 90 600 0 60");
		context.waitTicks(SETTLE_TICKS * 5);
		server.runCommand("execute in minecraft:the_nether run place structure minecraft:ruined_portal_nether 600 64 600");
		context.waitTicks(SETTLE_TICKS * 2);
		singleplayer.getConnection().waitForChunksRender();
		int portalBricks = context.computeOnClient(mc -> {
			int total = 0;
			int centerX = SectionPos.blockToSectionCoord(mc.player.getBlockX());
			int centerZ = SectionPos.blockToSectionCoord(mc.player.getBlockZ());
			for (int chunkX = centerX - 3; chunkX <= centerX + 3; chunkX++) {
				for (int chunkZ = centerZ - 3; chunkZ <= centerZ + 3; chunkZ++) {
					BastionScanner.ChunkSummary summary = BastionScanner.scan(mc.level.getChunk(chunkX, chunkZ));
					total += summary == null ? 0 : summary.bricks();
				}
			}
			return total;
		});
		System.out.println("[bastion] yikik portal tugla=" + portalBricks);
		if (portalBricks >= BastionSites.MIN_BRICKS) {
			throw new AssertionError("Yikik portal bastion esigini gecti: " + portalBricks + " tugla");
		}

		server.runCommand("execute in minecraft:the_nether run tp @a 0 110 -30 0 45");
		context.waitTicks(SETTLE_TICKS * 5);
		server.runCommand("execute in minecraft:the_nether run place structure minecraft:bastion_remnant 0 64 0");
		context.waitTicks(SETTLE_TICKS * 2);
		singleplayer.getConnection().waitForChunksRender();
		// Önceki test koşularının hafızası silinir: bastion ilk görülmede "yeni" olmalı
		java.nio.file.Path memoryFile = context.computeOnClient(mc -> com.emre.basefinder.config.WorldFiles.resolve("bastions", mc, Level.NETHER));
		try {
			java.nio.file.Files.deleteIfExists(memoryFile);
		} catch (java.io.IOException e) {
			throw new AssertionError("Bastion hafizasi silinemedi: " + memoryFile, e);
		}
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf bastion"));
		context.waitTicks(SETTLE_TICKS * 4);
		context.takeScreenshot("bastion_finder");
		int loaded = context.computeOnClient(mc -> BastionFinderModule.loadedCount());
		Boolean firstOld = context.computeOnClient(mc -> BastionFinderModule.lastAnnouncedOld());
		System.out.println("[bastion] yuklu=" + loaded + " ilk gorulme eski=" + firstOld);
		if (loaded < 1) {
			throw new AssertionError("Yerlestirilen bastion bulunmaliydi: yuklu " + loaded);
		}
		if (!Boolean.FALSE.equals(firstOld)) {
			throw new AssertionError("Ilk kez gorulen bastion yeni sayilmaliydi: " + firstOld);
		}
		// Yeniden bağlanmış gibi: oturum listesi ve hafıza kapanır (dosyaya yazılır), bastion tekrar bulununca "eski" olmalı
		context.runOnClient(mc -> ((BastionFinderModule) ModuleManager.instance().all().stream().filter(m -> m.id().equals("bastion")).findFirst().orElseThrow())
				.onLevelChange());
		if (!java.nio.file.Files.exists(memoryFile)) {
			throw new AssertionError("Bastion hafizasi diske yazilmadi: " + memoryFile);
		}
		context.waitTicks(SETTLE_TICKS * 4);
		Boolean secondOld = context.computeOnClient(mc -> BastionFinderModule.lastAnnouncedOld());
		System.out.println("[bastion] ikinci gorulme eski=" + secondOld);
		context.takeScreenshot("bastion_finder_old");
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf bastion"));
		context.waitTicks(2);
		if (!Boolean.TRUE.equals(secondOld)) {
			throw new AssertionError("Hafizadaki bastion eski sayilmaliydi: " + secondOld);
		}
	}

	/**
	 * Elde yay varken atış yolu çizilmeli (ekran görüntüsünde görülür) ve yay olmayınca hiçbir şey çizilmemeli.
	 * Profiler aynı anda açılır: açık modüllerin sürelerini listelemeli.
	 */
	private static void testTrajectories(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		server.runCommand("item replace entity @a weapon.mainhand with bow");
		context.getInput().pressKey(InputConstants.KEY_Z);
		context.getInput().pressKey(InputConstants.KEY_I);
		// Profiler ilk ortalamayı bir saniyelik pencere dolunca verir
		context.waitTicks(SETTLE_TICKS * 3);
		context.takeScreenshot("2a_trajectory_bow");
		server.runCommand("item replace entity @a weapon.mainhand with ender_pearl");
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("2a2_trajectory_pearl");
		server.runCommand("item replace entity @a weapon.mainhand with air");
		context.getInput().pressKey(InputConstants.KEY_Z);
		context.getInput().pressKey(InputConstants.KEY_I);
		context.waitTicks(SETTLE_TICKS);
	}

	/**
	 * /wp add ile eklenen nokta dosyaya yazılmalı, modül kapatılıp açılınca geri gelmeli ve /wp del ile silinmeli.
	 * Oyuncu Uyarısı /bf komutuyla açılıp kapatılır: tek oyunculuda başka oyuncu yoktur, sadece sorunsuz çalıştığına bakılır.
	 */
	private static void testWaypoints(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(5);
		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("wp clear");
			mc.player.connection.sendCommand("wp add Test Evi");
			mc.player.connection.sendCommand("bf playeralert");
		});
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("2b2_waypoint");
		List<String> saved = context.computeOnClient(BaseFinderClientTest::savedWaypoints);
		if (saved.size() != 1 || !saved.get(0).endsWith(" - Test Evi")) {
			throw new AssertionError("Dosyada tek bir \"Test Evi\" noktasi olmaliydi: " + saved);
		}

		// Koordinatla girilen nokta alarmlı ("A") kaydedilmeli; /wp alert var olan noktada aç/kapa yapmalı
		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("wp at 5000 64 -5000 Uzak Hedef");
			mc.player.connection.sendCommand("wp alert test evi");
		});
		context.waitTicks(5);
		saved = context.computeOnClient(BaseFinderClientTest::savedWaypoints);
		if (!saved.contains("5000 64 -5000 A Uzak Hedef") || saved.stream().noneMatch(line -> line.endsWith(" A Test Evi"))) {
			throw new AssertionError("Koordinatli nokta ve alarmi acilan nokta \"A\" tipiyle kaydedilmeliydi: " + saved);
		}
		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("wp alert test evi");
			mc.player.connection.sendCommand("wp del uzak hedef");
		});
		context.waitTicks(5);
		saved = context.computeOnClient(BaseFinderClientTest::savedWaypoints);
		if (saved.size() != 1 || !saved.get(0).endsWith(" - Test Evi")) {
			throw new AssertionError("Alarm kapatilinca nokta tekrar normal olmaliydi: " + saved);
		}

		// Kapatıp açınca dosyadan geri gelmeli; silme komutu ancak nokta yüklüyse onu bulur
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(5);
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(5);
		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("wp del test evi");
			mc.player.connection.sendCommand("bf playeralert");
		});
		context.waitTicks(5);
		saved = context.computeOnClient(BaseFinderClientTest::savedWaypoints);
		if (!saved.isEmpty()) {
			throw new AssertionError("Silinen nokta dosyadan da kalkmaliydi: " + saved);
		}

		// Anında yeniden doğuran sunucu: oyuncu hiç ölü görünmez, yalnızca sunucunun bildirdiği son ölüm konumu gelir.
		// Nether'deki ölüm, oyuncu dünyadayken de Nether dosyasına kaydedilmeli
		context.runOnClient(mc -> mc.player.setLastDeathLocation(
				Optional.of(GlobalPos.of(Level.NETHER, new BlockPos(123, 45, -678)))));
		context.waitTicks(5);
		saved = context.computeOnClient(BaseFinderClientTest::savedWaypoints);
		if (!saved.contains("123 45 -678 D Ölüm")) {
			throw new AssertionError("Sunucunun bildirdigi Nether olumu kaydedilmeliydi: " + saved);
		}

		// Ölüm geçmişi: bütün ölümler tutulur, aynı ölüm (tekrar bildirilse de) bir kez yazılır.
		// Modül kapalıyken de kaydedilmeli: ölüm kaydı noktaları göstermekten bağımsız
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(5);
		context.runOnClient(mc -> mc.player.setLastDeathLocation(Optional.of(GlobalPos.of(Level.NETHER, new BlockPos(123, 45, -678)))));
		context.waitTicks(3);
		context.runOnClient(mc -> mc.player.setLastDeathLocation(Optional.of(GlobalPos.of(Level.OVERWORLD, new BlockPos(7, 70, 9)))));
		context.waitTicks(5);
		List<String> deaths = context.computeOnClient(mc -> DeathLog.recent(mc, 10));
		saved = context.computeOnClient(BaseFinderClientTest::savedWaypoints);
		if (deaths.size() != 2 || !deaths.get(0).endsWith(" Dünya 7 70 9") || !deaths.get(1).endsWith(" Nether 123 45 -678")
				|| !saved.contains("7 70 9 D Ölüm")) {
			throw new AssertionError("Olum gecmisi iki olumu birer kez tutmali, modul kapaliyken de kaydetmeliydi: " + deaths + " / " + saved);
		}
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(5);
		context.runOnClient(mc -> {
			mc.player.setLastDeathLocation(Optional.empty());
			try {
				Files.deleteIfExists(WaypointFile.resolve(mc, Level.NETHER));
				Files.deleteIfExists(WaypointFile.resolve(mc, Level.OVERWORLD));
				Files.deleteIfExists(mc.gameDirectory.toPath().resolve("config/basefinder/deaths").resolve(
						WaypointFile.resolve(mc, Level.OVERWORLD).getFileName().toString().replace("_minecraft_overworld", "")));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(5);
	}

	/** Kırılmak üzere olan bir kazma ele alınınca uyarı HUD'da görünmeli (ekran görüntüsünde görülür). */
	private static void testDurability(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf durability"));
		server.runCommand("item replace entity @a weapon.mainhand with diamond_pickaxe[damage=1500]");
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("2b3_durability");
		server.runCommand("item replace entity @a weapon.mainhand with air");
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf durability"));
		context.waitTicks(5);
	}

	/**
	 * Zoom tuşu basılıyken görüş yakınlaşmalı (ekran görüntüsünde görülür). Zoom'un böleni ayrıca sayıyla sınanır.
	 */
	private static void testViewModules(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("bf zoom");
		});
		context.waitTicks(5);
		context.getInput().holdKey(InputConstants.KEY_C);
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("2b5_zoom");
		float zoomed = context.computeOnClient(mc -> ZoomModule.divisor(1.0F));
		context.getInput().releaseKey(InputConstants.KEY_C);
		context.waitTicks(SETTLE_TICKS);
		float released = context.computeOnClient(mc -> ZoomModule.divisor(1.0F));
		if (zoomed < 3.9F || released != 1.0F) {
			throw new AssertionError("Zoom tusu basiliyken bolen 4, birakinca 1 olmaliydi: " + zoomed + " / " + released);
		}

		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("bf zoom");
		});
		context.waitTicks(5);
	}

	/**
	 * Taş bir bloğun içine aşağı doğru oyulan 1x1'lik, 20 blok derinliğinde, ağzı açık kuyu bulunmalı; yatay bir tünel
	 * ve 2x2'lik geniş bir çukur ise kuyu sayılmamalı.
	 */
	private static void testTunnelEsp(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		String atPlayer = "execute as @a at @s run ";
		// Dar kuyu: 3x3 taş sütunun ortasında yukarıdan aşağı 1x1 boşluk, dibinde zemin
		server.runCommand(atPlayer + "fill ~10 ~ ~-22 ~12 ~20 ~-20 stone");
		server.runCommand(atPlayer + "fill ~11 ~1 ~-21 ~11 ~20 ~-21 air");
		// Yatay tünel: 3 genişlik x 4 yükseklik taşın ortasında 1x2 boşluk
		server.runCommand(atPlayer + "fill ~14 ~ ~-22 ~29 ~3 ~-20 stone");
		server.runCommand(atPlayer + "fill ~14 ~1 ~-21 ~29 ~2 ~-21 air");
		// Geniş çukur: 4x4 taş sütunun ortasında 2x2 boşluk
		server.runCommand(atPlayer + "fill ~10 ~ ~-30 ~13 ~20 ~-27 stone");
		server.runCommand(atPlayer + "fill ~11 ~1 ~-29 ~12 ~20 ~-28 air");
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf tunnelesp"));
		context.waitTicks(SETTLE_TICKS * 3);
		context.takeScreenshot("2b6_tunnel_esp");

		int[] found = context.computeOnClient(mc -> {
			BlockPos feet = mc.player.blockPosition();
			int shaft = 0;
			int other = 0;
			for (int chunkX = SectionPos.blockToSectionCoord(feet.getX() + 10); chunkX <= SectionPos.blockToSectionCoord(feet.getX() + 29); chunkX++) {
				for (int chunkZ = SectionPos.blockToSectionCoord(feet.getZ() - 30); chunkZ <= SectionPos.blockToSectionCoord(feet.getZ() - 20); chunkZ++) {
					for (AABB box : TunnelScanner.scan(mc.level, mc.level.getChunk(chunkX, chunkZ), 8)) {
						if (box.minX == feet.getX() + 11 && box.minZ == feet.getZ() - 21) {
							shaft += (int) box.getYsize();
						} else if (box.minX >= feet.getX() + 10 && box.minX <= feet.getX() + 29
								&& box.minZ >= feet.getZ() - 30 && box.minZ <= feet.getZ() - 20) {
							other += (int) box.getYsize();
						}
					}
				}
			}
			return new int[] {shaft, other};
		});
		if (found[0] != 20) {
			throw new AssertionError("20 blok derinligindeki kuyunun tamami bulunmaliydi, bulunan derinlik: " + found[0]);
		}
		if (found[1] != 0) {
			throw new AssertionError("Yatay tunel ve 2x2 cukur kuyu sayilmamaliydi, bulunan uzunluk: " + found[1]);
		}
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf tunnelesp"));
		server.runCommand(atPlayer + "fill ~10 ~ ~-30 ~29 ~20 ~-20 air");
		context.waitTicks(5);
	}

	/**
	 * /hud düzenleyiciyi açmalı; taşınan bir HUD öğesinin konumu düzenleyici kapanınca dosyaya yazılmalı ve
	 * /hud reset dosyayı (taşınmış öğe kalmadığı için) silmeli. Base Finder bu sırada açıktır: listesi taşınır.
	 */
	private static void testHudEditor(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.player.connection.sendCommand("hud"));
		context.waitForScreen(HudEditorScreen.class);
		context.waitTicks(5);
		context.runOnClient(mc -> HudLayout.setOffset("basefinder.list", 60, 40));
		context.waitTicks(5);
		context.takeScreenshot("2b7_hud_editor");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(null);
		context.waitTicks(2);
		List<String> saved = context.computeOnClient(BaseFinderClientTest::savedHudLayout);
		if (!saved.contains("basefinder.list=60,40")) {
			throw new AssertionError("Tasinan HUD ogesi dosyaya yazilmaliydi: " + saved);
		}
		context.runOnClient(mc -> mc.player.connection.sendCommand("hud reset"));
		context.waitTicks(5);
		saved = context.computeOnClient(BaseFinderClientTest::savedHudLayout);
		if (!saved.isEmpty()) {
			throw new AssertionError("/hud reset sonrasi kayitli konum kalmamaliydi: " + saved);
		}
	}

	/** HUD düzen dosyasının yorum olmayan satırları; dosya yoksa boş liste. */
	/** Modüllerin kare başına süresi ve menünün ilk / sonraki açılışlarındaki kare aralıkları: [hiz] satırları. */
	private static void measureSpeed(ClientGameTestContext context) {
		ModuleManager manager = ModuleManager.instance();
		context.runOnClient(mc -> manager.timings().setEnabled(true));
		context.waitTicks(100);
		context.runOnClient(mc -> {
			double total = 0;
			for (ModuleTimings.Entry entry : manager.timings().latest()) {
				total += entry.frameMillis();
				System.out.println(String.format(java.util.Locale.ROOT, "[hiz] modul %s tick=%.3f kare=%.3f", entry.module().id(), entry.tickMillis(), entry.frameMillis()));
			}
			System.out.println(String.format(java.util.Locale.ROOT, "[hiz] kare toplam=%.3f fps=%d", total, mc.getFps()));
			manager.timings().setEnabled(false);
		});
		for (String name : new String[] {"ilk", "ikinci", "ucuncu"}) {
			List<long[]> frames = new ArrayList<>();
			long[] pressed = {0}, begun = {0};
			boolean[] recording = {true};
			context.runOnClient(mc -> net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
				if (!recording[0] || !(screen instanceof ClickGuiScreen)) {
					return;
				}
				pressed[0] = System.nanoTime();
				net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.beforeExtract(screen).register((s, g, x, y, d) -> begun[0] = System.nanoTime());
				net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s, g, x, y, d) -> frames.add(new long[] {begun[0], System.nanoTime()}));
			}));
			context.getInput().pressKey(InputConstants.KEY_RSHIFT);
			context.waitForScreen(ClickGuiScreen.class);
			context.waitTicks(50);
			context.runOnClient(mc -> {
				StringBuilder out = new StringBuilder("[hiz] menu " + name + " kare=" + frames.size() + " yavas (an:aralik/cizim ms):");
				long before = pressed[0];
				for (long[] frame : frames) {
					long gap = (frame[1] - before) / 1_000_000, own = (frame[1] - frame[0]) / 1_000_000;
					if (gap >= 25 || own >= 4) {
						out.append(' ').append((frame[1] - pressed[0]) / 1_000_000).append(':').append(gap).append('/').append(own);
					}
					before = frame[1];
				}
				System.out.println(out);
				recording[0] = false;
				mc.gui.setScreen(null);
			});
			context.waitTicks(10);
		}
	}

	private static void setBaseFinder(ClientGameTestContext context, String id, boolean on) {
		context.runOnClient(mc -> find("basefinder").settings().stream().filter(setting -> setting.id().equals(id)).findFirst().orElseThrow()
				.deserialize(Boolean.toString(on)));
	}

	/** Dünyadaki kutular, etiketler ve kartlar yüksek ölçekli büyük ekranda (1920x1200, GUI ölçeği 4). */
	private static void espShots(ClientGameTestContext context) {
		int before = context.computeOnClient(mc -> mc.options.guiScale().get());
		context.getInput().resizeWindow(1920, 1200);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(4);
			mc.resizeGui();
			ModuleManager.instance().toggle(find("fullbright"));
		});
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("2b_kutular_1200");
		// Base bilgisinin üç yeri ayrı ayrı açılıp kapanır; her biri için bir görüntü
		String[] places = {"infolist", "infolabel", "infocard"};
		for (int place = 1; place <= 3; place++) {
			for (int i = 0; i < places.length; i++) {
				setBaseFinder(context, places[i], place == 3 || i == place);
			}
			context.waitTicks(25);
			context.takeScreenshot("2b_bilgi_" + place);
		}
		for (String id : places) {
			setBaseFinder(context, id, id.equals("infolist"));
		}
		context.runOnClient(mc -> Toasts.discovery("Tarla", "43 m · Güneybatı", 0, 4, true));
		context.waitTicks(20);
		context.takeScreenshot("2b_bildirim_ust");
		context.runOnClient(mc -> {
			mc.player.setYRot(mc.player.getYRot() + 70);
			ModuleManager.instance().toggle(find("baseesp"));
		});
		context.waitTicks(SETTLE_TICKS * 3);
		context.takeScreenshot("2b_kutular_1200_yan");
		context.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() - 70));
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("2b_kutular_1200_baseesp");
		context.getInput().resizeWindow(854, 480);
		context.runOnClient(mc -> {
			ModuleManager.instance().toggle(find("baseesp"));
			ModuleManager.instance().toggle(find("fullbright"));
			mc.options.guiScale().set(before);
			mc.resizeGui();
		});
		context.waitTicks(5);
	}

	private static List<String> savedHudLayout(Minecraft mc) {
		Path file = mc.gameDirectory.toPath().resolve("config/basefinder-hud.properties");
		if (!Files.exists(file)) {
			return List.of();
		}
		try {
			return Files.readAllLines(file).stream().filter(line -> !line.isBlank() && !line.startsWith("#")).toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Waypoint dosyalarındaki bütün satırlar. */
	private static List<String> savedWaypoints(Minecraft mc) {
		Path directory = mc.gameDirectory.toPath().resolve("config/basefinder/waypoints");
		if (!Files.isDirectory(directory)) {
			return List.of();
		}
		List<String> lines = new ArrayList<>();
		try (Stream<Path> files = Files.list(directory)) {
			for (Path file : files.toList()) {
				lines.addAll(Files.readAllLines(file));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return lines;
	}

	/**
	 * Donut defteri, sunucunun gerçek mesajlarını (oyun loglarından alınmış, İngilizce ve Türkçe) doğru saymalı:
	 * satış, alım, teslim ve shard ayrı ayrı toplanmalı; listeleme ve "parayı toplama" mesajı para sayılmamalı.
	 */
	/**
	 * Market: API yanıtı (resmi şemadaki alan adlarıyla) çözülmeli, normal fiyat satışların ortancası olmalı ve yalnızca
	 * yeterince ucuz ilan fırsat sayılmalı. Fiyat metni eşleşmesi yarım sayıları kabul etmemeli.
	 */
	private static void testMarket() {
		String listingJson = """
				{"status":200,"result":[
				{"item":{"id":"minecraft:totem_of_undying","count":1,"display_name":"Totem of Undying","lore":[]},"price":20000,"seller":{"name":"Ali","uuid":"u1"},"time_left":100},
				{"item":{"id":"minecraft:emerald","count":64,"display_name":"Emerald"},"price":640000.0,"seller":{"name":"Veli","uuid":"u2"},"time_left":5},
				{"item":{"id":"minecraft:diamond_sword","count":1,"display_name":"Kilic","enchants":{"enchantments":{"levels":{"minecraft:sharpness":5,"minecraft:looting":3}}}},"price":900,"seller":{"name":"Can","uuid":"u3"}},
				{"item":{"id":"minecraft:shulker_box","count":1,"display_name":"Kutu","contents":[{"id":"minecraft:dirt","count":64}]},"price":10,"seller":{"name":"Can","uuid":"u3"}},
				{"item":{"count":1},"price":5},
				"bozuk"]}""";
		List<MarketListing> listings = MarketParser.listings(listingJson);
		if (listings.size() != 4 || !listings.get(0).itemId().equals("totem_of_undying") || listings.get(1).unitPrice() != 10000
				|| !listings.get(2).key().equals("diamond_sword|looting=3,sharpness=5") || !listings.get(3).container()
				|| !listings.get(0).seller().equals("Ali") || !MarketParser.listings("<html>hata</html>").isEmpty()) {
			throw new AssertionError("Market ilanlari yanlis cozuldu: " + listings);
		}

		PriceBook book = new PriceBook();
		long[] soldFor = {90000, 100000, 110000, 100000, 5000000};
		StringBuilder salesJson = new StringBuilder("{\"result\":[");
		for (int i = 0; i < soldFor.length; i++) {
			salesJson.append(i == 0 ? "" : ",").append("{\"item\":{\"id\":\"minecraft:totem_of_undying\",\"count\":1},\"price\":").append(soldFor[i])
					.append(",\"seller\":{\"name\":\"S\",\"uuid\":\"s\"},\"unixMillisDateSold\":").append(1000 + i).append("}");
		}
		salesJson.append("]}");
		List<MarketParser.Sale> sales = MarketParser.sales(salesJson.toString());
		sales.forEach(book::add);
		// Aynı sayfa ikinci kez okununca satışlar yeniden sayılmamalı
		boolean countedAgain = book.add(sales.get(0));
		long reference = book.reference("totem_of_undying", 5);
		if (sales.size() != soldFor.length || countedAgain || reference != 100000 || book.reference("totem_of_undying", 6) != 0
				|| book.reference("emerald", 1) != 0) {
			throw new AssertionError("Normal fiyat, ucuk satisa ragmen ortanca (100000) olmaliydi: " + reference + ", yeniden sayildi=" + countedAgain);
		}
		MarketListing totem = listings.get(0);
		if (MarketModule.dealProfit(totem, reference, 40) != 80000 || MarketModule.dealProfit(totem, reference, 85) != 0
				|| MarketModule.dealProfit(totem, 0, 40) != 0 || MarketModule.dealProfit(listings.get(3), 1000000, 40) != 0) {
			throw new AssertionError("Firsat hesabi yanlis: " + MarketModule.dealProfit(totem, reference, 40));
		}
		if (!MarketBuyer.mentionsPrice("§7Price: §a$ 48K", 48000) || !MarketBuyer.mentionsPrice("Fiyat: $39.8K", 39800)
				|| !MarketBuyer.mentionsPrice("$48,000", 48000) || MarketBuyer.mentionsPrice("$480K", 48000)
				|| MarketBuyer.mentionsPrice("$48.5K", 48000) || MarketBuyer.mentionsPrice("$480000", 48000)
				|| MarketBuyer.mentionsPrice("$4K", 48000)) {
			throw new AssertionError("Fiyat metni eslesmesi yanlis");
		}
	}

	/** Fiyat Takibi: ilan açıklamasından fiyat/satıcı okuma ve en ucuzun seçilmesi. */
	private static void testPriceWatch() {
		long price = PriceWatch.lorePrice(List.of("§7Seller: §f.DeputyARK", "§7Expires in 2d", "§aPrice: §f$ 420K"));
		long fallback = PriceWatch.lorePrice(List.of("Left click to buy", "§e$1.2M"));
		long none = PriceWatch.lorePrice(List.of("Unbreaking III", "Mending"));
		String seller = PriceWatch.loreSeller(List.of("§7Price: $420K", "§7Seller: §f.DeputyARK"));
		if (price != 420_000L || fallback != 1_200_000L || none != 0L || !seller.equals(".DeputyARK")) {
			throw new AssertionError("Fiyat Takibi aciklama okumasi yanlis: " + price + " / " + fallback + " / " + none + " / " + seller);
		}
		PriceWatch watch = new PriceWatch();
		long now = System.currentTimeMillis();
		boolean first = watch.add(new PriceWatch.Sighting(900_000L, "Ali", 100, true, now));
		watch.add(new PriceWatch.Sighting(450_000L, "Veli", 80, false, now));
		boolean again = watch.add(new PriceWatch.Sighting(900_000L, "ali", 100, true, now + 1));
		watch.add(new PriceWatch.Sighting(300_000L, "Eski", 100, false, now - 31 * 60_000L));
		watch.expire(now);
		if (!first || again || watch.size() != 2 || watch.cheapest().price() != 450_000L) {
			throw new AssertionError("Fiyat Takibi en ucuzu yanlis secti: " + watch.size() + " / " + watch.cheapest());
		}
	}

	/** AFK Koruması: yalnızca gerçek tehlikede çıkmalı; düşük canla açılmış olmak (yeni hasar yokken) neden sayılmaz. */
	/**
	 * Yaklaşma bildirimi: ilk güncelleme sessiz, mesafeye girince bir kez, sınırın biraz dışına çıkıp girince tekrar
	 * gelmemeli; iyice uzaklaşıp dönünce yeniden gelmeli. Alarmsız noktalar hiç bildirilmemeli.
	 */
	private static void testProximityAlerts() {
		ProximityAlerts alerts = new ProximityAlerts();
		List<Waypoint> points = List.of(new Waypoint("Hedef", 1000, 64, 0, false, true), new Waypoint("Ev", 0, 64, 0, false, false));
		int[] xs = {0, 850, 920, 950, 890, 920, 700, 950};
		int[] expected = {0, 0, 1, 0, 0, 0, 0, 1};
		for (int i = 0; i < xs.length; i++) {
			List<Waypoint> entered = alerts.update(points, xs[i], 0, 100);
			if (entered.size() != expected[i] || (!entered.isEmpty() && !entered.get(0).name().equals("Hedef"))) {
				throw new AssertionError("x=" + xs[i] + " icin " + expected[i] + " bildirim beklendi: " + entered);
			}
		}
		// Dünyaya hedefin yanında girilince bildirim gelmemeli
		ProximityAlerts fresh = new ProximityAlerts();
		if (!fresh.update(points, 990, 0, 100).isEmpty()) {
			throw new AssertionError("Ilk guncelleme sessiz olmaliydi");
		}
	}

	private static void testAfkGuard() {
		if (AfkGuardModule.danger(true, false, 20.0F, 8, null) == null || AfkGuardModule.danger(false, true, 6.0F, 8, null) == null
				|| AfkGuardModule.danger(false, false, 20.0F, 8, "Ali") == null || AfkGuardModule.danger(false, false, 6.0F, 8, null) != null
				|| AfkGuardModule.danger(false, true, 12.0F, 8, null) != null || AfkGuardModule.danger(false, true, 6.0F, 0, null) != null
				|| AfkGuardModule.danger(false, true, 0.0F, 8, null) != null) {
			throw new AssertionError("AFK Korumasi tehlike karari yanlis");
		}
	}

	/**
	 * Farm Sayacı: açıldıktan sonra envantere giren eşyalar sayılmalı, açılmadan önce duranlar ve envanterden çıkanlar
	 * sayılmamalı (HUD ekran görüntüsünde görülür).
	 */
	/** Oto Büyü kararları: hedef listesi okuma, satır seçimi ve raf sayısına göre ulaşılabilecek en yüksek seviye. */
	private static void testEnchantPlanner() {
		EnchantTargets targets = EnchantTargets.parse("minecraft:efficiency:4, unbreaking:3 silk_touch");
		boolean parsed = targets.accepts("minecraft:efficiency", 5) && !targets.accepts("efficiency", 3)
				&& targets.accepts("minecraft:silk_touch", 1) && !targets.accepts("minecraft:fortune", 3)
				&& targets.format().equals("efficiency:4,unbreaking:3,silk_touch")
				&& EnchantTargets.parse(targets.format()).entries().equals(targets.entries())
				&& EnchantTargets.parse("").accepts("minecraft:fortune", 1);
		List<EnchantPlanner.Offer> offers = List.of(
				new EnchantPlanner.Offer(0, 9, "minecraft:unbreaking", 3),
				new EnchantPlanner.Offer(1, 20, "minecraft:fortune", 2),
				new EnchantPlanner.Offer(2, 30, "minecraft:efficiency", 3));
		int lowMatch = EnchantPlanner.bestMatch(offers, targets, 1);
		int strictMatch = EnchantPlanner.bestMatch(offers, targets, 30);
		EnchantPlanner.Budget poor = new EnchantPlanner.Budget(25, 64, 0, false);
		EnchantPlanner.Budget keep = new EnchantPlanner.Budget(31, 64, 29, false);
		int highestPoor = EnchantPlanner.highestAffordable(offers, poor, 1);
		int cheapest = EnchantPlanner.cheapestAffordable(offers, keep);
		boolean noLapis = new EnchantPlanner.Budget(40, 2, 0, false).canAfford(offers.get(2));
		if (!parsed || lowMatch != 0 || strictMatch != EnchantPlanner.NONE || highestPoor != 1 || cheapest != 0 || noLapis
				|| EnchantPlanner.maxCost(15) != 30 || EnchantPlanner.maxCost(0) != 8 || EnchantPlanner.maxCost(40) != 30) {
			throw new AssertionError("Oto Buyu kararlari yanlis: liste=" + parsed + " (" + targets.format() + "), eslesme "
					+ lowMatch + "/" + strictMatch + ", yuksek=" + highestPoor + ", ucuz=" + cheapest + ", lapissiz=" + noLapis);
		}
	}

	/**
	 * Oto Büyü: 15 kitaplıklı masada iki büyülenmemiş kazmadan birini Fortune, diğerini Silk Touch setinin tamamıyla,
	 * tohum çözülerek önceden hesaplanan sonuçlarla (gerekirse kitapla yenileyerek) büyüleyip envantere geri almalı.
	 * Her tahmin (yenileme kitapları dahil) gerçek sonuçla birebir tutmalı.
	 */
	private static void testAutoEnchant(ClientGameTestContext context, TestServerContext server) {
		String atPlayer = "execute as @a at @s run ";
		server.runCommand(atPlayer + "tp @s ~ ~ ~ 0 0");
		server.runCommand(atPlayer + "fill ~-2 ~ ~2 ~2 ~1 ~6 bookshelf");
		server.runCommand(atPlayer + "fill ~-1 ~ ~3 ~1 ~1 ~5 air");
		server.runCommand(atPlayer + "setblock ~ ~ ~4 enchanting_table");
		server.runCommand("clear @a");
		server.runCommand("gamemode survival @a");
		server.runCommand("xp set @a 2000 levels");
		server.runCommand("give @a diamond_pickaxe 2");
		server.runCommand("give @a book 256");
		server.runCommand("give @a lapis_lazuli 256");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf autoenchant"));
		context.runOnClient(mc -> {
			BlockPos table = mc.player.blockPosition().offset(0, 0, 4);
			mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(table), Direction.NORTH, table, false));
		});
		EnchantTargets fortune = EnchantTargets.parse("fortune:3,efficiency:4,unbreaking:3");
		EnchantTargets silk = EnchantTargets.parse("silk_touch,efficiency:4,unbreaking:3");
		int done = 0;
		int waited = 0;
		for (; waited < 6000 && done < 2; waited += 20) {
			context.waitTicks(20);
			done = context.computeOnClient(mc -> enchantedPickaxes(mc).size());
			// Şanssız tohumda yenileme kitapları envanteri doldurup modülü durduruyordu
			if (context.computeOnClient(mc -> countItem(mc, Items.ENCHANTED_BOOK)) >= 12) {
				server.runCommand("clear @a enchanted_book");
			}
		}
		context.takeScreenshot("9b8_auto_enchant");
		String result = context.computeOnClient(mc -> {
			StringBuilder text = new StringBuilder();
			for (ItemStack pickaxe : enchantedPickaxes(mc)) {
				java.util.Map<String, Integer> enchants = new java.util.LinkedHashMap<>();
				for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(pickaxe).entrySet()) {
					enchants.put(EnchantTargets.path(entry.getKey().getRegisteredName()), entry.getIntValue());
				}
				text.append(fortune.satisfiedBy(enchants) ? "FORTUNE " : silk.satisfiedBy(enchants) ? "SILK " : "EKSIK ")
						.append(enchants).append(' ');
			}
			return text.toString();
		});
		int[] predictions = context.computeOnClient(mc -> AutoEnchantModule.predictionStats());
		int[] after = context.computeOnClient(mc -> new int[] {
				mc.player.experienceLevel, countItem(mc, Items.BOOK), countItem(mc, Items.ENCHANTED_BOOK)});
		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("bf autoenchant");
			mc.player.closeContainer();
		});
		server.runCommand(atPlayer + "fill ~-2 ~ ~2 ~2 ~1 ~6 air");
		server.runCommand("kill @e[type=item]");
		server.runCommand("clear @a");
		server.runCommand("xp set @a 0 levels");
		server.runCommand("gamemode creative @a");
		context.waitTicks(5);
		int waitedTicks = waited;
		String summary = "Oto Buyu: " + result + "| tahmin " + predictions[0] + " dogru / " + predictions[1]
				+ " yanlis, " + waitedTicks + " tick, seviye " + after[0] + ", kitap " + after[1] + ", buyulu kitap " + after[2];
		System.out.println(summary);
		if (done < 2 || !result.contains("FORTUNE") || !result.contains("SILK") || predictions[1] != 0 || predictions[0] < 2) {
			throw new AssertionError("Oto Buyu bir Fortune bir Silk Touch kazma yapmali, tahminler tutmaliydi: " + summary);
		}
	}

	/**
	 * Oto Büyü masa dışı işleri: XP yokken kayıtlı farm noktasına dönüp önündeki moba vurmalı; XP gelince masaya
	 * dönüp kazmayı büyülemeli; iş bitince yenilemeden kalan değersiz kitapları öğütme taşında sökmeli.
	 */
	private static void testEnchantErrands(ClientGameTestContext context, TestServerContext server) {
		String atPlayer = "execute as @a at @s run ";
		server.runCommand(atPlayer + "tp @s ~ ~ ~ 0 0");
		server.runCommand(atPlayer + "fill ~-2 ~ ~2 ~2 ~1 ~6 bookshelf");
		server.runCommand(atPlayer + "fill ~-1 ~ ~3 ~1 ~1 ~5 air");
		server.runCommand(atPlayer + "setblock ~ ~ ~4 enchanting_table");
		server.runCommand(atPlayer + "setblock ~-2 ~ ~ grindstone[face=floor]");
		server.runCommand(atPlayer + "summon husk ~ ~ ~-2 {NoAI:1b,PersistenceRequired:1b}");
		server.runCommand("clear @a");
		server.runCommand("gamemode survival @a");
		server.runCommand("xp set @a 0 levels");
		server.runCommand("xp set @a 0 points");
		server.runCommand("give @a diamond_pickaxe 1");
		server.runCommand("give @a book 64");
		server.runCommand("give @a lapis_lazuli 64");
		// Farm noktası: husk'a bakarken kaydedilir; taş en yakın taş olarak bulunur
		server.runCommand(atPlayer + "tp @s ~ ~ ~ 180 0");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("buyu farm");
			mc.player.connection.sendCommand("buyu tas");
		});
		server.runCommand(atPlayer + "tp @s ~ ~ ~ 0 0");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf autoenchant"));
		context.runOnClient(mc -> {
			BlockPos table = mc.player.blockPosition().offset(0, 0, 4);
			mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(table), Direction.NORTH, table, false));
		});
		context.waitTicks(SETTLE_TICKS * 4);
		int attacksWhilePoor = context.computeOnClient(mc -> AutoEnchantModule.errandStats()[1]);
		boolean tableClosed = context.computeOnClient(mc -> mc.gui.screen() == null);
		context.takeScreenshot("9b9_enchant_farm");
		server.runCommand("xp add @a 60 levels");
		EnchantTargets fortune = EnchantTargets.parse("fortune:3,efficiency:4,unbreaking:3");
		boolean finished = false;
		int waited = 0;
		for (; waited < 4000 && !finished; waited += 20) {
			context.waitTicks(20);
			finished = context.computeOnClient(mc -> enchantedPickaxes(mc).size() == 1 && AutoEnchantModule.errandStats()[2] == 0
					&& mc.gui.screen() == null);
		}
		context.takeScreenshot("9b10_enchant_grind");
		String result = context.computeOnClient(mc -> {
			List<ItemStack> pickaxes = enchantedPickaxes(mc);
			if (pickaxes.isEmpty()) {
				return "kazma yok";
			}
			java.util.Map<String, Integer> enchants = new java.util.LinkedHashMap<>();
			for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(pickaxes.getFirst()).entrySet()) {
				enchants.put(EnchantTargets.path(entry.getKey().getRegisteredName()), entry.getIntValue());
			}
			return (fortune.satisfiedBy(enchants) ? "FORTUNE " : "EKSIK ") + enchants;
		});
		int[] errands = context.computeOnClient(mc -> AutoEnchantModule.errandStats());
		int[] predictions = context.computeOnClient(mc -> AutoEnchantModule.predictionStats());
		int[] items = context.computeOnClient(mc -> new int[] {countItem(mc, Items.BOOK), countItem(mc, Items.ENCHANTED_BOOK)});
		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("bf autoenchant");
			mc.player.closeContainer();
		});
		server.runCommand(atPlayer + "fill ~-2 ~ ~-2 ~2 ~1 ~6 air");
		server.runCommand("kill @e[type=husk]");
		server.runCommand("kill @e[type=item]");
		server.runCommand("kill @e[type=experience_orb]");
		server.runCommand("clear @a");
		server.runCommand("xp set @a 0 levels");
		server.runCommand("gamemode creative @a");
		context.waitTicks(5);
		int waitedTicks = waited;
		String summary = "Oto Buyu isleri: " + result + " | farmda vurus " + attacksWhilePoor + " (masa kapandi=" + tableClosed
				+ "), toplam vurus " + errands[1] + ", sokulen " + errands[0] + ", bekleyen " + errands[2]
				+ ", tahmin " + predictions[0] + "/" + predictions[1] + ", kitap " + items[0] + ", buyulu kitap " + items[1]
				+ ", " + waitedTicks + " tick";
		System.out.println(summary);
		if (attacksWhilePoor == 0 || !tableClosed || !result.startsWith("FORTUNE") || errands[2] != 0 || predictions[1] != 0
				|| items[0] + items[1] != 64) {
			throw new AssertionError("Oto Buyu XP icin farma gidip donmeli, kitaplari tasta sokmeliydi: " + summary);
		}
	}

	/** Envanterdeki (masadan geri alınmış) büyülü elmas kazmalar. */
	private static List<ItemStack> enchantedPickaxes(Minecraft mc) {
		List<ItemStack> found = new java.util.ArrayList<>();
		for (int slot = 0; slot < mc.player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = mc.player.getInventory().getItem(slot);
			if (stack.is(Items.DIAMOND_PICKAXE) && stack.isEnchanted()) {
				found.add(stack);
			}
		}
		return found;
	}

	private static int countItem(Minecraft mc, net.minecraft.world.item.Item item) {
		int count = 0;
		for (int slot = 0; slot < mc.player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = mc.player.getInventory().getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	private static void testFarmStats(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("give @a bone 5");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf farmstats"));
		context.waitTicks(SETTLE_TICKS);
		// Ganimeti sandığa giden farm: totem envantere girmez, ölen Evoker'lardan sayılır
		server.runCommand("execute as @a at @s run summon evoker ~2 ~ ~3 {NoAI:1b}");
		server.runCommand("execute as @a at @s run summon evoker ~-2 ~ ~3 {NoAI:1b}");
		server.runCommand("execute as @a at @s run summon husk ~ ~ ~4 {NoAI:1b}");
		server.runCommand("bossbar add basefinder:raid {translate:\"event.minecraft.raid\"}");
		server.runCommand("bossbar set basefinder:raid players @a");
		context.waitTicks(SETTLE_TICKS);
		server.runCommand("kill @e[type=evoker]");
		server.runCommand("bossbar remove basefinder:raid");
		context.waitTicks(SETTLE_TICKS);
		int[] killed = context.computeOnClient(mc -> new int[] {FarmStatsModule.killed(EntityTypes.EVOKER), FarmStatsModule.killed(EntityTypes.HUSK)});
		if (killed[0] != 2 || killed[1] != 0) {
			throw new AssertionError("Farm Sayaci olen 2 Evoker'i saymali, yasayan husk'i saymamaliydi: " + killed[0] + " / " + killed[1]);
		}
		server.runCommand("kill @e[type=husk]");
		server.runCommand("kill @e[type=item]");
		server.runCommand("give @a totem_of_undying 3");
		server.runCommand("give @a emerald 40");
		context.waitTicks(SETTLE_TICKS);
		server.runCommand("clear @a emerald 30");
		// Sayaç saniyede bir bakar: azalış ile artış aynı saniyeye düşerse yalnızca net fark görülür
		context.waitTicks(SETTLE_TICKS);
		server.runCommand("give @a emerald 2");
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("9b7_farm_stats");
		int[] gained = context.computeOnClient(mc -> new int[] {
				FarmStatsModule.gained(Items.TOTEM_OF_UNDYING), FarmStatsModule.gained(Items.EMERALD), FarmStatsModule.gained(Items.BONE)});
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf farmstats"));
		server.runCommand("clear @a totem_of_undying");
		server.runCommand("clear @a emerald");
		server.runCommand("clear @a bone");
		context.waitTicks(5);
		// Envanter sayımı varsayılan olarak kapalı: açılmadıkça eşyalar sayılmaz
		if (gained[0] != 0 || gained[1] != 0 || gained[2] != 0) {
			throw new AssertionError("Farm Sayaci envanter sayimi kapaliyken esya saymamaliydi: " + gained[0] + " / " + gained[1] + " / " + gained[2]);
		}
	}

	private static void testDonutLedger() {
		DonutLedger ledger = new DonutLedger();
		String[] messages = {
				"You listed 64 Block of Diamond for $ 2.7M",
				".DeputyARK bought your Block of Diamond for $2.7M",
				"Dinoguy19 bought your Redstone Dust for $30K while you were away",
				"fluffywuffy15 Block of Emerald eşyanızı şu fiyata satın aldı: $25K",
				"You earned $200K from auction",
				"You bought 6 Shulker Box for $ 12.5K",
				"3 Obsidian eşyasını $ 1.5K karşılığında satın aldınız",
				"64 Block of Emerald eşyasını $ 25K karşılığında listelediniz",
				"Teslim ettiniz 64 Ağlayan Obsidiyen ve aldınız $672K",
				"You earned 1 Shard for playing the server",
				"towering_tree sent you a teleport here request",
				"This item was already bought",
		};
		for (String message : messages) {
			ledger.accept(message);
		}
		if (ledger.salesTotal() != 2_755_000L || ledger.salesCount() != 3) {
			throw new AssertionError("Satis 2.755.000 (3 adet) olmaliydi: " + ledger.salesTotal() + " / " + ledger.salesCount());
		}
		if (ledger.spentTotal() != 14_000L || ledger.purchaseCount() != 2) {
			throw new AssertionError("Alim 14.000 (2 adet) olmaliydi: " + ledger.spentTotal() + " / " + ledger.purchaseCount());
		}
		if (ledger.deliveredTotal() != 672_000L || ledger.shards() != 1 || ledger.net() != 2_755_000L + 672_000L - 14_000L) {
			throw new AssertionError("Teslim 672.000, shard 1 olmaliydi: " + ledger.deliveredTotal() + " / " + ledger.shards() + " / " + ledger.net());
		}
		DonutLedger.Item diamond = ledger.find("block of diamond").get(0);
		if (diamond.listedCount() != 64 || diamond.listedPrice() != 2_700_000L || diamond.soldTotal() != 2_700_000L) {
			throw new AssertionError("Elmas blogu 64 adet 2.7M listelenip satilmis olmaliydi: " + diamond.listedCount() + " / " + diamond.listedPrice());
		}

		// Kaydedip geri yüklenen defter aynı rakamları vermeli
		DonutLedger restored = new DonutLedger();
		restored.deserialize(ledger.serialize());
		if (restored.net() != ledger.net() || restored.find("emerald").isEmpty()) {
			throw new AssertionError("Defter dosyadan ayni geri gelmeliydi: " + restored.net() + " / " + ledger.net());
		}
		if (!"$2.7M".equals(DonutLedger.formatMoney(2_700_000L)) || !"$12K".equals(DonutLedger.formatMoney(12_000L)) || !"-$500".equals(DonutLedger.formatMoney(-500L))) {
			throw new AssertionError("Para yazimi yanlis: " + DonutLedger.formatMoney(2_700_000L) + " " + DonutLedger.formatMoney(12_000L) + " " + DonutLedger.formatMoney(-500L));
		}

		// Reklam filtresi: gerçek reklam fısıltıları yakalanmalı, normal konuşma yakalanmamalı
		String[] adverts = {"Yo bro lookup auto-hub.cc for free money!", "LMAO I JUST GOT 2x ELYTRAS ON THIS SITE PASTAGAMER.STORE",
				"yoo wemmbu just launched public unstablesmp the ip is unstablesmp(.)im remove brackets"};
		for (String advert : adverts) {
			if (!DonutModule.isAdvert(advert)) {
				throw new AssertionError("Reklam olarak taninmaliydi: " + advert);
			}
		}
		for (String normal : new String[] {"sen kimsin", "can you tp me. i have 2 totems", "gg wp"}) {
			if (DonutModule.isAdvert(normal)) {
				throw new AssertionError("Reklam sayilmamaliydi: " + normal);
			}
		}
		System.out.println("[donut] defter ve reklam filtresi dogru");
	}

	/**
	 * Donut modülleri: bölge tablosu videodaki örnek koordinatlarla tutmalı, Farm Optimizer yerdeki eşyayı ve yanan
	 * TNT'yi gizlemeli, çark tuşa basılı tutunca açılmalı, Oto Kazı bedrock'a kadar kazıp kendiliğinden durmalı.
	 */
	private static void testDonutModules(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		testGrowthTraces(context, server);
		testVineGrowth(context, server);

		// Bildirimler: genel haber sohbete gider, totem haberi sağ altta kart olarak görünmeli (ekran görüntüsünde görülür)
		context.runOnClient(mc -> {
			Toasts.show("Base Finder", "Base (54p) bulundu: §e-1 -60 8 §7(7 depo, 1 spawner)", 0xFFFF8A3D);
			Toasts.showCorner("Totem", "Totem patladı! Envanterde 2 totem kaldı", 0xFFFDE047);
		});
		context.waitTicks(10);
		context.takeScreenshot("9b1_toasts");
		checkRegion(114708, 91676, 22, DonutRegions.Zone.EU_CENTRAL);
		checkRegion(-136116, 177460, 107, DonutRegions.Zone.EU_WEST);
		checkRegion(135912, 72949, 34, DonutRegions.Zone.EU_CENTRAL);
		checkRegion(-61589, 130111, 28, DonutRegions.Zone.EU_CENTRAL);
		checkRegion(-200000, -200000, 82, DonutRegions.Zone.OCEANIA);
		if (DonutRegions.index(300_000) != -1 || DonutRegions.index(-225_001) != -1 || !DonutRegions.range(6).equals("75k..125k")) {
			throw new AssertionError("Bolge haritasinin sinirlari yanlis: " + DonutRegions.index(300_000) + " / " + DonutRegions.range(6));
		}

		DonutWheel.Entry command = DonutWheel.parse("Ev = /home 1");
		DonutWheel.Entry toggle = DonutWheel.parse(" Base = " + DonutWheel.MODULE_PREFIX + "basefinder ");
		if (command == null || !command.label().equals("Ev") || !command.action().equals("/home 1") || command.moduleId() != null
				|| toggle == null || !"basefinder".equals(toggle.moduleId()) || DonutWheel.parse("bozuk satir") != null) {
			throw new AssertionError("Cark satiri yanlis cozuldu: " + command + " / " + toggle);
		}

		context.runOnClient(mc -> {
			mc.player.connection.sendCommand("bf regionmap");
			mc.player.connection.sendCommand("bf farmoptimizer");
		});
		server.runCommand("execute as @a at @s run summon item ~ ~1 ~3 {Item:{id:\"minecraft:diamond\",count:1}}");
		server.runCommand("execute as @a at @s run summon tnt ~3 ~1 ~3 {fuse:600}");
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("9b2_regionmap_farmoptimizer");
		int[] hiddenWhileOn = context.computeOnClient(BaseFinderClientTest::countFarmEntities);
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf farmoptimizer"));
		context.waitTicks(5);
		int[] hiddenWhileOff = context.computeOnClient(BaseFinderClientTest::countFarmEntities);
		if (hiddenWhileOn[0] < 2 || hiddenWhileOn[1] != hiddenWhileOn[0] || hiddenWhileOff[1] != 0) {
			throw new AssertionError("Farm Optimizer acikken esya ve TNT gizlenmeli, kapaliyken gizlenmemeliydi: acik "
					+ hiddenWhileOn[1] + "/" + hiddenWhileOn[0] + ", kapali " + hiddenWhileOff[1] + "/" + hiddenWhileOff[0]);
		}
		server.runCommand("kill @e[type=tnt]");
		server.runCommand("kill @e[type=item]");
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf regionmap"));

		// Çark: tuş basılıyken açılır; Esc ile seçim yapmadan kapanır ve tuş bırakılmadan yeniden açılmaz
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf donutwheel"));
		context.waitTicks(5);
		context.getInput().holdKey(InputConstants.KEY_LALT);
		context.waitForScreen(WheelScreen.class);
		context.waitTicks(5);
		context.takeScreenshot("9b3_donut_wheel");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(null);
		context.waitTicks(10);
		boolean reopened = context.computeOnClient(mc -> mc.gui.screen() != null);
		context.getInput().releaseKey(InputConstants.KEY_LALT);
		context.waitTicks(5);
		if (reopened) {
			throw new AssertionError("Cark, tus birakilmadan yeniden acilmamaliydi");
		}
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf donutwheel"));

		// Oto Kazı: havada üç blok toprak, altı bedrock (test dünyasının zemini hedef Y'nin altında olduğu için sütun
		// yükseğe kurulur). Toprağı kazıp bedrock'ta kendiliğinden durmalı.
		Vec3 ground = context.computeOnClient(mc -> mc.player.position());
		server.runCommand("gamemode survival @a");
		server.runCommand("execute as @a at @s run fill ~ " + DIG_TEST_Y + " ~ ~ " + DIG_TEST_Y + " ~ bedrock");
		server.runCommand("execute as @a at @s run fill ~ " + (DIG_TEST_Y + 1) + " ~ ~ " + (DIG_TEST_Y + 3) + " ~ dirt");
		server.runCommand("execute as @a at @s align xyz run tp @s ~0.5 " + (DIG_TEST_Y + 4) + " ~0.5");
		context.waitTicks(SETTLE_TICKS);
		double startY = context.computeOnClient(mc -> mc.player.getY());
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf autodig"));
		context.waitTicks(SETTLE_TICKS * 4);
		context.takeScreenshot("9b4_auto_dig");
		double dugY = context.computeOnClient(mc -> mc.player.getY());
		boolean stillDigging = context.computeOnClient(mc -> AutoDigModule.isDigging());
		if (Math.abs(startY - (DIG_TEST_Y + 4)) > 0.1 || Math.abs(startY - dugY - 3.0) > 0.1 || stillDigging) {
			throw new AssertionError("Oto Kazi 3 blok kazip bedrock'ta durmaliydi: " + startY + " -> " + dugY + ", kaziyor=" + stillDigging);
		}
		// Kendini kapattıysa, altındaki bedrock toprağa çevrilince kazmaya devam etmez
		server.runCommand("execute as @a at @s run setblock ~ ~-1 ~ dirt");
		context.waitTicks(SETTLE_TICKS);
		double restingY = context.computeOnClient(mc -> mc.player.getY());
		if (Math.abs(restingY - dugY) > 0.1) {
			throw new AssertionError("Oto Kazi durduktan sonra kazmaya devam etti: " + dugY + " -> " + restingY);
		}
		server.runCommand("execute as @a at @s run setblock ~ ~-1 ~ air");
		server.runCommand("gamemode creative @a");
		server.runCommand("tp @a " + ground.x + " " + ground.y + " " + ground.z);
		context.waitTicks(SETTLE_TICKS);
		testAutoAttack(context, server);
		testPvp(context, server);
		testAutoRaid(context, server);
		testFarmStats(context, server);
		testAutoEnchant(context, server);
		testEnchantErrands(context, server);
		testKryptonFeatures(context, server);
	}

	/**
	 * Oto Raid: raid çubuğu ekrandayken şişe içilmemeli; çubuk kalkınca hotbar'daki şişe içilmeli (Kötü Kehanet
	 * etkisi gelir) ve seçili göz eski yerine dönmeli.
	 */
	private static void testAutoRaid(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("effect clear @a");
		server.runCommand("bossbar add basefinder:raid {translate:\"event.minecraft.raid\"}");
		server.runCommand("bossbar set basefinder:raid players @a");
		server.runCommand("item replace entity @a hotbar.8 with ominous_bottle 2");
		context.waitTicks(SETTLE_TICKS);
		int slotBefore = context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf autoraid"));
		context.waitTicks(SETTLE_TICKS * 2);
		boolean drankDuringRaid = context.computeOnClient(mc -> mc.player.hasEffect(MobEffects.BAD_OMEN));
		server.runCommand("bossbar remove basefinder:raid");
		context.waitTicks(SETTLE_TICKS * 2);
		context.takeScreenshot("9b6_auto_raid");
		boolean drankAfterRaid = context.computeOnClient(mc -> mc.player.hasEffect(MobEffects.BAD_OMEN));
		int slotAfter = context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
		boolean stillDrinking = context.computeOnClient(mc -> AutoRaidModule.isDrinking());
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf autoraid"));
		server.runCommand("item replace entity @a hotbar.8 with air");
		server.runCommand("effect clear @a");
		context.waitTicks(5);
		if (drankDuringRaid || !drankAfterRaid || slotAfter != slotBefore || slotBefore == 8 || stillDrinking) {
			throw new AssertionError("Oto Raid raid surerken icmemeli, bitince icip eski goze donmeliydi: raidde=" + drankDuringRaid
					+ ", sonra=" + drankAfterRaid + ", goz " + slotBefore + " -> " + slotAfter + ", iciyor=" + stillDrinking);
		}
	}

	/**
	 * Oto Vuruş: nişangahın önündeki ineğe (varsayılan "sadece düşman moblar" ayarıyla) dokunmamalı, aynı yere konan
	 * düşman moba vurmalı. Husk kullanılır: zombi gün ışığında yanıp kendiliğinden can kaybeder.
	 */
	private static void testAutoAttack(ClientGameTestContext context, TestServerContext server) {
		String atPlayer = "execute as @a at @s run ";
		server.runCommand(atPlayer + "tp @s ~ ~ ~ 0 0");
		server.runCommand(atPlayer + "summon cow ~ ~ ~2 {NoAI:1b}");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf autoattack"));
		context.waitTicks(SETTLE_TICKS);
		float[] cow = context.computeOnClient(mc -> healthOf(mc, Cow.class));
		server.runCommand("kill @e[type=cow]");
		server.runCommand(atPlayer + "summon husk ~ ~ ~2 {NoAI:1b,PersistenceRequired:1b}");
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("9b5_auto_attack");
		float[] husk = context.computeOnClient(mc -> healthOf(mc, Husk.class));
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf autoattack"));
		server.runCommand("kill @e[type=husk]");
		server.runCommand("kill @e[type=item]");
		context.waitTicks(5);
		if (cow[0] != cow[1] || husk[0] >= husk[1]) {
			throw new AssertionError("Oto Vurus inege dokunmamali, husk'a vurmaliydi: inek " + cow[0] + "/" + cow[1]
					+ ", husk " + husk[0] + "/" + husk[1]);
		}
	}

	/**
	 * AimAssist: yan taraftaki hedefe nişangahı kendisi çeker; nişangah hedefe girince bakışa artık dokunmaz (kutunun
	 * ortasına kilitlenip fareyle çekişmez).
	 */
	private static void testAimAssist(ClientGameTestContext context, TestServerContext server) {
		Module aim = context.computeOnClient(mc -> find("aimassist"));
		context.runOnClient(mc -> {
			setSetting(aim, "t_hostile", "true");
			setSetting(aim, "t_players", "false");
			setSetting(aim, "predict", "0");
			setSetting(aim, "weapon", "false");
		});
		server.runCommand("kill @e[type=!player]");
		// Öldürülen canlı ölüm animasyonu boyunca (20 tick) nişangaha takılmaya devam eder
		context.waitTicks(30);
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
		server.runCommand("execute as @a at @s run summon husk ~2.5 ~ ~3 {NoAI:1b,PersistenceRequired:1b}");
		context.waitTicks(10);
		boolean onBefore = context.computeOnClient(mc -> mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Husk);
		String before = context.computeOnClient(mc -> "yaw " + mc.player.getYRot() + ", açık: " + ModuleManager.instance().all().stream().filter(Module::isEnabled).map(Module::id).toList());
		context.runOnClient(mc -> aim.setEnabled(true));
		context.waitTicks(30);
		float[] first = context.computeOnClient(mc -> new float[] {mc.player.getYRot(), mc.player.getXRot(),
				mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Husk ? 1 : 0});
		context.waitTicks(20);
		float[] second = context.computeOnClient(mc -> new float[] {mc.player.getYRot(), mc.player.getXRot()});
		context.runOnClient(mc -> {
			aim.setEnabled(false);
			setSetting(aim, "t_hostile", "false");
			setSetting(aim, "t_players", "true");
			setSetting(aim, "predict", "2");
			setSetting(aim, "weapon", "true");
		});
		server.runCommand("kill @e[type=husk]");
		if (onBefore || first[2] != 1) {
			throw new AssertionError("AimAssist nişangahı yandaki husk'a çekmeliydi (önce hedefte: " + onBefore
					+ ", " + before + ", sonra yaw " + first[0] + ")");
		}
		if (Math.abs(first[0] - second[0]) > 0.01 || Math.abs(first[1] - second[1]) > 0.01) {
			throw new AssertionError("Nişangah hedefteyken bakış değişmemeliydi: " + first[0] + "/" + first[1]
					+ " -> " + second[0] + "/" + second[1]);
		}
	}

	/** TriggerBot: "yalnızca silahla" açıkken boş elle vurmamalı, kılıç alınınca nişangahtaki husk'a vurmalı. */
	private static void testTriggerBot(ClientGameTestContext context, TestServerContext server) {
		Module trigger = context.computeOnClient(mc -> find("triggerbot"));
		context.runOnClient(mc -> {
			setSetting(trigger, "t_hostile", "true");
			setSetting(trigger, "t_players", "false");
			setSetting(trigger, "weapon", "true");
		});
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(30);
		server.runCommand("item replace entity @a weapon.mainhand with air");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
		server.runCommand("execute as @a at @s run summon husk ~ ~ ~2.5 {NoAI:1b,PersistenceRequired:1b}");
		context.waitTicks(10);
		context.runOnClient(mc -> trigger.setEnabled(true));
		context.waitTicks(30);
		float bareHand = context.computeOnClient(mc -> healthOf(mc, Husk.class)[0]);
		server.runCommand("item replace entity @a weapon.mainhand with iron_sword");
		context.waitTicks(30);
		float withSword = context.computeOnClient(mc -> healthOf(mc, Husk.class)[0]);
		// Oyunun 3 bloğunun ötesi: yüzü yaklaşık 3.5 blokta, menzil ayarına uymalı
		server.runCommand("kill @e[type=husk]");
		context.waitTicks(30);
		server.runCommand("execute as @a at @s run summon husk ~ ~ ~3.8 {NoAI:1b,PersistenceRequired:1b}");
		context.runOnClient(mc -> setSetting(trigger, "reach", "300"));
		context.waitTicks(30);
		float shortReach = context.computeOnClient(mc -> healthOf(mc, Husk.class)[0]);
		context.runOnClient(mc -> setSetting(trigger, "reach", "400"));
		context.waitTicks(30);
		float longReach = context.computeOnClient(mc -> healthOf(mc, Husk.class)[0]);
		if (shortReach != 20.0F || longReach >= 20.0F) {
			throw new AssertionError("TriggerBot menzile uymadi: 3 blokta can " + shortReach + ", 4 blokta can " + longReach);
		}
		context.runOnClient(mc -> {
			setSetting(trigger, "reach", "340");
			trigger.setEnabled(false);
			setSetting(trigger, "t_hostile", "false");
			setSetting(trigger, "t_players", "true");
			setSetting(trigger, "weapon", "false");
		});
		server.runCommand("item replace entity @a weapon.mainhand with air");
		server.runCommand("kill @e[type=husk]");
		if (bareHand != 20.0F) {
			throw new AssertionError("TriggerBot silah yokken vurmamalıydı (husk canı " + bareHand + ")");
		}
		// -1: husk öldü (o da vurulduğu demek)
		if (withSword >= 20.0F) {
			throw new AssertionError("TriggerBot kılıçla nişangahtaki husk'a vurmalıydı (husk canı " + withSword + ")");
		}
	}

	/** Verilen türden ilk canlının {can, azami can} değeri; yoksa {-1, -1}. */
	private static float[] healthOf(Minecraft mc, Class<? extends LivingEntity> type) {
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (type.isInstance(entity)) {
				LivingEntity living = (LivingEntity) entity;
				return new float[] {living.getHealth(), living.getMaxHealth()};
			}
		}
		return new float[] {-1.0F, -1.0F};
	}

	/**
	 * Büyüme izi: havadaki bir tomurcuklanan ametistin tek yüzünde küme varken (doğal üretimdeki gibi) iz sayılmamalı;
	 * altı yüzü de kümeyle dolunca (uzun süre yüklü kalmış chunk) altı küme de büyüme izi olarak sayılmalı.
	 */
	private static void testGrowthTraces(ClientGameTestContext context, TestServerContext server) {
		int[] origin = context.computeOnClient(mc -> new int[] {
				SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(mc.player.getBlockX())) + 8,
				SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(mc.player.getBlockZ())) + 8});
		int x = origin[0];
		int y = GROWTH_TEST_Y;
		int z = origin[1];
		BlockPos center = new BlockPos(x, y, z);

		server.runCommand("setblock " + x + " " + y + " " + z + " budding_amethyst");
		server.runCommand("setblock " + x + " " + (y + 1) + " " + z + " amethyst_cluster[facing=up]");
		context.waitTicks(SETTLE_TICKS);
		int natural = context.computeOnClient(mc -> amethystGrowth(mc, center));

		server.runCommand("setblock " + x + " " + (y - 1) + " " + z + " amethyst_cluster[facing=down]");
		server.runCommand("setblock " + (x + 1) + " " + y + " " + z + " amethyst_cluster[facing=east]");
		server.runCommand("setblock " + (x - 1) + " " + y + " " + z + " amethyst_cluster[facing=west]");
		server.runCommand("setblock " + x + " " + y + " " + (z + 1) + " amethyst_cluster[facing=south]");
		server.runCommand("setblock " + x + " " + y + " " + (z - 1) + " amethyst_cluster[facing=north]");
		context.waitTicks(SETTLE_TICKS);
		int grown = context.computeOnClient(mc -> amethystGrowth(mc, center));
		System.out.println("[buyume-izi] tek kume=" + natural + " alti kume=" + grown);
		if (natural != 0 || grown != 6) {
			throw new AssertionError("Ametist buyume izi yanlis sayildi: tek kumeyle " + natural + " (0 olmali), alti kumeyle " + grown + " (6 olmali)");
		}
		server.runCommand("fill " + (x - 1) + " " + (y - 1) + " " + (z - 1) + " " + (x + 1) + " " + (y + 1) + " " + (z + 1) + " air");
		context.waitTicks(5);
	}

	private static int amethystGrowth(Minecraft mc, BlockPos pos) {
		ChunkScanResult result = ChunkScanner.scan(mc.level, mc.level.getChunkAt(pos), EnumSet.noneOf(BlockCategory.class));
		return result == null ? 0 : result.finding().counts()[BlockCategory.AMETHYST_GROWTH.ordinal()];
	}

	private static void checkRegion(int x, int z, int number, DonutRegions.Zone zone) {
		int column = DonutRegions.index(x);
		int row = DonutRegions.index(z);
		if (column < 0 || row < 0 || DonutRegions.number(column, row) != number || DonutRegions.zone(column, row) != zone) {
			throw new AssertionError("Bolge yanlis: " + x + " " + z + " icin " + number + " / " + zone + " bekleniyordu");
		}
	}

	/** @return {yerdeki eşya ve yanan TNT sayısı, bunlardan Farm Optimizer'ın gizledikleri} */
	private static int[] countFarmEntities(Minecraft mc) {
		int total = 0;
		int hidden = 0;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof ItemEntity || entity instanceof PrimedTnt) {
				total++;
				if (FarmOptimizerModule.hidesEntity(entity)) {
					hidden++;
				}
			}
		}
		return new int[] {total, hidden};
	}

	/**
	 * Home Yenile: önce silme komutu gider ve sunucunun "Home deleted" cevabı beklenir, sonra kurma komutu gider;
	 * "Home set" gelince modül kendini kapatır. Tek oyunculuda bu komutlar yok; cevaplar tellraw ile taklit edilir.
	 */
	private static void testHomeReset(ClientGameTestContext context, TestServerContext server) {
		Module module = ModuleManager.instance().all().stream().filter(m -> m.id().equals("homereset")).findFirst().orElseThrow();
		context.getInput().pressKey(InputConstants.KEY_Y);
		context.waitTicks(20);
		boolean waitingForDelete = context.computeOnClient(mc -> module.isEnabled());
		server.runCommand("tellraw @a \"Home deleted\"");
		context.waitTicks(20);
		boolean waitingForSet = context.computeOnClient(mc -> module.isEnabled());
		server.runCommand("tellraw @a \"Home set\"");
		context.waitTicks(5);
		boolean finished = context.computeOnClient(mc -> !module.isEnabled());
		System.out.println("[home] silme bekleniyor=" + waitingForDelete + " kurma bekleniyor=" + waitingForSet + " bitti=" + finished);
		context.takeScreenshot("home_reset");
		check(waitingForDelete && waitingForSet && finished, "Home Yenile adimlari yanlis");
	}

	/**
	 * Home İşareti: gönderilen "/sethome 3" komutu sunucu "Home set" deyince komutun gönderildiği yerle kaydedilir;
	 * onaysız komut kayıt bırakmaz, "/delhome 3" + "Home deleted" kaydı siler. Cevaplar tellraw ile taklit edilir.
	 */
	private static void testHomeMarker(ClientGameTestContext context, TestServerContext server) {
		HomeMarkerModule module = (HomeMarkerModule) ModuleManager.instance().all().stream().filter(m -> m.id().equals("homemarker")).findFirst().orElseThrow();
		context.runOnClient(mc -> module.setEnabled(true));
		BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
		context.waitTicks(5);
		context.runOnClient(mc -> mc.player.connection.sendCommand("sethome 3"));
		context.waitTicks(5);
		boolean unconfirmedIgnored = context.computeOnClient(mc -> module.homes().isEmpty());
		server.runCommand("tellraw @a \"Home set\"");
		context.waitTicks(5);
		boolean stored = context.computeOnClient(mc -> module.homes().size() == 1 && module.homes().getFirst().name().equals("3")
				&& module.homes().getFirst().x() == feet.getX() && module.homes().getFirst().z() == feet.getZ());

		// Uzaktan bakış: ışın, alan duvarları ve ızgara görünsün
		server.runCommand("gamemode creative @a");
		context.runOnClient(mc -> { mc.player.getAbilities().flying = true; });
		server.runCommand("tp @a " + (feet.getX() + 55.5) + " " + (feet.getY() + 8) + " " + (feet.getZ() + 55.5) + " 135 15");
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("home_marker");
		server.runCommand("tp @a " + (feet.getX() + 5.5) + " " + (feet.getY() + 3) + " " + (feet.getZ() + 5.5) + " 135 25");
		context.waitTicks(10);
		context.takeScreenshot("home_marker_near");

		context.runOnClient(mc -> mc.player.connection.sendCommand("delhome 3"));
		context.waitTicks(5);
		server.runCommand("tellraw @a \"Home deleted\"");
		context.waitTicks(5);
		boolean deleted = context.computeOnClient(mc -> module.homes().isEmpty());

		// Uzaklaşınca (varsayılan 150 blok) işaret kendiliğinden silinmeli
		context.runOnClient(mc -> mc.player.connection.sendCommand("sethome 3"));
		context.waitTicks(5);
		server.runCommand("tellraw @a \"Home set\"");
		context.waitTicks(5);
		boolean storedAgain = context.computeOnClient(mc -> module.homes().size() == 1);
		server.runCommand("tp @a " + (feet.getX() + 300.5) + " " + (feet.getY() + 8) + " " + (feet.getZ() + 0.5));
		context.waitTicks(20);
		boolean forgotten = context.computeOnClient(mc -> module.homes().isEmpty());
		System.out.println("[homemarker] onaysiz=" + unconfirmedIgnored + " kaydedildi=" + stored + " silindi=" + deleted + " uzaklasinca silindi=" + (storedAgain && forgotten));
		check(unconfirmedIgnored && stored && deleted && storedAgain && forgotten, "Home Isareti kaydi yanlis");
	}

	/** Kazı şeritleri: aralık 2r+1, şeritler dünya ızgarasına bağlı, verim katları worldgen aralıklarıyla aynı. */
	private static void testDebrisLanes() {
		check(DebrisLanes.spacing(2) == 5, "Serit araligi 5 olmali: " + DebrisLanes.spacing(2));
		check(DebrisLanes.nearestLane(7.3, 5) == 5, "7.3 icin en yakin serit 5 olmali");
		check(DebrisLanes.nearestLane(-2.0, 5) == 0, "-2 icin en yakin serit 0 olmali");
		check(DebrisLanes.nearestLane(-3.0, 5) == -5, "-3 icin en yakin serit -5 olmali");
		check(DebrisLanes.yieldLevel(15) == 2 && DebrisLanes.yieldLevel(22) == 1 && DebrisLanes.yieldLevel(40) == 0, "Verim katlari yanlis");
	}

	/**
	 * Yazıcı: sahte bir şemadaki yönlü blokları hayatta kalma modunda, malzemeler hotbar'da değil envanterdeyken ve
	 * oyuncu fareyi durmadan oynatırken doğru koymalı. Kapsananlar: ters merdiven, yukarı piston, gözlemci, yatay kütük,
	 * çift basamak, duvar meşalesi, kapı, komşusuna tutunan huni, yan yana iki çift sandık (yanlış eşleşmemeli),
	 * sandığa ve huniye bakan huniler (eğilerek tıklanır), sandığa asılı tabela (yazı ekranı kapanmalı), çıkarma
	 * modunda karşılaştırıcı (sağ tıkla ayarlanır), etrafı kapalı su kaynağı (kovayla). Katman katman: alt katman
	 * bitmeden üst katmana blok konmamalı. Yerinde başka blok olan yere dokunmamalı.
	 */
	private static void testPrinter(ClientGameTestContext context, TestServerContext server) {
		BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
		int fx = feet.getX();
		int fy = feet.getY();
		int fz = feet.getZ();
		server.runCommand("fill " + (fx - 6) + " " + fy + " " + (fz - 6) + " " + (fx + 6) + " " + (fy + 4) + " " + (fz + 6) + " air");
		server.runCommand("fill " + (fx - 6) + " " + (fy - 1) + " " + (fz - 6) + " " + (fx + 6) + " " + (fy - 1) + " " + (fz + 6) + " stone");
		// Yerinde başka blok olan şema konumu: yazıcı kırmamalı
		server.runCommand("setblock " + (fx - 2) + " " + fy + " " + (fz - 2) + " dirt");
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		for (int slot = 0; slot < 9; slot++) {
			server.runCommand("item replace entity @a hotbar." + slot + " with dirt 64");
		}
		for (String item : new String[] {"oak_stairs 4", "piston 2", "observer 2", "oak_log 4", "stone_slab 4", "stone 4", "torch 4",
				"oak_door 2", "hopper 4", "cobblestone 4", "chest 4", "oak_sign 2", "comparator 1", "glass 4", "water_bucket 1"}) {
			server.runCommand("give @a " + item);
		}
		server.runCommand("tp @a " + (fx + 0.5) + " " + fy + " " + (fz + 0.5) + " 45 0");
		context.waitTicks(SETTLE_TICKS);

		Map<BlockPos, BlockState> schematic = new HashMap<>();
		schematic.put(feet.offset(2, 0, 0), Blocks.OAK_STAIRS.defaultBlockState()
				.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST).setValue(BlockStateProperties.HALF, Half.TOP));
		schematic.put(feet.offset(2, 0, 1), Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
		schematic.put(feet.offset(2, 0, -1), Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH));
		schematic.put(feet.offset(-2, 0, 0), Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
		schematic.put(feet.offset(-3, 0, 0), Blocks.STONE.defaultBlockState());
		schematic.put(feet.offset(-1, 0, 0), Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.WEST));
		schematic.put(feet.offset(-2, 0, 1), Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
		schematic.put(feet.offset(1, 0, -2), Blocks.STONE.defaultBlockState());
		schematic.put(feet.offset(1, 0, -1), Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
		BlockState doorLower = Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
		schematic.put(feet.offset(0, 0, -2), doorLower);
		schematic.put(feet.offset(0, 1, -2), doorLower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
		schematic.put(feet.offset(-2, 0, -2), Blocks.COBBLESTONE.defaultBlockState());
		// İki çift sandık yan yana: ortadaki ikisi (0 ve 1) yanlışlıkla birbiriyle birleşebilir
		BlockState chest = Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
		schematic.put(feet.offset(-1, 0, 2), chest.setValue(BlockStateProperties.CHEST_TYPE, ChestType.LEFT));
		schematic.put(feet.offset(0, 0, 2), chest.setValue(BlockStateProperties.CHEST_TYPE, ChestType.RIGHT));
		schematic.put(feet.offset(1, 0, 2), chest.setValue(BlockStateProperties.CHEST_TYPE, ChestType.LEFT));
		schematic.put(feet.offset(2, 0, 2), chest.setValue(BlockStateProperties.CHEST_TYPE, ChestType.RIGHT));
		// Üst katman: sandığa dökülen huni ve ona dökülen huni
		schematic.put(feet.offset(-1, 1, 2), Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN));
		schematic.put(feet.offset(-1, 1, 1), Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.SOUTH));
		schematic.put(feet.offset(0, 0, 1), Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
		schematic.put(feet.offset(-1, 0, -1), Blocks.COMPARATOR.defaultBlockState()
				.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST).setValue(BlockStateProperties.MODE_COMPARATOR, ComparatorMode.SUBTRACT));
		// Su kaynağı: piston, tabela, sandık ve camla çevrili (akan su tabelaya ve sandığa giremez)
		schematic.put(feet.offset(1, 0, 1), Blocks.WATER.defaultBlockState());
		schematic.put(feet.offset(1, 0, 0), Blocks.GLASS.defaultBlockState());
		BoundingBox box = BoundingBox.encapsulatingPositions(schematic.keySet()).orElseThrow();
		SchematicSources.override(new SchematicSource() {
			@Override
			public BlockState target(BlockPos pos) {
				return schematic.getOrDefault(pos, box.isInside(pos) ? Blocks.AIR.defaultBlockState() : null);
			}

			@Override
			public List<BoundingBox> boxes() {
				return List.of(box);
			}
		});

		PrinterModule printer = (PrinterModule) ModuleManager.instance().all().stream().filter(m -> m.id().equals("printer")).findFirst().orElseThrow();
		Setting<?> range = printer.settings().stream().filter(s -> s.id().equals("range")).findFirst().orElseThrow();
		try {
			context.runOnClient(mc -> {
				range.deserialize("5");
				printer.setEnabled(true);
			});
			List<String> layerViolations = new ArrayList<>();
			for (int t = 0; t < 400; t++) {
				// Fareyi oynatan oyuncu: yazıcı o anki bakışa güvenirse yön bozulur
				int step = t;
				context.runOnClient(mc -> {
					mc.player.setYRot(mc.player.getYRot() + 37.0F);
					mc.player.setXRot((float) (Math.sin(step * 0.3) * 60.0));
				});
				context.waitTick();
				String violation = context.computeOnClient(mc -> {
					boolean upperPlaced = mc.level.getBlockState(feet.offset(-1, 1, 2)).is(Blocks.HOPPER)
							|| mc.level.getBlockState(feet.offset(-1, 1, 1)).is(Blocks.HOPPER);
					if (!upperPlaced) {
						return null;
					}
					for (Map.Entry<BlockPos, BlockState> entry : schematic.entrySet()) {
						BlockPos pos = entry.getKey();
						BlockState actual = mc.level.getBlockState(pos);
						if (pos.getY() == fy && !entry.getValue().is(Blocks.COBBLESTONE) && !StateMatcher.matches(actual, entry.getValue())
								&& !StateMatcher.awaitsPartner(mc.level, pos, actual, entry.getValue())) {
							return pos.subtract(feet).toShortString() + " bitmeden ust katmana gecildi";
						}
					}
					return null;
				});
				if (violation != null && layerViolations.isEmpty()) {
					layerViolations.add(violation);
				}
			}
			context.waitTicks(20);
			context.takeScreenshot("printer");
			List<String> wrong = context.computeOnClient(mc -> {
				List<String> problems = new ArrayList<>();
				for (Map.Entry<BlockPos, BlockState> entry : schematic.entrySet()) {
					BlockState actual = mc.level.getBlockState(entry.getKey());
					boolean expectDirt = entry.getValue().is(Blocks.COBBLESTONE);
					boolean ok = expectDirt ? actual.is(Blocks.DIRT)
							: StateMatcher.matches(actual, entry.getValue()) && !StateMatcher.needsAdjust(actual, entry.getValue());
					if (!ok) {
						problems.add(entry.getKey().subtract(feet).toShortString() + " beklenen=" + entry.getValue() + " olan=" + actual);
					}
				}
				return problems;
			});
			int placed = context.computeOnClient(mc -> printer.placedTotal());
			int wrongPlaced = context.computeOnClient(mc -> printer.wrongPlaced());
			boolean signScreen = context.computeOnClient(mc -> mc.gui.screen() != null);
			System.out.println("[printer] konan=" + placed + " hatali=" + wrongPlaced + " ekran=" + signScreen + " katman=" + layerViolations + " sorunlar=" + wrong);
			check(wrong.isEmpty(), "Yazici yanlis koydu: " + wrong);
			check(layerViolations.isEmpty(), "Katman sirasi bozuldu: " + layerViolations);
			check(wrongPlaced == 0, "Sunucudan yanlis blok geldi: " + wrongPlaced);
			check(!signScreen, "Tabela yazi ekrani acik kaldi");
		} finally {
			context.runOnClient(mc -> {
				printer.setEnabled(false);
				range.reset();
			});
			SchematicSources.override(null);
			server.runCommand("gamemode creative @a");
		}
	}

	/**
	 * Gerçek Litematica yüklüyken (-Plitematica): yazıcı şema kaynağını bulmalı, şema yokken çökmeden çalışmalı.
	 * -PprinterSchematic=<.litematic yolu> verilirse o şema test dünyasına yerleştirilir ve yazıcıyla baştan sona
	 * basılır: oyuncu (yaratıcı modda uçarak) bitmemiş en alt katmanın iki blok üstünde ızgara boyunca dolaşır.
	 */
	private static void testPrinterWithLitematica(ClientGameTestContext context, TestServerContext server) {
		PrinterModule printer = (PrinterModule) ModuleManager.instance().all().stream().filter(m -> m.id().equals("printer")).findFirst().orElseThrow();
		context.runOnClient(mc -> printer.setEnabled(true));
		context.waitTicks(40);
		boolean enabled = context.computeOnClient(mc -> printer.isEnabled());
		int boxes = context.computeOnClient(mc -> SchematicSources.get() == null ? -1 : SchematicSources.get().boxes().size());
		context.runOnClient(mc -> printer.setEnabled(false));
		System.out.println("[printer-lit] acik=" + enabled + " kutu=" + boxes);
		check(enabled && boxes == 0, "Litematica ile yazici calismadi: acik=" + enabled + " kutu=" + boxes);

		String schematicPath = System.getProperty("basefinder.printerSchematic");
		if (schematicPath != null) {
			printWholeSchematic(context, server, printer, java.nio.file.Path.of(schematicPath));
		}
	}

	private static void printWholeSchematic(ClientGameTestContext context, TestServerContext server, PrinterModule printer, java.nio.file.Path file) {
		BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
		BlockPos origin = feet.offset(4, 0, 4);
		server.runCommand("fill " + (origin.getX() - 8) + " " + origin.getY() + " " + (origin.getZ() - 8) + " " + (origin.getX() + 30) + " "
				+ (origin.getY() + 24) + " " + (origin.getZ() + 26) + " air");
		server.runCommand("fill " + (origin.getX() - 8) + " " + (origin.getY() - 1) + " " + (origin.getZ() - 8) + " " + (origin.getX() + 30) + " "
				+ (origin.getY() - 1) + " " + (origin.getZ() + 26) + " stone");
		server.runCommand("gamemode creative @a");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> {
			fi.dy.masa.litematica.schematic.LitematicaSchematic schematic = fi.dy.masa.litematica.schematic.LitematicaSchematic
					.createFromFile(file.getParent(), file.getFileName().toString());
			fi.dy.masa.litematica.schematic.placement.SchematicPlacement placement = fi.dy.masa.litematica.schematic.placement.SchematicPlacement
					.createFor(schematic, origin, "printer-test", true, true);
			fi.dy.masa.litematica.data.DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, false);
		});
		context.waitTicks(40);
		BoundingBox box = context.computeOnClient(mc -> SchematicSources.get().boxes().getFirst());
		System.out.println("[printer-lit] sema kutusu=" + box);

		for (Setting<?> setting : printer.settings()) {
			switch (setting.id()) {
				case "delay" -> setting.deserialize("0");
				case "pertick" -> setting.deserialize("4");
				case "range" -> setting.deserialize("5");
				default -> {
				}
			}
		}
		context.runOnClient(mc -> printer.setEnabled(true));
		int lastRemaining = Integer.MAX_VALUE;
		int stalls = 0;
		for (int pass = 0; pass < 200 && stalls < 4; pass++) {
			int layer = context.computeOnClient(mc -> openLayer(mc, box));
			if (layer == Integer.MAX_VALUE) {
				break;
			}
			// Oyuncu, katmanda kalan blokların yakınındaki noktalara uğrar (yürüyen oyuncu gibi)
			List<BlockPos> remainingInLayer = context.computeOnClient(mc -> layerWork(mc, box, layer));
			for (int x = box.minX() - 2; x <= box.maxX() + 2; x += 2) {
				for (int z = box.minZ() - 2; z <= box.maxZ() + 2; z += 2) {
					int px = x;
					int pz = z;
					if (remainingInLayer.stream().noneMatch(p -> Math.abs(p.getX() - px) <= 3 && Math.abs(p.getZ() - pz) <= 3)) {
						continue;
					}
					String tp = "tp @a " + (x + 0.5) + " " + (layer + 2) + " " + (z + 0.5);
					server.runCommand(tp);
					server.runOnServer(s -> {
						net.minecraft.server.level.ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
						p.getAbilities().flying = true;
						p.onUpdateAbilities();
					});
					context.waitTicks(12);
				}
			}
			int remaining = context.computeOnClient(mc -> mismatches(mc, box).size());
			System.out.println("[printer-lit] tur=" + pass + " katman=" + layer + " kalan=" + remaining + " konan=" + printer.placedTotal());
			stalls = remaining >= lastRemaining ? stalls + 1 : 0;
			lastRemaining = remaining;
			if (stalls == 1) {
				// Oyuncunun HUD'daki "Elle koy (havada)" uyarısıyla yapacağı gibi: havada duran blokları elle koy
				List<String> manual = context.computeOnClient(mc -> {
					List<String> commands = new ArrayList<>();
					SchematicSource source = SchematicSources.get();
					for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
						BlockState target = source.target(pos);
						if (target != null && com.emre.basefinder.printer.Printable.item(target) != null && !target.is(Blocks.WATER)
								&& mc.level.getBlockState(pos).canBeReplaced()
								&& com.emre.basefinder.printer.MaterialScan.isFloating(mc.level, source, pos)) {
							commands.add("setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " "
									+ net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(target));
						}
					}
					return commands;
				});
				System.out.println("[printer-lit] elle konan havadaki blok=" + manual.size());
				manual.forEach(server::runCommand);
			}
			if (!printer.isEnabled()) {
				break;
			}
		}
		List<String> problems = context.computeOnClient(mc -> mismatches(mc, box));
		int wrongPlaced = context.computeOnClient(mc -> printer.wrongPlaced());
		context.takeScreenshot("printer_schematic");
		context.runOnClient(mc -> printer.setEnabled(false));
		System.out.println("[printer-lit] bitti kalan=" + problems.size() + " hatali=" + wrongPlaced);
		int stuckLayer = context.computeOnClient(mc -> openLayer(mc, box));
		problems.stream().filter(problem -> problem.contains(", " + (stuckLayer - box.minY()) + ", "))
				.limit(30).forEach(problem -> System.out.println("[printer-lit] katman sorunu " + problem));
		problems.stream().limit(40).forEach(problem -> System.out.println("[printer-lit] sorun " + problem));
	}

	/** Şemada yazıcının koyacağı ama henüz doğru olmayan bloklar. */
	private static List<String> mismatches(Minecraft mc, BoundingBox box) {
		List<String> problems = new ArrayList<>();
		SchematicSource source = SchematicSources.get();
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockState target = source.target(pos);
			if (target == null || com.emre.basefinder.printer.Printable.item(target) == null) {
				continue;
			}
			BlockState actual = mc.level.getBlockState(pos);
			if (StateMatcher.awaitsPartner(mc.level, pos, actual, target)
					|| (StateMatcher.matches(actual, target) && !StateMatcher.needsAdjust(actual, target))) {
				continue;
			}
			problems.add(pos.subtract(new BlockPos(box.minX(), box.minY(), box.minZ())).toShortString() + " beklenen=" + target + " olan=" + actual);
		}
		return problems;
	}

	private static List<BlockPos> layerWork(Minecraft mc, BoundingBox box, int y) {
		List<BlockPos> work = new ArrayList<>();
		SchematicSource source = SchematicSources.get();
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), y, box.minZ(), box.maxX(), y, box.maxZ())) {
			BlockState target = source.target(pos);
			if (target == null || com.emre.basefinder.printer.Printable.item(target) == null) {
				continue;
			}
			BlockState actual = mc.level.getBlockState(pos);
			if (!StateMatcher.matches(actual, target) && !StateMatcher.awaitsPartner(mc.level, pos, actual, target)
					&& !com.emre.basefinder.printer.MaterialScan.isFloating(mc.level, source, pos)) {
				work.add(pos.immutable());
			}
		}
		return work;
	}

	private static int openLayer(Minecraft mc, BoundingBox box) {
		SchematicSource source = SchematicSources.get();
		for (int y = box.minY(); y <= box.maxY(); y++) {
			for (BlockPos pos : BlockPos.betweenClosed(box.minX(), y, box.minZ(), box.maxX(), y, box.maxZ())) {
				BlockState target = source.target(pos);
				if (target == null || com.emre.basefinder.printer.Printable.item(target) == null) {
					continue;
				}
				BlockState actual = mc.level.getBlockState(pos);
				if (!StateMatcher.matches(actual, target) && !StateMatcher.awaitsPartner(mc.level, pos, actual, target)
						&& (actual.canBeReplaced() || actual.is(target.getBlock()))
						&& !com.emre.basefinder.printer.MaterialScan.isFloating(mc.level, source, pos)) {
					return y;
				}
			}
		}
		return Integer.MAX_VALUE;
	}

	/**
	 * Elden satış: satıcı (sunucu taklidi) yalnızca ana eldeki yığını siler, kırık taşı satmaz. Envanterdeki
	 * satılabilirler ve 1 blok yanındaki sandığın içi sırayla ele alınıp satılmalı; kılıç, sıcak çubuk, totem ve
	 * satılmayan kırık taş yerinde kalmalı, seçili göz eski haline dönmeli.
	 */
	private static void testHandSell(ClientGameTestContext context, TestServerContext server) {
		AutoSellModule module = (AutoSellModule) ModuleManager.instance().all().stream()
				.filter(m -> m.id().equals("autosell")).findFirst().orElseThrow();
		BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
		BlockPos chest = feet.offset(1, 0, 0);
		BlockPos far = feet.offset(4, 0, 0);
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("setblock " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " chest");
		server.runCommand("setblock " + far.getX() + " " + far.getY() + " " + far.getZ() + " chest");
		String at = chest.getX() + " " + chest.getY() + " " + chest.getZ();
		for (int slot = 0; slot < 3; slot++) {
			server.runCommand("item replace block " + at + " container." + slot + " with rotten_flesh 64");
		}
		server.runCommand("item replace block " + at + " container.4 with totem_of_undying");
		server.runCommand("item replace block " + far.getX() + " " + far.getY() + " " + far.getZ() + " container.0 with rotten_flesh 64");
		server.runCommand("item replace entity @a hotbar.0 with diamond_sword");
		for (int slot = 1; slot < 9; slot++) {
			if (slot != 4) {
				server.runCommand("item replace entity @a hotbar." + slot + " with dirt 64");
			}
		}
		server.runCommand("item replace entity @a inventory.0 with bone 10");
		server.runCommand("item replace entity @a inventory.1 with cobblestone 32");
		for (int slot = 2; slot < 5; slot++) {
			server.runCommand("item replace entity @a inventory." + slot + " with stone 64");
		}
		server.runCommand("tp @a " + (feet.getX() + 0.5) + " " + feet.getY() + " " + (feet.getZ() + 0.5) + " 0 -90");
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		context.waitTicks(SETTLE_TICKS);

		List<String> soldInHand = new ArrayList<>();
		module.setHandSeller(player -> {
			ItemStack hand = player.getMainHandItem();
			if (!hand.isEmpty() && !hand.is(Items.COBBLESTONE)) {
				soldInHand.add(hand.getItem().toString());
				// Sunucu komutu oyun testi iş parçacığı dışından çağrılamaz; satış doğrudan sunucuda taklit edilir
				var integrated = Minecraft.getInstance().getSingleplayerServer();
				integrated.execute(() -> integrated.getPlayerList().getPlayer(player.getUUID()).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
			}
		});
		String started = context.computeOnClient(mc -> {
			module.setWay(true);
			module.chests().clear(mc, mc.level);
			module.rejected().clear();
			return module.sellNow(mc);
		});
		context.waitFor(mc -> !module.isSelling(), 1200);
		context.waitTicks(5);

		int chestFlesh = server.computeOnServer(s -> count(s.overworld().getBlockEntity(chest), Items.ROTTEN_FLESH));
		int chestTotems = server.computeOnServer(s -> count(s.overworld().getBlockEntity(chest), Items.TOTEM_OF_UNDYING));
		int farFlesh = server.computeOnServer(s -> count(s.overworld().getBlockEntity(far), Items.ROTTEN_FLESH));
		int ownFlesh = server.computeOnServer(s -> count(s.getPlayerList().getPlayers().get(0).getInventory(), Items.ROTTEN_FLESH));
		int ownBones = server.computeOnServer(s -> count(s.getPlayerList().getPlayers().get(0).getInventory(), Items.BONE));
		int ownStone = server.computeOnServer(s -> count(s.getPlayerList().getPlayers().get(0).getInventory(), Items.STONE));
		int ownCobble = server.computeOnServer(s -> count(s.getPlayerList().getPlayers().get(0).getInventory(), Items.COBBLESTONE));
		int ownDirt = server.computeOnServer(s -> count(s.getPlayerList().getPlayers().get(0).getInventory(), Items.DIRT));
		int ownSwords = server.computeOnServer(s -> count(s.getPlayerList().getPlayers().get(0).getInventory(), Items.DIAMOND_SWORD));
		int selected = context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
		System.out.println("[sellhand] " + started + " | satilan " + soldInHand.size() + " yigin | sandik: et=" + chestFlesh + " totem=" + chestTotems
				+ " uzak=" + farFlesh + " | oyuncu: et=" + ownFlesh + " kemik=" + ownBones + " tas=" + ownStone + " kirik=" + ownCobble
				+ " toprak=" + ownDirt + " kilic=" + ownSwords + " secili=" + selected);
		context.takeScreenshot("autosell_hand");
		module.setWay(false);
		check(soldInHand.size() == 7, "7 yigin elden satilmali (3 et, 1 kemik, 3 tas): " + soldInHand);
		check(chestFlesh == 0 && chestTotems == 1 && farFlesh == 64, "Yandaki sandik bosalmali (totem kalmali), uzaktakine dokunulmamali");
		check(ownFlesh == 0 && ownBones == 0 && ownStone == 0 && ownCobble == 32, "Envanterdeki satilabilirler satilmali, satilmayan geri donmeli");
		check(ownDirt == 7 * 64 && ownSwords == 1 && selected == 0, "Sicak cubuga ve secili goze dokunulmamali");
	}

	/**
	 * Oto Satış: kayıtlı sandık, satış menüsü yerine açılan bir fıçıya satılır. Envanterde yalnızca 2 boş göz var, bu yüzden
	 * birkaç tur gerekir. Beklenen: sandıktaki satılabilirlerin hepsi fıçıda, korunan totem sandıkta kalır, oyuncunun kendi
	 * eşyaları (yarım kemik yığını, taşlar, kılıç) yerinde kalır. Ardından sandık ekranında "Sat" düğmesi çıkmalı.
	 */
	private static void testAutoSell(ClientGameTestContext context, TestServerContext server) {
		AutoSellModule module = (AutoSellModule) ModuleManager.instance().all().stream()
				.filter(m -> m.id().equals("autosell")).findFirst().orElseThrow();
		testSellRules();
		BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
		BlockPos chest = feet.offset(2, 0, 0);
		BlockPos barrel = feet.offset(-2, 0, 0);
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("setblock " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " chest");
		server.runCommand("setblock " + barrel.getX() + " " + barrel.getY() + " " + barrel.getZ() + " barrel");
		String at = chest.getX() + " " + chest.getY() + " " + chest.getZ();
		for (int slot = 0; slot < 4; slot++) {
			server.runCommand("item replace block " + at + " container." + slot + " with rotten_flesh 64");
		}
		server.runCommand("item replace block " + at + " container.5 with bone 20");
		server.runCommand("item replace block " + at + " container.7 with totem_of_undying");
		server.runCommand("item replace entity @a hotbar.0 with diamond_sword");
		for (int slot = 1; slot < 9; slot++) {
			server.runCommand("item replace entity @a hotbar." + slot + " with dirt 64");
		}
		server.runCommand("item replace entity @a inventory.0 with bone 10");
		for (int slot = 1; slot < 25; slot++) {
			server.runCommand("item replace entity @a inventory." + slot + " with stone 64");
		}
		// Gökyüzüne bak: /sat bakılan sandığı değil kayıtlı sandıkları satsın
		server.runCommand("tp @a " + (feet.getX() + 0.5) + " " + feet.getY() + " " + (feet.getZ() + 0.5) + " 0 -90");
		context.waitTicks(SETTLE_TICKS);

		module.setSellOpener(player -> {
			Minecraft mc = Minecraft.getInstance();
			Vec3 center = Vec3.atCenterOf(barrel);
			mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(center.add(0, 0.5, 0), Direction.UP, barrel, false));
		});
		String started = context.computeOnClient(mc -> {
			module.setWay(false);
			module.chests().clear(mc, mc.level);
			module.chests().add(mc, mc.level, chest);
			module.rejected().clear();
			return module.sellNow(mc);
		});
		context.waitFor(mc -> !module.isSelling(), 600);
		context.waitTicks(5);

		int soldFlesh = server.computeOnServer(s -> count(s.overworld().getBlockEntity(barrel), Items.ROTTEN_FLESH));
		int soldBones = server.computeOnServer(s -> count(s.overworld().getBlockEntity(barrel), Items.BONE));
		int barrelOther = server.computeOnServer(s -> count(s.overworld().getBlockEntity(barrel), null)) - soldFlesh - soldBones;
		int chestTotems = server.computeOnServer(s -> count(s.overworld().getBlockEntity(chest), Items.TOTEM_OF_UNDYING));
		int chestOther = server.computeOnServer(s -> count(s.overworld().getBlockEntity(chest), null)) - chestTotems;
		int ownBones = server.computeOnServer(s -> count(s.getPlayerList().getPlayers().get(0).getInventory(), Items.BONE));
		int ownStone = server.computeOnServer(s -> count(s.getPlayerList().getPlayers().get(0).getInventory(), Items.STONE));
		int ownSwords = server.computeOnServer(s -> count(s.getPlayerList().getPlayers().get(0).getInventory(), Items.DIAMOND_SWORD));
		System.out.println("[sell] " + started + " | fici: et=" + soldFlesh + " kemik=" + soldBones + " diger=" + barrelOther
				+ " | sandik: totem=" + chestTotems + " diger=" + chestOther
				+ " | oyuncu: kemik=" + ownBones + " tas=" + ownStone + " kilic=" + ownSwords);
		context.takeScreenshot("autosell_done");
		check(soldFlesh == 256 && soldBones == 20 && barrelOther == 0, "Sandiktaki satilabilirler fiçiya gitmedi");
		check(chestTotems == 1 && chestOther == 0, "Totem sandikta kalmali, baska bir sey kalmamali");
		check(ownBones == 10 && ownStone == 24 * 64 && ownSwords == 1, "Oyuncunun kendi esyalarina dokunuldu");

		// Sandık ekranındaki Sat düğmesi: sandığa bakarak aç
		server.runCommand("item replace block " + at + " container.0 with rotten_flesh 32");
		context.runOnClient(mc -> {
			Vec3 eyes = mc.player.getEyePosition();
			Vec3 delta = Vec3.atCenterOf(chest).subtract(eyes);
			float yaw = (float) (Math.atan2(delta.z, delta.x) * 180.0 / Math.PI) - 90.0F;
			float pitch = (float) -(Math.atan2(delta.y, Math.sqrt(delta.x * delta.x + delta.z * delta.z)) * 180.0 / Math.PI);
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		});
		context.waitTicks(3);
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(chest).add(-0.5, 0, 0), Direction.WEST, chest, false)));
		context.waitTicks(10);
		boolean hasButton = context.computeOnClient(mc -> mc.gui.screen() != null
				&& Screens.getWidgets(mc.gui.screen()).stream().anyMatch(w -> w.getMessage().getString().equals("Sat")));
		context.takeScreenshot("autosell_button");
		boolean buttonStarted = context.computeOnClient(mc -> module.sellOpenChest(mc, chest));
		context.waitFor(mc -> !module.isSelling(), 400);
		context.waitTicks(5);
		int fleshAfterButton = server.computeOnServer(s -> count(s.overworld().getBlockEntity(barrel), Items.ROTTEN_FLESH));
		System.out.println("[sell] dugme=" + hasButton + " basladi=" + buttonStarted + " fici et=" + fleshAfterButton);
		check(hasButton, "Sandik ekraninda Sat dugmesi yok");
		check(buttonStarted && fleshAfterButton == 256 + 32, "Dugmeyle acik sandik satilmadi");
		module.setSellOpener(player -> DonutChat.send(player, "/sell"));
	}

	/** Filtre kuralları ve gelir mesajı okuma. */
	private static void testSellRules() {
		SellFilter filter = new SellFilter("totem_of_undying,*shulker_box,netherite_*", "", true, true, true);
		check(filter.sellable(new ItemStack(Items.ROTTEN_FLESH, 64)), "Curuk et satilabilir olmali");
		check(!filter.sellable(new ItemStack(Items.TOTEM_OF_UNDYING)), "Totem korunmali");
		check(!filter.sellable(new ItemStack(Items.SHULKER_BOX)), "*shulker_box joker calismadi");
		check(!filter.sellable(new ItemStack(Items.NETHERITE_INGOT)), "netherite_* joker calismadi");
		check(!filter.sellable(new ItemStack(Items.IRON_SWORD)), "Yiginlanamayan esya korunmali");
		SellFilter only = new SellFilter("", "minecraft:emerald, *_ingot", false, false, false);
		check(only.sellable(new ItemStack(Items.EMERALD)) && only.sellable(new ItemStack(Items.GOLD_INGOT)), "Yalnizca listesi calismadi");
		check(!only.sellable(new ItemStack(Items.BONE)), "Yalnizca listesi disindaki satilmamali");
		check(SellEarnings.parse("You sold 64 items for $ 4.4K") == 4400, "Satis mesaji okunmadi");
		check(SellEarnings.parse("§aSold §f12 items for §e$1,250") == 1250, "Renkli satis mesaji okunmadi");
		check(SellEarnings.parse("You bought 1 Elytra for $ 5M") == 0, "Alis mesaji satis sayilmamali");
	}

	/** Kaptaki eşya sayısı; item null ise hepsi. */
	private static int count(Object container, Item item) {
		if (!(container instanceof Container box)) {
			return -1;
		}
		int total = 0;
		for (int slot = 0; slot < box.getContainerSize(); slot++) {
			ItemStack stack = box.getItem(slot);
			if (!stack.isEmpty() && (item == null || stack.is(item))) {
				total += stack.getCount();
			}
		}
		return total;
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	/**
	 * Nether sarmaşığı büyüme izi: ucu son yaşta (25) olan 10 ağlayan sarmaşık iz sayılmalı; 18 yaşında ve altı açık
	 * olanlar (doğal üretimdeki gibi, hâlâ büyüyebilir) sayılmamalı.
	 */
	private static void testVineGrowth(ClientGameTestContext context, TestServerContext server) {
		int[] origin = context.computeOnClient(mc -> new int[] {
				SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(mc.player.getBlockX())),
				SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(mc.player.getBlockZ())) + 8});
		int x = origin[0] + 3;
		int y = GROWTH_TEST_Y + 6;
		int z = origin[1];
		BlockPos probe = new BlockPos(x, y, z);
		server.runCommand("fill " + x + " " + y + " " + z + " " + (x + 9) + " " + y + " " + z + " netherrack");
		server.runCommand("fill " + x + " " + (y - 1) + " " + z + " " + (x + 9) + " " + (y - 1) + " " + z + " weeping_vines[age=18]");
		context.waitTicks(SETTLE_TICKS);
		int young = context.computeOnClient(mc -> growthCount(mc, probe, BlockCategory.VINE_GROWTH));

		// Beklerken rastgele uzayan genç sarmaşık alta uç bırakır, üstteki blok gövdeye döner ve sayım 9 çıkardı
		server.runCommand("fill " + x + " " + (y - 5) + " " + z + " " + (x + 9) + " " + (y - 1) + " " + z + " air");
		server.runCommand("fill " + x + " " + (y - 1) + " " + z + " " + (x + 9) + " " + (y - 1) + " " + z + " weeping_vines[age=25]");
		context.waitTicks(SETTLE_TICKS);
		int grown = context.computeOnClient(mc -> growthCount(mc, probe, BlockCategory.VINE_GROWTH));
		boolean loadedArea = context.computeOnClient(mc -> {
			ChunkScanResult result = ChunkScanner.scan(mc.level, mc.level.getChunkAt(probe), EnumSet.noneOf(BlockCategory.class));
			int[] scanned = result == null ? new int[BlockCategory.values().length] : result.finding().counts();
			// Yalnızca büyüme izleri: rastgele dünyada aynı chunk'ın derinindeki doğal zindan spawner'ı ya da maden
			// sandığı sınıfı değiştirip testi şansa bağlıyordu; burada sınanan büyüme izinin sınıflandırması
			int[] counts = new int[scanned.length];
			for (BlockCategory category : BlockCategory.values()) {
				if (category.isGrowth()) {
					counts[category.ordinal()] = scanned[category.ordinal()];
				}
			}
			return SiteType.classify(counts, 0, SiteType.score(counts)) == SiteType.LOADED_AREA;
		});
		System.out.println("[sarmasik-izi] genc=" + young + " tam=" + grown + " yer=" + loadedArea);
		server.runCommand("fill " + x + " " + (y - 1) + " " + z + " " + (x + 9) + " " + y + " " + z + " air");
		context.waitTicks(5);
		check(young == 0, "18 yasindaki sarmasiklar iz sayildi: " + young);
		check(grown == 10, "Tam buyumus sarmasiklar sayilmadi: " + grown + " (10 olmali)");
		check(loadedArea, "Tek izli chunk 'Uzun sure yuklu alan' olmadi");
	}

	/**
	 * Özel Chunk Bulucu: yaş 0 siğil ve kamış (doğal hali) iz sayılmamalı; yaşlanınca iz olmalı, süre yaştan doğru
	 * hesaplanmalı, chunk ekranda en uzun süreli izin rengiyle görünmeli. Kendi etkisi: oyuncu chunk'ı uzun tuttuysa
	 * hızlı izin yeni sonucu yerine önceki sonuç kullanılmalı.
	 */
	private static void testSpecialChunks(ClientGameTestContext context, TestServerContext server) {
		SpecialChunksModule module = (SpecialChunksModule) ModuleManager.instance().all().stream().filter(m -> m.id().equals("specialchunks")).findFirst().orElseThrow();
		server.runCommand("gamerule random_tick_speed 0");
		server.runCommand("gamemode creative @a");
		module.settings().stream().filter(s -> s.id().equals("selffilter")).findFirst().orElseThrow().deserialize("false");
		context.runOnClient(mc -> module.setEnabled(true));
		int[] chunk = context.computeOnClient(mc -> new int[] {mc.player.chunkPosition().x() + 2, mc.player.chunkPosition().z()});
		long key = ChunkPos.pack(chunk[0], chunk[1]);
		int x0 = chunk[0] * 16 + 2;
		int x1 = x0 + 7;
		int z = chunk[1] * 16 + 4;
		int y = GROWTH_TEST_Y;
		// Siğil sırası (8) ve kamış sırası (8 sütun, 2 boy); kamışın yanındaki su cam havuzda, taşmasın
		server.runCommand("fill " + x0 + " " + y + " " + z + " " + x1 + " " + y + " " + z + " soul_sand");
		server.runCommand("fill " + x0 + " " + (y + 1) + " " + z + " " + x1 + " " + (y + 1) + " " + z + " nether_wart[age=0]");
		server.runCommand("fill " + x0 + " " + y + " " + (z + 4) + " " + x1 + " " + y + " " + (z + 4) + " dirt");
		server.runCommand("fill " + (x0 - 1) + " " + (y - 1) + " " + (z + 5) + " " + (x1 + 1) + " " + y + " " + (z + 6) + " glass");
		server.runCommand("fill " + x0 + " " + y + " " + (z + 5) + " " + x1 + " " + y + " " + (z + 5) + " water");
		server.runCommand("fill " + x0 + " " + (y + 1) + " " + (z + 4) + " " + x1 + " " + (y + 2) + " " + (z + 4) + " sugar_cane[age=0]");
		context.waitTicks(SETTLE_TICKS);
		boolean[] natural = context.computeOnClient(mc -> traces(mc, key));

		server.runCommand("fill " + x0 + " " + (y + 1) + " " + z + " " + x1 + " " + (y + 1) + " " + z + " nether_wart[age=2]");
		server.runCommand("fill " + x0 + " " + (y + 2) + " " + (z + 4) + " " + x1 + " " + (y + 2) + " " + (z + 4) + " sugar_cane[age=6]");
		context.waitTicks(SETTLE_TICKS);
		boolean[] aged = context.computeOnClient(mc -> traces(mc, key));
		int[] minutes = context.computeOnClient(mc -> {
			ChunkEvidence evidence = SpecialChunkScanner.scan(mc.level.getChunk(chunk[0], chunk[1]));
			return new int[] {evidence.result(GrowthSignal.NETHER_WART).minutes(), evidence.result(GrowthSignal.SUGAR_CANE).minutes()};
		});
		// Modül chunk'ı yeniden tarasın (normalde 10 sn'de bir), sonra liste yenilensin
		context.runOnClient(mc -> {
			module.setEnabled(false);
			module.setEnabled(true);
		});
		context.waitTicks(30);
		SpecialChunksModule.Shown shown = context.computeOnClient(mc -> module.shown().stream().filter(s -> s.evidence().chunkKey() == key).findFirst().orElse(null));

		// Kendi etkisi: güvenilmeyen hızlı iz için yeni (izsiz) sonuç yerine önceki (izli) sonuç kalmalı; kısa sürede yenisi alınmalı
		ChunkEvidence old = context.computeOnClient(mc -> SpecialChunkScanner.scan(mc.level.getChunk(chunk[0], chunk[1])));
		server.runCommand("fill " + x0 + " " + (y + 1) + " " + z + " " + x1 + " " + (y + 1) + " " + z + " nether_wart[age=0]");
		context.waitTicks(SETTLE_TICKS);
		ChunkEvidence fresh = context.computeOnClient(mc -> SpecialChunkScanner.scan(mc.level.getChunk(chunk[0], chunk[1])));
		ChunkEvidence keptOld = SpecialChunksModule.merge(key, fresh, old, 600);
		ChunkEvidence tookFresh = SpecialChunksModule.merge(key, fresh, old, 5);
		boolean selfFilter = keptOld.result(GrowthSignal.NETHER_WART).trace() && !tookFresh.result(GrowthSignal.NETHER_WART).trace();

		server.runCommand("fill " + x0 + " " + (y + 1) + " " + z + " " + x1 + " " + (y + 1) + " " + z + " nether_wart[age=2]");
		context.runOnClient(mc -> { mc.player.getAbilities().flying = true; });
		server.runCommand("tp @a " + (chunk[0] * 16 + 8.5) + " " + (y + 22) + " " + (chunk[1] * 16 - 6.5) + " 0 55");
		context.waitTicks(5);
		context.runOnClient(mc -> {
			mc.player.getAbilities().flying = true;
			mc.player.setYRot(0.0F);
			mc.player.setXRot(55.0F);
		});
		context.waitTicks(40);
		context.takeScreenshot("special_chunks");

		// Yeni izler (2 chunk güneyde): böğürtlen, köy ekini, arı yuvası, mağara sarmaşığı; önce doğal hâlleri, sonra izli hâlleri
		int[] other = {chunk[0], chunk[1] + 2};
		long otherKey = ChunkPos.pack(other[0], other[1]);
		int bx = other[0] * 16 + 2;
		int bz = other[1] * 16 + 2;
		server.runCommand("fill " + bx + " " + y + " " + bz + " " + (bx + 3) + " " + y + " " + bz + " grass_block");
		server.runCommand("fill " + bx + " " + y + " " + (bz + 2) + " " + (bx + 3) + " " + y + " " + (bz + 2) + " farmland");
		server.runCommand("fill " + (bx + 6) + " " + (y + 6) + " " + (bz + 4) + " " + (bx + 13) + " " + (y + 6) + " " + (bz + 4) + " stone");
		java.util.function.Consumer<int[]> plant = ages -> {
			server.runCommand("fill " + bx + " " + (y + 1) + " " + bz + " " + (bx + 3) + " " + (y + 1) + " " + bz + " sweet_berry_bush[age=" + ages[0] + "]");
			server.runCommand("fill " + bx + " " + (y + 1) + " " + (bz + 2) + " " + (bx + 3) + " " + (y + 1) + " " + (bz + 2) + " carrots[age=" + ages[1] + "]");
			server.runCommand("setblock " + (bx + 5) + " " + (y + 1) + " " + bz + " bee_nest[honey_level=" + ages[2] + "]");
			server.runCommand("fill " + (bx + 6) + " " + (y + 5) + " " + (bz + 4) + " " + (bx + 13) + " " + (y + 5) + " " + (bz + 4) + " cave_vines[age=" + ages[3] + "]");
		};
		plant.accept(new int[] {3, 0, 0, 23});
		context.waitTicks(SETTLE_TICKS);
		String newNatural = context.computeOnClient(mc -> newTraces(mc, otherKey));
		plant.accept(new int[] {1, 3, 2, 25});
		context.waitTicks(SETTLE_TICKS);
		String newAged = context.computeOnClient(mc -> newTraces(mc, otherKey));
		// Hassasiyet: izli chunk'ta 4 farklı iz var; eşik 4 iken görünür, 6 iken görünmez
		module.settings().stream().filter(s -> s.id().equals("minsignals")).findFirst().orElseThrow().deserialize("4");
		context.runOnClient(mc -> {
			module.setEnabled(false);
			module.setEnabled(true);
		});
		context.waitTicks(30);
		boolean shownAt4 = context.computeOnClient(mc -> module.shown().stream().anyMatch(s -> s.evidence().chunkKey() == otherKey));
		module.settings().stream().filter(s -> s.id().equals("minsignals")).findFirst().orElseThrow().deserialize("6");
		context.waitTicks(30);
		boolean shownAt6 = context.computeOnClient(mc -> module.shown().stream().anyMatch(s -> s.evidence().chunkKey() == otherKey));
		module.settings().stream().filter(s -> s.id().equals("minsignals")).findFirst().orElseThrow().deserialize("1");
		server.runCommand("fill " + bx + " " + y + " " + bz + " " + (bx + 13) + " " + (y + 6) + " " + (bz + 4) + " air");
		System.out.println("[ozel-chunk] yeni izler dogal=" + newNatural + " izli=" + newAged + " esik4=" + shownAt4 + " esik6=" + shownAt6);
		check(newNatural.equals("----"), "Dogal bogurtlen/ekin/ari yuvasi/magara sarmasigi iz sayildi: " + newNatural);
		check(newAged.equals("BEAC"), "Izli bogurtlen/ekin/ari yuvasi/magara sarmasigi bulunmadi: " + newAged);
		check(shownAt4 && !shownAt6, "Hassasiyet esigi calismadi: 4=" + shownAt4 + " 6=" + shownAt6);

		server.runCommand("fill " + (x0 - 1) + " " + (y - 1) + " " + z + " " + (x1 + 1) + " " + (y + 2) + " " + (z + 6) + " air");
		server.runCommand("gamerule random_tick_speed 3");
		module.settings().stream().filter(s -> s.id().equals("selffilter")).findFirst().orElseThrow().deserialize("true");
		context.runOnClient(mc -> module.setEnabled(false));
		System.out.println("[ozel-chunk] dogal sigil/kamis=" + natural[0] + "/" + natural[1] + " yaslanmis=" + aged[0] + "/" + aged[1]
				+ " dk=" + minutes[0] + "/" + minutes[1] + " gosterilen=" + (shown == null ? "yok" : shown.main() + " " + shown.visible().size())
				+ " kendi etkisi=" + selfFilter);
		check(!natural[0] && !natural[1], "Yas 0 sigil/kamis iz sayildi");
		check(aged[0] && aged[1], "Yaslanmis sigil/kamis iz sayilmadi");
		check(minutes[0] == 23 && minutes[1] == 7, "Sure yanlis: sigil " + minutes[0] + " (23), kamis " + minutes[1] + " (7)");
		check(shown != null && shown.main() == GrowthSignal.NETHER_WART && shown.visible().size() == 2, "Chunk ekranda dogru gosterilmedi");
		check(selfFilter, "Kendi etkisi ayiklanmadi");
	}

	/** Böğürtlen (B), ekin (E), arı yuvası (A), mağara sarmaşığı (C) izi; iz yoksa '-'. */
	private static String newTraces(Minecraft mc, long key) {
		ChunkEvidence evidence = SpecialChunkScanner.scan(mc.level.getChunk(ChunkPos.getX(key), ChunkPos.getZ(key)));
		StringBuilder out = new StringBuilder();
		GrowthSignal[] signals = {GrowthSignal.SWEET_BERRY, GrowthSignal.CROPS, GrowthSignal.BEE_NEST, GrowthSignal.CAVE_VINES};
		String letters = "BEAC";
		for (int i = 0; i < signals.length; i++) {
			ChunkEvidence.SignalResult result = evidence == null ? null : evidence.result(signals[i]);
			out.append(result != null && result.trace() ? letters.charAt(i) : '-');
		}
		return out.toString();
	}

	private static boolean[] traces(Minecraft mc, long key) {
		ChunkEvidence evidence = SpecialChunkScanner.scan(mc.level.getChunk(ChunkPos.getX(key), ChunkPos.getZ(key)));
		ChunkEvidence.SignalResult wart = evidence == null ? null : evidence.result(GrowthSignal.NETHER_WART);
		ChunkEvidence.SignalResult cane = evidence == null ? null : evidence.result(GrowthSignal.SUGAR_CANE);
		return new boolean[] {wart != null && wart.trace(), cane != null && cane.trace()};
	}

	/** Kullanıcının açık modülleri (config'den), görüş mesafesi 12: önce durarak, sonra uçarak modül başına süre ölçer. */
	private static final String[] PERF_MODULES = {"autototem", "basefinder", "bastion", "blockesp", "coords", "durability", "entityesp",
			"farmoptimizer", "fullbright", "homemarker", "itemesp", "nofog", "playeralert", "signals", "specialchunks"};

	private static void testPerformance(ClientGameTestContext context, TestServerContext server) {
		ModuleManager manager = ModuleManager.instance();
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(12);
			for (String id : PERF_MODULES) {
				manager.all().stream().filter(m -> m.id().equals(id)).findFirst().orElseThrow().setEnabled(true);
			}
		});
		server.runCommand("gamemode creative @a");
		server.runCommand("tp @a 0 120 0 0 30");
		context.waitTicks(40);
		context.runOnClient(mc -> mc.player.getAbilities().flying = true);
		context.waitTicks(400);
		perfPhase(context, server, "durarak", false);
		perfPhase(context, server, "ucarak", true);
	}

	private static void perfPhase(ClientGameTestContext context, TestServerContext server, String name, boolean flying) {
		ModuleManager manager = ModuleManager.instance();
		Map<String, double[]> totals = new TreeMap<>();
		int[] windows = {0};
		long[] frames = {0};
		context.runOnClient(mc -> manager.timings().setEnabled(true));
		for (int second = 0; second < 30; second++) {
			if (flying) {
				for (int tick = 0; tick < 20; tick++) {
					// 20 blok/sn: elytra hızına yakın, her saniye yeni chunk'lar yüklenir
					int x = (second * 20 + tick) * 1;
					server.runCommand("tp @a " + x + " 120 0 -90 30");
					context.waitTicks(1);
				}
			} else {
				context.waitTicks(20);
			}
			context.runOnClient(mc -> {
				for (ModuleTimings.Entry entry : manager.timings().latest()) {
					double[] sum = totals.computeIfAbsent(entry.module().id(), key -> new double[2]);
					sum[0] += entry.tickMillis();
					sum[1] += entry.frameMillis();
				}
				windows[0]++;
				frames[0] += mc.getFps();
			});
		}
		context.runOnClient(mc -> manager.timings().setEnabled(false));
		StringBuilder report = new StringBuilder("[perf] " + name + " fps=" + frames[0] / Math.max(1, windows[0]) + " (ms: tick / kare)");
		double tickTotal = 0;
		double frameTotal = 0;
		for (Map.Entry<String, double[]> entry : totals.entrySet()) {
			double tick = entry.getValue()[0] / windows[0];
			double frame = entry.getValue()[1] / windows[0];
			tickTotal += tick;
			frameTotal += frame;
			report.append(String.format(java.util.Locale.ROOT, "\n[perf]   %-14s %.3f / %.3f", entry.getKey(), tick, frame));
		}
		report.append(String.format(java.util.Locale.ROOT, "\n[perf]   TOPLAM         %.3f / %.3f", tickTotal, frameTotal));
		System.out.println(report);
	}

	/**
	 * Oyuncu izleri ve hafıza: yer altındaki meşale ışık kaynağı sayılmalı, ateş sayılmamalı; sunucunun taş gösterdiği
	 * ama ışığı duran blok gizli ışık kaynağı olmalı. Spawner'lar: çevresiz tek zombi spawner'ı oyuncu işi, zindan yosunu
	 * yanındaki doğal; Overworld'de blaze spawner'ı ve yan yana iki spawner yosun olsa da oyuncu işi. Base hafızası
	 * yakın kayıtları birleştirmeli, diske yazılıp geri okunmalı; Base Haritası açılmalı.
	 */
	private static void testPlayerTraces(ClientGameTestContext context, TestServerContext server) {
		int[] origin = context.computeOnClient(mc -> new int[] {
				SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(mc.player.getBlockX())),
				SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(mc.player.getBlockZ()))});
		int y = 25;
		int z = origin[1] + 8;
		// Her durum ayrı bir chunk'ta: sayımlar birbirine karışmasın
		int lightX = origin[0] + 16 + 4;
		int hiddenX = origin[0] + 32 + 4;
		int loneX = origin[0] + 48 + 4;
		int dungeonX = origin[0] + 64 + 4;
		int blazeX = origin[0] + 80 + 4;
		int pairX = origin[0] + 96 + 4;
		int lavaX = origin[0] + 112 + 4;
		server.runCommand("fill " + (origin[0] + 16) + " " + (y - 3) + " " + (z - 4) + " " + (origin[0] + 127) + " " + (y + 3) + " " + (z + 4) + " air");
		server.runCommand("setblock " + lightX + " " + (y - 1) + " " + z + " stone");
		server.runCommand("setblock " + lightX + " " + y + " " + z + " torch");
		server.runCommand("setblock " + (lightX + 4) + " " + (y - 1) + " " + z + " netherrack");
		server.runCommand("setblock " + (lightX + 4) + " " + y + " " + z + " fire");
		server.runCommand("setblock " + hiddenX + " " + y + " " + z + " glowstone");
		String zombie = " spawner{SpawnData:{entity:{id:\"minecraft:zombie\"}}}";
		server.runCommand("setblock " + loneX + " " + y + " " + z + zombie);
		server.runCommand("fill " + (dungeonX - 2) + " " + (y - 1) + " " + (z - 2) + " " + (dungeonX + 2) + " " + (y - 1) + " " + (z + 2) + " mossy_cobblestone");
		server.runCommand("setblock " + dungeonX + " " + y + " " + z + zombie);
		server.runCommand("fill " + (blazeX - 2) + " " + (y - 1) + " " + (z - 2) + " " + (blazeX + 2) + " " + (y - 1) + " " + (z + 2) + " mossy_cobblestone");
		server.runCommand("setblock " + blazeX + " " + y + " " + z + " spawner{SpawnData:{entity:{id:\"minecraft:blaze\"}}}");
		server.runCommand("fill " + (pairX - 2) + " " + (y - 1) + " " + (z - 2) + " " + (pairX + 3) + " " + (y - 1) + " " + (z + 2) + " mossy_cobblestone");
		server.runCommand("setblock " + pairX + " " + y + " " + z + zombie);
		server.runCommand("setblock " + (pairX + 2) + " " + y + " " + z + zombie);
		// Taş havuzda 3x3 lav: sunucu derin katmanı sahte taşla doldurunca lav da taşın içinde ışık gibi görünür
		server.runCommand("fill " + (lavaX - 2) + " " + (y - 1) + " " + (z - 2) + " " + (lavaX + 2) + " " + y + " " + (z + 2) + " stone");
		server.runCommand("fill " + (lavaX - 1) + " " + y + " " + (z - 1) + " " + (lavaX + 1) + " " + y + " " + (z + 1) + " lava");
		context.waitTicks(SETTLE_TICKS);

		// Hiçbir şey gizlenmemişken (doğal dünya: mağaralar, lav gölleri) hiçbir chunk'ta gizli ışık çıkmamalı
		int[] falseAlarms = context.computeOnClient(mc -> {
			int hidden = 0;
			int chunks = 0;
			int radius = mc.options.getEffectiveRenderDistance();
			int playerChunkX = mc.player.chunkPosition().x();
			int playerChunkZ = mc.player.chunkPosition().z();
			for (int cx = playerChunkX - radius; cx <= playerChunkX + radius; cx++) {
				for (int cz = playerChunkZ - radius; cz <= playerChunkZ + radius; cz++) {
					LevelChunk chunk = mc.level.getChunkSource().getChunk(cx, cz, false);
					if (chunk == null) {
						continue;
					}
					chunks++;
					ChunkScanResult result = ChunkScanner.scan(mc.level, chunk, EnumSet.noneOf(BlockCategory.class));
					hidden += result == null ? 0 : result.finding().counts()[BlockCategory.HIDDEN_LIGHT.ordinal()];
				}
			}
			return new int[] {hidden, chunks};
		});
		System.out.println("[oyuncu-izleri] dogal dunyada gizli isik=" + falseAlarms[0] + " (" + falseAlarms[1] + " chunk)");
		check(falseAlarms[0] == 0 && falseAlarms[1] > 0, "Dogal dunyada gizli isik cikti (yanlis alarm): " + falseAlarms[0] + " / " + falseAlarms[1] + " chunk");
		int lights = context.computeOnClient(mc -> growthCount(mc, new BlockPos(lightX, y, z), BlockCategory.LIGHT));
		// Sunucunun bloğu gizlemesi: istemcideki blok, ışık güncellemesi olmadan taşa çevrilir (anti-xray'in yaptığı gibi)
		int hiddenLights = context.computeOnClient(mc -> {
			BlockPos pos = new BlockPos(hiddenX, y, z);
			LevelChunk chunk = mc.level.getChunkAt(pos);
			chunk.getSection(chunk.getSectionIndex(y)).setBlockState(pos.getX() & 15, y & 15, pos.getZ() & 15, Blocks.STONE.defaultBlockState());
			return growthCount(mc, pos, BlockCategory.HIDDEN_LIGHT);
		});
		int hiddenLava = context.computeOnClient(mc -> {
			LevelChunk chunk = mc.level.getChunkAt(new BlockPos(lavaX, y, z));
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					chunk.getSection(chunk.getSectionIndex(y)).setBlockState((lavaX + dx) & 15, y & 15, (z + dz) & 15, Blocks.STONE.defaultBlockState());
				}
			}
			return growthCount(mc, new BlockPos(lavaX, y, z), BlockCategory.HIDDEN_LIGHT);
		});
		int[][] spawners = context.computeOnClient(mc -> new int[][] {
				spawnerCounts(mc, new BlockPos(loneX, y, z)), spawnerCounts(mc, new BlockPos(dungeonX, y, z)),
				spawnerCounts(mc, new BlockPos(blazeX, y, z)), spawnerCounts(mc, new BlockPos(pairX, y, z))});
		server.runCommand("fill " + (origin[0] + 16) + " " + (y - 3) + " " + (z - 4) + " " + (origin[0] + 127) + " " + (y + 3) + " " + (z + 4) + " air");
		System.out.println("[oyuncu-izleri] isik=" + lights + " gizli=" + hiddenLights + " gizli-lav=" + hiddenLava + " spawner(dogal/oyuncu): yalniz="
				+ Arrays.toString(spawners[0]) + " zindan=" + Arrays.toString(spawners[1]) + " blaze=" + Arrays.toString(spawners[2])
				+ " cift=" + Arrays.toString(spawners[3]));
		check(lights == 1, "Mesale isik kaynagi sayilmali, ates sayilmamali: " + lights + " (1 olmali)");
		check(hiddenLights >= 1, "Tasa donen isik taşı gizli isik kaynagi sayilmadi");
		check(hiddenLava == 0, "Taşla gizlenen lav golu gizli isik kaynagi sayildi (yanlis alarm): " + hiddenLava);
		check(Arrays.equals(spawners[0], new int[] {0, 1}), "Cevresiz tek zombi spawner'i oyuncu isi sayilmali: " + Arrays.toString(spawners[0]));
		check(Arrays.equals(spawners[1], new int[] {1, 0}), "Zindan yosunu yanindaki spawner dogal sayilmali: " + Arrays.toString(spawners[1]));
		check(Arrays.equals(spawners[2], new int[] {0, 1}), "Overworld'de blaze spawner'i oyuncu isi sayilmali: " + Arrays.toString(spawners[2]));
		check(Arrays.equals(spawners[3], new int[] {0, 2}), "Yan yana iki spawner oyuncu isi sayilmali: " + Arrays.toString(spawners[3]));

		// Hafıza: yakındaki kamp aynı base'in kaydını güncellemeli (yeni kayıt açmamalı), ışıklı alan ayrı kayıt olmalı
		int[] memory = context.computeOnClient(mc -> {
			SiteMemory first = new SiteMemory();
			first.open(mc, mc.level);
			first.clear();
			first.remember(testSite(SiteType.BASE, 30, 100, 100));
			first.remember(testSite(SiteType.CAMP, 10, 120, 110));
			first.remember(testSite(SiteType.LIT_AREA, 0, 110, 100));
			first.save();
			SiteMemory second = new SiteMemory();
			second.open(mc, mc.level);
			int count = second.entries().size();
			int bestScore = second.entries().stream().mapToInt(SiteMemory.Entry::score).max().orElse(-1);
			mc.gui.setScreen(new SiteMapScreen(null, second));
			return new int[] {count, bestScore};
		});
		context.waitTicks(10);
		context.takeScreenshot("base_map");
		context.runOnClient(mc -> {
			mc.gui.setScreen(null);
			SiteMemory cleanup = new SiteMemory();
			cleanup.open(mc, mc.level);
			cleanup.clear();
			cleanup.save();
		});
		check(memory[0] == 2 && memory[1] == 30, "Base hafizasi kayitlari yanlis birlestirdi ya da geri okuyamadi: " + memory[0] + " kayit, en yuksek puan " + memory[1]);
	}

	/** Chunk'taki {doğal spawner, oyuncu spawner'ı} sayısı. */
	private static int[] spawnerCounts(Minecraft mc, BlockPos pos) {
		ChunkScanResult result = ChunkScanner.scan(mc.level, mc.level.getChunkAt(pos), EnumSet.noneOf(BlockCategory.class));
		if (result == null) {
			return new int[] {0, 0};
		}
		int[] counts = result.finding().counts();
		return new int[] {counts[BlockCategory.SPAWNER.ordinal()], counts[BlockCategory.PLAYER_SPAWNER.ordinal()]};
	}

	private static Site testSite(SiteType type, int score, int x, int z) {
		AABB bounds = new AABB(x - 2, 30, z - 2, x + 2, 32, z + 2);
		return new Site(type, score, new Vec3(x + 0.5, 30.5, z + 0.5), bounds, "test", new LongArrayList(), List.of());
	}

	private static int growthCount(Minecraft mc, BlockPos pos, BlockCategory category) {
		ChunkScanResult result = ChunkScanner.scan(mc.level, mc.level.getChunkAt(pos), EnumSet.noneOf(BlockCategory.class));
		return result == null ? 0 : result.finding().counts()[category.ordinal()];
	}

	/**
	 * Kalıntı Bulucu: Nether'da netherrack içine gömülü kalıntılar (doğal olanlar dahil) görülmeli; sunucu sonradan (kazarken açığa çıkan gibi)
	 * yeni kalıntı gönderince periyodik tarama beklenmeden yakalanmalı; oyuncunun dibinde kaybolan kalıntı kazılmış
	 * sayılmalı.
	 */
	private static void testDebrisFinder(ClientGameTestContext context, TestServerContext server) {
		String nether = "execute in minecraft:the_nether run ";
		server.runCommand("gamemode creative @a");
		server.runCommand(nether + "forceload add -16 -16 16 16");
		server.runCommand(nether + "fill -6 12 -6 6 19 6 netherrack");
		server.runCommand(nether + "fill 0 15 0 0 16 0 air");
		server.runCommand(nether + "tp @a 0.5 15 0.5 -90 0");
		context.waitTicks(SETTLE_TICKS * 2);
		context.runOnClient(mc -> mc.player.connection.sendCommand("bf debrisfinder"));
		context.waitTicks(SETTLE_TICKS);
		// Tek oyunculuda blok gizlenmez: yüklü chunk'lardaki doğal kalıntıların hepsi görünür
		int natural = DebrisFinderModule.knownCount();
		server.runCommand(nether + "setblock 3 15 0 ancient_debris");
		context.waitTicks(15);
		int initial = DebrisFinderModule.knownCount();

		// Açığa çıkan kalıntı: blok güncellemesi, 60 tick'lik periyodik taramadan önce yakalanmalı
		server.runCommand(nether + "setblock 0 17 2 ancient_debris");
		context.waitTicks(15);
		int revealed = DebrisFinderModule.knownCount();
		context.takeScreenshot("debris_finder");

		int minedBefore = DebrisFinderModule.minedCount();
		server.runCommand(nether + "setblock 3 15 0 air");
		context.waitTicks(15);
		int mined = DebrisFinderModule.minedCount() - minedBefore;
		int remaining = DebrisFinderModule.knownCount();
		System.out.println("[kalinti] dogal=" + natural + " ilk=" + initial + " acilan=" + revealed + " kazilan=" + mined + " kalan=" + remaining);

		context.runOnClient(mc -> mc.player.connection.sendCommand("bf debrisfinder"));
		server.runCommand(nether + "fill -6 12 -6 6 19 6 air");
		context.waitTicks(5);
		check(natural > 0, "Dogal kalintilar gorulmedi");
		check(initial == natural + 1 && revealed == initial + 1, "Sonradan gelen kalinti hemen yakalanmadi: " + natural + " -> " + initial + " -> " + revealed);
		check(mined == 1 && remaining == revealed - 1, "Kazilan kalinti dogru sayilmadi: kazilan " + mined + ", kalan " + remaining);
	}

	/** Freecam'de sol tuş basılıyken oyuncu kendi baktığı bloğu kazmaya devam etmeli; kamera oyuncudan uzakta olsa da. */
	private static void testFreecamMining(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		server.runCommand("execute as @a at @s run fill ~-2 ~-3 ~-2 ~2 ~-1 ~2 stone");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 90");
		context.waitTicks(SETTLE_TICKS);
		BlockPos below = context.computeOnClient(mc -> mc.player.blockPosition().below());
		context.getInput().pressKey(InputConstants.KEY_V);
		context.runOnClient(mc -> {
			if (!mc.mouseHandler.isMouseGrabbed()) {
				mc.mouseHandler.grabMouse();
			}
		});
		context.getInput().holdKeyFor(options -> options.keyUp, 10);
		context.getInput().holdKeyFor(options -> options.keyAttack, 20);
		context.waitTicks(5);
		boolean broken = context.computeOnClient(mc -> mc.level.getBlockState(below).isAir());
		context.takeScreenshot("freecam_mining");
		context.getInput().pressKey(InputConstants.KEY_V);
		context.waitTicks(5);
		check(broken, "Freecam'de sol tikla kazma calismadi: " + below);
	}

	/**
	 * Freecam'e W ve sol tık basılıyken geçilirse, tuşlar bırakılsa da oyuncu baktığı yeri kazıp yürümeye devam etmeli;
	 * freecam'de sol tık oyuncuyu durdurur. Baş hizasında bir taş sırası kazılır, ayak hizası boştur.
	 */
	private static void testFreecamHeldKeys(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		// Önceki test Nether'de; bu test üst dünyada, havada kurulan taşlarda
		String overworld = "execute in minecraft:overworld run ";
		int x = 100;
		int y = 81;
		int z = 100;
		server.runCommand(overworld + "forceload add 96 96 120 120");
		server.runCommand(overworld + "fill " + (x - 2) + " " + (y - 1) + " " + (z - 2) + " " + (x + 2) + " " + (y - 1) + " " + (z + 16) + " stone");
		server.runCommand(overworld + "fill " + x + " " + (y + 1) + " " + (z + 1) + " " + x + " " + (y + 1) + " " + (z + 16) + " stone");
		server.runCommand(overworld + "tp @a " + x + ".5 " + y + " " + z + ".5 0 0");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> {
			if (!mc.mouseHandler.isMouseGrabbed()) {
				mc.mouseHandler.grabMouse();
			}
		});

		context.getInput().holdKey(options -> options.keyUp);
		context.getInput().holdKey(options -> options.keyAttack);
		context.waitTicks(2);
		context.getInput().pressKey(InputConstants.KEY_V);
		context.waitTicks(2);
		context.getInput().releaseKey(options -> options.keyUp);
		context.getInput().releaseKey(options -> options.keyAttack);
		// Her kırılan bloktan sonra "breakdelay" (varsayılan 4) tick vurulmamalı
		int pausedTicks = 0;
		for (int i = 0; i < 80; i++) {
			context.waitTick();
			if (context.computeOnClient(mc -> FreecamModule.miningPaused())) {
				pausedTicks++;
			}
		}
		boolean holding = context.computeOnClient(mc -> FreecamModule.holdsAttack() && FreecamModule.heldInput().forward());
		Vec3 pos = context.computeOnClient(mc -> mc.player.position());
		boolean dug = context.computeOnClient(mc -> {
			for (int k = 1; k <= 3; k++) {
				if (!mc.level.getBlockState(new BlockPos(x, y + 1, z + k)).isAir()) {
					return false;
				}
			}
			return true;
		});
		context.takeScreenshot("freecam_held_keys");

		// Freecam'de sol tık: oyuncu durmalı
		context.getInput().holdKeyFor(options -> options.keyAttack, 1);
		context.waitTicks(10);
		Vec3 stoppedAt = context.computeOnClient(mc -> mc.player.position());
		context.waitTicks(20);
		Vec3 later = context.computeOnClient(mc -> mc.player.position());
		boolean released = context.computeOnClient(mc -> !FreecamModule.holdsAttack());
		context.getInput().pressKey(InputConstants.KEY_V);
		context.waitTicks(5);

		check(holding, "Freecam'e gecerken basili W / sol tik tutulmadi");
		check(dug, "Freecam'de tutulan sol tik kazmaya devam etmedi");
		check(pausedTicks >= 3 * 3, "Freecam'de kirma arasi bekleme uygulanmadi: " + pausedTicks + " tick");
		check(pos.z - (z + 0.5) >= 2.5, "Freecam'de tutulan W ile oyuncu ilerlemedi: " + pos);
		check(released && stoppedAt.distanceTo(later) < 0.05, "Freecam'de sol tik oyuncuyu durdurmadi: " + stoppedAt + " -> " + later);
	}

	/** Freecam'de W'ye basınca kamera ilerlemeli, oyuncu ise olduğu yerde kalmalı. */
	private static void testFreecam(ClientGameTestContext context) {
		Vec3 playerBefore = context.computeOnClient(mc -> mc.player.position());
		context.getInput().pressKey(InputConstants.KEY_V);
		context.waitTicks(5);
		context.getInput().holdKeyFor(options -> options.keyUp, 20);
		context.waitTicks(5);
		context.takeScreenshot("5_freecam");

		Vec3 playerAfter = context.computeOnClient(mc -> mc.player.position());
		Vec3 camera = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().position());
		if (playerBefore.distanceTo(playerAfter) > 0.01) {
			throw new AssertionError("Freecam sirasinda oyuncu hareket etti: " + playerBefore + " -> " + playerAfter);
		}
		if (camera.distanceTo(playerAfter) < 5.0) {
			throw new AssertionError("Freecam kamerasi ilerlemedi: " + camera);
		}

		context.getInput().pressKey(InputConstants.KEY_V);
		context.waitTicks(5);
		Vec3 restored = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().position());
		if (restored.distanceTo(playerAfter) > 3.0) {
			throw new AssertionError("Freecam kapaninca kamera oyuncuya donmedi: " + restored);
		}
	}

	/**
	 * İngilizce: bütün modül, ayar ve seçenek adlarının çevrildiğini (Türkçe harf kalmadığını) ve birkaç kalıbın
	 * sözlükten geldiğini doğrular; sonra Türkçe'ye döner ki diğer bölümlerin metin kontrolleri bozulmasın.
	 */
	private static void testLanguage() {
		Lang.force(Lang.MODE_ENGLISH);
		try {
			String counted = Lang.count(1, " yer") + Lang.count(2, " yer") + ", " + com.emre.basefinder.scan.BlockCategory.HOPPER.count(1) + ", "
					+ com.emre.basefinder.scan.BlockCategory.HOPPER.count(7) + ", " + com.emre.basefinder.scan.BlockCategory.UTILITY.count(1) + ", " + Lang.f("Kalan %d blok", 1);
			if (!counted.equals("1 site2 sites, 1 hopper, 7 hoppers, 1 furnace/anvil, 1 block left")) {
				throw new AssertionError("Tekil / çoğul: " + counted);
			}
			if (Lang.size() < 600) {
				throw new AssertionError("Çeviri sözlüğü yüklenmedi: " + Lang.size() + " anahtar");
			}
			List<String> untranslated = new ArrayList<>();
			for (Module module : ModuleManager.instance().all()) {
				checkEnglish(untranslated, module.id() + " adı", module.name());
				checkEnglish(untranslated, module.id() + " açıklaması", module.description());
				checkEnglish(untranslated, module.id() + " kategorisi", module.category().label());
				String info = ModuleInfo.text(module.id());
				if (info == null || info.length() < 80) {
					untranslated.add(module.id() + " Info açıklaması yok");
				} else {
					checkEnglish(untranslated, module.id() + " Info açıklaması", info);
				}
				for (Setting<?> setting : module.settings()) {
					checkEnglish(untranslated, module.id() + "." + setting.id(), setting.name());
					if (setting instanceof ChoiceSetting choice) {
						int start = choice.get();
						do {
							if (!(setting.id().equals("language") && choice.display().equals("Türkçe"))) {
								checkEnglish(untranslated, module.id() + "." + setting.id() + " seçeneği", choice.display());
							}
							choice.cycle(true);
						} while (choice.get() != start);
					}
				}
			}
			if (!untranslated.isEmpty()) {
				throw new AssertionError("Çevrilmemiş metinler:\n" + String.join("\n", untranslated));
			}
			assertEquals("On", new BooleanSetting("x", "x", true).display(), "açık/kapalı çevirisi");
			assertEquals("12 chests", 12 + Lang.t(" sandık"), "parça çevirisi");
			assertEquals("Drinking bottle #3", Lang.f("%d. şişe içiliyor", 3), "kalıp çevirisi");
			assertEquals("2h 5m", Lang.f("%dsa %ddk", 2, 5), "süre çevirisi");
			assertEquals("Default: ", Lang.t("Varsayılan: "), "sondaki boşluk korunmalı");
			assertEquals("Sözlükte olmayan", Lang.t("Sözlükte olmayan"), "bilinmeyen metin aynen kalmalı");
			Lang.force(Lang.MODE_TURKISH);
			assertEquals("Açık", new BooleanSetting("x", "x", true).display(), "Türkçe'ye dönüş");
		} finally {
			Lang.force(Lang.MODE_TURKISH);
		}
	}

	private static void checkEnglish(List<String> untranslated, String where, String text) {
		if (text.chars().anyMatch(c -> "çğıöşüÇĞİÖŞÜ".indexOf(c) >= 0)) {
			untranslated.add(where + ": " + text);
		}
	}

	private static void assertEquals(String expected, String actual, String what) {
		if (!expected.equals(actual)) {
			throw new AssertionError(what + ": beklenen \"" + expected + "\", gelen \"" + actual + "\"");
		}
	}

	/** İngilizce arayüzün ekran görüntüleri: ClickGUI ana sayfa ve Ayarlar sayfası (dil satırı). */
	private static void testLanguageScreens(ClientGameTestContext context) {
		Lang.force(Lang.MODE_ENGLISH);
		try {
			context.getInput().pressKey(InputConstants.KEY_RSHIFT);
			context.waitForScreen(ClickGuiScreen.class);
			context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).useGlass(false));
			context.waitTicks(2);
			context.takeScreenshot("lang_en_clickgui");
			clickGui(context, screen -> screen.generalPoint(3), LEFT_BUTTON);
			context.waitTicks(2);
			context.takeScreenshot("lang_en_settings");
			testInfoPage(context, "info_en");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(null);
		} finally {
			Lang.force(Lang.MODE_TURKISH);
		}
	}

	private static void showAlertSounds(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("title @a times 0 75 5");
		for (AlertSounds.Alert alert : AlertSounds.Alert.values()) {
			String when = switch (alert) {
				case LARGE_BASE -> "60 puan ve üstü base bulununca";
				case BASE -> "20-59 puanlık base bulununca";
				case CAMP -> "8-19 puanlık kamp bulununca";
				case PLACE -> "Köy, spawner, tarla gibi yer bulununca";
				case BASTION -> "İlk kez görülen bastion bulununca";
				case OLD_BASTION -> "Daha önce bulduğun bastion görününce";
				case DEBRIS -> "Ancient debris bulununca";
				case SPECIAL_CHUNK -> "Özel chunk izi bulununca";
				case SALE -> "DonutSMP'de eşyan satılınca";
				case ARRIVAL -> "Av hedefine ya da waypoint'e yaklaşınca";
				case RTP_FOUND -> "Auto RTP base bulup durunca";
				case RTP_STOPPED -> "Auto RTP başka sebeple durunca";
				case TOTEM_POP -> "Totemin patlayınca, yedeğin varsa";
				case NO_TOTEM -> "Elinde totem kalmayınca";
				case PLAYER -> "Yakına bir oyuncu gelince";
				case STAFF -> "Yetkili uyarısı gelince";
				case TELEPORT_TRAP -> "Biri seni kendi yanına çağırınca";
				case DURABILITY -> "Eşyan kırılmak üzereyken";
				case WEATHER -> "Yağmur ya da fırtına başlayıp bitince";
			};
			server.runCommand("title @a subtitle \"" + when + "\"");
			server.runCommand("title @a title \"" + alert.label() + "\"");
			context.waitTicks(10);
			context.runOnClient(mc -> AlertSounds.preview(alert));
			context.waitTicks(75);
			if (alert == AlertSounds.Alert.LARGE_BASE) {
				context.takeScreenshot("sesgoster");
			}
		}
	}

	/** Uyarı ezgileri: hepsi sonuna kadar çalar; tehlike diğerlerini keser, yinelenen ve kapatılan uyarı çalmaz. */
	private static void testAlertSounds(ClientGameTestContext context) {
		if (!context.computeOnClient(mc -> find("alertsounds").isEnabled())) {
			throw new AssertionError("Uyarı Sesleri varsayılan olarak açık değil");
		}
		// Gerçek uyarılar (totem hatırlatması gibi) ezgilerin arasına girmesin
		List<String> others = context.computeOnClient(mc -> {
			List<String> on = ModuleManager.instance().all().stream().filter(m -> m.isEnabled() && !m.id().equals("alertsounds")).map(Module::id).toList();
			on.forEach(id -> find(id).setEnabled(false));
			return on;
		});
		for (AlertSounds.Alert alert : AlertSounds.Alert.values()) {
			context.runOnClient(mc -> {
				AlertSounds.resetForTest();
				AlertSounds.play(alert);
			});
			for (int tick = 0; tick < 25 && context.computeOnClient(mc -> AlertSounds.playing() != null); tick++) {
				context.waitTick();
			}
			int notes = context.computeOnClient(mc -> AlertSounds.playing() == null ? AlertSounds.playedNotes() : -1);
			if (notes < 2) {
				throw new AssertionError(alert + " ezgisi tam çalmadı: " + notes + ", çalan " + context.computeOnClient(mc -> AlertSounds.playing() + " " + AlertSounds.waiting()));
			}
		}
		String failure = context.computeOnClient(mc -> {
			AlertSounds.resetForTest();
			AlertSounds.play(AlertSounds.Alert.BASE);
			AlertSounds.play(AlertSounds.Alert.BASE);
			AlertSounds.play(AlertSounds.Alert.SALE);
			AlertSounds.play(AlertSounds.Alert.BASTION);
			if (AlertSounds.playing() != AlertSounds.Alert.BASE
					|| !AlertSounds.waiting().equals(List.of(AlertSounds.Alert.BASTION, AlertSounds.Alert.SALE))) {
				return "sıra yanlış: " + AlertSounds.playing() + " " + AlertSounds.waiting();
			}
			AlertSounds.play(AlertSounds.Alert.STAFF);
			if (AlertSounds.playing() != AlertSounds.Alert.STAFF) {
				return "tehlike sesi diğerini kesmedi: " + AlertSounds.playing();
			}
			AlertSounds.resetForTest();
			ChoiceSetting sale = (ChoiceSetting) find("alertsounds").settings().stream().filter(s -> s.id().equals("sale")).findFirst().orElseThrow();
			ChoiceSetting all = (ChoiceSetting) find("alertsounds").settings().stream().filter(s -> s.id().equals("all")).findFirst().orElseThrow();
			for (AlertSounds.Mode mode : List.of(AlertSounds.Mode.CLASSIC, AlertSounds.Mode.OFF)) {
				sale.cycle(true);
				AlertSounds.resetForTest();
				AlertSounds.play(AlertSounds.Alert.SALE);
				if (AlertSounds.playing() != null) {
					return mode + " seçiliyken ezgi çaldı";
				}
				AlertSounds.play(AlertSounds.Alert.BASE);
				if (AlertSounds.playing() != AlertSounds.Alert.BASE) {
					return "bir uyarının ayarı diğerini etkiledi";
				}
			}
			if (!all.display().equals(Lang.t("Karışık"))) {
				return "farklı ayarlarda Karışık yazmadı: " + all.display();
			}
			// Karışıkken ilk tık hepsini yeni ezgiye alır, sonraki iki tık varsayılan sese ve kapalıya
			all.cycle(true);
			all.cycle(true);
			all.cycle(true);
			if (!sale.display().equals(Lang.t("Kapalı")) || !all.display().equals(Lang.t("Kapalı"))) {
				return "Tüm uyarılar hepsini değiştirmedi: " + sale.display() + " " + all.display();
			}
			all.reset();
			AlertSounds.resetForTest();
			find("alertsounds").setEnabled(false);
			AlertSounds.play(AlertSounds.Alert.BASE);
			boolean tune = AlertSounds.playing() != null;
			find("alertsounds").setEnabled(true);
			return tune ? "modül kapalıyken ezgi çaldı" : null;
		});
		if (failure != null) {
			throw new AssertionError("Uyarı Sesleri: " + failure);
		}
		// Menüden: satıra tıklayınca o uyarı varsayılan sese geçer ve duyulur
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(ClickGuiScreen.class);
		context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).useGlass(false));
		context.waitTicks(2);
		context.getInput().typeChars("Uyarı Sesleri");
		context.waitTicks(5);
		clickGui(context, screen -> screen.cardPoint(0), RIGHT_BUTTON);
		context.waitTicks(10);
		clickGui(context, screen -> screen.settingPoint(3), LEFT_BUTTON);
		context.waitTicks(5);
		context.takeScreenshot("uyari_sesleri");
		String chosen = context.computeOnClient(mc -> {
			var setting = find("alertsounds").settings().get(3);
			String text = setting.id() + " " + setting.display();
			setting.reset();
			return text;
		});
		context.setScreen(() -> null);
		context.runOnClient(mc -> others.forEach(id -> find(id).setEnabled(true)));
		if (!chosen.equals("large_base Varsayılan ses")) {
			throw new AssertionError("Uyarı Sesleri menüden değişmedi: " + chosen);
		}
		System.out.println("[ses] tamam");
	}

	/**
	 * Güncelleme bildirimi: aynı sürümde ve bozuk yanıtta susar, yeni sürümü sonraki girişte bir kez haber verir, oynarken yeniden sormaz, istekte
	 * kimlik göndermez; modül kapalıyken siteye hiç sorulmaz.
	 */
	private static void testUpdateNotifier(ClientGameTestContext context) {
		String installed = com.emre.basefinder.BaseFinderClient.version();
		String[][] versions = {{"1.0.7-beta", "1.0.6-beta", "true"}, {"1.0.10-beta", "1.0.9-beta", "true"}, {"1.0.6", "1.0.6-beta", "true"},
				{"1.0.6-beta", "1.0.6-beta", "false"}, {"1.0.5-beta", "1.0.6-beta", "false"}, {"<html>9.9.9</html>", "1.0.6-beta", "false"},
				{"", "1.0.6-beta", "false"}, {"9.9.9 visit evil.com", "1.0.6-beta", "false"}};
		for (String[] row : versions) {
			if (com.emre.basefinder.util.UpdateCheck.isNewer(row[0], row[1]) != Boolean.parseBoolean(row[2])) {
				throw new AssertionError("Sürüm karşılaştırması yanlış: " + String.join(" / ", row));
			}
		}
		java.util.concurrent.atomic.AtomicReference<String> answer = new java.util.concurrent.atomic.AtomicReference<>(installed);
		List<String> requests = new java.util.concurrent.CopyOnWriteArrayList<>();
		com.sun.net.httpserver.HttpServer server;
		try {
			server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
		} catch (java.io.IOException e) {
			throw new AssertionError("Test sunucusu açılamadı", e);
		}
		server.createContext("/version.txt", exchange -> {
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + exchange.getRequestHeaders().get("User-Agent")
					+ " " + exchange.getRequestBody().readAllBytes().length);
			byte[] body = (answer.get() + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();
		Lang.force(Lang.MODE_ENGLISH);
		try {
			context.runOnClient(mc -> {
				if (!find("updatenotifier").isEnabled()) {
					throw new AssertionError("Güncelleme bildirimi varsayılan olarak açık değil");
				}
				System.setProperty("basefinder.updateUrl", "http://127.0.0.1:" + server.getAddress().getPort() + "/version.txt");
				com.emre.basefinder.util.UpdateCheck.resetForTest();
			});
			context.waitTicks(200);
			if (!requests.equals(List.of("GET /version.txt [BaseFinder] 0"))) {
				throw new AssertionError("Beklenmeyen sorgu: " + requests);
			}
			expectAnnounced(context, null);
			// Oynarken çıkan sürüm ancak yeniden girince duyulur
			answer.set("99.0.0-beta");
			context.waitTicks(200);
			expectAnnounced(context, null);
			context.runOnClient(mc -> com.emre.basefinder.util.UpdateCheck.rejoinForTest());
			context.waitTicks(200);
			expectAnnounced(context, "99.0.0-beta");
			context.takeScreenshot("guncelleme_bildirimi");
			// Kapalıyken sorulmaz
			context.runOnClient(mc -> {
				find("updatenotifier").setEnabled(false);
				com.emre.basefinder.util.UpdateCheck.resetForTest();
			});
			context.waitTicks(200);
			if (requests.size() != 2) {
				throw new AssertionError("Kapalıyken de soruldu: " + requests);
			}
			expectAnnounced(context, null);
			System.out.println("[guncelleme] tamam");
		} finally {
			System.clearProperty("basefinder.updateUrl");
			context.runOnClient(mc -> find("updatenotifier").setEnabled(true));
			Lang.force(Lang.MODE_TURKISH);
			server.stop(0);
		}
	}

	private static void expectAnnounced(ClientGameTestContext context, String version) {
		String announced = context.computeOnClient(mc -> com.emre.basefinder.util.UpdateCheck.announcedForTest());
		if (!java.util.Objects.equals(announced, version)) {
			throw new AssertionError("Haber verilen sürüm " + announced + ", beklenen " + version);
		}
	}

	/**
	 * Kullanıcı sayımı: girişte bir sinyal gider, dünyada kalınca yenisi gitmez, çıkınca aynı numarayla çıkış sinyali gider;
	 * modül kapalıyken hiçbir şey gönderilmez.
	 */
	private static void testUserCount(ClientGameTestContext context) {
		List<String> bodies = new java.util.concurrent.CopyOnWriteArrayList<>();
		com.sun.net.httpserver.HttpServer server;
		try {
			server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
		} catch (java.io.IOException e) {
			throw new AssertionError("Test sunucusu açılamadı", e);
		}
		server.createContext("/ping", exchange -> {
			bodies.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
			exchange.sendResponseHeaders(204, -1);
			exchange.close();
		});
		server.start();
		Lang.force(Lang.MODE_ENGLISH);
		try {
			if (!context.computeOnClient(mc -> find("usercount").isEnabled())) {
				throw new AssertionError("Kullanıcı sayımı varsayılan olarak açık değil");
			}
			context.runOnClient(mc -> {
				try {
					com.emre.basefinder.util.UserCount.resetForTest();
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
				System.setProperty("basefinder.countUrl", "http://127.0.0.1:" + server.getAddress().getPort() + "/ping");
			});
			context.waitTicks(40);
			if (bodies.size() != 1 || !bodies.get(0).matches("\\{\"id\":\"[0-9a-f-]{36}\",\"v\":\"[^\"]+\",\"on\":true\\}")) {
				throw new AssertionError("Beklenmeyen giriş sinyali: " + bodies);
			}
			String left = bodies.get(0).replace("\"on\":true", "\"on\":false");
			context.waitTicks(100);
			if (bodies.size() != 1) {
				throw new AssertionError("Dünyada kalınca yeni sinyal gitti: " + bodies);
			}
			// Kapatılamaz: ne menü ve tuşun kullandığı yol ne de doğrudan çağrı kapatır, sinyal de gitmez
			context.runOnClient(mc -> {
				find("usercount").setEnabled(false);
				com.emre.basefinder.module.ModuleManager.instance().toggle(find("usercount"));
			});
			context.waitTicks(40);
			if (!context.computeOnClient(mc -> find("usercount").isEnabled()) || bodies.size() != 1) {
				throw new AssertionError("Kullanıcı sayımı kapatılabildi: " + bodies);
			}
			// Çıkış ve hemen ardından giriş sırayla ulaşmalı
			context.runOnClient(mc -> com.emre.basefinder.util.UserCount.leave());
			context.waitTicks(40);
			if (bodies.size() != 3 || !bodies.get(1).equals(left) || !bodies.get(2).equals(bodies.get(0))) {
				throw new AssertionError("Çıkış giriş sırası yanlış: " + bodies);
			}
			System.out.println("[sayim] tamam: " + bodies.get(0));
		} finally {
			System.clearProperty("basefinder.countUrl");
			Lang.force(Lang.MODE_TURKISH);
			server.stop(0);
		}
	}

	/**
	 * Discord daveti: ilk girişteki mesaj bir kez çıkar ve bir daha planlanmaz; menüdeki düğme oyunun bağlantı onayını
	 * açar, Esc ile tarayıcı açılmadan menüye dönülür.
	 */
	private static void testDiscordInvite(ClientGameTestContext context) {
		Lang.force(Lang.MODE_ENGLISH);
		try {
			context.runOnClient(mc -> com.emre.basefinder.util.DiscordInvite.resetForTest());
			context.waitTicks(110);
			context.takeScreenshot("discord_message");
			if (!context.computeOnClient(mc -> com.emre.basefinder.util.DiscordInvite.shownOnce())) {
				throw new AssertionError("Discord daveti gösterilmedi ya da yeniden planlandı");
			}
		} finally {
			Lang.force(Lang.MODE_TURKISH);
		}
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(ClickGuiScreen.class);
		context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).useGlass(false));
		context.waitTicks(2);
		context.takeScreenshot("discord_button");
		clickGui(context, ClickGuiScreen::discordPoint, LEFT_BUTTON);
		context.waitForScreen(net.minecraft.client.gui.screens.ConfirmLinkScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("discord_confirm");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(ClickGuiScreen.class);
		clickGui(context, screen -> screen.generalPoint(3), LEFT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("discord_button_settings");
		testInfoPage(context, "info_tr");
		clickGui(context, screen -> screen.categoryPoint(0), LEFT_BUTTON);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(null);
	}

	/** Info sayfası: ilk modüle tıklayınca açıklaması açılır (görüntüden kontrol edilir). */
	private static void testInfoPage(ClientGameTestContext context, String screenshot) {
		clickGui(context, screen -> screen.generalPoint(4), LEFT_BUTTON);
		context.waitTicks(10);
		clickGui(context, ClickGuiScreen::firstInfoPoint, LEFT_BUTTON);
		context.waitTicks(5);
		context.takeScreenshot(screenshot);
		clickGui(context, ClickGuiScreen::firstInfoPoint, LEFT_BUTTON);
		context.waitTicks(2);
	}

	private static void openGlass(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(ClickGuiScreen.class);
	}

	private static void checkGlass(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError("Cam menü: " + what);
		}
	}

	private static boolean isOn(ClientGameTestContext context, String id) {
		return context.computeOnClient(mc -> find(id).isEnabled());
	}

	/** Cam menü: açılışı atlama, kart ve anahtar, ayarlar, arama, küçük pencere, bütün modüller, base kartı. */
	private static void testGlassMenu(ClientGameTestContext context) {
		openGlass(context);
		context.waitTicks(4);
		context.takeScreenshot("cam_1_acilis_a");
		context.waitTicks(4);
		context.takeScreenshot("cam_1_acilis");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		checkGlass(context.computeOnClient(mc -> mc.gui.screen() instanceof ClickGuiScreen), "Esc açılışı atlamalı, menüyü kapatmamalı");
		int scale = context.computeOnClient(mc -> mc.options.guiScale().get());
		try {
			for (int size = 1; size <= 2; size++) {
				int value = size;
				context.runOnClient(mc -> {
					mc.options.guiScale().set(value);
					mc.resizeGui();
				});
				context.waitTicks(20);
				context.takeScreenshot("cam_2_liste_olcek" + size);
				clickGui(context, ClickGuiScreen::glassDiscordPoint, LEFT_BUTTON);
				context.waitForScreen(net.minecraft.client.gui.screens.ConfirmLinkScreen.class);
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitForScreen(ClickGuiScreen.class);
				context.waitTicks(9);
				boolean before = isOn(context, "blockesp");
				clickGui(context, screen -> screen.glassTilePoint(1, true), LEFT_BUTTON);
				checkGlass(isOn(context, "blockesp") != before, "kart anahtarı modülü açmalı, ölçek " + size);
				clickGui(context, screen -> screen.glassTilePoint(1, true), LEFT_BUTTON);
				checkGlass(isOn(context, "blockesp") == before, "kart anahtarı geri almalı, ölçek " + size);
				clickGui(context, screen -> screen.glassTilePoint(1, false), LEFT_BUTTON);
				checkGlass(isOn(context, "blockesp") == before, "karta tıklamak modülü açmamalı, ölçek " + size);
				context.waitTicks(10);
				context.takeScreenshot("cam_3_ayarlar_olcek" + size);
				if (size == 1) {
					String line = context.computeOnClient(mc -> find("blockesp").settings().get(2).serialize());
					clickGui(context, screen -> screen.glassSettingPoint(2), LEFT_BUTTON);
					checkGlass(!line.equals(context.computeOnClient(mc -> find("blockesp").settings().get(2).serialize())), "ayar anahtarı değişmeli");
					clickGui(context, screen -> screen.glassSettingPoint(2), LEFT_BUTTON);
					String range = context.computeOnClient(mc -> find("blockesp").settings().get(1).serialize());
					clickGui(context, screen -> screen.glassSliderPoint(1, 0.8), LEFT_BUTTON);
					checkGlass(!range.equals(context.computeOnClient(mc -> find("blockesp").settings().get(1).serialize())), "kaydırıcı değişmeli");
					context.runOnClient(mc -> find("blockesp").settings().get(1).deserialize(range));
				}
				context.getInput().typeChars("rtp");
				context.waitTicks(4);
				context.takeScreenshot("cam_4_arama_olcek" + size);
				checkGlass("rtp".equals(context.computeOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).searchText())), "yazınca arama, ölçek " + size);
				if (size == 1) {
					context.getInput().pressKey(InputConstants.KEY_RETURN);
					context.waitTicks(2);
					checkGlass(!isOn(context, "autortp"), "aramada Enter Oto RTP'yi başlatmamalı");
				}
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitTicks(3);
				checkGlass(context.computeOnClient(mc -> mc.gui.screen() instanceof ClickGuiScreen), "Esc önce geri dönmeli, ölçek " + size);
				if (size == 1) {
					// Dar düzende ilk Esc ayrıntıyı kapatır, ikincisi aramayı temizler
					context.getInput().pressKey(InputConstants.KEY_ESCAPE);
					context.waitTicks(3);
				}
			}
			context.getInput().resizeWindow(1600, 900);
			context.runOnClient(mc -> {
				mc.options.guiScale().set(2);
				mc.resizeGui();
				((ClickGuiScreen) mc.gui.screen()).glassShow(find("basefinder"), false);
			});
			context.waitTicks(20);
			context.takeScreenshot("cam_a_buyuk");
			context.runOnClient(mc -> {
				if (!find("basefinder").isEnabled()) ModuleManager.instance().toggle(find("basefinder"));
				if (!find("entityesp").isEnabled()) ModuleManager.instance().toggle(find("entityesp"));
			});
			context.waitTicks(14);
			context.takeScreenshot("cam_a_buyuk_acik");
			for (String id : new String[] {"autocrystal", "autototem", "fullbright"}) {
				context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).glassShow(find(id), true));
				context.waitTicks(14);
				context.takeScreenshot("cam_a_" + id);
			}
			clickGui(context, ClickGuiScreen::glassGearPoint, LEFT_BUTTON);
			context.waitTicks(10);
			context.takeScreenshot("cam_a_ayarlar");
			clickGui(context, ClickGuiScreen::glassGearPoint, LEFT_BUTTON);
			context.runOnClient(mc -> {
				mc.options.guiScale().set(3);
				mc.resizeGui();
				((ClickGuiScreen) mc.gui.screen()).glassShow(find("blockesp"), false);
			});
			context.waitTicks(14);
			context.takeScreenshot("cam_a_olcek3");
			// Büyük ekran: 1920x1200, GUI ölçeği 4. Menü burada da iki panelli kalmalı
			context.getInput().resizeWindow(1920, 1200);
			context.runOnClient(mc -> {
				mc.options.guiScale().set(4);
				mc.resizeGui();
				((ClickGuiScreen) mc.gui.screen()).glassShow(find("basefinder"), false);
			});
			context.waitTicks(20);
			System.out.println("CAM_1200 " + context.computeOnClient(mc -> mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()
					+ " gui=" + mc.getWindow().getGuiScale()));
			context.takeScreenshot("cam_b_1200_olcek4");
			boolean wide = isOn(context, "blockesp");
			clickGui(context, screen -> screen.glassTilePoint(1, true), LEFT_BUTTON);
			checkGlass(isOn(context, "blockesp") != wide, "ölçek 4'te kart anahtarı");
			clickGui(context, screen -> screen.glassTilePoint(1, true), LEFT_BUTTON);
			context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).glassShow(find("autortp"), false));
			context.waitTicks(14);
			context.takeScreenshot("cam_b_1200_rtp");
			context.runOnClient(mc -> {
				ModuleManager.instance().toggle(find("basefinder"));
				ModuleManager.instance().toggle(find("entityesp"));
			});
			context.getInput().resizeWindow(854, 480);
			for (Module module : ModuleManager.instance().all()) {
				checkGlass(com.emre.basefinder.gui.Smooth.hasIcon(module.id()), "ikon yok: " + module.id());
				context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).glassShow(module, false));
				context.waitTick();
				context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).glassShow(module, true));
				context.waitTick();
			}
			context.runOnClient(mc -> {
				mc.options.guiScale().set(1);
				mc.resizeGui();
				Lang.force(Lang.MODE_ENGLISH);
				((ClickGuiScreen) mc.gui.screen()).glassShow(find("autortp"), true);
			});
			context.waitTicks(20);
			context.takeScreenshot("cam_5_en_nasil");
			context.runOnClient(mc -> {
				Lang.force(Lang.MODE_TURKISH);
				((ClickGuiScreen) mc.gui.screen()).glassShow(find("autortp"), false);
			});
			context.waitTicks(20);
			context.takeScreenshot("cam_6_rtp_ayar");
			for (int size = 1; size <= 2; size++) {
				int value = size;
				context.runOnClient(mc -> {
					mc.options.guiScale().set(value);
					mc.resizeGui();
				});
				context.waitTicks(10);
				clickGui(context, ClickGuiScreen::glassGearPoint, LEFT_BUTTON);
				context.waitTicks(8);
				String[] tabs = {"THEMES", "CONFIGS", "KEYBINDS", "SETTINGS"};
				for (int index : new int[] {3, 0, 1, 2}) {
					if (index != 3) clickGui(context, screen -> screen.glassTabPoint(index), LEFT_BUTTON);
					context.waitTicks(8);
					checkGlass(tabs[index].equals(context.computeOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).glassPageName())), tabs[index]);
					if (index == 0) {
						if (size == 1) {
							clickGui(context, screen -> screen.glassThemePoint(2), LEFT_BUTTON);
							checkGlass(context.computeOnClient(mc -> com.emre.basefinder.gui.Theme.accent()) == 0xFF8B5CF6, "Signature");
						}
						clickGui(context, screen -> screen.glassThemePoint(0), LEFT_BUTTON);
						checkGlass(context.computeOnClient(mc -> com.emre.basefinder.gui.Theme.accent()) == 0xFFFFDA87, "Altın");
					}
					if (index == 1 && size == 1) {
						clickGui(context, ClickGuiScreen::newProfilePoint, LEFT_BUTTON);
						context.waitForScreen(TextInputScreen.class);
						context.getInput().typeChars("cam-profil");
						context.getInput().pressKey(InputConstants.KEY_RETURN);
						context.waitForScreen(ClickGuiScreen.class);
						context.waitTicks(8);
						checkGlass(context.computeOnClient(mc -> Files.exists(mc.gameDirectory.toPath()
								.resolve("config/basefinder/profiles/cam-profil.properties"))), "cam menüde profil kaydı");
					}
					if (index == 2 && size == 1) {
						checkGlass(context.computeOnClient(mc -> find("autortp").keyMapping().isUnbound()), "Oto RTP başlangıç tuşu");
						clickGui(context, screen -> screen.glassKeyPoint(2), LEFT_BUTTON);
						context.getInput().pressKey(InputConstants.KEY_F9);
						context.waitTicks(3);
						checkGlass(context.computeOnClient(mc -> !find("autortp").keyMapping().isUnbound()), "tuş atama");
						clickGui(context, screen -> screen.glassKeyPoint(2), 2);
						checkGlass(context.computeOnClient(mc -> find("autortp").keyMapping().isUnbound()), "tuş kaldırma");
					}
					context.takeScreenshot("cam_7_" + tabs[index] + "_olcek" + size);
				}
				if (size == 1) measureGlassMotion(context);
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitTicks(5);
				checkGlass(context.computeOnClient(mc -> mc.gui.screen() instanceof ClickGuiScreen gui && gui.glassPageName().isEmpty()), "Esc ile modüllere dön");
			}
			context.runOnClient(mc -> mc.gui.setScreen(null));
			context.waitForScreen(null);
			// Klipteki HUD: solda base kutusu, sağda açık modüller, altta bildirim (yüksek ölçekli büyük ekranda)
			context.getInput().resizeWindow(1920, 1200);
			List<String> hudModules = List.of("basefinder", "entityesp", "fullbright", "modulelist");
			List<String> opened = context.computeOnClient(mc -> hudModules.stream().filter(id -> !find(id).isEnabled()).toList());
			context.runOnClient(mc -> {
				mc.options.guiScale().set(4);
				mc.resizeGui();
				opened.forEach(id -> ModuleManager.instance().toggle(find(id)));
				Toasts.configure(true, 4);
			});
			context.waitTicks(20);
			context.runOnClient(mc -> Toasts.discovery("Yeni üs bulundu", "84 m · Kuzeydoğu", 61, 4, false));
			context.waitTicks(16);
			context.takeScreenshot("cam_c_hud_1200");
			context.runOnClient(mc -> {
				opened.forEach(id -> ModuleManager.instance().toggle(find(id)));
			});
			context.getInput().resizeWindow(854, 480);
			context.waitTicks(3);
			for (int size = 1; size <= 2; size++) {
				int value = size;
				context.runOnClient(mc -> {
					mc.options.guiScale().set(value);
					mc.resizeGui();
					com.emre.basefinder.render.Toasts.configure(true, 4);
					com.emre.basefinder.render.Toasts.discovery("Yeni üs bulundu", "84 m · Kuzeydoğu", 61, 4, false);
				});
				context.waitTicks(20);
				context.takeScreenshot("cam_8_base_karti_olcek" + size);
				context.runOnClient(mc -> {
					Toasts.discovery("Yeni üs bulundu", "84 m · Kuzeydoğu", 61, 4, false);
					Toasts.showCorner("Totem", "Totem patladı! Envanterde 2 totem kaldı", 0xFFFFDA87);
					Toasts.showCorner("Zırh", "Kask %12", 0xFFFF8877);
					Toasts.showCorner("Totem", "Elinde totem yok! Envanterde 2 totem var", 0xFFFFDA87);
					Toasts.showCorner("Zırh", "Göğüslük %5", 0xFFFF8877);
				});
				context.waitTicks(14);
				context.takeScreenshot("cam_9_uyarilar_olcek" + size);
				context.runOnClient(mc -> {
					List<HudLayout.Element> items = new ArrayList<>();
					HudLayout.collectReported(items);
					var card = items.stream().filter(e -> e.id().equals("basefinder.discovery")).findFirst().orElseThrow();
					var stack = items.stream().filter(e -> e.id().equals("toasts.corner")).findFirst().orElseThrow();
					checkGlass(Toasts.visibleTexts().size() == 4, "dört uyarı");
					checkGlass(card.bottom() <= stack.top() || card.right() <= stack.left() || card.top() >= stack.bottom()
							|| card.left() >= stack.right(), "uyarılar üst üste binmemeli");
					checkGlass(stack.left() >= mc.getWindow().getGuiScaledWidth() / 2 + 92 ||
							stack.bottom() <= mc.getWindow().getGuiScaledHeight() - 50, "can ve eşya çubuğu açık kalmalı");
					Toasts.configure(false, 4);
				});
			}
		} finally {
			context.runOnClient(mc -> {
				com.emre.basefinder.render.Toasts.clearDiscovery();
				Lang.force(Lang.MODE_TURKISH);
				mc.options.guiScale().set(scale);
				mc.resizeGui();
			});
			context.waitTicks(2);
		}
	}

	/** Ekran görüntüsü kaydı olmadan, gerçek sekme geçişlerindeki ardışık çizim aralıklarını kaydet. */
	private static void measureGlassMotion(ClientGameTestContext context) {
		List<Long> frames = new ArrayList<>();
		boolean[] recording = {true};
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(mc.gui.screen())
				.register((screen, graphics, x, y, delta) -> {
					if (recording[0]) frames.add(System.nanoTime());
				}));
		for (int tab : new int[] {3, 0, 1, 2}) {
			clickGui(context, screen -> screen.glassTabPoint(tab), LEFT_BUTTON);
			context.waitTicks(6);
		}
		context.runOnClient(mc -> {
			recording[0] = false;
			List<Long> gaps = new ArrayList<>();
			for (int i = 1; i < frames.size(); i++) gaps.add((frames.get(i) - frames.get(i - 1)) / 1_000_000);
			gaps.sort(null);
			checkGlass(!gaps.isEmpty(), "kare ölçümü");
			System.out.println("CAM_FRAME_MS samples=" + gaps.size() + " median=" + gaps.get(gaps.size() / 2)
					+ " p95=" + gaps.get((gaps.size() - 1) * 95 / 100) + " max=" + gaps.getLast());
		});
	}

	private static void testClickGui(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(ClickGuiScreen.class);
		context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).useGlass(false));
		context.waitTicks(2);
		context.takeScreenshot("6_clickgui");

		// Base Finder (1. kart): sağ tık ayarlarını açar; 3. ayar "Ender sandıkları"nı kapat
		clickGui(context, screen -> screen.cardPoint(0), RIGHT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("6a_clickgui_detail");
		clickGui(context, screen -> screen.settingPoint(2), LEFT_BUTTON);
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(null);
		context.waitTicks(SETTLE_TICKS * 2);
		context.takeScreenshot("6b_ender_chests_off");
		// GUI açık detay sayfasını hatırlar: aynı satır tekrar tıklanınca ayar geri açılır
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(ClickGuiScreen.class);
		context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).useGlass(false));
		context.waitTicks(2);
		clickGui(context, screen -> screen.settingPoint(2), LEFT_BUTTON);
		clickGui(context, ClickGuiScreen::backPoint, LEFT_BUTTON);
		context.waitTicks(2);

		// "Bulucu" sekmesi: Block ESP kartına (2. kart) sağ tık -> detay sayfası
		clickGui(context, screen -> screen.cardPoint(1), RIGHT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("7_clickgui_settings");

		// 3. ayar (Yön çizgileri) bir anahtar: gerçek tıklamayla değişmeli
		clickGui(context, screen -> screen.settingPoint(2), LEFT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("7a_clickgui_setting_toggled");

		// 2. ayar (Menzil) bir kaydırıcı: basılı tutup sola sürükle, bırak
		clickGui(context, screen -> screen.sliderPoint(1, 0.8), LEFT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("7a2_slider_clicked");
		context.getInput().holdMouse(LEFT_BUTTON);
		context.waitTick();
		context.getInput().moveCursor(-60, 0);
		context.waitTicks(2);
		context.getInput().releaseMouse(LEFT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("7a3_slider_dragged");
		clickGui(context, screen -> screen.settingPoint(2), LEFT_BUTTON);

		// 1. ayar (Bloklar): blok seçiciyi açar
		testBlockPicker(context);
		clickGui(context, ClickGuiScreen::backPoint, LEFT_BUTTON);

		// Arama: sadece adı eşleşen modül listelenmeli
		context.getInput().typeChars("free");
		context.waitTicks(2);
		context.takeScreenshot("7b_clickgui_search");

		// "Diğer" sekmesi: Oto Komut'un metnini yaz, modülü aç -> komut bir kez gitmeli, sonra kapat
		clickGui(context, screen -> screen.categoryPoint(Category.MISC.ordinal()), LEFT_BUTTON);
		context.waitTicks(2);
		clickGui(context, screen -> screen.cardPoint(0), RIGHT_BUTTON);
		context.waitTicks(2);
		clickGui(context, screen -> screen.settingPoint(0), LEFT_BUTTON);
		context.waitForScreen(TextInputScreen.class);
		context.waitTicks(2);
		// /me yetki gerektirmez ve sunucudan sohbet mesajı olarak geri döner: kaç kez gittiği sayılabilir
		AtomicInteger received = new AtomicInteger();
		context.runOnClient(mc -> {
			ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) -> countMarker(message, received));
			ClientReceiveMessageEvents.GAME.register((message, overlay) -> countMarker(message, received));
		});
		context.getInput().typeChars("/me " + AUTO_COMMAND_MARKER);
		context.waitTicks(2);
		context.takeScreenshot("7e_text_input");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitForScreen(ClickGuiScreen.class);
		context.waitTicks(2);
		// Detay sayfasındaki modül kartı: sol tık modülü açar
		clickGui(context, ClickGuiScreen::detailCardPoint, LEFT_BUTTON);
		context.waitTicks(SETTLE_TICKS);
		context.takeScreenshot("7f_autocommand_sent");
		if (received.get() != 1) {
			throw new AssertionError("Oto Komut tam bir kez gonderilmeliydi, " + received.get() + " kez geldi");
		}
		clickGui(context, ClickGuiScreen::detailCardPoint, LEFT_BUTTON);
		clickGui(context, ClickGuiScreen::backPoint, LEFT_BUTTON);

		// "Görüntü" sekmesi (2. kategori), 4. kart: Modül Listesi'ni aç
		clickGui(context, screen -> screen.categoryPoint(1), LEFT_BUTTON);
		context.waitTicks(2);
		clickGui(context, screen -> screen.cardPoint(3), LEFT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("8b_clickgui_render_tab");

		// Seçenek ayarı: Modül Listesi'nin ilk ayar satırı (Konum) sol tıkla sıradaki seçeneğe, sağ tıkla geri geçmeli
		clickGui(context, screen -> screen.cardPoint(3), RIGHT_BUTTON);
		context.waitTicks(2);
		clickGui(context, screen -> screen.settingPoint(0), LEFT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("8c_clickgui_choice_setting");
		String corner = context.computeOnClient(BaseFinderClientTest::readConfig).getProperty("modulelist.corner");
		if (!"2".equals(corner)) {
			throw new AssertionError("Konum ayari tiklaninca siradaki secenege (2) gecmeliydi, config'deki deger: " + corner);
		}
		clickGui(context, screen -> screen.settingPoint(0), RIGHT_BUTTON);
		context.waitTicks(2);
		corner = context.computeOnClient(BaseFinderClientTest::readConfig).getProperty("modulelist.corner");
		if (!"1".equals(corner)) {
			throw new AssertionError("Konum ayari sag tikla onceki secenege (1) donmeliydi, config'deki deger: " + corner);
		}
		clickGui(context, ClickGuiScreen::backPoint, LEFT_BUTTON);
		context.waitTicks(2);

		testGeneralPages(context);
	}

	/**
	 * Izgara görünümü, Temalar (seçilen tema config'e yazılmalı), Configler (yeni profil dosyası oluşmalı), Ayarlar ve
	 * oradan panel arayüzüne geçiş. Sonunda GUI kapalı kalır.
	 */
	private static void testGeneralPages(ClientGameTestContext context) {
		clickGui(context, screen -> screen.viewTogglePoint(true), LEFT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("8d_clickgui_grid");
		clickGui(context, screen -> screen.viewTogglePoint(false), LEFT_BUTTON);

		clickGui(context, screen -> screen.generalPoint(0), LEFT_BUTTON);
		context.waitTicks(2);
		clickGui(context, screen -> screen.themeCardPoint(4), LEFT_BUTTON);
		context.waitTicks(5);
		context.takeScreenshot("8e_themes");
		String preset = context.computeOnClient(BaseFinderClientTest::readConfig).getProperty("theme.preset");
		clickGui(context, screen -> screen.themeCardPoint(1), LEFT_BUTTON);
		context.waitTicks(2);
		String restored = context.computeOnClient(BaseFinderClientTest::readConfig).getProperty("theme.preset");
		if (!"4".equals(preset) || !"1".equals(restored)) {
			throw new AssertionError("Tema karti secimi config'e yazilmadi: " + preset + " / " + restored);
		}

		clickGui(context, screen -> screen.generalPoint(1), LEFT_BUTTON);
		context.waitTicks(2);
		clickGui(context, ClickGuiScreen::newProfilePoint, LEFT_BUTTON);
		context.waitForScreen(TextInputScreen.class);
		context.getInput().typeChars("deneme");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitForScreen(ClickGuiScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("8f_configs");
		boolean saved = context.computeOnClient(mc -> Files.exists(mc.gameDirectory.toPath().resolve("config/basefinder/profiles/deneme.properties")));
		if (!saved) {
			throw new AssertionError("Yeni profil dosyasi olusmadi");
		}

		clickGui(context, screen -> screen.generalPoint(3), LEFT_BUTTON);
		context.waitTicks(2);
		context.takeScreenshot("8g_settings");
		clickGui(context, ClickGuiScreen::panelSwitchPoint, LEFT_BUTTON);
		context.waitForScreen(PanelGuiScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("8h_panels");
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(null);
	}

	/**
	 * Block ESP'nin "Bloklar" satırı blok seçiciyi açmalı; aramayla bulunan ilk bloğa tıklamak onu listeye eklemeli,
	 * tekrar tıklamak çıkarmalı; Esc ClickGUI'ye geri dönmeli.
	 */
	private static void testBlockPicker(ClientGameTestContext context) {
		clickGui(context, screen -> screen.settingPoint(0), LEFT_BUTTON);
		context.waitForScreen(BlockPickerScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("7c_block_picker");

		context.getInput().typeChars("emerald");
		context.waitTicks(2);
		int before = selectedBlockCount(context);
		clickFirstPickerCell(context);
		context.waitTicks(2);
		context.takeScreenshot("7d_block_picker_selected");
		if (selectedBlockCount(context) != before + 1) {
			throw new AssertionError("Blok secicide tiklanan blok listeye eklenmedi");
		}
		clickFirstPickerCell(context);
		context.waitTicks(2);
		if (selectedBlockCount(context) != before) {
			throw new AssertionError("Blok secicide ikinci tiklama blogu listeden cikarmadi");
		}

		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(ClickGuiScreen.class);
		context.waitTicks(2);
	}

	private static void countMarker(Component message, AtomicInteger counter) {
		if (message.getString().contains(AUTO_COMMAND_MARKER)) {
			counter.incrementAndGet();
		}
	}

	private static int selectedBlockCount(ClientGameTestContext context) {
		return context.computeOnClient(mc -> {
			String raw = BaseFinderClientTest.readConfig(mc).getProperty("blockesp.blocks", "");
			return raw.isBlank() ? 0 : raw.split(",").length;
		});
	}

	private static Properties readConfig(Minecraft mc) {
		Properties properties = new Properties();
		try (Reader reader = Files.newBufferedReader(mc.gameDirectory.toPath().resolve("config/basefinder.properties"))) {
			properties.load(reader);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return properties;
	}

	private static void clickFirstPickerCell(ClientGameTestContext context) {
		int[] cell = context.computeOnClient(mc -> {
			BlockPickerScreen screen = (BlockPickerScreen) mc.gui.screen();
			return new int[] {screen.gridLeft() + 8, screen.gridTop() + 8};
		});
		clickAt(context, cell[0], cell[1], LEFT_BUTTON);
	}

	/**
	 * ClickGUI'de ekranın kendi yerleşim hesabının verdiği noktaya tıklar (kart, ayar satırı, kaydırıcı...).
	 * Piksel sabitlerine bağlı kalmaz: arayüzün düzeni değişse de test aynı öğeye tıklar.
	 */
	static void clickGui(ClientGameTestContext context, Function<ClickGuiScreen, int[]> point, int button) {
		int[] target = context.computeOnClient(mc -> point.apply((ClickGuiScreen) mc.gui.screen()));
		clickAt(context, target[0], target[1], button);
	}

	/**
	 * Verilen GUI koordinatına gerçek fare girdisiyle tıklar
	 * (imleci taşı + tuşa bas): oyunun kendi fare işleme yolundan geçer.
	 */
	private static void clickAt(ClientGameTestContext context, int guiX, int guiY, int button) {
		double[] pixel = context.computeOnClient(mc -> {
			double scaleX = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
			double scaleY = (double) mc.getWindow().getScreenHeight() / mc.getWindow().getGuiScaledHeight();
			return new double[] {(guiX + 0.5) * scaleX, (guiY + 0.5) * scaleY};
		});
		context.getInput().setCursorPos(pixel[0], pixel[1]);
		context.waitTick();
		context.getInput().pressMouse(button);
		context.waitTick();
	}

	private static void buildScene(TestServerContext server) {
		String atPlayer = "execute as @a at @s run ";
		server.runCommand("time set midnight");
		// Güneye (+Z) ve hafif aşağı bak
		server.runCommand(atPlayer + "tp @s ~ ~ ~ 0 15");

		// Duvarın arkasında sandıklar + shulker: ESP duvarın içinden görünmeli
		server.runCommand(atPlayer + "fill ~-3 ~ ~5 ~3 ~3 ~5 stone");
		server.runCommand(atPlayer + "fill ~-2 ~ ~8 ~2 ~ ~8 chest");
		server.runCommand(atPlayer + "setblock ~ ~1 ~8 purple_shulker_box");
		server.runCommand(atPlayer + "setblock ~3 ~1 ~8 ender_chest");
		// Her blok tipi kendi renginde çizilmeli: tuzaklı sandık, fıçı, piston, dropper, dispenser
		server.runCommand(atPlayer + "setblock ~4 ~ ~8 trapped_chest");
		server.runCommand(atPlayer + "setblock ~-4 ~1 ~8 barrel");
		server.runCommand(atPlayer + "setblock ~-5 ~ ~6 piston");
		server.runCommand(atPlayer + "setblock ~-4 ~ ~6 dropper");
		server.runCommand(atPlayer + "setblock ~-3 ~ ~6 dispenser");
		server.runCommand(atPlayer + "setblock ~6 ~ ~6 spawner");
		server.runCommand(atPlayer + "setblock ~-6 ~ ~6 hopper");
		server.runCommand(atPlayer + "setblock ~-6 ~1 ~6 observer");

		// Uzakta ikinci bir depo ve bir tarla (ayrı chunk'lar)
		server.runCommand(atPlayer + "fill ~30 ~ ~40 ~32 ~ ~42 barrel");
		server.runCommand(atPlayer + "fill ~-30 ~-1 ~30 ~-25 ~-1 ~35 farmland");
		server.runCommand(atPlayer + "fill ~-30 ~ ~30 ~-25 ~ ~35 wheat");

		// Canlı ESP ve Item ESP: duvarın önünde hayvan + düşman + zombi köylü + eşya, duvarın arkasında köylü
		server.runCommand("difficulty normal");
		server.runCommand(atPlayer + "summon cow ~-2 ~ ~3 {NoAI:1b}");
		server.runCommand(atPlayer + "summon zombie ~2 ~ ~3 {NoAI:1b,PersistenceRequired:1b}");
		server.runCommand(atPlayer + "summon villager ~-4 ~ ~8 {NoAI:1b}");
		server.runCommand(atPlayer + "summon zombie_villager ~4 ~ ~3 {NoAI:1b,PersistenceRequired:1b}");
		server.runCommand(atPlayer + "summon item ~ ~ ~3 {Item:{id:\"minecraft:diamond\",count:3}}");
		server.runCommand(atPlayer + "summon item ~1 ~ ~7 {Item:{id:\"minecraft:nether_star\",count:1}}");

		// Puanlama: base'e büyü masası (değerli blok), tezgah ve yatak ekle -> puanı artmalı
		server.runCommand(atPlayer + "setblock ~1 ~ ~10 enchanting_table");
		server.runCommand(atPlayer + "setblock ~2 ~ ~10 crafting_table");
		server.runCommand(atPlayer + "setblock ~-1 ~ ~10 red_bed");
		// Köy taklidi (sandıklar + çan): varsayılan ayarda listede görünmemeli
		server.runCommand(atPlayer + "fill ~40 ~ ~-10 ~43 ~ ~-10 chest");
		server.runCommand(atPlayer + "setblock ~40 ~ ~-12 bell");

		// Block ESP ve X-Ray için yerin altına cevher
		server.runCommand(atPlayer + "fill ~-2 ~-3 ~3 ~2 ~-3 ~4 diamond_ore");
	}

	/**
	 * Oto Kristal, gerçek sunucuya karşı:
	 * 1) CrystalDamage tahmini, sunucudaki gerçek kristal patlamasının can kaybıyla karşılaştırılır (zırhsız ve
	 *    Patlama Koruması IV elmas göğüslükle).
	 * 2) Modül açılır; hedef yalnızca istemcide var olan bir oyuncu (tek oyunculuda başka oyuncu yok). Oyuncu ile
	 *    taban arasında obsidyen duvar var, yani kendi hasarı 0. Modül kristali koymalı, kırmalı ve tekrar koymalı:
	 *    envanterden en az 2 kristal eksilmesi koy-kır-koy döngüsünün sunucuda gerçekten işlediğini gösterir.
	 */
	private static void testAutoCrystal(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		server.runCommand("difficulty normal");
		server.runCommand("gamerule natural_health_regeneration false");
		// Patlamaya dayanıklı zemin: kraterler oyuncuyu düşürüp ölçümü bozmasın; tek kristal tabanı ayrıca konur
		server.runCommand("fill -6 -61 -8 14 -61 8 reinforced_deepslate");
		server.runCommand("fill -6 -60 -8 14 -50 8 air");
		server.runCommand("kill @e[type=!player]");
		server.runCommand("tp @a 0.5 -60 0.5 0 0");
		context.waitTicks(10);

		// Üç durum: zırhsız, zırhlı, zırhlı ve duvar arkasında (görüş 0: sunucu yine de +1 taban hasarı verir)
		for (int scenario = 0; scenario < 3; scenario++) {
			boolean armored = scenario > 0;
			server.runCommand(armored
					? "item replace entity @a armor.chest with diamond_chestplate[enchantments={blast_protection:4}]"
					: "item replace entity @a armor.chest with air");
			server.runCommand(scenario == 2 ? "fill 5 -60 -3 5 -56 3 obsidian" : "fill 5 -60 -3 5 -56 3 air");
			server.runCommand("effect give @a instant_health 1 3 true");
			// Hasar sonrası dokunulmazlık (10 tick) geçsin, can ve zırh istemciye ulaşsın
			context.waitTicks(25);
			Vec3 center = new Vec3(9.5, -60.0, 0.5);
			float[] before = context.computeOnClient(mc -> new float[] {
					mc.player.getHealth(), CrystalDamage.damage(mc.level, mc.player, center)});
			server.runCommand("summon end_crystal 9.5 -60 0.5");
			context.waitTicks(2);
			server.runCommand("damage @e[type=end_crystal,limit=1] 1");
			context.waitTicks(5);
			float after = context.computeOnClient(mc -> mc.player.getHealth());
			float actual = before[0] - after;
			if (before[0] < 20.0F || Math.abs(actual - before[1]) > 0.5F) {
				throw new AssertionError(String.format("Kristal hasari tahmini tutmadi (durum %d): can %.2f, tahmin %.2f, gercek %.2f",
						scenario, before[0], before[1], actual));
			}
			BaseFinderClient.LOGGER.info("Oto Kristal hasar testi (durum {}): tahmin {} gercek {}", scenario, before[1], actual);
		}

		// Modül döngüsü: oyuncu (1.2, -60) -> obsidyen duvar x=2 -> taban (4, -61, 0) -> hedef (5.5, -60, 0.5)
		server.runCommand("fill 5 -60 -3 5 -56 3 air");
		server.runCommand("fill 2 -60 -3 2 -57 3 obsidian");
		server.runCommand("setblock 4 -61 0 obsidian");
		server.runCommand("effect give @a instant_health 1 3 true");
		server.runCommand("clear @a end_crystal");
		server.runCommand("item replace entity @a hotbar.0 with end_crystal 16");
		server.runCommand("item replace entity @a hotbar.1 with diamond_sword");
		server.runCommand("tp @a 1.2 -60 0.5 -90 0");
		context.waitTicks(20);

		AutoCrystalModule module = (AutoCrystalModule) ModuleManager.instance().all().stream()
				.filter(m -> m.id().equals("autocrystal")).findFirst().orElseThrow();
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
		int[] state = runAutoCrystal(context, server, module, true);
		int used = 16 - state[0];
		if (used < 2) {
			throw new AssertionError("Oto Kristal koy-kir-koy dongusu islemedi: kullanilan kristal " + used);
		}
		// Duvar arkasında da her patlama ~0.5 hasar verir (taban hasarı); modül kendi hasarını ayarın altında tutmalı
		if (state[1] < 20 - 8) {
			throw new AssertionError("Kendi hasari en fazla 8 olmaliydi, can: " + state[1]);
		}
		if (state[2] != 0) {
			throw new AssertionError("Kristal yuvasina gecilmeliydi, secili yuva: " + state[2]);
		}
		assertSelectedSlot(state, 1, "hotbar");
		BaseFinderClient.LOGGER.info("Oto Kristal dongu testi: {} kristal kullanildi, can {}", used, state[1]);

		testCrystalInventory(context, server, module);
		testCrystalMacro(context, server);

		server.runCommand("clear @a end_crystal");
		server.runCommand("item replace entity @a armor.chest with air");
		server.runCommand("gamerule natural_health_regeneration true");
		server.runCommand("gamemode creative @a");
	}


	/**
	 * Oto Kristal'i istemcide var olan bir hedefe karşı 60 tick çalıştırır, sonra kapatır.
	 *
	 * @return {istemcideki kristal sayısı, can, çalışırken seçili yuva, sol eldeki kristal, kapatınca istemcide seçili
	 *     yuva, kapatınca sunucuda seçili yuva, sol el totem mi (1/0)}
	 */
	private static int[] runAutoCrystal(ClientGameTestContext context, TestServerContext server, AutoCrystalModule module, boolean screenshot) {
		context.runOnClient(mc -> {
			RemotePlayer target = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "KristalHedef"));
			// 26.3'te istemcide yaratılan varlığa kimlik verilmez; sunucu kimlikleri pozitif, çakışmasın diye negatif
			target.setId(-4242);
			target.setPos(5.5, -60.0, 0.5);
			mc.level.addEntity(target);
			module.setEnabled(true);
		});
		context.waitTicks(60);
		int[] running = context.computeOnClient(mc -> new int[] {
				count(mc.player.getInventory(), Items.END_CRYSTAL), Math.round(mc.player.getHealth()), mc.player.getInventory().getSelectedSlot(),
				mc.player.getOffhandItem().is(Items.END_CRYSTAL) ? mc.player.getOffhandItem().getCount() : 0});
		if (screenshot) {
			context.takeScreenshot("autocrystal");
		}
		context.runOnClient(mc -> {
			module.setEnabled(false);
			mc.level.removeEntity(-4242, Entity.RemovalReason.DISCARDED);
		});
		// Seçili yuva MultiPlayerGameMode.tick'te sunucuya gider; patlamalar da bitsin
		context.waitTicks(5);
		int clientSlot = context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
		int serverSlot = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getInventory().getSelectedSlot());
		int totem = context.computeOnClient(mc -> mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) ? 1 : 0);
		server.runCommand("kill @e[type=end_crystal]");
		server.runCommand("effect give @a instant_health 1 3 true");
		context.waitTicks(10);
		return new int[] {running[0], running[1], running[2], running[3], clientSlot, serverSlot, totem};
	}

	/** Modül kapandıktan sonra hem istemcide hem sunucuda oyuncunun kendi yuvası seçili olmalı. */
	private static void assertSelectedSlot(int[] state, int expected, String scenario) {
		if (state[4] != expected || state[5] != expected) {
			throw new AssertionError(String.format("Oto Kristal (%s): kapatinca yuva %d olmaliydi, istemci %d sunucu %d",
					scenario, expected, state[4], state[5]));
		}
	}

	/**
	 * Pro PvP, gerçek sunucuya karşı; tuş atanmadığı için modül açık kalır (basılı tutma denenmez). Hedef yalnızca
	 * istemcide duran bir oyuncu (sunucu onu bilmez); koyma, kırma ve yeme sunucuda gerçekten olur.
	 * 1) Totem: sol el boş, totem envanterde: sol ele gelmeli.
	 * 2) Obsidyen + kristal: zeminde taban yok; hedefin yanına obsidyen konmalı, üstüne kristal konup kırılmalı.
	 * 3) Kılıç: kristal kapalı, hedef yakında, elde kılıç: vurulmalı.
	 * 4) Elma: hedef yok, emicilik yok: altın elma yenmeli (envanterden eksilmeli).
	 */
	private static void testProPvp(ClientGameTestContext context, TestServerContext server) {
		Module module = find("propvp");
		context.runOnClient(mc -> {
			find("autototem").setEnabled(false);
			find("pvp").setEnabled(false);
			find("predictdoublehand").setEnabled(false);
		});
		setSetting(module, "doublehand", "false");
		setSetting(module, "pearl", "false");
		setSetting(module, "gapple", "false");
		setSetting(module, "sword", "false");
		setSetting(module, "crystal", "false");
		String atPlayer = "execute as @a at @s run ";
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("effect give @a resistance 600 4 true");
		server.runCommand("effect give @a saturation 600 1 true");
		// Patlamalar oyuncuyu itmesin: itilen oyuncu kristal menzilinden çıkıyor, kombo yarıda kalıyordu
		server.runCommand("execute as @a run attribute @s minecraft:explosion_knockback_resistance base set 1");
		server.runCommand(atPlayer + "tp @s ~ ~ ~ 0 30");
		server.runCommand("item replace entity @a weapon.offhand with air");
		server.runCommand("item replace entity @a inventory.3 with totem_of_undying");
		server.runCommand("item replace entity @a inventory.4 with totem_of_undying");
		context.waitTicks(SETTLE_TICKS);

		// 1) Totem
		context.runOnClient(mc -> module.setEnabled(true));
		context.waitTicks(10);
		boolean totem = context.computeOnClient(mc -> mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING));
		context.runOnClient(mc -> module.setEnabled(false));
		if (!totem) {
			throw new AssertionError("Pro PvP: totem sol ele gelmeliydi");
		}

		// 2) Obsidyen + kristal
		setSetting(module, "crystal", "true");
		setSetting(module, "obsidian", "true");
		setSetting(module, "mindamage", "4");
		server.runCommand("item replace entity @a hotbar.0 with diamond_sword");
		server.runCommand("item replace entity @a hotbar.1 with obsidian 16");
		server.runCommand("item replace entity @a hotbar.2 with end_crystal 16");
		context.waitTicks(SETTLE_TICKS);
		double[] origin = context.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()});
		context.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(0);
			RemotePlayer target = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "ProHedef"));
			target.setId(-4343);
			target.setPos(origin[0], origin[1], origin[2] + 3.0);
			mc.level.addEntity(target);
			module.setEnabled(true);
		});
		context.waitTicks(80);
		int[] crystalState = context.computeOnClient(mc -> new int[] {count(mc.player.getInventory(), Items.OBSIDIAN),
				count(mc.player.getInventory(), Items.END_CRYSTAL)});
		int[] crystalStats = context.computeOnClient(mc -> com.emre.basefinder.modules.pvp.ProPvpModule.stats());
		context.takeScreenshot("propvp_crystal");
		context.runOnClient(mc -> module.setEnabled(false));
		int slotAfter = context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
		server.runCommand("kill @e[type=end_crystal]");
		BaseFinderClient.LOGGER.info("Pro PvP kristal: obsidyen {}, kristal {}, istatistik {}", crystalState[0], crystalState[1],
				java.util.Arrays.toString(crystalStats));
		if (crystalState[0] >= 16 || crystalStats[1] < 1) {
			throw new AssertionError("Pro PvP: hedefin yanına obsidyen konmaliydi, kalan " + crystalState[0]);
		}
		if (16 - crystalState[1] < 2 || crystalStats[5] < 2) {
			throw new AssertionError("Pro PvP: kristal dongusu islemedi, harcanan " + (16 - crystalState[1]) + ", kirma " + crystalStats[5]);
		}
		if (slotAfter != 0) {
			throw new AssertionError("Pro PvP: kapatinca kilic yuvasina (0) donmeliydi, secili " + slotAfter);
		}

		// 3) Kılıç
		setSetting(module, "crystal", "false");
		setSetting(module, "sword", "true");
		context.runOnClient(mc -> {
			Entity target = mc.level.getEntity(-4343);
			target.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ() + 2.0);
			mc.player.getInventory().setSelectedSlot(2);
			module.setEnabled(true);
		});
		context.waitTicks(60);
		int[] swordStats = context.computeOnClient(mc -> com.emre.basefinder.modules.pvp.ProPvpModule.stats());
		context.runOnClient(mc -> module.setEnabled(false));
		if (swordStats[2] < 2) {
			throw new AssertionError("Pro PvP: kiliça gecip en az 2 kez vurmaliydi, vurus " + swordStats[2]);
		}

		// 3b) Kombo: kılıç (zıplayıp) + 2 kristal. Hedef yalnızca istemcide: hasar paketi gelmez, 2. kristal yedek süreyle
		// (en az 12 tick sonra) patlamalı; hemen ardından patlarsa d-tap zamanlaması bozuk demektir
		setSetting(module, "crystal", "true");
		server.runCommand("kill @e[type=end_crystal]");
		// Önceki senaryonun patlamaları oyuncuyu itmiş olabilir: başlangıç noktasına dön
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f 0 30", origin[0], origin[1], origin[2]));
		server.runCommand("item replace entity @a hotbar.1 with obsidian 16");
		server.runCommand("item replace entity @a hotbar.2 with end_crystal 16");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> {
			Entity target = mc.level.getEntity(-4343);
			target.setPos(mc.player.getX() + 0.5, mc.player.getY(), mc.player.getZ() + 2.5);
			mc.player.getInventory().setSelectedSlot(2);
			module.setEnabled(true);
		});
		context.waitTicks(100);
		int[] comboStats = context.computeOnClient(mc -> com.emre.basefinder.modules.pvp.ProPvpModule.stats());
		int comboGap = context.computeOnClient(mc -> com.emre.basefinder.modules.pvp.ProPvpModule.lastComboGap());
		context.takeScreenshot("propvp_combo");
		context.runOnClient(mc -> {
			module.setEnabled(false);
			mc.level.removeEntity(-4343, Entity.RemovalReason.DISCARDED);
		});
		server.runCommand("kill @e[type=end_crystal]");
		setSetting(module, "crystal", "false");
		BaseFinderClient.LOGGER.info("Pro PvP kombo: istatistik {}, kristal arasi {} tick", java.util.Arrays.toString(comboStats), comboGap);
		if (comboStats[6] < 1 || comboStats[2] < 1 || comboStats[5] < 2) {
			throw new AssertionError("Pro PvP: kombo (kilic + 2 kristal) tamamlanmaliydi: " + java.util.Arrays.toString(comboStats));
		}
		if (comboGap < 12) {
			throw new AssertionError("Pro PvP: 2. kristal hasarsizlik bitmeden patladi, ara " + comboGap + " tick");
		}

		// 4) Altın elma
		setSetting(module, "sword", "false");
		setSetting(module, "gapple", "true");
		server.runCommand("effect clear @a absorption");
		server.runCommand("item replace entity @a hotbar.4 with golden_apple 3");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> module.setEnabled(true));
		context.waitTicks(60);
		int apples = context.computeOnClient(mc -> count(mc.player.getInventory(), Items.GOLDEN_APPLE));
		boolean absorption = context.computeOnClient(mc -> mc.player.hasEffect(net.minecraft.world.effect.MobEffects.ABSORPTION));
		boolean useDown = context.computeOnClient(mc -> mc.options.keyUse.isDown());
		context.runOnClient(mc -> module.setEnabled(false));
		server.runCommand("clear @a");
		server.runCommand("execute as @a run attribute @s minecraft:explosion_knockback_resistance base reset");
		server.runCommand("effect clear @a");
		server.runCommand("gamemode creative @a");
		setSetting(module, "gapple", "true");
		setSetting(module, "crystal", "true");
		setSetting(module, "pearl", "true");
		setSetting(module, "doublehand", "true");
		setSetting(module, "mindamage", "6");
		if (apples != 2 || !absorption) {
			throw new AssertionError("Pro PvP: tek altin elma yenmeliydi, kalan " + apples + ", emicilik " + absorption);
		}
		if (useDown) {
			throw new AssertionError("Pro PvP: yedikten sonra sag tik birakilmaliydi");
		}
		BaseFinderClient.LOGGER.info("Pro PvP testi gecti: totem, obsidyen+kristal {}, kilic {}, elma", crystalStats[5], swordStats[2]);
	}

	private static void setSetting(Module module, String id, String value) {
		module.settings().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow().deserialize(value);
	}

	/**
	 * PvP: totem sol ele geçer; kılıç, nişangah yönündeki düşman moba vurur (oyuncu varsayılan, testte moblar da açık).
	 */
	/**
	 * KryptonPlus karşılığı olarak eklenen modüller: her biri gerçek bir durum kurulup sonucuna bakılarak denenir.
	 * Düz dünyada zemin Y -61'dir; oyuncu Y -60'ta durur.
	 */
	/** F3 Radar: konan 2 sandık, 1 shulker ve 1 spawner sayılmalı; en yakın spawner doğru konumda olmalı. */
	private static void testF3Radar(ClientGameTestContext context, TestServerContext server, BlockPos base) {
		List<BlockPos> chestsAt = List.of(base.offset(20, 0, 20), base.offset(22, 0, 20));
		BlockPos shulker = base.offset(20, 0, 24);
		BlockPos spawner = base.offset(24, 0, 24);
		// Tam testte önceki sahnelerden kalan sandık ve spawner'lar da sayılır: yalnız eklenenlerin farkına bakılır
		context.runOnClient(mc -> find("f3radar").setEnabled(true));
		context.waitTicks(15);
		Map<F3RadarModule.Kind, F3RadarModule.Summary> before = Map.copyOf(context.computeOnClient(mc -> F3RadarModule.summaries()));
		context.runOnClient(mc -> find("f3radar").setEnabled(false));
		for (BlockPos chest : chestsAt) {
			server.runCommand("setblock " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " chest");
		}
		server.runCommand("setblock " + shulker.getX() + " " + shulker.getY() + " " + shulker.getZ() + " shulker_box");
		server.runCommand("setblock " + spawner.getX() + " " + spawner.getY() + " " + spawner.getZ() + " spawner");
		context.waitTicks(5);
		context.runOnClient(mc -> find("f3radar").setEnabled(true));
		context.waitTicks(15);
		Map<F3RadarModule.Kind, F3RadarModule.Summary> radar = context.computeOnClient(mc -> F3RadarModule.summaries());
		context.takeScreenshot("f3radar");
		context.runOnClient(mc -> find("f3radar").setEnabled(false));
		for (BlockPos pos : List.of(chestsAt.get(0), chestsAt.get(1), shulker, spawner)) {
			server.runCommand("setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " air");
		}
		System.out.println("[krypton] f3radar " + radar + " (once " + before + ")");
		if (radarAdded(before, radar, F3RadarModule.Kind.CHEST) != 2 || radarAdded(before, radar, F3RadarModule.Kind.SHULKER) != 1
				|| radarAdded(before, radar, F3RadarModule.Kind.SPAWNER) != 1
				|| (radarAdded(Map.of(), before, F3RadarModule.Kind.SPAWNER) == 0 && !spawner.equals(radar.get(F3RadarModule.Kind.SPAWNER).nearest()))) {
			throw new AssertionError("F3 Radar yanlis saydi: once " + before + ", sonra " + radar);
		}
	}

	private static int radarAdded(Map<F3RadarModule.Kind, F3RadarModule.Summary> before,
			Map<F3RadarModule.Kind, F3RadarModule.Summary> after, F3RadarModule.Kind kind) {
		return (after.containsKey(kind) ? after.get(kind).count() : 0) - (before.containsKey(kind) ? before.get(kind).count() : 0);
	}

	/** Canlı Sayacı: 4 inek ve 1 köylü sayılmalı; uyarı eşiği 3 iken inek kalabalığı bildirilmeli. */
	/**
	 * Admin Uyarısı: rütbe yazısı eşleşmesi (kelime başı, renk kodları atılır) ve tek oyunculu dünyada yanlış uyarı
	 * vermeden çalışması (oyuncunun kendisi sayılmaz).
	 */
	private static void testNaturalChunks(ClientGameTestContext context, TestServerContext server) {
		com.emre.basefinder.modules.NaturalChunksModule module = (com.emre.basefinder.modules.NaturalChunksModule) find("naturalchunks");
		context.runOnClient(mc -> {
			// Vanilla'da Y 0 altı gerçek: derin kontrol açıkken maskeli chunk ayırt edilebilir
			setSetting(module, "deepcheckv2", "true");
			// Vanilla yer altını gizlemez; görülme şartı yalnız DonutSMP gibi sunucular için
			setSetting(module, "minrevealed", "0");
			module.setEnabled(true);
		});
		for (int i = 0; i < 1200 && !context.computeOnClient(mc -> module.idle()); i += 20) {
			context.waitTicks(20);
		}
		java.util.Map<com.emre.basefinder.modules.NaturalChunksModule.Verdict, Integer> counts = context.computeOnClient(mc -> module.counts());
		System.out.println("[dogal-chunk] dogal arazi: " + counts + " ms: bloklar en uzun " + com.emre.basefinder.scan.NaturalChunkAnalyzer.PROFILE[0] / 1e6 + " ort " + com.emre.basefinder.scan.NaturalChunkAnalyzer.PROFILE[1] / 1e6 / com.emre.basefinder.scan.NaturalChunkAnalyzer.PROFILE_COUNT[0] + ", inis en uzun " + com.emre.basefinder.scan.NaturalChunkAnalyzer.PROFILE[2] / 1e6 + " ort " + com.emre.basefinder.scan.NaturalChunkAnalyzer.PROFILE[3] / 1e6 / com.emre.basefinder.scan.NaturalChunkAnalyzer.PROFILE_COUNT[0]);
		context.runOnClient(mc -> {
			for (long key : module.loadedKeys()) {
				com.emre.basefinder.modules.NaturalChunksModule.Verdict verdict = module.verdict(key);
				if (verdict != null && verdict != com.emre.basefinder.modules.NaturalChunksModule.Verdict.NATURAL) {
					System.out.println("[dogal-chunk] " + verdict + " " + net.minecraft.world.level.ChunkPos.getX(key) + " "
							+ net.minecraft.world.level.ChunkPos.getZ(key) + ": " + module.result(key));
				}
			}
		});
		int natural = counts.getOrDefault(com.emre.basefinder.modules.NaturalChunksModule.Verdict.NATURAL, 0);
		int touched = counts.getOrDefault(com.emre.basefinder.modules.NaturalChunksModule.Verdict.TOUCHED, 0);
		int suspect = counts.getOrDefault(com.emre.basefinder.modules.NaturalChunksModule.Verdict.SUSPECT, 0);
		check(natural > 0 && (double) touched / (natural + touched + suspect) <= 0.05,
				"Dogal arazide cok fazla degismis chunk: " + counts);

		// Oyuncu izi: 3 chunk doğuda tahta platform + sandık, 3 chunk batıda çimeni kazılmış 4x4 toprak
		int[] base = context.computeOnClient(mc -> new int[] {mc.player.chunkPosition().x(), mc.player.chunkPosition().z()});
		int bx = (base[0] + 3) * 16 + 6;
		int bz = base[1] * 16 + 6;
		int by = server.computeOnServer(s -> s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, bx, bz)) + 3;
		server.runCommand("fill " + bx + " " + by + " " + bz + " " + (bx + 3) + " " + by + " " + (bz + 3) + " oak_planks");
		server.runCommand("setblock " + (bx + 1) + " " + (by + 1) + " " + (bz + 1) + " chest");
		int dx = (base[0] - 3) * 16 + 6;
		int dz = base[1] * 16 + 6;
		int dy = server.computeOnServer(s -> s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dx, dz)) - 1;
		server.runCommand("fill " + (dx - 1) + " " + (dy + 1) + " " + (dz - 1) + " " + (dx + 4) + " " + (dy + 8) + " " + (dz + 4) + " air");
		server.runCommand("fill " + (dx - 1) + " " + dy + " " + (dz - 1) + " " + (dx + 4) + " " + dy + " " + (dz + 4) + " grass_block");
		server.runCommand("fill " + dx + " " + dy + " " + dz + " " + (dx + 3) + " " + dy + " " + (dz + 3) + " dirt");
		// Aşağı kazı: 3 chunk güneyde yüzeyden inen 1x2 kuyu, 3 chunk kuzeyde 2 blok yüksek merdiven
		int sx = base[0] * 16 + 7;
		int sz = (base[1] + 3) * 16 + 7;
		int sy = server.computeOnServer(s -> s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz));
		server.runCommand("fill " + (sx - 2) + " " + (sy - 18) + " " + (sz - 2) + " " + (sx + 3) + " " + sy + " " + (sz + 2) + " stone");
		server.runCommand("fill " + sx + " " + (sy - 14) + " " + sz + " " + (sx + 1) + " " + (sy + 2) + " " + sz + " air");
		int tx = base[0] * 16 + 2;
		int tz = (base[1] - 3) * 16 + 7;
		int ty = server.computeOnServer(s -> s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz));
		server.runCommand("fill " + (tx - 2) + " " + (ty - 18) + " " + (tz - 2) + " " + (tx + 13) + " " + ty + " " + (tz + 2) + " stone");
		for (int i = 0; i < 12; i++) {
			server.runCommand("fill " + (tx + i) + " " + (ty - i - 1) + " " + tz + " " + (tx + i) + " " + (ty - i + 2) + " " + tz + " air");
		}
		// Maskelenmiş chunk: 3 chunk güneybatıda yer altı tamamen dolu (DonutSMP'nin uzak chunk'ları gibi)
		int mx = (base[0] - 3) * 16;
		int mz = (base[1] + 3) * 16;
		int mTop = server.computeOnServer(s -> {
			int min = Integer.MAX_VALUE;
			for (int x = 0; x < 16; x++) {
				for (int z = 0; z < 16; z++) {
					min = Math.min(min, s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, mx + x, mz + z));
				}
			}
			return min;
		});
		server.runCommand("fill " + mx + " -63 " + mz + " " + (mx + 15) + " -1 " + (mz + 15) + " deepslate");
		for (int y = 0; y < mTop - 5; y += 64) {
			server.runCommand("fill " + mx + " " + y + " " + mz + " " + (mx + 15) + " " + Math.min(mTop - 5, y + 63) + " " + (mz + 15) + " stone");
		}
		context.waitTicks(60);
		long builtKey = net.minecraft.world.level.ChunkPos.pack(base[0] + 3, base[1]);
		long dugKey = net.minecraft.world.level.ChunkPos.pack(base[0] - 3, base[1]);
		com.emre.basefinder.modules.NaturalChunksModule.Verdict built = context.computeOnClient(mc -> module.verdict(builtKey));
		com.emre.basefinder.modules.NaturalChunksModule.Verdict dug = context.computeOnClient(mc -> module.verdict(dugKey));
		Object dugResult = context.computeOnClient(mc -> module.result(dugKey));
		long shaftKey = net.minecraft.world.level.ChunkPos.pack(base[0], base[1] + 3);
		// Görülen yer altı: sunucunun blok güncellemesiyle açtığı hücreler chunk başına sayılır
		int rx = (base[0] + 3) * 16 + 2;
		int rz = (base[1] - 3) * 16 + 2;
		server.runCommand("fill " + rx + " 20 " + rz + " " + (rx + 9) + " 22 " + (rz + 9) + " stone");
		context.waitTicks(10);
		server.runCommand("fill " + rx + " 20 " + rz + " " + (rx + 9) + " 21 " + (rz + 9) + " air");
		context.waitTicks(20);
		int seen = context.computeOnClient(mc -> module.revealed(net.minecraft.world.level.ChunkPos.pack(base[0] + 3, base[1] - 3)));
		check(seen >= 150, "Acilan yer alti hucreleri sayilmadi: " + seen);
		long stairKey = net.minecraft.world.level.ChunkPos.pack(base[0], base[1] - 3);
		Object shaft = context.computeOnClient(mc -> module.verdict(shaftKey) + " " + module.result(shaftKey));
		Object stair = context.computeOnClient(mc -> module.verdict(stairKey) + " " + module.result(stairKey));
		long maskedKey = net.minecraft.world.level.ChunkPos.pack(base[0] - 3, base[1] + 3);
		Object masked = context.computeOnClient(mc -> module.verdict(maskedKey) + " " + module.result(maskedKey));
		System.out.println("[dogal-chunk] maskeli: " + masked);
		System.out.println("[dogal-chunk] kuyu: " + shaft + " merdiven: " + stair);
		context.runOnClient(mc -> module.setEnabled(false));
		check(built == com.emre.basefinder.modules.NaturalChunksModule.Verdict.TOUCHED, "Tahta + sandik chunk'i degismis sayilmadi: " + built);
		check(dug == com.emre.basefinder.modules.NaturalChunksModule.Verdict.TOUCHED, "Cimeni kazilmis chunk degismis sayilmadi: " + dug + " " + dugResult);
		check(!masked.toString().startsWith("NATURAL"), "Yer alti dolu (maskeli) chunk yesil sayildi: " + masked);
		check(shaft.toString().startsWith("TOUCHED"), "Yuzeyden inen kuyu bulunmadi: " + shaft);
		check(stair.toString().startsWith("TOUCHED"), "Asagi inen merdiven bulunmadi: " + stair);
		BaseFinderClient.LOGGER.info("Dogal Chunk testi gecti: {}", counts);

		// Render Ölçümü: vanilla sunucu yer altını maskelemez; DonutSMP sonuçlarıyla karşılaştırmak için taban çizgisi
		com.emre.basefinder.modules.RenderProbeModule probe = (com.emre.basefinder.modules.RenderProbeModule) find("renderprobe");
		context.runOnClient(mc -> probe.setEnabled(true));
		for (int i = 0; i < 1200 && !context.computeOnClient(mc -> probe.idle()); i += 20) {
			context.waitTicks(20);
		}
		List<String> summary = context.computeOnClient(mc -> probe.summary());
		context.runOnClient(mc -> probe.setEnabled(false));
		System.out.println("[render-olcum] vanilla: " + summary);
		check(!summary.isEmpty() && !summary.get(0).contains("hava %0.00 /"), "Render Olcumu vanilla yer altinda hava bulamadi: " + summary);
	}

	private static void testStaffWatch(ClientGameTestContext context) {
		java.util.Set<String> words = com.emre.basefinder.modules.StaffWatchModule.split("admin, Mod ,helper");
		check(com.emre.basefinder.modules.StaffWatchModule.isStaffText("00a7c[ADMIN] ", words), "ADMIN oneki yetkili sayilmadi");
		check(com.emre.basefinder.modules.StaffWatchModule.isStaffText("Moderat00f6r", words), "Moderator yetkili sayilmadi");
		check(!com.emre.basefinder.modules.StaffWatchModule.isStaffText("[VIP] Ammo", words), "Ammo yanlislikla yetkili sayildi");
		check(!com.emre.basefinder.modules.StaffWatchModule.isStaffText("", words), "Bos onek yetkili sayildi");
		context.runOnClient(mc -> find("staffwatch").setEnabled(true));
		context.waitTicks(45);
		String alert = context.computeOnClient(mc -> com.emre.basefinder.modules.StaffWatchModule.lastAlert());
		context.runOnClient(mc -> find("staffwatch").setEnabled(false));
		check(alert.isEmpty(), "Tek oyunculu dunyada yanlis uyari: " + alert);
	}

	private static void testStreamerMode(ClientGameTestContext context, TestServerContext server, BlockPos base) {
		String name = context.computeOnClient(mc -> mc.getUser().getName());
		context.runOnClient(mc -> {
			setSetting(find("streamer"), "alias", "Gizli");
			find("streamer").setEnabled(true);
		});
		String[][] cases = {
				// girdi, beklenen
				{"[Base Finder] Base -129515 -49 130166", "[Base Finder] Base ******* -49 ******"},
				{"§e180538 -19 -175024§r, 22 m", "§e****** -19 *******§r, 22 m"},
				{"XYZ: -129515.234 / 64.000 / 130166.500", "XYZ: *********** / 64.000 / **********"},
				{"Steve1234 $15000 1840MB 1500 m", "Steve1234 $15000 1840MB 1500 m"},
				{"Can 20 FPS 60 Y -59", "Can 20 FPS 60 Y -59"},
				{"<" + name + "> merhaba", "<Gizli> merhaba"},
		};
		for (String[] c : cases) {
			String got = context.computeOnClient(mc -> com.emre.basefinder.modules.StreamerModeModule.maskCoords(
					com.emre.basefinder.modules.NameHiderModule.filter(c[0])));
			check(c[1].equals(got), "Yayinci Modu: \"" + c[0] + "\" -> \"" + got + "\", beklenen \"" + c[1] + "\"");
		}
		// Ekran: uzak bir koordinatta Koordinat paneli + Base Finder açık, sayılar yıldızlı görünmeli
		server.runCommand("tp @a 120345 100 -98765");
		context.waitTicks(40);
		context.runOnClient(mc -> {
			find("coords").setEnabled(true);
			find("basefinder").setEnabled(true);
		});
		context.waitTicks(10);
		context.takeScreenshot("streamer_mode");
		context.runOnClient(mc -> {
			find("coords").setEnabled(false);
			find("basefinder").setEnabled(false);
			find("streamer").setEnabled(false);
		});
		String off = context.computeOnClient(mc -> com.emre.basefinder.modules.StreamerModeModule.maskCoords("X 120345"));
		check("X 120345".equals(off), "Yayinci Modu kapaliyken de gizledi: " + off);
		server.runCommand("tp @a " + base.getX() + " " + base.getY() + " " + base.getZ());
		context.waitTicks(40);
	}

	private static void testLiveCount(ClientGameTestContext context, TestServerContext server, BlockPos base) {
		for (int i = 0; i < 4; i++) {
			server.runCommand("summon cow " + (base.getX() + 6 + i) + " " + base.getY() + " " + (base.getZ() + 6) + " {NoAI:1b,Tags:[\"lc\"]}");
		}
		server.runCommand("summon villager " + (base.getX() + 6) + " " + base.getY() + " " + (base.getZ() + 9) + " {NoAI:1b,Tags:[\"lc\"]}");
		context.waitTicks(10);
		context.runOnClient(mc -> {
			setSetting(find("livecount"), "crowd", "3");
			find("livecount").setEnabled(true);
		});
		context.waitTicks(15);
		LiveCountModule.Snapshot snap = context.computeOnClient(mc -> LiveCountModule.snapshot());
		String alertText = context.computeOnClient(mc -> LiveCountModule.lastAlert());
		context.takeScreenshot("livecount");
		context.runOnClient(mc -> {
			find("livecount").setEnabled(false);
			setSetting(find("livecount"), "crowd", "25");
		});
		server.runCommand("kill @e[tag=lc]");
		System.out.println("[krypton] livecount " + snap + " uyari=" + alertText);
		int cows = snap.types().getOrDefault(net.minecraft.world.entity.EntityTypes.COW, 0);
		if (cows != 4 || snap.groups().getOrDefault(LiveCountModule.Group.VILLAGER, 0) != 1
				|| snap.groups().getOrDefault(LiveCountModule.Group.ANIMAL, 0) < 4) {
			throw new AssertionError("Canli Sayaci yanlis saydi: " + snap);
		}
		if (!alertText.startsWith("4x")) {
			throw new AssertionError("Inek kalabaligi bildirilmedi: " + alertText);
		}
	}

	private static void testKryptonFeatures(ClientGameTestContext context, TestServerContext server) {
		// Arama öbür dildeki adı ve kimliği de tanır: Türkçe arayüzde "auto totem" Otomatik Totem'i bulmalı
		if (!context.computeOnClient(mc -> ClickGuiScreen.searchMatches(find("autototem"), "auto totem")
				&& ClickGuiScreen.searchMatches(find("autototem"), "otomatik totem"))) {
			throw new AssertionError("ClickGUI aramasi Otomatik Totem'i \"auto totem\" ile bulmadi");
		}
		BlockPos base = context.computeOnClient(mc -> mc.player.blockPosition());
		testF3Radar(context, server, base);
		testLiveCount(context, server, base);
		testStaffWatch(context);


		// Hole ESP: oyuncunun 3 blok doğusunda, zemine gömülü obsidyen 1x1 delik
		BlockPos hole = base.offset(3, -1, 0);
		for (BlockPos wall : List.of(hole.east(), hole.west(), hole.north(), hole.south(), hole.below())) {
			server.runCommand("setblock " + wall.getX() + " " + wall.getY() + " " + wall.getZ() + " obsidian");
		}
		server.runCommand("setblock " + hole.getX() + " " + hole.getY() + " " + hole.getZ() + " air");
		context.waitTicks(5);
		context.runOnClient(mc -> find("holeesp").setEnabled(true));
		context.waitTicks(15);
		List<BlockPos> holes = context.computeOnClient(mc -> ((HoleEspModule) find("holeesp")).holePositions());
		context.runOnClient(mc -> find("holeesp").setEnabled(false));
		if (!holes.contains(hole)) {
			throw new AssertionError("Hole ESP obsidyen deligi bulmadi: " + hole + " bulunanlar " + holes);
		}

		// Suspicious ESP ve Light Finder: yan yatırılmış deepslate ve yer altı meşalesi
		BlockPos deepslate = base.offset(-3, 0, 0);
		BlockPos torch = base.offset(0, 0, 3);
		// Toprağın içine gömülü yan deepslate: anti-xray dolgusundan ayırt edilemez, işaretlenmemeli
		BlockPos buried = base.offset(-6, -3, 0);
		server.runCommand("setblock " + buried.getX() + " " + buried.getY() + " " + buried.getZ() + " deepslate[axis=x]");
		server.runCommand("setblock " + deepslate.getX() + " " + deepslate.getY() + " " + deepslate.getZ() + " deepslate[axis=x]");
		server.runCommand("setblock " + torch.getX() + " " + torch.getY() + " " + torch.getZ() + " torch");
		context.waitTicks(5);
		context.runOnClient(mc -> {
			find("suspiciousesp").setEnabled(true);
			find("lightfinder").setEnabled(true);
		});
		boolean marked = false;
		for (int i = 0; i < 10 && !marked; i++) {
			context.waitTicks(20);
			marked = context.computeOnClient(mc -> ((SuspiciousEspModule) find("suspiciousesp")).marks(deepslate)
					&& ((LightFinderModule) find("lightfinder")).marks(torch));
		}
		boolean buriedMarked = context.computeOnClient(mc -> ((SuspiciousEspModule) find("suspiciousesp")).marks(buried));
		context.runOnClient(mc -> {
			find("suspiciousesp").setEnabled(false);
			find("lightfinder").setEnabled(false);
		});
		if (!marked) {
			throw new AssertionError("Suspicious ESP yan deepslate'i ya da Light Finder mesaleyi isaretlemedi");
		}
		if (buriedMarked) {
			throw new AssertionError("Suspicious ESP gomulu (havaya acik olmayan) deepslate'i isaretledi");
		}

		// Coord Snapper: koordinatlar panoya "x y z" olarak gider, modül kendiliğinden kapanır
		String expected = context.computeOnClient(mc -> mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ());
		context.runOnClient(mc -> find("coordsnapper").setEnabled(true));
		context.waitTicks(2);
		String clipboard = context.computeOnClient(mc -> mc.keyboardHandler.getClipboard());
		if (!clipboard.equals(expected) || context.computeOnClient(mc -> find("coordsnapper").isEnabled())) {
			throw new AssertionError("Coord Snapper panoya yanlis yazdi ya da kapanmadi: '" + clipboard + "' beklenen '" + expected + "'");
		}

		// Weather Notifier: girişteki 5 saniyelik bekleme bitince başlayan yağmur haber verilir
		context.runOnClient(mc -> find("weathernotifier").setEnabled(true));
		context.waitTicks(110);
		server.runCommand("weather rain");
		boolean rainNotified = false;
		for (int i = 0; i < 10 && !rainNotified; i++) {
			context.waitTicks(20);
			rainNotified = chatContains(context, "Yağmur başladı");
		}
		server.runCommand("weather clear");
		context.runOnClient(mc -> find("weathernotifier").setEnabled(false));
		if (!rainNotified) {
			throw new AssertionError("Weather Notifier yagmur basladigini haber vermedi");
		}

		// Free Look: kamera üçüncü şahsa geçer ve oyuncudan bağımsız döner; kapanınca eski görünüm geri gelir
		CameraType cameraBefore = context.computeOnClient(mc -> mc.options.getCameraType());
		float playerYaw = context.computeOnClient(mc -> mc.player.getYRot());
		context.runOnClient(mc -> {
			find("freelook").setEnabled(true);
			FreeLookModule.turn(600.0, 0.0);
		});
		context.waitTicks(3);
		float cameraYaw = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().yRot());
		float playerYawAfter = context.computeOnClient(mc -> mc.player.getYRot());
		CameraType cameraDuring = context.computeOnClient(mc -> mc.options.getCameraType());
		context.runOnClient(mc -> find("freelook").setEnabled(false));
		context.waitTicks(1);
		if (cameraDuring != CameraType.THIRD_PERSON_BACK || Math.abs(Mth.wrapDegrees(cameraYaw - playerYaw - 90.0F)) > 1.0F
				|| playerYawAfter != playerYaw || context.computeOnClient(mc -> mc.options.getCameraType()) != cameraBefore) {
			throw new AssertionError("Free Look kamerayi oyuncudan bagimsiz cevirmedi: kamera " + cameraYaw + " oyuncu " + playerYaw + " -> "
					+ playerYawAfter + " gorunum " + cameraDuring);
		}

		testSpearSwap(context, server);
		testBlockClicks(context);
		testDoubleAndSafeAnchor(context, server);
		testAutoTpaAndChatMacro(context, server);
		testStreamerMode(context, server, base);
	}

	/**
	 * Spear Swap: hedef kılıcın yetişmediği ama mızrağın yetiştiği uzaklıktayken mızrağa geçilir, hedef gidince kılıca
	 * dönülür. Target HUD da aynı hedefle denenir: vurulan hedefin kartı HUD'da çizilmeli.
	 */
	private static void testSpearSwap(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a hotbar.0 with diamond_sword");
		server.runCommand("item replace entity @a hotbar.1 with iron_spear");
		BlockPos base = context.computeOnClient(mc -> mc.player.blockPosition());
		server.runCommand("tp @a " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 0.5) + " 0 0");
		context.waitTicks(5);
		// Ölçüler eşyaların kendi menzil bileşeninden: kılıcın en uzağı ile mızrağın en uzağının ortası
		double[] reach = context.computeOnClient(mc -> {
			AttackRange spear = mc.player.getInventory().getItem(1).get(DataComponents.ATTACK_RANGE);
			AttackRange sword = mc.player.getInventory().getItem(0).getOrDefault(DataComponents.ATTACK_RANGE, AttackRange.defaultFor(mc.player));
			return new double[] {sword.effectiveMaxRange(mc.player), spear == null ? 0.0 : spear.effectiveMaxRange(mc.player)};
		});
		if (reach[1] <= reach[0]) {
			throw new AssertionError("Mizragin menzili kilictan uzun degil: kilic " + reach[0] + " mizrak " + reach[1]);
		}
		// Yaw 0 güneye (+Z) bakar; zombinin kutusu 0.3 yarım genişlikte
		double distance = (reach[0] + reach[1]) / 2.0 + 0.3;
		server.runCommand("summon zombie " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 0.5 + distance) + " {NoAI:1b,Tags:[\"spearswap\"]}");
		context.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(0);
			find("spearswap").setEnabled(true);
			find("targethud").setEnabled(true);
		});
		context.waitTicks(5);
		int swapped = context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
		// Target HUD: hedefe vurulmuş say, kartı bir sonraki karede raporlanmalı
		context.runOnClient(mc -> {
			Entity zombie = mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(8.0)).getFirst();
			find("targethud").onAttackEntity(mc, zombie);
		});
		context.waitTicks(3);
		boolean cardShown = context.computeOnClient(mc -> {
			List<HudLayout.Element> reported = new ArrayList<>();
			HudLayout.collectReported(reported);
			return reported.stream().anyMatch(element -> element.id().equals("targethud.panel"));
		});
		server.runCommand("kill @e[tag=spearswap]");
		context.waitTicks(5);
		int restored = context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
		context.runOnClient(mc -> {
			find("spearswap").setEnabled(false);
			find("targethud").setEnabled(false);
		});
		if (swapped != 1 || restored != 0) {
			throw new AssertionError("Spear Swap mizraga gecip geri donmedi: hedef varken slot " + swapped + ", hedef gidince " + restored);
		}
		if (!cardShown) {
			throw new AssertionError("Target HUD vurulan hedefin kartini cizmedi");
		}
		server.runCommand("clear @a");
	}

	/**
	 * Tıklama noktaları: koyarken önce zemin, olmazsa görünen komşu seçilmeli; çapanın ve menü açan bloğun yüzü hiç
	 * seçilmemeli. Bloklar yalnızca istemcide, tek seferde konup geri alınır: sunucu ve oyuncu etkilenmez.
	 */
	private static void testBlockClicks(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			BlockPos feet = mc.player.blockPosition();
			BlockPos space = feet.south(2);
			BlockPos floor = space.below();
			Map<BlockPos, BlockState> before = new HashMap<>();
			for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, -1, 0), feet.offset(1, 2, 3))) {
				before.put(pos.immutable(), mc.level.getBlockState(pos));
			}
			int slot = mc.player.getInventory().getSelectedSlot();
			ItemStack held = mc.player.getInventory().getItem(slot);
			try {
				before.keySet().forEach(pos -> clientBlock(mc, pos, pos.getY() < feet.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState()));
				mc.player.getInventory().setItem(slot, new ItemStack(Items.RESPAWN_ANCHOR));

				checkClick("zemin", BlockClicks.intoSpace(space), floor, Direction.UP);
				checkClick("gömülü blok", BlockClicks.onBlock(floor), floor, Direction.UP);
				if (BlockClicks.onBlock(space) != null) {
					throw new AssertionError("Havaya tıklama noktası olmamalı");
				}
				clientBlock(mc, space, Blocks.WATER.defaultBlockState());
				if (BlockClicks.onBlock(space) != null) {
					throw new AssertionError("Suya tıklama noktası olmamalı");
				}
				checkClick("sulu konum", BlockClicks.intoSpace(space), floor, Direction.UP);
				clientBlock(mc, space, Blocks.SHORT_GRASS.defaultBlockState());
				checkClick("çimen", BlockClicks.intoSpace(space), space, null);
				clientBlock(mc, space, Blocks.STONE.defaultBlockState());
				if (BlockClicks.intoSpace(space) != null) {
					throw new AssertionError("Dolu konuma blok konamaz");
				}
				clientBlock(mc, space, Blocks.STONE_SLAB.defaultBlockState());
				checkClick("yarım blok", BlockClicks.onBlock(space), space, null);
				double height = BlockClicks.onBlock(space).getLocation().y - space.getY();
				if (height < 0.0 || height > 0.5) {
					throw new AssertionError("Yarım blokta nokta bloğun üstünde değil: " + height);
				}
				clientBlock(mc, space, Blocks.AIR.defaultBlockState());

				for (Block reacting : List.of(Blocks.RESPAWN_ANCHOR, Blocks.CRAFTING_TABLE, Blocks.CHEST, Blocks.LEVER)) {
					clientBlock(mc, floor, reacting.defaultBlockState());
					BlockHitResult none = BlockClicks.intoSpace(space);
					if (none != null) {
						throw new AssertionError(reacting + " yüzüne tıklanmamalı: " + none.getBlockPos() + " " + none.getDirection());
					}
				}
				clientBlock(mc, floor, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 4));
				clientBlock(mc, space.south(), Blocks.STONE.defaultBlockState());
				checkClick("çapanın üstü, arkada duvar", BlockClicks.intoSpace(space), space.south(), Direction.NORTH);

				BlockPos head = BlockPos.containing(mc.player.getEyePosition());
				clientBlock(mc, head, Blocks.STONE.defaultBlockState());
				checkClick("göz bloğun içinde", BlockClicks.onBlock(head), head, null);
			} finally {
				before.forEach((pos, state) -> clientBlock(mc, pos, state));
				mc.player.getInventory().setItem(slot, held);
			}
		});
	}

	private static void clientBlock(Minecraft mc, BlockPos pos, BlockState state) {
		mc.level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	/** @param face beklenen yüz; fark etmiyorsa null */
	private static void checkClick(String what, BlockHitResult hit, BlockPos pos, Direction face) {
		if (hit == null || !hit.getBlockPos().equals(pos) || (face != null && hit.getDirection() != face)) {
			throw new AssertionError("Tıklama noktası (" + what + "): beklenen " + pos + " " + face + ", gelen "
					+ (hit == null ? null : hit.getBlockPos() + " " + hit.getDirection()));
		}
	}

	/**
	 * Double Anchor iki çapa koyup ikisini de doldurup patlatır; Safe Anchor ise tek çapa için bir ışık taşı daha
	 * harcar (doldurma + araya konan kalkan). Patlamalar oyuncuyu öldürmesin diye Direnç V verilir.
	 */
	private static void testDoubleAndSafeAnchor(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a resistance 120 4 true");
		// Patlamanın itmesi oyuncuyu menzil dışına atmasın; ikinci patlatma tıklaması yetişsin
		server.runCommand("execute as @a run attribute @s minecraft:explosion_knockback_resistance base set 1");
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a hotbar.0 with respawn_anchor 4");
		server.runCommand("item replace entity @a hotbar.1 with glowstone 16");
		server.runCommand("item replace entity @a hotbar.2 with stick");
		BlockPos base = context.computeOnClient(mc -> mc.player.blockPosition());
		// Oyuncu iki blok ötedeki zemine bakar: çapa oraya konur
		server.runCommand("tp @a " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 0.5) + " 0 50");
		context.waitTicks(10);
		context.runOnClient(mc -> find("doubleanchor").setEnabled(true));
		for (int i = 0; i < 8 && context.computeOnClient(mc -> find("doubleanchor").isEnabled()); i++) {
			context.waitTicks(10);
		}
		int[] afterDouble = context.computeOnClient(mc -> new int[] {
				Inventories.count(stack -> stack.is(Items.RESPAWN_ANCHOR)), Inventories.count(stack -> stack.is(Items.GLOWSTONE))});
		if (afterDouble[0] != 2 || afterDouble[1] != 14) {
			throw new AssertionError("Double Anchor iki tur atmadi: kalan capa " + afterDouble[0] + ", isik tasi " + afterDouble[1]);
		}

		// Patlamanın açtığı çukur doldurulur. Oyuncu iki blok öteye bakar: kalkan çapayla oyuncunun arasına sığsın
		server.runCommand("fill " + (base.getX() - 3) + " " + (base.getY() - 3) + " " + (base.getZ() - 1) + " " + (base.getX() + 3) + " "
				+ (base.getY() - 1) + " " + (base.getZ() + 5) + " stone");
		server.runCommand("fill " + (base.getX() - 3) + " " + base.getY() + " " + (base.getZ() - 1) + " " + (base.getX() + 3) + " "
				+ (base.getY() + 3) + " " + (base.getZ() + 5) + " air");
		server.runCommand("tp @a " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 0.5) + " 0 35");
		context.waitTicks(10);
		context.runOnClient(mc -> find("safeanchor").setEnabled(true));
		for (int i = 0; i < 8 && context.computeOnClient(mc -> find("safeanchor").isEnabled()); i++) {
			context.waitTicks(10);
		}
		int[] afterSafe = context.computeOnClient(mc -> new int[] {
				Inventories.count(stack -> stack.is(Items.RESPAWN_ANCHOR)), Inventories.count(stack -> stack.is(Items.GLOWSTONE))});
		server.runCommand("clear @a");
		server.runCommand("effect clear @a");
		server.runCommand("execute as @a run attribute @s minecraft:explosion_knockback_resistance base reset");
		server.runCommand("gamemode creative @a");
		if (afterSafe[0] != 1 || afterSafe[1] != 12) {
			throw new AssertionError("Safe Anchor araya isik tasi koymadi: kalan capa " + afterSafe[0] + ", isik tasi " + afterSafe[1]);
		}
	}

	/**
	 * Auto Tpa sunucudan gelen "X sent you a teleport request" mesajına kabul komutu gönderir (tek oyunculuda komut
	 * yok, sunucunun "bilinmeyen komut" cevabı gönderildiğini gösterir). Chat Macro tuşa basınca ayarlı komutu yollar.
	 */
	private static void testAutoTpaAndChatMacro(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(mc -> {
			Module tpa = find("autotpa");
			setSetting(tpa, "everyone", "true");
			setSetting(tpa, "delay", "0");
			tpa.setEnabled(true);
		});
		server.runCommand("tellraw @a \"Testci sent you a teleport request\"");
		boolean accepted = false;
		for (int i = 0; i < 10 && !accepted; i++) {
			context.waitTicks(5);
			accepted = chatContains(context, "tpaccept Testci");
		}
		context.runOnClient(mc -> {
			Module tpa = find("autotpa");
			tpa.setEnabled(false);
			setSetting(tpa, "everyone", "false");
			setSetting(tpa, "delay", "10");
		});
		if (!accepted) {
			throw new AssertionError("Auto Tpa istegi kabul komutunu gondermedi");
		}

		context.runOnClient(mc -> {
			Module macro = find("chatmacro");
			setSetting(macro, "message1", "/say makro-testi");
			macro.setEnabled(true);
			chatMacroKey(mc).setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F9));
			KeyMapping.resetMapping();
		});
		context.getInput().pressKey(InputConstants.KEY_F9);
		boolean sent = false;
		for (int i = 0; i < 10 && !sent; i++) {
			context.waitTicks(5);
			sent = chatContains(context, "makro-testi");
		}
		context.runOnClient(mc -> {
			Module macro = find("chatmacro");
			macro.setEnabled(false);
			setSetting(macro, "message1", "/home");
			chatMacroKey(mc).setKey(InputConstants.UNKNOWN);
			KeyMapping.resetMapping();
		});
		if (!sent) {
			throw new AssertionError("Chat Macro tusa basinca mesaji gondermedi");
		}
	}

	private static KeyMapping chatMacroKey(Minecraft mc) {
		return java.util.Arrays.stream(mc.options.keyMappings).filter(key -> key.getName().equals("key.basefinder.chatmacro1")).findFirst().orElseThrow();
	}

	/** Sohbet geçmişinde (renk kodları yok sayılarak) bu metni içeren bir satır var mı? */
	private static boolean chatContains(ClientGameTestContext context, String text) {
		return context.computeOnClient(mc -> ((ChatComponentAccessor) mc.gui.hud.getChat()).basefinder$getAllMessages().stream()
				.anyMatch(message -> message.content().getString().replaceAll("§.", "").contains(text)));
	}

	private static final String ORESIM_SEED = "basefinder-oresim";

	/**
	 * Ore Sim: seed'den hesaplanan cevherler sunucunun gerçekten ürettikleriyle tutmalı. İsabet (gösterilenlerin
	 * gerçekten cevher olanı) ve kapsama (gerçek cevherlerin bulunanı) ayrı ayrı ölçülür. Tek oyunculuda anti-xray
	 * olmadığından istemci gerçek cevherleri görür; simülatör onları önce taşa çevirip yeniden üretir.
	 */
	private static void testOreSim(ClientGameTestContext context, TestServerContext server) {
		OreSimModule module = context.computeOnClient(mc -> (OreSimModule) ModuleManager.instance().all().stream()
				.filter(m -> m.id().equals("oresim")).findFirst().orElseThrow());
		context.runOnClient(mc -> {
			setSetting(module, "seed", ORESIM_SEED);
			setSetting(module, "area", "2");
			module.setEnabled(true);
		});
		for (int i = 0; i < 1200 && !context.computeOnClient(mc -> module.idle() && module.visibleOres().size() > 0); i += 20) {
			context.waitTicks(20);
		}
		context.waitTicks(100);
		List<OreSimulator.Ore> simulated = context.computeOnClient(mc -> module.visibleOres());
		ChunkPos center = context.computeOnClient(mc -> mc.player.chunkPosition());
		// Demir ve bakır büyük cevher damarlarında da oluşur; damarlar arazi üretiminin parçası, simüle edilmez
		Set<Block> tracked = Set.of(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE,
				Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.LAPIS_ORE,
				Blocks.DEEPSLATE_LAPIS_ORE, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE);
		// Yalnızca merkez chunk ve komşuları: dış halkanın cevherleri, daha dışarıdaki simüle edilmemiş chunk'lardan da gelebilir
		int[] counts = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			int hits = 0;
			int inner = 0;
			for (OreSimulator.Ore ore : simulated) {
				if (Math.abs((ore.pos().getX() >> 4) - center.x()) > 1 || Math.abs((ore.pos().getZ() >> 4) - center.z()) > 1) {
					continue;
				}
				inner++;
				if (level.getBlockState(ore.pos()).is(ore.block())) {
					hits++;
				}
			}
			int real = 0;
			int found = 0;
			Set<BlockPos> simulatedPositions = new java.util.HashSet<>();
			for (OreSimulator.Ore ore : simulated) {
				simulatedPositions.add(ore.pos());
			}
			for (int cx = center.x() - 1; cx <= center.x() + 1; cx++) {
				for (int cz = center.z() - 1; cz <= center.z() + 1; cz++) {
					for (BlockPos pos : BlockPos.betweenClosed(cx * 16, level.getMinY(), cz * 16, cx * 16 + 15, level.getMaxY(), cz * 16 + 15)) {
						BlockState state = level.getBlockState(pos);
						if (tracked.contains(state.getBlock())) {
							real++;
							if (simulatedPositions.contains(pos)) {
								found++;
							}
						}
					}
				}
			}
			return new int[] {hits, inner, found, real};
		});
		context.runOnClient(mc -> module.setEnabled(false));
		double precision = counts[1] == 0 ? 0.0 : (double) counts[0] / counts[1];
		double recall = counts[3] == 0 ? 0.0 : (double) counts[2] / counts[3];
		BaseFinderClient.LOGGER.info("Ore Sim testi: isabet {}/{} ({}), kapsama {}/{} ({})", counts[0], counts[1],
				String.format("%.3f", precision), counts[2], counts[3], String.format("%.3f", recall));
		if (counts[1] < 50 || precision < 0.9 || recall < 0.9) {
			throw new AssertionError("Ore Sim gerçek cevherlerle tutmuyor: isabet " + counts[0] + "/" + counts[1] + ", kapsama " + counts[2] + "/" + counts[3]);
		}
	}

	private static void testPvp(ClientGameTestContext context, TestServerContext server) {
		PvpModule module = (PvpModule) ModuleManager.instance().all().stream()
				.filter(m -> m.id().equals("pvp")).findFirst().orElseThrow();
		setSetting(module, "crystal", "false");
		setSetting(module, "macro", "false");
		setSetting(module, "sword", "false");
		setSetting(module, "totem", "true");
		setSetting(module, "totemdelay", "0");
		setSetting(module, "replace", "true");
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a weapon.offhand with air");
		server.runCommand("item replace entity @a inventory.1 with totem_of_undying");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> module.setEnabled(true));
		context.waitTicks(SETTLE_TICKS);
		boolean totemOn = context.computeOnClient(mc -> mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING));
		if (!totemOn) {
			context.runOnClient(mc -> module.setEnabled(false));
			throw new AssertionError("PvP totemi sol ele koymaliydi");
		}

		setSetting(module, "sword", "true");
		setSetting(module, "mobs", "true");
		setSetting(module, "players", "false");
		setSetting(module, "los", "false");
		setSetting(module, "meleefirst", "true");
		setSetting(module, "switchweapon", "true");
		setSetting(module, "cooldown", "10");
		String atPlayer = "execute as @a at @s run ";
		server.runCommand(atPlayer + "tp @s ~ ~ ~ 0 0");
		server.runCommand("item replace entity @a hotbar.0 with diamond_sword");
		// Bol canlı husk: tam dolumlu elmas kılıç normal husk'ı birkaç vuruşta öldürür, o zaman "vurdu mu" ölçülemezdi
		server.runCommand(atPlayer + "summon husk ~ ~ ~2 {NoAI:1b,PersistenceRequired:1b,Health:500f,attributes:[{id:\"minecraft:max_health\",base:500}]}");
		context.waitTicks(SETTLE_TICKS);
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		context.waitTicks(SETTLE_TICKS * 2);
		context.takeScreenshot("pvp");
		float[] husk = context.computeOnClient(mc -> healthOf(mc, Husk.class));
		context.runOnClient(mc -> module.setEnabled(false));
		server.runCommand("kill @e[type=husk]");
		server.runCommand("kill @e[type=item]");
		server.runCommand("clear @a");
		server.runCommand("gamemode creative @a");
		setSetting(module, "crystal", "true");
		setSetting(module, "macro", "true");
		setSetting(module, "sword", "true");
		setSetting(module, "mobs", "false");
		setSetting(module, "players", "true");
		setSetting(module, "los", "true");
		setSetting(module, "cooldown", "100");
		if (husk[0] < 0 || husk[0] >= husk[1]) {
			throw new AssertionError("PvP kilici husk'a vurmaliydi: " + husk[0] + "/" + husk[1]);
		}
		BaseFinderClient.LOGGER.info("PvP testi gecti: totem sol elde, husk {}/{}", husk[0], husk[1]);
	}

	/**
	 * CrystalInventory, gerçek sunucuya karşı. Her durumda oyuncunun elinde 1. yuvadaki kılıç seçilidir, hotbar'da
	 * kristal yoktur; kristaller ana envanterdedir (yuva 10).
	 * 1) Envanterden getirme kapalı: modül envantere dokunmamalı, kristal harcanmamalı.
	 * 2) Envanterden getirme açık: kristal boş hotbar yuvasına gelmeli, döngü işlemeli, kapatınca kılıca dönülmeli.
	 * 3) Sol el açık, sol el boş: kristal sol ele gitmeli, seçili yuva hiç değişmemeli.
	 * 4) Sol el açık ama sol elde totem: totem yerinden oynamamalı, kristal harcanmamalı.
	 */
	private static void testCrystalInventory(ClientGameTestContext context, TestServerContext server, AutoCrystalModule module) {
		for (int scenario = 0; scenario < 4; scenario++) {
			server.runCommand("clear @a end_crystal");
			server.runCommand("clear @a totem_of_undying");
			server.runCommand("item replace entity @a hotbar.0 with air");
			server.runCommand("item replace entity @a inventory.1 with end_crystal 16");
			server.runCommand(scenario == 3 ? "item replace entity @a weapon.offhand with totem_of_undying" : "item replace entity @a weapon.offhand with air");
			setSetting(module, "frominventory", scenario == 1 ? "true" : "false");
			setSetting(module, "offhand", scenario >= 2 ? "true" : "false");
			context.waitTicks(5);
			context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
			context.waitTicks(2);
			int[] state = runAutoCrystal(context, server, module, false);
			int used = 16 - state[0];
			String name = new String[] {"getirme kapali", "envanterden", "sol el", "sol elde totem"}[scenario];
			switch (scenario) {
				case 0, 3 -> {
					if (used != 0) {
						throw new AssertionError("Oto Kristal (" + name + "): kristal harcanmamaliydi, harcanan " + used);
					}
					if (scenario == 3 && state[6] != 1) {
						throw new AssertionError("Oto Kristal (sol elde totem): totem sol elden alinmamaliydi");
					}
				}
				case 1 -> {
					if (used < 2) {
						throw new AssertionError("Oto Kristal (envanterden): dongu islemedi, harcanan " + used);
					}
					if (state[2] != 0) {
						throw new AssertionError("Oto Kristal (envanterden): kristal bos yuva 0'a gelip secilmeliydi, secili " + state[2]);
					}
				}
				default -> {
					if (used < 2 || state[3] == 0) {
						throw new AssertionError(String.format("Oto Kristal (sol el): kristal sol elden kullanilmaliydi, harcanan %d, sol el %d",
								used, state[3]));
					}
					if (state[2] != 1) {
						throw new AssertionError("Oto Kristal (sol el): secili yuva degismemeliydi, secili " + state[2]);
					}
				}
			}
			assertSelectedSlot(state, 1, name);
			BaseFinderClient.LOGGER.info("Oto Kristal envanter testi ({}): {} kristal kullanildi, calisirken yuva {}, sol el {}",
					name, used, state[2], state[3]);
		}
		setSetting(module, "frominventory", "false");
		setSetting(module, "offhand", "false");
		server.runCommand("item replace entity @a weapon.offhand with air");
	}

	/**
	 * Kristal Makrosu, gerçek sağ tıkla: elde kristal, zemine (obsidyen olmayan blok) bakarken tek sağ tık obsidyen
	 * koymalı, üstüne kristal koymalı ve kristali patlatmalı. Direnç III ve can dolu iken patlama öldürmez
	 * ; can düşükken makro "seni öldürürdü" deyip patlatmamalı, o da ayrıca denenir.
	 */
	private static void testCrystalMacro(ClientGameTestContext context, TestServerContext server) {
		// Önceki testin obsidyen tabanı kalkar: makro obsidyeni kendisi koymalı
		server.runCommand("setblock 4 -61 0 reinforced_deepslate");
		server.runCommand("fill -6 -60 -8 14 -50 8 air");
		server.runCommand("kill @e[type=!player]");
		server.runCommand("clear @a");
		server.runCommand("effect give @a instant_health 1 3 true");
		server.runCommand("item replace entity @a hotbar.0 with end_crystal 16");
		server.runCommand("item replace entity @a hotbar.1 with obsidian 16");
		// "facing" bakışı ayaktan hesaplar; göz 1.62 yukarıda, 28° aşağı bakış zemindeki (3, -61, 0) bloğuna denk gelir
		server.runCommand("tp @a 0.5 -60 0.5 -90 28");
		context.waitTicks(20);

		CrystalMacroModule macro = (CrystalMacroModule) ModuleManager.instance().all().stream()
				.filter(m -> m.id().equals("crystalmacro")).findFirst().orElseThrow();
		context.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(0);
			macro.setEnabled(true);
		});
		context.waitTicks(2);

		// Bu noktadaki patlama zırhsız oyuncuya ~17 hasar verir: can 14 iken öldürücü, makro koymalı ama patlatmamalı
		server.runCommand("damage @p 6 minecraft:generic");
		context.waitTicks(15);
		context.getInput().pressMouse(RIGHT_BUTTON);
		context.waitTicks(20);
		int[] unsafe = context.computeOnClient(mc -> new int[] {
				count(mc.player.getInventory(), Items.END_CRYSTAL), count(mc.player.getInventory(), Items.OBSIDIAN),
				mc.level.getEntitiesOfClass(EndCrystal.class, mc.player.getBoundingBox().inflate(8)).size(),
				mc.level.getBlockState(new BlockPos(3, -60, 0)).is(Blocks.OBSIDIAN) ? 1 : 0});
		if (unsafe[0] != 15 || unsafe[1] != 15 || unsafe[2] != 1 || unsafe[3] != 1) {
			throw new AssertionError("Makro obsidyen + kristal koymali, oldurecek patlamayi yapmamaliydi: kristal " + unsafe[0]
					+ ", obsidyen " + unsafe[1] + ", dunyadaki kristal " + unsafe[2] + ", obsidyen konuldu " + unsafe[3]);
		}

		// Can dolu ve Direnç III ile (~7 hasar): aynı obsidyene sağ tık -> patlatmalı
		server.runCommand("kill @e[type=end_crystal]");
		server.runCommand("effect give @a instant_health 1 3 true");
		server.runCommand("effect give @a resistance 60 3 true");
		context.waitTicks(30);
		context.getInput().pressMouse(RIGHT_BUTTON);
		context.waitTicks(20);
		context.takeScreenshot("crystal_macro");
		int[] safe = context.computeOnClient(mc -> new int[] {
				count(mc.player.getInventory(), Items.END_CRYSTAL), count(mc.player.getInventory(), Items.OBSIDIAN),
				mc.level.getEntitiesOfClass(EndCrystal.class, mc.player.getBoundingBox().inflate(8)).size(),
				mc.player.isAlive() ? 1 : 0, mc.player.getInventory().getSelectedSlot()});
		context.runOnClient(mc -> macro.setEnabled(false));
		if (safe[0] != 14 || safe[1] != 15 || safe[2] != 0 || safe[3] != 1 || safe[4] != 0) {
			throw new AssertionError("Makro kristali koyup patlatmaliydi: kristal " + safe[0] + ", obsidyen " + safe[1]
					+ ", dunyada kalan kristal " + safe[2] + ", hayatta " + safe[3] + ", secili yuva " + safe[4]);
		}
		// Yan yüz: obsidyenin batıya bakan yüzüne bakılır (göz üst yüzün üstünde). Her sağ tık kristali koyup patlatmalı
		server.runCommand("kill @e[type=end_crystal]");
		server.runCommand("setblock 3 -60 0 obsidian");
		server.runCommand("effect give @a instant_health 1 3 true");
		server.runCommand("tp @a 0.5 -60 0.5 -90 24");
		context.waitTicks(10);
		int sideBefore = context.computeOnClient(mc -> count(mc.player.getInventory(), Items.END_CRYSTAL));
		boolean sideFace = context.computeOnClient(mc -> mc.hitResult instanceof BlockHitResult side && side.getDirection() == Direction.WEST
				&& side.getBlockPos().equals(new BlockPos(3, -60, 0)));
		context.runOnClient(mc -> macro.setEnabled(true));
		for (int i = 0; i < 3; i++) {
			context.getInput().pressMouse(RIGHT_BUTTON);
			context.waitTicks(8);
		}
		int[] side = context.computeOnClient(mc -> new int[] {sideBefore - count(mc.player.getInventory(), Items.END_CRYSTAL),
				mc.level.getEntitiesOfClass(EndCrystal.class, mc.player.getBoundingBox().inflate(8)).size()});
		context.runOnClient(mc -> macro.setEnabled(false));
		if (!sideFace || side[0] != 3 || side[1] != 0) {
			throw new AssertionError("Yan yuzden makro her tikta koyup patlatmaliydi: yan yuze bakiyor " + sideFace + ", kullanilan " + side[0]
					+ ", kalan kristal " + side[1]);
		}
		BaseFinderClient.LOGGER.info("Kristal Makrosu testi gecti");
		server.runCommand("effect clear @a");
	}
}
