package com.emre.basefinder.test;

import com.emre.basefinder.gui.ClickGuiScreen;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.render.Toasts;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

/**
 * README ve sitedeki ekran görüntülerini (docs/screenshots) İngilizce arayüzle çeker; bir şey sınamaz.
 * Çalıştırmak için: gradlew runClientGameTest -PonlyTest=vitrin
 * Sonuçlar build/run/clientGameTest/screenshots altına "vitrin_" ile başlayan adlarla yazılır; seçilenler elle kopyalanır.
 */
final class Showcase {
	private static final int WIDTH = 1920;
	private static final int HEIGHT = 1080;
	private static final int SETTLE_TICKS = 60;
	private static final int TARGET_ID = -4344;

	private Showcase() {
	}

	static void run(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		Lang.force(Lang.MODE_ENGLISH);
		context.getInput().resizeWindow(WIDTH, HEIGHT);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(3);
			mc.resizeGui();
		});
		// Komut yanıtları ve başarımlar görüntüye girmesin
		server.runCommand("gamerule send_command_feedback false");
		server.runCommand("gamerule show_advancement_messages false");
		server.runCommand("gamerule advance_time false");
		server.runCommand("gamerule spawn_mobs false");
		server.runCommand("time set 6000");
		context.waitTicks(SETTLE_TICKS);

		clickGui(context);
		autoTotem(context, server);
		proPvp(context, server);
		baseEsp(context, singleplayer);
		xray(context, server);
		bastion(context, singleplayer);
	}

	private static void shoot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of("vitrin_" + name).disableCounterPrefix());
	}

	private static void clean(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			mc.gui.hud.getChat().clearMessages(false);
			mc.gui.toastManager().clear();
		});
	}

	private static Module find(String id) {
		return ModuleManager.instance().all().stream().filter(m -> m.id().equals(id)).findFirst().orElseThrow();
	}

	private static void enable(ClientGameTestContext context, String id, boolean enabled) {
		context.runOnClient(mc -> find(id).setEnabled(enabled));
	}

	private static void set(ClientGameTestContext context, String id, String setting, String value) {
		context.runOnClient(mc -> find(id).settings().stream().filter(s -> s.id().equals(setting)).findFirst().orElseThrow()
				.deserialize(value));
	}

	private static void clickGui(ClientGameTestContext context) {
		for (String id : new String[] {"basefinder", "entityesp", "itemesp", "fullbright"}) {
			enable(context, id, true);
		}
		clean(context);
		context.getInput().pressKey(InputConstants.KEY_RSHIFT);
		context.waitForScreen(ClickGuiScreen.class);
		// Açılış animasyonu bitsin
		context.waitTicks(50);
		for (String id : new String[] {"basefinder", "propvp"}) {
			context.runOnClient(mc -> ((ClickGuiScreen) mc.gui.screen()).glassShow(find(id), false));
			context.waitTicks(30);
			shoot(context, "clickgui_" + id);
		}
		BaseFinderClientTest.clickGui(context, ClickGuiScreen::glassGearPoint, InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(30);
		shoot(context, "settings");
		BaseFinderClientTest.clickGui(context, screen -> screen.glassTabPoint(0), InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(30);
		shoot(context, "themes");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitForScreen(null);
		for (String id : new String[] {"basefinder", "entityesp", "itemesp", "fullbright"}) {
			enable(context, id, false);
		}
	}

	private static void autoTotem
(ClientGameTestContext context, TestServerContext server) {
		// Başarım önceden verilir ki totem patlayınca "Goal Reached" kutusu çıkmasın
		server.runCommand("advancement grant @a only minecraft:adventure/totem_of_undying");
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("tp @a 0.5 -60 0.5 0 5");
		server.runCommand("item replace entity @a hotbar.0 with diamond_sword");
		server.runCommand("item replace entity @a weapon.offhand with totem_of_undying");
		server.runCommand("item replace entity @a inventory.3 with totem_of_undying");
		server.runCommand("item replace entity @a inventory.4 with totem_of_undying");
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		enable(context, "autototem", true);
		context.waitTicks(SETTLE_TICKS * 2);
		clean(context);
		server.runCommand("damage @p 100 minecraft:generic");
		context.waitTicks(12);
		shoot(context, "auto-totem_a");
		context.waitTicks(10);
		shoot(context, "auto-totem_b");
		enable(context, "autototem", false);
	}

	private static void proPvp(ClientGameTestContext context, TestServerContext server) {
		for (String setting : new String[] {"doublehand", "pearl", "gapple", "sword"}) {
			set(context, "propvp", setting, "false");
		}
		set(context, "propvp", "crystal", "true");
		set(context, "propvp", "obsidian", "true");
		set(context, "propvp", "mindamage", "4");
		server.runCommand("clear @a");
		server.runCommand("effect clear @a");
		server.runCommand("effect give @a resistance 600 4 true");
		server.runCommand("effect give @a saturation 600 1 true");
		server.runCommand("effect give @a instant_health 1 5 true");
		server.runCommand("execute as @a run attribute @s minecraft:explosion_knockback_resistance base set 1");
		server.runCommand("item replace entity @a hotbar.0 with diamond_sword");
		server.runCommand("item replace entity @a hotbar.1 with obsidian 16");
		server.runCommand("item replace entity @a hotbar.2 with end_crystal 16");
		server.runCommand("item replace entity @a weapon.offhand with totem_of_undying");
		server.runCommand("item replace entity @a inventory.3 with totem_of_undying");
		server.runCommand("tp @a 30.5 -60 0.5 0 25");
		context.waitTicks(SETTLE_TICKS * 2);
		clean(context);
		// Hedef yalnızca istemcide duran bir oyuncu, testProPvp'deki gibi
		context.runOnClient(mc -> {
			RemotePlayer target = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "Target"));
			target.setId(TARGET_ID);
			target.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ() + 3.0);
			target.setYRot(180);
			target.setYHeadRot(180);
			target.setYBodyRot(180);
			mc.level.addEntity(target);
			find("propvp").setEnabled(true);
		});
		context.runOnClient(mc -> mc.options.particles().set(net.minecraft.server.level.ParticleStatus.MINIMAL));
		// Patlama dumanı kareden kareye değişir: birkaç kare çekilir, en okunaklısı seçilir
		for (int frame = 0; frame < 16; frame++) {
			context.waitTicks(frame == 0 ? 3 : 1);
			shoot(context, "propvp_" + (char) ('a' + frame));
		}
		context.runOnClient(mc -> {
			find("propvp").setEnabled(false);
			mc.level.removeEntity(TARGET_ID, Entity.RemovalReason.DISCARDED);
		});
		server.runCommand("kill @e[type=end_crystal]");
		server.runCommand("clear @a");
		server.runCommand("gamemode creative @a");
	}

	private static void baseEsp(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		server.runCommand("tp @a 108 -60 8 0 0");
		context.waitTicks(SETTLE_TICKS);
		server.runCommand("fill 112 -59 14 118 -58 14 barrel");
		server.runCommand("fill 112 -57 14 118 -57 14 hopper");
		server.runCommand("setblock 115 -59 12 furnace");
		server.runCommand("item replace block 115 -59 12 container.0 with minecraft:raw_iron 64");
		server.runCommand("item replace block 115 -59 12 container.1 with minecraft:coal 64");
		context.waitTicks(SETTLE_TICKS);
		singleplayer.getConnection().waitForChunksRender();
		clean(context);
		enable(context, "baseesp", true);
		enable(context, "basefinder", true);
		server.runCommand("tp @a 108 -60 6 facing 115 -58 14");
		context.waitTicks(SETTLE_TICKS * 2);
		clean(context);
		context.waitTicks(2);
		shoot(context, "base-esp");
		enable(context, "baseesp", false);
		enable(context, "basefinder", false);
	}

	private static void xray(ClientGameTestContext context, TestServerContext server) {
		int x = 208;
		int y = -40;
		int z = 0;
		server.runCommand("gamemode spectator @a");
		server.runCommand("tp @a " + (x + 7) + " " + (y + 14) + " " + (z - 6) + " 0 50");
		context.waitTicks(SETTLE_TICKS * 2);
		server.runCommand(String.format("fill %d %d %d %d %d %d deepslate", x, y - 2, z, x + 15, y + 8, z + 15));
		server.runCommand(String.format("fill %d %d %d %d %d %d air", x + 1, y, z + 1, x + 5, y + 2, z + 4));
		server.runCommand(String.format("fill %d %d %d %d %d %d air", x + 1, y, z + 13, x + 12, y + 1, z + 13));
		// Odada fıçılar (sandık Noel'de hediye paketi çizilir), oda ve tünel duvarında cevherler: X-Ray yalnızca boşluğa bakan
		// cevher yüzlerini gösterir, taşın içine gömülü cevher çizilmez
		server.runCommand(String.format("fill %d %d %d %d %d %d barrel", x + 1, y, z + 4, x + 3, y, z + 4));
		server.runCommand(String.format("fill %d %d %d %d %d %d deepslate_emerald_ore", x + 4, y + 1, z + 5, x + 5, y + 2, z + 5));
		server.runCommand(String.format("fill %d %d %d %d %d %d deepslate_diamond_ore", x + 3, y, z + 14, x + 4, y + 1, z + 14));
		server.runCommand(String.format("fill %d %d %d %d %d %d deepslate_gold_ore", x + 7, y, z + 14, x + 8, y, z + 14));
		server.runCommand(String.format("fill %d %d %d %d %d %d deepslate_redstone_ore", x + 11, y, z + 14, x + 12, y + 1, z + 14));
		context.waitTicks(SETTLE_TICKS);
		set(context, "xray", "boxes", "true");
		clean(context);
		enable(context, "xray", true);
		context.waitTicks(SETTLE_TICKS * 2);
		clean(context);
		shoot(context, "xray");
		enable(context, "xray", false);
	}

	private static void bastion(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		// Gece görüşü Nether sisini kıpkırmızı yapıyor; Fullbright yalnızca blokları aydınlatır
		enable(context, "fullbright", true);
		context.runOnClient(mc -> Toasts.configure(false, 4));
		server.runCommand("execute in minecraft:the_nether run tp @a 0 110 -30 0 45");
		context.waitTicks(SETTLE_TICKS * 5);
		server.runCommand("execute in minecraft:the_nether run place structure minecraft:bastion_remnant 0 64 0");
		context.waitTicks(SETTLE_TICKS * 2);
		singleplayer.getConnection().waitForChunksRender();
		enable(context, "bastion", true);
		context.waitTicks(SETTLE_TICKS * 4);
		String[] views = {"-40 110 -40 -45 35", "-30 100 -40 -40 28", "-45 95 10 -100 25"};
		for (int i = 0; i < views.length; i++) {
			server.runCommand("execute in minecraft:the_nether run tp @a " + views[i]);
			context.waitTicks(SETTLE_TICKS);
			singleplayer.getConnection().waitForChunksRender();
			clean(context);
			shoot(context, "bastion_" + (char) ('a' + i));
		}
		enable(context, "bastion", false);
		enable(context, "fullbright", false);
	}
}
