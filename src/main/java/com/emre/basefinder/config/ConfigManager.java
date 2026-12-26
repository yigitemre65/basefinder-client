package com.emre.basefinder.config;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.setting.Setting;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

/**
 * Modüllerin açık/kapalı durumunu ve ayarlarını config/basefinder.properties dosyasında saklar.
 * Anahtar biçimi: "&lt;modül&gt;.enabled" ve "&lt;modül&gt;.&lt;ayar&gt;".
 * Ayrıca adlandırılmış profiller (ayar setleri) config/basefinder/profiles altında aynı biçimde saklanır.
 */
public class ConfigManager {
	private final ModuleManager modules;
	private final Path file = FabricLoader.getInstance().getConfigDir().resolve("basefinder.properties");
	private final Path profiles = FabricLoader.getInstance().getConfigDir().resolve("basefinder").resolve("profiles");
	private static final String PROFILE_SUFFIX = ".properties";
	private static final int MAX_PROFILE_NAME = 32;

	public ConfigManager(ModuleManager modules) {
		this.modules = modules;
	}

	public void load() {
		if (!Files.exists(file)) {
			// İlk kurulum: sadece varsayılan olarak açık gelen modüller açılır
			for (Module module : modules.all()) {
				module.setEnabled(module.enabledByDefault());
			}
			return;
		}

		Properties properties = new Properties();
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			properties.load(reader);
		} catch (IOException | IllegalArgumentException e) {
			// IllegalArgumentException: elle düzenlenmiş dosyada bozuk bir unicode kaçışı. İkisinde de varsayılanlarla devam edilir
			BaseFinderClient.LOGGER.warn("Config okunamadı, varsayılanlar kullanılıyor: {}", file, e);
			for (Module module : modules.all()) {
				module.setEnabled(module.enabledByDefault());
			}
			backUpUnreadable();
			return;
		}

		apply(properties);
	}

	/** Okunan anahtarları modüllere uygular: önce ayarlar, sonra favori ve açık/kapalı durumu. */
	private void apply(Properties properties) {
		for (Module module : modules.all()) {
			for (Setting<?> setting : module.settings()) {
				String raw = properties.getProperty(module.id() + "." + setting.id());
				if (raw != null) {
					setting.deserialize(raw);
				}
			}
			module.setFavorite(Boolean.parseBoolean(properties.getProperty(module.id() + ".favorite", "false")));
			// Ayarlar önce yüklenir ki onEnable doğru değerleri görsün
			if (module.persistsEnabled()) {
				module.setEnabled(module.alwaysOn() || Boolean.parseBoolean(properties.getProperty(module.id() + ".enabled", String.valueOf(module.enabledByDefault()))));
			}
		}
	}

	/**
	 * Okunamayan dosyayı yanına kopyalar: ilk ayar değişikliği dosyanın üstüne varsayılanları yazacak ve kullanıcının
	 * ayarları geri dönüşsüz kaybolacaktı. Kopyalanamazsa (dosya kilitliyse) yapılacak bir şey yok; sadece kaydedilir.
	 */
	private void backUpUnreadable() {
		Path backup = file.resolveSibling(file.getFileName() + ".bozuk");
		try {
			Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
			BaseFinderClient.LOGGER.warn("Okunamayan config yedeklendi: {}", backup);
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Okunamayan config yedeklenemedi: {}", file, e);
		}
	}

	public void save() {
		write(file, snapshot());
	}

	/** Bütün modüllerin şu anki durumu, dosyaya yazılacak biçimde. */
	private Properties snapshot() {
		Properties properties = new Properties();
		for (Module module : modules.all()) {
			if (module.persistsEnabled()) {
				properties.setProperty(module.id() + ".enabled", String.valueOf(module.isEnabled()));
			}
			if (module.isFavorite()) {
				properties.setProperty(module.id() + ".favorite", "true");
			}
			for (Setting<?> setting : module.settings()) {
				properties.setProperty(module.id() + "." + setting.id(), setting.serialize());
			}
		}

		return properties;
	}

	/**
	 * Kayıtlı bir profil (ayar seti): config/basefinder/profiles/&lt;ad&gt;.properties.
	 *
	 * @param enabledModules profilde açık kayıtlı modül sayısı (kartta gösterilir)
	 */
	public record Profile(String name, Path path, long modifiedMillis, int enabledModules) {
	}

	public Path profileDirectory() {
		return profiles;
	}

	/** Kayıtlı profiller, en son değiştirilen en üstte. Klasör yoksa boş liste. */
	public List<Profile> listProfiles() {
		if (!Files.isDirectory(profiles)) {
			return List.of();
		}
		List<Profile> found = new ArrayList<>();
		try (Stream<Path> files = Files.list(profiles)) {
			for (Path path : files.filter(p -> p.getFileName().toString().endsWith(PROFILE_SUFFIX)).toList()) {
				String fileName = path.getFileName().toString();
				Properties properties = read(path);
				int enabled = 0;
				for (String key : properties.stringPropertyNames()) {
					if (key.endsWith(".enabled") && Boolean.parseBoolean(properties.getProperty(key))) {
						enabled++;
					}
				}
				found.add(new Profile(fileName.substring(0, fileName.length() - PROFILE_SUFFIX.length()), path,
						Files.getLastModifiedTime(path).toMillis(), enabled));
			}
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Profiller okunamadı: {}", profiles, e);
		}
		found.sort(Comparator.comparingLong(Profile::modifiedMillis).reversed());
		return found;
	}

	/**
	 * Şu anki ayarları verilen adla profil olarak kaydeder (aynı adlı profilin üzerine yazar).
	 *
	 * @return kaydedildiyse true; ad geçersizse ya da yazılamadıysa false
	 */
	public boolean saveProfile(String name) {
		String safe = sanitize(name);
		if (safe.isEmpty()) {
			return false;
		}
		try {
			Files.createDirectories(profiles);
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Profil klasörü oluşturulamadı: {}", profiles, e);
			return false;
		}
		return write(profiles.resolve(safe + PROFILE_SUFFIX), snapshot());
	}

	/** Profili yükler: ayarlar ve açık modüller profildeki gibi olur, sonra asıl config'e de yazılır. */
	public boolean applyProfile(Profile profile) {
		Properties properties = read(profile.path());
		if (properties.isEmpty()) {
			return false;
		}
		apply(properties);
		save();
		return true;
	}

	public boolean deleteProfile(Profile profile) {
		try {
			return Files.deleteIfExists(profile.path());
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Profil silinemedi: {}", profile.path(), e);
			return false;
		}
	}

	/** Dosya adı olarak güvenli hale getirir: harf, rakam, boşluk, tire ve alt çizgi kalır; en fazla 32 karakter. */
	static String sanitize(String name) {
		String cleaned = name.trim().replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
		return cleaned.length() > MAX_PROFILE_NAME ? cleaned.substring(0, MAX_PROFILE_NAME).trim() : cleaned;
	}

	private static Properties read(Path path) {
		Properties properties = new Properties();
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			properties.load(reader);
		} catch (IOException | IllegalArgumentException e) {
			BaseFinderClient.LOGGER.warn("Profil okunamadı: {}", path, e);
		}
		return properties;
	}

	private static boolean write(Path target, Properties properties) {
		try (Writer writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
			properties.store(writer, "BaseFinder");
			return true;
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Config kaydedilemedi: {}", target, e);
			return false;
		}
	}
}
