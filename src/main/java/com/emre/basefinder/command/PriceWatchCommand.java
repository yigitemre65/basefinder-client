package com.emre.basefinder.command;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.donut.DonutLedger;
import com.emre.basefinder.market.PriceWatch;
import com.emre.basefinder.modules.PriceWatchModule;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * /fiyat: takip edilen eşyanın görülen en ucuz ilanları.
 * /fiyat kontrol: /ah menüsünü hemen açıp okur (menü düzeni dosyaya da yazılır).
 */
public final class PriceWatchCommand {
	private static final String PREFIX = "Fiyat Takibi: ";
	private static final int LIST_LIMIT = 10;

	private PriceWatchCommand() {
	}

	public static void register(PriceWatchModule module) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("fiyat")
						.executes(context -> {
							List<PriceWatch.Sighting> cheapest = module.cheapest(LIST_LIMIT);
							StringBuilder message = new StringBuilder(Lang.t(PREFIX) + module.itemName() + Lang.t(", hedef ")
									+ DonutLedger.formatMoney(module.targetPrice()));
							if (cheapest.isEmpty()) {
								message.append(Lang.t("\n§7Henüz ilan görülmedi: /ah menüsünü aç ya da /fiyat kontrol"));
							}
							for (PriceWatch.Sighting sighting : cheapest) {
								message.append("\n§f").append(PriceWatchModule.describe(sighting));
							}
							if (!module.isEnabled()) {
								message.append(Lang.t("\n§cModül kapalı (/bf pricewatch)"));
							}
							context.getSource().sendFeedback(Component.literal(message.toString()));
							return 1;
						})
						.then(ClientCommands.literal("kontrol")
								.executes(context -> {
									boolean started = module.checkNow();
									context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + (started
											? Lang.t("/ah açılıyor...")
											: Lang.t("başlatılamadı (modül kapalı ya da kontrol sürüyor)"))));
									return started ? 1 : 0;
								}))));
	}
}
