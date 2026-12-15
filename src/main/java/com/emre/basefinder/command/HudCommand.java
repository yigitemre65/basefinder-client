package com.emre.basefinder.command;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.gui.HudEditorScreen;
import com.emre.basefinder.render.HudLayout;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * /hud: HUD düzenleyiciyi açar (parçaları fareyle sürükleyip yerleştirmek için).
 * /hud reset: bütün HUD parçalarını varsayılan konumlarına döndürür.
 * Client komutudur: sunucuya gönderilmez, sadece bu oyuncuda çalışır.
 */
public final class HudCommand {
	private HudCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("hud")
						.executes(context -> {
							Minecraft mc = Minecraft.getInstance();
							// Komut çalıştıktan hemen sonra sohbet ekranı kendini kapatır ve o anda açılan ekranı da
							// götürür. execute aynı thread'de hemen çalıştırdığı için schedule ile kuyruğa konur
							mc.schedule(() -> mc.gui.setScreen(new HudEditorScreen(null)));
							return 1;
						})
						.then(ClientCommands.literal("reset")
								.executes(context -> {
									HudLayout.resetAll();
									context.getSource().sendFeedback(Component.literal(Lang.t("HUD parçaları varsayılan konumlarına döndü")));
									return 1;
								}))));
	}
}
