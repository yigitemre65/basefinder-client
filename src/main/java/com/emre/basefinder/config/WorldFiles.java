package com.emre.basefinder.config;

import com.emre.basefinder.BaseFinderClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * Dünya ve boyut başına tutulan kayıt dosyalarının (kalıntı hafızası, base kaydı) ortak kısmı:
 * dosya adı ve düz metin okuma / yazma. Hepsi config/basefinder/ altında durur.
 * Düz metin olması bilinçli: dosya oyun dışında da okunabilir, elle düzenlenebilir.
 */
public final class WorldFiles {
	private static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve("basefinder");
	public static final String EXTENSION = ".txt";

	private WorldFiles() {
	}

	/**
	 * Bu dünya ve boyutun, verilen alt klasördeki dosyası. Tek oyunculuda dünya adı, sunucuda adres kullanılır;
	 * aynı adı taşıyan iki tek oyunculu dünya aynı dosyayı paylaşır.
	 */
	public static Path resolve(String folder, Minecraft mc, ClientLevel level) {
		return resolve(folder, mc, level.dimension());
	}

	/** Bu dünyanın verilen boyutunun dosyası; o boyutta bulunulmasa da (ör. Nether'de ölüp dünyada doğunca). */
	public static Path resolve(String folder, Minecraft mc, ResourceKey<Level> level) {
		Identifier dimension = level.identifier();
		return file(folder, worldName(mc) + "_" + dimension.getNamespace() + "_" + dimension.getPath());
	}

	/** Bu dünyanın, bütün boyutları için ortak olan dosyası (ör. seed: boyuttan boyuta değişmez). */
	public static Path resolveWorld(String folder, Minecraft mc) {
		return file(folder, worldName(mc));
	}

	private static String worldName(Minecraft mc) {
		IntegratedServer local = mc.getSingleplayerServer();
		ServerData remote = mc.getCurrentServer();
		if (local != null) {
			return "sp_" + local.getWorldData().getLevelName();
		}
		return remote != null ? "mp_" + remote.ip : "unknown";
	}

	private static Path file(String folder, String name) {
		return ROOT.resolve(folder).resolve(name.replaceAll("[^A-Za-z0-9._-]", "_") + EXTENSION);
	}

	/** Aynı kaydın yan dosyası: "dünya.txt" -> "dünya.ek.txt". */
	public static Path sibling(Path file, String suffix) {
		String name = file.getFileName().toString();
		return file.resolveSibling(name.substring(0, name.length() - EXTENSION.length()) + suffix + EXTENSION);
	}

	/** Dosyanın satırları; dosya yoksa ya da okunamıyorsa boş liste. */
	public static List<String> readLines(Path file) {
		if (!Files.exists(file)) {
			return List.of();
		}
		try {
			return Files.readAllLines(file, StandardCharsets.UTF_8);
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Kayıt okunamadı: {}", file, e);
			return List.of();
		}
	}

	/**
	 * Önce geçici dosyaya yazıp sonra yerine taşır: yazarken oyun kapanırsa eski dosya bozulmaz.
	 * Yazılacak satır yoksa dosya silinir.
	 */
	public static void writeLines(Path file, List<String> lines) {
		try {
			if (lines.isEmpty()) {
				Files.deleteIfExists(file);
				return;
			}
			Files.createDirectories(file.getParent());
			Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
			try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
				for (String line : lines) {
					writer.write(line);
					writer.newLine();
				}
			}
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Kayıt kaydedilemedi: {}", file, e);
		}
	}
}
