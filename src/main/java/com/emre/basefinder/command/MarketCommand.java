package com.emre.basefinder.command;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.donut.DonutLedger;
import com.emre.basefinder.market.MarketListing;
import com.emre.basefinder.modules.MarketModule;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

/**
 * /market: izleyicinin durumu ve şu anki fırsatlar.
 * /market key &lt;anahtar&gt;: DonutSMP API anahtarını kaydeder (oyunda /api ile alınır).
 * Client komutudur: sunucuya gönderilmez, anahtar da sohbete düşmez.
 */
public final class MarketCommand {
	private static final String PREFIX = "Market: ";
	private static final String KEY_ARGUMENT = "anahtar";

	private MarketCommand() {
	}

	/** @param save anahtar değişince config'i yazan çağrı */
	public static void register(MarketModule module, Runnable save) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("market")
						.executes(context -> {
							StringBuilder message = new StringBuilder(Lang.t(PREFIX) + module.status());
							for (MarketModule.Deal deal : module.deals()) {
								MarketListing listing = deal.listing();
								message.append("\n§f").append(listing.count()).append(" ").append(listing.name())
										.append(" §a").append(DonutLedger.formatMoney(listing.price()))
										.append(" §7(-%").append(deal.discount()).append(") §f/ah ").append(listing.seller());
							}
							if (!module.isEnabled()) {
								message.append(Lang.t("\n§cModül kapalı (/bf market)"));
							}
							context.getSource().sendFeedback(Component.literal(message.toString()));
							return 1;
						})
						.then(ClientCommands.literal("key")
								.then(ClientCommands.argument(KEY_ARGUMENT, StringArgumentType.greedyString())
										.executes(context -> {
											module.setApiKey(StringArgumentType.getString(context, KEY_ARGUMENT));
											save.run();
											context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + Lang.t("API anahtarı kaydedildi; açmak için /bf market")));
											return 1;
										})))));
	}
}
