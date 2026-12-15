package com.emre.basefinder.command;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.donut.DonutLedger;
import com.emre.basefinder.modules.DonutModule;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * /donut: alışveriş defterinin özeti ve en çok kazandıran eşyalar.
 * /donut price &lt;eşya&gt;: o eşyayı kaça listeleyip sattığın ve kaça aldığın (ör. /donut price emerald).
 * /donut reset: defteri siler.
 * Client komutudur: sunucuya gönderilmez, sadece bu oyuncuda çalışır.
 */
public final class DonutCommand {
	private static final String PREFIX = "Donut: ";
	private static final String ITEM_ARGUMENT = "eşya";
	private static final int TOP_SELLERS = 5;
	private static final int MAX_PRICE_RESULTS = 6;

	private DonutCommand() {
	}

	public static void register(DonutModule module) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("donut")
						.executes(context -> {
							DonutLedger ledger = module.ledger();
							StringBuilder message = new StringBuilder(Lang.t(PREFIX) + Lang.t("alışveriş defteri"));
							message.append(Lang.t("\n§fSatış: §a")).append(DonutLedger.formatMoney(ledger.salesTotal())).append(" §7(").append(ledger.salesCount()).append(Lang.t(" satış)"));
							if (ledger.deliveredTotal() > 0) {
								message.append(Lang.t("\n§fTeslim: §a")).append(DonutLedger.formatMoney(ledger.deliveredTotal()));
							}
							message.append(Lang.t("\n§fAlım: §c")).append(DonutLedger.formatMoney(ledger.spentTotal())).append(" §7(").append(ledger.purchaseCount()).append(Lang.t(" alım)"));
							message.append(Lang.t("\n§fKâr: §e")).append(DonutLedger.formatMoney(ledger.net()));
							if (ledger.shards() > 0) {
								message.append("\n§fShard: §b+").append(ledger.shards());
							}
							List<DonutLedger.Item> top = ledger.topSellers(TOP_SELLERS);
							if (!top.isEmpty()) {
								message.append(Lang.t("\n§7En çok kazandıranlar:"));
								for (DonutLedger.Item item : top) {
									message.append("\n§f").append(item.name()).append(" §a").append(DonutLedger.formatMoney(item.soldTotal()))
											.append(" §7(").append(item.soldTimes()).append(Lang.t(" satış)"));
								}
							}
							if (!module.isEnabled()) {
								message.append(Lang.t("\n§cModül kapalı: yeni mesajlar deftere işlenmiyor (/bf donut)"));
							}
							context.getSource().sendFeedback(Component.literal(message.toString()));
							return 1;
						})
						.then(ClientCommands.literal("price")
								.then(ClientCommands.argument(ITEM_ARGUMENT, StringArgumentType.greedyString())
										.executes(context -> {
											String text = StringArgumentType.getString(context, ITEM_ARGUMENT);
											List<DonutLedger.Item> found = module.ledger().find(text);
											if (found.isEmpty()) {
												context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + "\"" + text + Lang.t("\" için kayıt yok")));
												return 0;
											}
											StringBuilder message = new StringBuilder(Lang.t(PREFIX) + "\"" + text + Lang.t("\" fiyatları"));
											for (DonutLedger.Item item : found.subList(0, Math.min(found.size(), MAX_PRICE_RESULTS))) {
												message.append("\n§f").append(item.name()).append("§7:");
												if (item.listedCount() > 0) {
													message.append(Lang.t(" son listeleme ")).append(item.listedCount()).append(Lang.t(" adet §e"))
															.append(DonutLedger.formatMoney(item.listedPrice())).append("§7;");
												}
												if (item.soldTimes() > 0) {
													message.append(" ").append(item.soldTimes()).append(Lang.t(" satış, ortalama §a"))
															.append(DonutLedger.formatMoney(item.soldTotal() / item.soldTimes())).append("§7;");
												}
												if (item.boughtUnits() > 0) {
													message.append(Lang.t(" alış tanesi §c")).append(DonutLedger.formatMoney(item.boughtTotal() / item.boughtUnits())).append("§7;");
												}
											}
											context.getSource().sendFeedback(Component.literal(message.toString()));
											return found.size();
										})))
						.then(ClientCommands.literal("reset")
								.executes(context -> {
									boolean done = module.reset();
									context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + (done ? Lang.t("defter silindi") : Lang.t("önce modülü aç (/bf donut)"))));
									return done ? 1 : 0;
								}))));
	}
}
