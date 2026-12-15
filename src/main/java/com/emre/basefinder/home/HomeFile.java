package com.emre.basefinder.home;

import com.emre.basefinder.config.WorldFiles;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Sunucuya kurulan home'ların diskteki kaydı, dünya ve boyut başına config/basefinder/homes/ altında.
 * Her satır "x y z isim"; sıra kurulma sırasıdır, en son kurulan en sondadır.
 */
public final class HomeFile {
	private static final String FOLDER = "homes";
	private static final int FIELDS_BEFORE_NAME = 3;

	private HomeFile() {
	}

	public record Home(String name, int x, int y, int z) {
	}

	public static Path resolve(Minecraft mc, ResourceKey<Level> dimension) {
		return WorldFiles.resolve(FOLDER, mc, dimension);
	}

	public static List<Home> read(Path file) {
		List<Home> homes = new ArrayList<>();
		for (String line : WorldFiles.readLines(file)) {
			String[] parts = line.trim().split("\\s+", FIELDS_BEFORE_NAME + 1);
			if (parts.length <= FIELDS_BEFORE_NAME) {
				continue;
			}
			try {
				homes.add(new Home(parts[FIELDS_BEFORE_NAME], Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
			} catch (NumberFormatException ignored) {
				// Bozuk satır: atla, gerisini oku
			}
		}
		return homes;
	}

	public static void write(Path file, List<Home> homes) {
		List<String> lines = new ArrayList<>(homes.size());
		for (Home home : homes) {
			lines.add(home.x() + " " + home.y() + " " + home.z() + " " + home.name());
		}
		WorldFiles.writeLines(file, lines);
	}
}
