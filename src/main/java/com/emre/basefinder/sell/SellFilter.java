package com.emre.basefinder.sell;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bir eşyanın satılıp satılmayacağına karar verir. Satış modülünün bütün yolları (envanter, sandık) aynı kuralı kullanır.
 *
 * Liste kuralları virgülle ayrılır, "minecraft:" öneki yazılmasa da olur. Yıldız joker: "*shulker_box" sonu, "raw_*" başı,
 * "*ore*" içi eşleşir. "Yalnızca bunları sat" listesi boşsa her şey aday sayılır; "Satılmayacaklar" her zaman önce gelir.
 */
public final class SellFilter {
	/** Sunucunun satış aletleri: kendileri asla satılmaz (adlarında bu sözcükler geçer). */
	private static final String[] SELL_TOOL_NAMES = {"sell axe", "sell wand"};

	private final List<Rule> keep;
	private final List<Rule> only;
	private final boolean protectEnchanted;
	private final boolean protectNamed;
	private final boolean stackableOnly;

	public SellFilter(String keepList, String onlyList, boolean protectEnchanted, boolean protectNamed, boolean stackableOnly) {
		this.keep = parse(keepList);
		this.only = parse(onlyList);
		this.protectEnchanted = protectEnchanted;
		this.protectNamed = protectNamed;
		this.stackableOnly = stackableOnly;
	}

	public boolean sellable(ItemStack stack) {
		if (stack.isEmpty() || isSellTool(stack)) {
			return false;
		}
		if (stackableOnly && !stack.isStackable()) {
			return false;
		}
		if (protectEnchanted && stack.isEnchanted()) {
			return false;
		}
		if (protectNamed && stack.has(DataComponents.CUSTOM_NAME)) {
			return false;
		}
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (matchesAny(keep, id)) {
			return false;
		}
		return only.isEmpty() || matchesAny(only, id);
	}

	/** DonutSMP'nin Sell Axe'i gibi, sandığa vurunca içini satan alet mi (ada bakılır, eşya türü önemsiz). */
	public static boolean isSellTool(ItemStack stack) {
		if (stack.isEmpty() || !stack.has(DataComponents.CUSTOM_NAME)) {
			return false;
		}
		String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
		for (String tool : SELL_TOOL_NAMES) {
			if (name.contains(tool)) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchesAny(List<Rule> rules, String id) {
		for (Rule rule : rules) {
			if (rule.matches(id)) {
				return true;
			}
		}
		return false;
	}

	static List<Rule> parse(String list) {
		List<Rule> rules = new ArrayList<>();
		for (String raw : list.split("[,;\\s]+")) {
			String entry = raw.trim().toLowerCase(Locale.ROOT);
			if (entry.startsWith("minecraft:")) {
				entry = entry.substring("minecraft:".length());
			}
			boolean prefix = entry.startsWith("*");
			boolean suffix = entry.endsWith("*");
			String core = entry.replace("*", "");
			if (!core.isEmpty()) {
				rules.add(new Rule(core, prefix, suffix));
			}
		}
		return rules;
	}

	/** wildcardStart: başında yıldız var (sonu eşleşir); wildcardEnd: sonunda yıldız var (başı eşleşir). */
	record Rule(String core, boolean wildcardStart, boolean wildcardEnd) {
		boolean matches(String id) {
			if (wildcardStart && wildcardEnd) {
				return id.contains(core);
			}
			if (wildcardStart) {
				return id.endsWith(core);
			}
			if (wildcardEnd) {
				return id.startsWith(core);
			}
			return id.equals(core);
		}
	}
}
