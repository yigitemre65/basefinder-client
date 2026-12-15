package com.emre.basefinder.waypoint;

import com.emre.basefinder.config.WorldFiles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Waypoint'lerin diskteki kaydı, dünya ve boyut başına config/basefinder/waypoints/ altında.
 * Her satır "x y z tip isim": tip normal nokta için "-", ölüm noktası için "D", yaklaşınca bildirim veren nokta
 * için "A"; isim satırın geri kalanıdır.
 */
public final class WaypointFile {
	private static final String FOLDER = "waypoints";
	private static final String NORMAL = "-";
	private static final String DEATH = "D";
	private static final String ALERT = "A";
	/** İsimden önceki alan sayısı; isim boşluk içerebildiği için satırın geri kalanının tamamıdır. */
	private static final int FIELDS_BEFORE_NAME = 4;

	private WaypointFile() {
	}

	public static Path resolve(Minecraft mc, ClientLevel level) {
		return WorldFiles.resolve(FOLDER, mc, level);
	}

	public static Path resolve(Minecraft mc, ResourceKey<Level> dimension) {
		return WorldFiles.resolve(FOLDER, mc, dimension);
	}

	public static List<Waypoint> read(Path file) {
		List<Waypoint> waypoints = new ArrayList<>();
		for (String line : WorldFiles.readLines(file)) {
			String[] parts = line.trim().split("\\s+", FIELDS_BEFORE_NAME + 1);
			if (parts.length <= FIELDS_BEFORE_NAME) {
				continue;
			}
			try {
				waypoints.add(new Waypoint(parts[FIELDS_BEFORE_NAME], Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
						Integer.parseInt(parts[2]), DEATH.equals(parts[3]), ALERT.equals(parts[3])));
			} catch (NumberFormatException ignored) {
				// Bozuk satır: atla, gerisini oku
			}
		}
		return waypoints;
	}

	public static void write(Path file, List<Waypoint> waypoints) {
		List<String> lines = new ArrayList<>(waypoints.size());
		for (Waypoint waypoint : waypoints) {
			lines.add(waypoint.x() + " " + waypoint.y() + " " + waypoint.z() + " " + type(waypoint) + " " + waypoint.name());
		}
		WorldFiles.writeLines(file, lines);
	}

	private static String type(Waypoint waypoint) {
		if (waypoint.death()) {
			return DEATH;
		}
		return waypoint.alert() ? ALERT : NORMAL;
	}
}
