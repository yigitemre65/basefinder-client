package com.emre.basefinder.command;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

/**
 * /bf &lt;modül&gt;: modülü açar ya da kapatır (ör. /bf playeralert); tuşu olmayan modüller için ClickGUI'ye alternatif.
 * /bf: bütün modülleri durumlarıyla listeler.
 * Client komutudur: sunucuya gönderilmez, sadece bu oyuncuda çalışır.
 */
public final class ModuleCommand {
	private static final String MODULE_ARGUMENT = "modül";

	private ModuleCommand() {
	}

	public static void register(ModuleManager modules) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("bf")
						.executes(context -> {
							StringBuilder message = new StringBuilder(Lang.t("Modüller:"));
							for (Module module : modules.all()) {
								message.append('\n').append(module.isEnabled() ? "§a" : "§7").append(module.id()).append(" §f").append(module.name());
							}
							context.getSource().sendFeedback(Component.literal(message.toString()));
							return modules.all().size();
						})
						.then(ClientCommands.argument(MODULE_ARGUMENT, StringArgumentType.word())
								.suggests((context, builder) -> {
									for (Module module : modules.all()) {
										builder.suggest(module.id());
									}
									return builder.buildFuture();
								})
								.executes(context -> {
									String id = StringArgumentType.getString(context, MODULE_ARGUMENT);
									for (Module module : modules.all()) {
										if (module.id().equalsIgnoreCase(id)) {
											// Durum mesajını toggle kendisi gösterir (tuşla açıp kapatmakla aynı)
											modules.toggle(module);
											return 1;
										}
									}
									context.getSource().sendFeedback(Component.literal("\"" + id + Lang.t("\" adında bir modül yok; liste için /bf")));
									return 0;
								}))));
	}
}
