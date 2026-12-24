package com.emre.basefinder.donut;

import com.emre.basefinder.config.WorldFiles;
import net.fabricmc.loader.api.FabricLoader;

import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Donut Çarkı'nın dilimleri ve kalıcı kaydı (config/basefinder/wheel.txt). Her satır bir dilimdir:
 * "Etiket = eylem". Eylem "/" ile başlıyorsa komut, "modül:" ile başlıyorsa o modülü açıp kapatma,
 * diğer her şey sohbet mesajıdır. Dosya düz metindir: oyun dışında da düzenlenebilir.
 */
public final class DonutWheel {
	/** Çarka sığan en fazla dilim; daha fazlasında etiketler üst üste biner. */
	public static final int MAX_ENTRIES = 10;
	public static final String MODULE_PREFIX = "modül:";
	private static final String SEPARATOR = "=";
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("basefinder").resolve("wheel.txt");

	public record Entry(String label, String action) {
		/** Eylem bir modülü açıp kapatıyorsa modülün kimliği; değilse null. */
		public @Nullable String moduleId() {
			return action.startsWith(MODULE_PREFIX) ? action.substring(MODULE_PREFIX.length()).trim() : null;
		}
	}

	private static final List<Entry> DEFAULTS = List.of(
			new Entry("Ev 1", "/home 1"),
			new Entry("Ev 2", "/home 2"),
			new Entry("RTP", "/rtp eu central"),
			new Entry("Base Finder", MODULE_PREFIX + "basefinder"),
			new Entry("Block ESP", MODULE_PREFIX + "blockesp"),
			new Entry("Oto Satış", MODULE_PREFIX + "autosell"),
			new Entry("Farm Optimizer", MODULE_PREFIX + "farmoptimizer"));

	private final List<Entry> entries = new ArrayList<>();

	public DonutWheel() {
		load();
	}

	public List<Entry> entries() {
		return Collections.unmodifiableList(entries);
	}

	/** Dosyadan okur; dosya yoksa ya da içinde geçerli satır yoksa varsayılan dilimlerle başlar. */
	public void load() {
		entries.clear();
		for (String line : WorldFiles.readLines(FILE)) {
			Entry entry = parse(line);
			if (entry != null && entries.size() < MAX_ENTRIES) {
				entries.add(entry);
			}
		}
		if (entries.isEmpty()) {
			entries.addAll(DEFAULTS);
		}
	}

	/** "Etiket = eylem" satırını dilime çevirir; biçim bozuksa null. */
	public static @Nullable Entry parse(String line) {
		int split = line.indexOf(SEPARATOR);
		if (split <= 0) {
			return null;
		}
		String label = line.substring(0, split).trim();
		String action = line.substring(split + 1).trim();
		return label.isEmpty() || action.isEmpty() ? null : new Entry(label, action);
	}

	/**
	 * Dilimi ekler; aynı etiketli dilim varsa yerini alır.
	 *
	 * @return eklendi mi (çark doluysa eklenmez)
	 */
	public boolean put(Entry entry) {
		for (int i = 0; i < entries.size(); i++) {
			if (entries.get(i).label().equalsIgnoreCase(entry.label())) {
				entries.set(i, entry);
				save();
				return true;
			}
		}
		if (entries.size() >= MAX_ENTRIES) {
			return false;
		}
		entries.add(entry);
		save();
		return true;
	}

	/** @return bu etikette bir dilim vardı ve silindi mi */
	public boolean remove(String label) {
		boolean removed = entries.removeIf(entry -> entry.label().equalsIgnoreCase(label.trim()));
		if (removed) {
			save();
		}
		return removed;
	}

	/** Varsayılan dilimlere döner. */
	public void reset() {
		entries.clear();
		entries.addAll(DEFAULTS);
		save();
	}

	private void save() {
		List<String> lines = new ArrayList<>(entries.size());
		for (Entry entry : entries) {
			lines.add(entry.label() + " " + SEPARATOR + " " + entry.action());
		}
		WorldFiles.writeLines(FILE, lines);
	}
}
