package com.emre.basefinder.command;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.donut.DonutWheel;
import com.emre.basefinder.modules.DonutWheelModule;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * /wheel add &lt;etiket&gt; = &lt;eylem&gt;: çarka dilim ekler (aynı etiket varsa yerini alır). Eylem bir komut (/home 1),
 * bir modül (modül:basefinder) ya da sohbet mesajı olabilir.
 * /wheel del &lt;etiket&gt;: dilimi siler. /wheel list: dilimleri yazar. /wheel reset: varsayılan dilimlere döner.
 * Client komutudur: sunucuya gönderilmez, sadece bu oyuncuda çalışır.
 */
public final class WheelCommand {
	private static final String PREFIX = "Donut Çarkı: ";
	private static final String ENTRY_ARGUMENT = "dilim";
	private static final String LABEL_ARGUMENT = "etiket";

	private WheelCommand() {
	}

	public static void register(DonutWheelModule module) {
		DonutWheel wheel = module.wheel();
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("wheel")
						.then(ClientCommands.literal("add")
								.then(ClientCommands.argument(ENTRY_ARGUMENT, StringArgumentType.greedyString())
										.executes(context -> {
											DonutWheel.Entry entry = DonutWheel.parse(StringArgumentType.getString(context, ENTRY_ARGUMENT));
											if (entry == null) {
												context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + Lang.t("biçim: /wheel add Etiket = /komut  §7(ya da = ")
														+ DonutWheel.MODULE_PREFIX + "basefinder)"));
												return 0;
											}
											boolean added = wheel.put(entry);
											context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + (added
													? "\"" + entry.label() + Lang.t("\" eklendi: §e") + entry.action()
													: Lang.t("çark dolu (") + DonutWheel.MAX_ENTRIES + Lang.t(" dilim); önce /wheel del ile yer aç"))));
											return added ? 1 : 0;
										})))
						.then(ClientCommands.literal("del")
								.then(ClientCommands.argument(LABEL_ARGUMENT, StringArgumentType.greedyString())
										.suggests((context, builder) -> {
											for (DonutWheel.Entry entry : wheel.entries()) {
												builder.suggest(entry.label());
											}
											return builder.buildFuture();
										})
										.executes(context -> {
											String label = StringArgumentType.getString(context, LABEL_ARGUMENT);
											boolean removed = wheel.remove(label);
											context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + (removed
													? "\"" + label + Lang.t("\" silindi")
													: "\"" + label + Lang.t("\" adında bir dilim yok"))));
											return removed ? 1 : 0;
										})))
						.then(ClientCommands.literal("list")
								.executes(context -> {
									List<DonutWheel.Entry> entries = wheel.entries();
									StringBuilder message = new StringBuilder(Lang.t(PREFIX) + Lang.count(entries.size(), " dilim"));
									for (DonutWheel.Entry entry : entries) {
										message.append("\n§f").append(entry.label()).append(" §7= §e").append(entry.action());
									}
									context.getSource().sendFeedback(Component.literal(message.toString()));
									return entries.size();
								}))
						.then(ClientCommands.literal("reset")
								.executes(context -> {
									wheel.reset();
									context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + Lang.t("varsayılan dilimlere dönüldü")));
									return 1;
								}))));
	}
}
