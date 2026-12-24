package com.emre.basefinder.command;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.modules.WaypointsModule;
import com.emre.basefinder.waypoint.DeathLog;
import com.emre.basefinder.waypoint.Waypoint;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * /wp add &lt;isim&gt;: durduğun yeri kaydeder (aynı isim varsa yerini alır).
 * /wp at &lt;x&gt; &lt;y&gt; &lt;z&gt; &lt;isim&gt;: elle girilen koordinatı kaydeder; oraya yaklaşınca bildirim gelir.
 * /wp alert &lt;isim&gt;: noktanın yaklaşma bildirimini açar/kapatır.
 * /wp del &lt;isim&gt;: noktayı siler. /wp list: noktaları koordinatlarıyla yazar. /wp clear: bu boyutun hepsini siler.
 * Client komutudur: sunucuya gönderilmez, sadece bu oyuncuda çalışır.
 */
public final class WaypointCommand {
	private static final String PREFIX = "Waypoint: ";
	private static final String NOT_ENABLED = PREFIX + "önce modülü aç";
	private static final int DEATHS_SHOWN = 10;
	private static final String NAME_ARGUMENT = "isim";

	private WaypointCommand() {
	}

	public static void register(WaypointsModule module) {
		SuggestionProvider<FabricClientCommandSource> names = (context, builder) -> {
			for (Waypoint waypoint : module.waypoints()) {
				builder.suggest(waypoint.name());
			}
			return builder.buildFuture();
		};
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("wp")
						.then(ClientCommands.literal("add")
								.then(ClientCommands.argument(NAME_ARGUMENT, StringArgumentType.greedyString())
										.executes(context -> {
											Waypoint added = module.add(StringArgumentType.getString(context, NAME_ARGUMENT));
											context.getSource().sendFeedback(Component.literal(added == null ? Lang.t(NOT_ENABLED)
													: Lang.t(PREFIX) + "\"" + added.name() + Lang.t("\" kaydedildi: §e") + added.x() + " " + added.y() + " " + added.z()));
											return added == null ? 0 : 1;
										})))
						.then(ClientCommands.literal("at")
								.then(ClientCommands.argument("x", IntegerArgumentType.integer())
										.then(ClientCommands.argument("y", IntegerArgumentType.integer())
												.then(ClientCommands.argument("z", IntegerArgumentType.integer())
														.then(ClientCommands.argument(NAME_ARGUMENT, StringArgumentType.greedyString())
																.executes(context -> {
																	Waypoint added = module.addAt(StringArgumentType.getString(context, NAME_ARGUMENT),
																			IntegerArgumentType.getInteger(context, "x"), IntegerArgumentType.getInteger(context, "y"),
																			IntegerArgumentType.getInteger(context, "z"));
																	context.getSource().sendFeedback(Component.literal(added == null ? Lang.t(NOT_ENABLED)
																			: Lang.t(PREFIX) + "\"" + added.name() + Lang.t("\" kaydedildi: §e") + added.x() + " " + added.y() + " " + added.z()
																					+ " §f(" + module.alertRange() + Lang.t(" blok yaklaşınca bildirim)")));
																	return added == null ? 0 : 1;
																}))))))
						.then(ClientCommands.literal("alert")
								.then(ClientCommands.argument(NAME_ARGUMENT, StringArgumentType.greedyString())
										.suggests(names)
										.executes(context -> {
											String name = StringArgumentType.getString(context, NAME_ARGUMENT);
											Waypoint toggled = module.toggleAlert(name);
											context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + (toggled == null
													? "\"" + name + Lang.t("\" adında bir nokta yok (modül açık mı?)")
													: "\"" + toggled.name() + Lang.t("\" bildirimi ") + (toggled.alert() ? Lang.t("§aaçık") : Lang.t("§ckapalı")))));
											return toggled == null ? 0 : 1;
										})))
						.then(ClientCommands.literal("del")
								.then(ClientCommands.argument(NAME_ARGUMENT, StringArgumentType.greedyString())
										.suggests(names)
										.executes(context -> {
											String name = StringArgumentType.getString(context, NAME_ARGUMENT);
											boolean removed = module.remove(name);
											context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + (removed
													? "\"" + name + Lang.t("\" silindi")
													: "\"" + name + Lang.t("\" adında bir nokta yok (modül açık mı?)"))));
											return removed ? 1 : 0;
										})))
						.then(ClientCommands.literal("list")
								.executes(context -> {
									if (!module.isEnabled()) {
										context.getSource().sendFeedback(Component.literal(Lang.t(NOT_ENABLED)));
										return 0;
									}
									List<Waypoint> waypoints = module.waypoints();
									StringBuilder message = new StringBuilder(Lang.t(PREFIX) + Lang.count(waypoints.size(), " nokta"));
									for (Waypoint waypoint : waypoints) {
										message.append("\n§f").append(waypoint.name()).append(" §e")
												.append(waypoint.x()).append(' ').append(waypoint.y()).append(' ').append(waypoint.z());
										if (waypoint.alert()) {
											message.append(Lang.t(" §b(bildirim)"));
										}
									}
									context.getSource().sendFeedback(Component.literal(message.toString()));
									return waypoints.size();
								}))
						// Ölüm geçmişi modül kapalıyken de okunur: kayıt diskte durur
						.then(ClientCommands.literal("deaths")
								.executes(context -> {
									List<String> deaths = DeathLog.recent(context.getSource().getClient(), DEATHS_SHOWN);
									StringBuilder message = new StringBuilder(Lang.t(PREFIX) + (deaths.isEmpty() ? Lang.t("kayıtlı ölüm yok") : Lang.t("son ") + Lang.count(deaths.size(), " ölüm")));
									for (String death : deaths) {
										message.append("\n§e").append(death);
									}
									context.getSource().sendFeedback(Component.literal(message.toString()));
									return deaths.size();
								}))
						.then(ClientCommands.literal("clear")
								.executes(context -> {
									int removed = module.clear();
									context.getSource().sendFeedback(Component.literal(removed < 0 ? Lang.t(NOT_ENABLED) : Lang.t(PREFIX) + Lang.count(removed, " nokta silindi")));
									return Math.max(removed, 0);
								}))));
	}
}
