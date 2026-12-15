package com.emre.basefinder.command;

import com.emre.basefinder.donut.DonutLedger;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.modules.AutoSellModule;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import java.util.List;

/**
 * /sat: bakılan sandığı (yoksa yakındaki kayıtlı sandıkları) satar.
 * /sat ekle | sil: bakılan sandığı kaydeder / kaydını siler. /sat liste, /sat temizle.
 * /sat dur: süren satışı durdurur. /sat durum: oturum geliri ve satılmayan türler; /sat sifirla bu listeyi boşaltır.
 */
public final class SellCommand {
	private static final String PREFIX = "Satış: ";

	private SellCommand() {
	}

	public static void register(AutoSellModule module) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("sat")
						.executes(context -> reply(context, module.sellNow(Minecraft.getInstance())))
						.then(ClientCommands.literal("ekle").executes(context -> {
							Minecraft mc = Minecraft.getInstance();
							BlockPos pos = AutoSellModule.lookedContainer(mc);
							if (pos == null) {
								return reply(context, Lang.t("Önce bir sandığa bak"));
							}
							return reply(context, module.chests().add(mc, mc.level, pos)
									? Lang.f("Sandık kaydedildi: %d %d %d", pos.getX(), pos.getY(), pos.getZ())
									: Lang.t("Bu sandık zaten kayıtlı"));
						}))
						.then(ClientCommands.literal("sil").executes(context -> {
							Minecraft mc = Minecraft.getInstance();
							BlockPos pos = AutoSellModule.lookedContainer(mc);
							if (pos == null) {
								return reply(context, Lang.t("Önce bir sandığa bak"));
							}
							return reply(context, module.chests().remove(mc, mc.level, pos)
									? Lang.t("Sandığın kaydı silindi")
									: Lang.t("Bu sandık kayıtlı değil"));
						}))
						.then(ClientCommands.literal("liste").executes(context -> {
							Minecraft mc = Minecraft.getInstance();
							List<BlockPos> chests = module.chests().all(mc, mc.level);
							StringBuilder text = new StringBuilder(Lang.f("%d kayıtlı sandık", chests.size()));
							for (BlockPos pos : chests) {
								boolean near = mc.player != null && mc.player.isWithinBlockInteractionRange(pos, 0.0);
								text.append("\n§f").append(pos.getX()).append(' ').append(pos.getY()).append(' ').append(pos.getZ())
										.append(near ? Lang.t(" §a(erişilebilir)") : "");
							}
							return reply(context, text.toString());
						}))
						.then(ClientCommands.literal("temizle").executes(context -> {
							Minecraft mc = Minecraft.getInstance();
							return reply(context, Lang.f("%d sandığın kaydı silindi", module.chests().clear(mc, mc.level)));
						}))
						.then(ClientCommands.literal("dur").executes(context ->
								reply(context, module.cancel(Minecraft.getInstance()) ? Lang.t("Satış durduruldu") : Lang.t("Süren satış yok"))))
						.then(ClientCommands.literal("durum").executes(context -> {
							StringBuilder text = new StringBuilder(Lang.f("Bu oturum: %s (%d satış)",
									DonutLedger.formatMoney(module.earnings().sessionTotal()), module.earnings().sessionSales()));
							if (!module.rejected().isEmpty()) {
								text.append(Lang.t("\n§7Satılmayanlar (bir daha alınmaz): "));
								int index = 0;
								for (Item item : module.rejected()) {
									text.append(index++ > 0 ? ", " : "").append(BuiltInRegistries.ITEM.getKey(item).getPath());
								}
								text.append(Lang.t("\n§7/sat sifirla ile yeniden denenir"));
							}
							if (!module.isEnabled()) {
								text.append(Lang.t("\n§7Oto satış kapalı; /sat ve Sat düğmesi yine çalışır (/bf autosell)"));
							}
							return reply(context, text.toString());
						}))
						.then(ClientCommands.literal("sifirla").executes(context -> {
							int count = module.rejected().size();
							module.rejected().clear();
							return reply(context, Lang.f("%d tür yeniden denenecek", count));
						}))));
	}

	private static int reply(CommandContext<FabricClientCommandSource> context, String text) {
		context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + text));
		return 1;
	}
}
