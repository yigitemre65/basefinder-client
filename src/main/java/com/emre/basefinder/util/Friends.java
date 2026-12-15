package com.emre.basefinder.util;

import com.emre.basefinder.BaseFinderClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Arkadaş listesi ({@code config/basefinder/friends.txt}, satır başına bir oyuncu adı) ve takım arkadaşı kontrolü.
 * Friends ve Teams modülleri açıkken savaş modülleri bu oyunculara vurmaz (bkz. TargetFilter).
 */
public final class Friends {
	private static final Set<String> NAMES = new TreeSet<>();
	private static boolean loaded;
	/** Friends modülü açık mı (modül kendisi yazar). */
	private static boolean protectFriends;
	/** Teams modülü açık mı. */
	private static boolean protectTeam;

	private Friends() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("basefinder").resolve("friends.txt");
	}

	private static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			if (Files.exists(file())) {
				for (String line : Files.readAllLines(file(), StandardCharsets.UTF_8)) {
					if (!line.isBlank()) {
						NAMES.add(line.trim().toLowerCase(Locale.ROOT));
					}
				}
			}
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Arkadaş listesi okunamadı", e);
		}
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.write(file(), NAMES, StandardCharsets.UTF_8);
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Arkadaş listesi kaydedilemedi", e);
		}
	}

	public static boolean isFriend(String name) {
		load();
		return NAMES.contains(name.toLowerCase(Locale.ROOT));
	}

	/** Listede varsa çıkarır, yoksa ekler; eklendiyse true. */
	public static boolean toggle(String name) {
		load();
		String key = name.toLowerCase(Locale.ROOT);
		boolean added = NAMES.add(key);
		if (!added) {
			NAMES.remove(key);
		}
		save();
		return added;
	}

	public static Set<String> names() {
		load();
		return NAMES;
	}

	public static void setFriendProtection(boolean value) {
		protectFriends = value;
	}

	public static void setTeamProtection(boolean value) {
		protectTeam = value;
	}

	/** Bu varlığa savaş modülleri dokunmasın mı (arkadaş ya da takım arkadaşı)? */
	public static boolean protects(Entity entity) {
		if (!(entity instanceof Player player)) {
			return false;
		}
		if (protectFriends && isFriend(player.getGameProfile().name())) {
			return true;
		}
		if (protectTeam) {
			LocalPlayer self = Minecraft.getInstance().player;
			PlayerTeam team = self == null ? null : self.getTeam();
			return team != null && team == player.getTeam();
		}
		return false;
	}
}
