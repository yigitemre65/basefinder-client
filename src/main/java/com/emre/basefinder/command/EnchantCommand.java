package com.emre.basefinder.command;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.enchant.EnchantStations;
import com.emre.basefinder.enchant.EnchantTargets;
import com.emre.basefinder.modules.AutoEnchantModule;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * /buyu: Oto Büyü'nün hedef listesi ve sayaçları.
 * /buyu ekle &lt;büyü&gt; [seviye], /buyu sil &lt;büyü&gt;, /buyu temizle: hedef listesini düzenler (ClickGUI'deki metni
 * elle yazmaya gerek kalmasın).
 * /buyu liste: masadan çıkabilen bütün büyülerin kayıt adları ve en yüksek seviyeleri.
 * /buyu farm: oyuncunun durduğu yeri ve baktığı yönü XP farmının kesim noktası olarak kaydeder.
 * /buyu tas, /buyu masa: bakılan (yoksa en yakın) öğütme taşını / büyü masasını kaydeder.
 * /buyu yerler: kayıtlı yerler.
 */
public final class EnchantCommand {
	private static final String PREFIX = "Oto Büyü: ";
	private static final String ENCHANT_ARGUMENT = "buyu";
	private static final String LEVEL_ARGUMENT = "seviye";
	private static final int MAX_LEVEL = 10;

	private EnchantCommand() {
	}

