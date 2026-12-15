package com.emre.basefinder.command;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.modules.BlockEspModule;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.commands.arguments.blocks.BlockInput;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

import java.util.stream.Collectors;

/**
 * /blockesp add|remove &lt;blok&gt;, /blockesp list, /blockesp clear
 * Client komutudur: sunucuya gönderilmez, sadece bu oyuncuda çalışır. Blok adı Tab ile tamamlanır.
 */
public final class BlockEspCommand {
	private static final String BLOCK_ARGUMENT = "block";

	private BlockEspCommand() {
	}

	/** @param onChanged liste değişince çağrılır (config'i kaydetmek için) */
	public static void register(BlockEspModule module, Runnable onChanged) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("blockesp")
						.then(ClientCommands.literal("add")
								.then(ClientCommands.argument(BLOCK_ARGUMENT, BlockStateArgument.block(buildContext))
										.executes(context -> {
											Block block = blockArgument(context);
											boolean added = module.addBlock(block);
											return report(context, onChanged, added, nameOf(block) + (added ? Lang.t(" eklendi") : Lang.t(" zaten listede")));
										})))
						.then(ClientCommands.literal("remove")
								.then(ClientCommands.argument(BLOCK_ARGUMENT, BlockStateArgument.block(buildContext))
										.executes(context -> {
											Block block = blockArgument(context);
											boolean removed = module.removeBlock(block);
											return report(context, onChanged, removed, nameOf(block) + (removed ? Lang.t(" çıkarıldı") : Lang.t(" listede yok")));
										})))
						.then(ClientCommands.literal("clear")
								.executes(context -> {
									module.clearBlocks();
									return report(context, onChanged, true, Lang.t("Liste temizlendi"));
								}))
						.then(ClientCommands.literal("list")
								.executes(context -> {
									String names = module.blocks().stream().map(BlockEspCommand::nameOf).collect(Collectors.joining(", "));
									context.getSource().sendFeedback(Component.literal(
											"Block ESP (" + module.blocks().size() + "): " + (names.isEmpty() ? Lang.t("boş") : names)));
									return module.blocks().size();
								}))));
	}

	private static Block blockArgument(CommandContext<FabricClientCommandSource> context) {
		// BlockStateArgument.getBlock sunucu komut kaynağı ister; client'ta argümanı doğrudan okuyoruz
		return context.getArgument(BLOCK_ARGUMENT, BlockInput.class).getState().getBlock();
	}

	private static String nameOf(Block block) {
		return BuiltInRegistries.BLOCK.getKey(block).getPath();
	}

	private static int report(CommandContext<FabricClientCommandSource> context, Runnable onChanged, boolean changed, String message) {
		if (changed) {
			onChanged.run();
		}
		context.getSource().sendFeedback(Component.literal("Block ESP: " + message));
		return changed ? 1 : 0;
	}
}
