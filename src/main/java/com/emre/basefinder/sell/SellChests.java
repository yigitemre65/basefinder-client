package com.emre.basefinder.sell;

import com.emre.basefinder.config.WorldFiles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Satışa kayıtlı sandıklar (ör. farmın ganimet sandıkları), dünya ve boyut başına bir dosyada: her satır "x y z".
 * Oto satış bunları sırayla boşaltır; /sat ekle, /sat sil ile yönetilir.
 */
public final class SellChests {
	private static final String FOLDER = "sell";

	private final List<BlockPos> chests = new ArrayList<>();
	private Path loadedFile;

	/** Bu dünyanın kayıtlı sandıkları (dünya değiştiyse dosyadan yeniden okunur). */
	public List<BlockPos> all(Minecraft mc, ClientLevel level) {
		ensureLoaded(mc, level);
		return List.copyOf(chests);
	}

	/** @return yeni eklendiyse true (zaten kayıtlıysa false) */
	public boolean add(Minecraft mc, ClientLevel level, BlockPos pos) {
		ensureLoaded(mc, level);
		if (chests.contains(pos)) {
			return false;
		}
		chests.add(pos.immutable());
		save();
		return true;
	}

	public boolean remove(Minecraft mc, ClientLevel level, BlockPos pos) {
		ensureLoaded(mc, level);
		boolean removed = chests.remove(pos);
		if (removed) {
			save();
		}
		return removed;
	}

	public int clear(Minecraft mc, ClientLevel level) {
		ensureLoaded(mc, level);
		int count = chests.size();
		chests.clear();
		save();
		return count;
	}

	private void ensureLoaded(Minecraft mc, ClientLevel level) {
		Path file = WorldFiles.resolve(FOLDER, mc, level);
		if (file.equals(loadedFile)) {
			return;
		}
		loadedFile = file;
		chests.clear();
		for (String line : WorldFiles.readLines(file)) {
			String[] parts = line.trim().split("\\s+");
			if (parts.length != 3) {
				continue;
			}
			try {
				chests.add(new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
			} catch (NumberFormatException ignored) {
				// Bozuk satır: atla
			}
		}
	}

	private void save() {
		List<String> lines = new ArrayList<>(chests.size());
		for (BlockPos pos : chests) {
			lines.add(pos.getX() + " " + pos.getY() + " " + pos.getZ());
		}
		WorldFiles.writeLines(loadedFile, lines);
	}
}