	public static void register(AutoEnchantModule module, Runnable save) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("buyu")
						.executes(context -> {
							StringBuilder message = new StringBuilder(Lang.t(PREFIX) + module.enchantedCount() + Lang.t(" büyülendi, ")
									+ Lang.count(module.targetHits(), " hedef, ") + Lang.count(module.rerollCount(), " yenileme, ")
									+ Lang.count(module.levelsSpent(), " seviye harcandı")
									+ Lang.t("\n§aFortune kazma ") + module.fortunePickaxes() + Lang.t(", Silk Touch kazma ") + module.silkPickaxes());
							EnchantTargets targets = module.targets();
							if (targets.isEmpty()) {
								message.append(Lang.t("\n§7Hedef yok: her büyü kabul edilir"));
							}
							for (Map.Entry<String, Integer> entry : targets.entries().entrySet()) {
								message.append("\n§f").append(describe(entry.getKey(), entry.getValue()));
							}
							if (!module.isEnabled()) {
								message.append(Lang.t("\n§cModül kapalı (/bf autoenchant)"));
							}
							context.getSource().sendFeedback(Component.literal(message.toString()));
							return 1;
						})
						.then(ClientCommands.literal("ekle")
								.then(ClientCommands.argument(ENCHANT_ARGUMENT, StringArgumentType.word())
										.suggests((context, builder) -> {
											for (Holder.Reference<Enchantment> holder : tableEnchantments()) {
												builder.suggest(EnchantTargets.path(holder.getRegisteredName()));
											}
											return builder.buildFuture();
										})
										.executes(context -> add(context, module, save, 1))
										.then(ClientCommands.argument(LEVEL_ARGUMENT, IntegerArgumentType.integer(1, MAX_LEVEL))
												.executes(context -> add(context, module, save,
														IntegerArgumentType.getInteger(context, LEVEL_ARGUMENT))))))
						.then(ClientCommands.literal("sil")
								.then(ClientCommands.argument(ENCHANT_ARGUMENT, StringArgumentType.word())
										.suggests((context, builder) -> {
											for (String id : module.targets().entries().keySet()) {
												builder.suggest(id);
											}
											return builder.buildFuture();
										})
										.executes(context -> {
											String id = StringArgumentType.getString(context, ENCHANT_ARGUMENT);
											EnchantTargets targets = module.targets();
											boolean removed = targets.contains(id);
											if (removed) {
												module.setTargets(targets.without(id));
												save.run();
											}
											context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + (removed
													? describe(EnchantTargets.path(id), 1) + Lang.t(" listeden çıkarıldı")
													: "\"" + id + Lang.t("\" listede yok"))));
											return removed ? 1 : 0;
										})))
						.then(ClientCommands.literal("temizle")
								.executes(context -> {
									module.setTargets(EnchantTargets.parse(""));
									save.run();
									context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + Lang.t("hedef listesi boşaltıldı; artık her büyü kabul edilir")));
									return 1;
								}))
						.then(ClientCommands.literal("farm")
								.executes(context -> {
									Minecraft mc = Minecraft.getInstance();
									if (mc.player == null) {
										return 0;
									}
									module.stations().setFarm(mc, new EnchantStations.FarmSpot(mc.player.getYRot(), mc.player.getXRot(), mc.player.position()));
									context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + Lang.t("farm noktası kaydedildi: XP yetmezse burada durup bu yöne bakarak ")
											+ Lang.t("önüne gelen düşman moblara vurur")));
									return 1;
								}))
						.then(ClientCommands.literal("tas")
								.executes(context -> saveBlock(context, module, Blocks.GRINDSTONE)))
						.then(ClientCommands.literal("masa")
								.executes(context -> saveBlock(context, module, Blocks.ENCHANTING_TABLE)))
						.then(ClientCommands.literal("yerler")
								.executes(context -> {
									Minecraft mc = Minecraft.getInstance();
									EnchantStations stations = module.stations();
									EnchantStations.FarmSpot farm = stations.farm(mc);
									context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + Lang.t("kayıtlı yerler")
											+ Lang.t("\n§fMasa: ") + describe(stations.table(mc)) + " §7(/buyu masa)"
											+ Lang.t("\n§fÖğütme taşı: ") + describe(stations.grindstone(mc)) + " §7(/buyu tas)"
											+ "\n§fFarm: " + (farm == null ? Lang.t("§ckayıtlı değil") : describe(BlockPos.containing(farm.position()))) + " §7(/buyu farm)"));
									return 1;
								}))
						.then(ClientCommands.literal("liste")
								.executes(context -> {
									List<Holder.Reference<Enchantment>> available = tableEnchantments();
									StringBuilder message = new StringBuilder(Lang.t(PREFIX) + Lang.t("masadan çıkabilen ") + Lang.count(available.size(), " büyü"));
									for (Holder.Reference<Enchantment> holder : available) {
										message.append("\n§f").append(EnchantTargets.path(holder.getRegisteredName()))
												.append(" §7").append(holder.value().description().getString())
												.append(Lang.t(" (en fazla ")).append(holder.value().getMaxLevel()).append(')');
									}
									context.getSource().sendFeedback(Component.literal(message.toString()));
									return 1;
								}))));
	}

	private static int add(CommandContext<FabricClientCommandSource> context, AutoEnchantModule module, Runnable save, int level) {
		String id = EnchantTargets.path(StringArgumentType.getString(context, ENCHANT_ARGUMENT));
		Optional<Holder.Reference<Enchantment>> holder = find(id);
		if (holder.isEmpty()) {
			context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + "\"" + id + Lang.t("\" diye bir büyü yok (/buyu liste)")));
			return 0;
		}
		if (!holder.get().is(EnchantmentTags.IN_ENCHANTING_TABLE)) {
			context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + holder.get().value().description().getString()
					+ Lang.t(" masadan çıkmaz (hazine büyüsü); köylü ya da sandıktan bulunur")));
			return 0;
		}
		int capped = Math.min(level, holder.get().value().getMaxLevel());
		module.setTargets(module.targets().with(id, capped));
		save.run();
		context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + describe(id, capped) + Lang.t(" hedeflere eklendi")));
		return 1;
	}

	/** Nişangahın baktığı bloğu, o tür değilse oyuncuya en yakın olanını kaydeder. */
	private static int saveBlock(CommandContext<FabricClientCommandSource> context, AutoEnchantModule module, Block block) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return 0;
		}
		BlockPos pos = mc.hitResult instanceof BlockHitResult hit && mc.level.getBlockState(hit.getBlockPos()).is(block)
				? hit.getBlockPos()
				: EnchantStations.findNearby(mc, block);
		String name = block.getName().getString();
		if (pos == null) {
			context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + Lang.t("yakında ") + name + Lang.t(" yok; ona bakarak yeniden dene")));
			return 0;
		}
		if (block == Blocks.GRINDSTONE) {
			module.stations().setGrindstone(mc, pos);
		} else {
			module.stations().setTable(mc, pos);
		}
		context.getSource().sendFeedback(Component.literal(Lang.t(PREFIX) + name + Lang.t(" kaydedildi: ") + describe(pos)));
		return 1;
	}

	private static String describe(@Nullable BlockPos pos) {
		return pos == null ? Lang.t("§ckayıtlı değil") : pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
	}

	/** "Verimlilik IV+ (efficiency)": seviye 1 ise "her seviye" demektir, yazılmaz. */
	private static String describe(String id, int minLevel) {
		Optional<Holder.Reference<Enchantment>> holder = find(id);
		if (holder.isEmpty()) {
			return id + Lang.t(" §c(bilinmeyen büyü)");
		}
		String name = minLevel > 1
				? Enchantment.getFullname(holder.get(), minLevel).getString() + "+"
				: holder.get().value().description().getString();
		String warning = holder.get().is(EnchantmentTags.IN_ENCHANTING_TABLE) ? "" : Lang.t(" §c(masadan çıkmaz)");
		return name + " §7(" + id + ")" + warning;
	}

	private static Optional<Holder.Reference<Enchantment>> find(String id) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return Optional.empty();
		}
		return mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
				.listElements()
				.filter(holder -> EnchantTargets.path(holder.getRegisteredName()).equals(id))
				.findFirst();
	}

	private static List<Holder.Reference<Enchantment>> tableEnchantments() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return List.of();
		}
		return mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
				.listElements()
				.filter(holder -> holder.is(EnchantmentTags.IN_ENCHANTING_TABLE))
				.toList();
	}
}
