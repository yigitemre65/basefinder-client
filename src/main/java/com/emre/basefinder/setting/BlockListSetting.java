package com.emre.basefinder.setting;

import com.emre.basefinder.i18n.Lang;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Blok kümesi ayarı. Config'de "minecraft:diamond_ore,minecraft:ancient_debris" biçiminde saklanır.
 * ClickGUI'de blok seçici ekranıyla (BlockPickerScreen) veya /blockesp komutuyla değiştirilir.
 */
public class BlockListSetting extends Setting<Set<Block>> {
	private Runnable changeListener = () -> {
	};

	/** Varsayılan bloklar. Değer kümesi yerinde değiştiği için üst sınıfın sakladığı "varsayılan" aynı nesnedir; ayrı kopya şart. */
	private final List<Block> defaults;

	public BlockListSetting(String id, String name, List<Block> defaults) {
		super(id, name, new LinkedHashSet<>(defaults));
		this.defaults = List.copyOf(defaults);
	}

	@Override
	public void reset() {
		boolean changed = !isDefault();
		value.clear();
		value.addAll(defaults);
		notifyIf(changed);
	}

	@Override
	public boolean isDefault() {
		return value.size() == defaults.size() && value.containsAll(defaults);
	}

	/** Liste kullanıcı tarafından değiştirildiğinde çağrılır (config yüklenirken değil). */
	public void setChangeListener(Runnable changeListener) {
		this.changeListener = changeListener;
	}

	public boolean contains(Block block) {
		return value.contains(block);
	}

	public boolean add(Block block) {
		return notifyIf(value.add(block));
	}

	public boolean remove(Block block) {
		return notifyIf(value.remove(block));
	}

	public void clear() {
		boolean hadBlocks = !value.isEmpty();
		value.clear();
		notifyIf(hadBlocks);
	}

	private boolean notifyIf(boolean changed) {
		if (changed) {
			changeListener.run();
		}
		return changed;
	}

	@Override
	public String display() {
		return Lang.count(value.size(), " blok");
	}

	@Override
	public String serialize() {
		return value.stream()
				.map(block -> BuiltInRegistries.BLOCK.getKey(block).toString())
				.collect(Collectors.joining(","));
	}

	@Override
	public void deserialize(String raw) {
		Set<Block> parsed = new LinkedHashSet<>();
		for (String part : raw.split(",")) {
			Identifier id = Identifier.tryParse(part.trim());
			// Bilinmeyen id'ler (kaldırılmış mod bloğu vb.) sessizce atlanır
			if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
				parsed.add(BuiltInRegistries.BLOCK.getValue(id));
			}
		}
		value = parsed;
	}
}
