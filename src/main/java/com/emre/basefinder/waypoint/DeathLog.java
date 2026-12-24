package com.emre.basefinder.waypoint;

import com.emre.basefinder.config.WorldFiles;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Bütün ölümlerin geçmişi, dünya başına tek dosyada (config/basefinder/deaths/). Waypoint'teki "Ölüm" noktası her
 * boyutta yalnızca son ölümü tutar ve yenisi eskisinin üstüne yazılır; burada hepsi tarih ve boyutla birlikte kalır.
 * Her satır "tarih saat boyut x y z".
 */
public final class DeathLog {
	private static final String FOLDER = "deaths";
	/** Bundan eski kayıtlar silinir: dosya sınırsız büyümesin. */
	private static final int MAX_ENTRIES = 200;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	private DeathLog() {
	}

	/**
	 * Ölümü geçmişe ekler. Son kayıt aynı yerdeyse eklemez: aynı ölüm hem ölüm anında hem de sunucu yeniden doğuşta
	 * (ve sonraki her girişte) bildirdiğinde bir kez yazılsın.
	 *
	 * @return yeni kayıt eklendiyse true
	 */
	public static boolean record(Minecraft mc, ResourceKey<Level> dimension, BlockPos pos) {
		Path file = WorldFiles.resolveWorld(FOLDER, mc);
		List<String> lines = new ArrayList<>(WorldFiles.readLines(file));
		String place = " " + dimensionName(dimension) + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
		if (!lines.isEmpty() && lines.get(lines.size() - 1).endsWith(place)) {
			return false;
		}
		lines.add(LocalDateTime.now().format(TIME) + place);
		if (lines.size() > MAX_ENTRIES) {
			lines = new ArrayList<>(lines.subList(lines.size() - MAX_ENTRIES, lines.size()));
		}
		WorldFiles.writeLines(file, lines);
		return true;
	}

	/** En yeni ölümler, yeniden eskiye. */
	public static List<String> recent(Minecraft mc, int limit) {
		List<String> lines = WorldFiles.readLines(WorldFiles.resolveWorld(FOLDER, mc));
		List<String> recent = new ArrayList<>(Math.min(limit, lines.size()));
		for (int i = lines.size() - 1; i >= 0 && recent.size() < limit; i--) {
			if (!lines.get(i).isBlank()) {
				recent.add(lines.get(i));
			}
		}
		return recent;
	}

	public static String dimensionName(ResourceKey<Level> dimension) {
		if (dimension == Level.NETHER) {
			return "Nether";
		}
		return dimension == Level.END ? "End" : "Dünya";
	}
}
