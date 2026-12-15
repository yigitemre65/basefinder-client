package com.emre.basefinder.scan;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.config.WorldFiles;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Taranan alan haritası: sunucunun bu dünyada (boyut başına) bize gönderdiği her chunk, kalıcı olarak.
 *
 * Base aramanın asıl sınırı sunucunun görüş mesafesi (DonutSMP'de ~13 chunk): onun ötesi hiç gelmez, yani bir yeri
 * taramanın tek yolu oradan geçmek. Bu kayıt "nereden geçtim" sorusunu cevaplar: Base Haritası taranmış yerleri
 * koyulaştırır, öneriler taranmamış bölgeleri seçer, aynı yer boşuna tekrar uçulmaz.
 *
 * Bellekte ve diskte 32x32 chunk'lık bölgeler halinde bit dizisi: bölge başına 3 katman x 1024 bit (yalnızca "görüldü" kullanılıyor; diğer ikisi eski Chunk Yaşı modülündendi, dosya biçimi bozulmasın diye yer tutuyor).
 * Dosya gzip'li ikili; config/basefinder/coverage/ altında, base kaydıyla aynı adla (.bin).
 */
public final class ChunkCoverage implements ChunkTracker.Listener {
	public static final int REGION_SHIFT = 5;
	public static final int REGION_CHUNKS = 1 << REGION_SHIFT;
	private static final int WORDS = REGION_CHUNKS * REGION_CHUNKS / 64;
	public static final int LAYER_SEEN = 0;
	private static final int REGION_LONGS = 3 * WORDS;
	private static final int FILE_MAGIC = 0x42464356;
	private static final int FILE_VERSION = 1;
	private static final String FOLDER = "coverage";
	private static final long SAVE_INTERVAL_MILLIS = 30_000L;

	private static @Nullable ChunkCoverage instance;

	private final Long2ObjectMap<long[]> regions = new Long2ObjectOpenHashMap<>();
	private @Nullable Path file;
	private boolean dirty;
	private long lastSave;

	public ChunkCoverage(ChunkTracker tracker) {
		tracker.addListener(this);
		instance = this;
	}

	public static @Nullable ChunkCoverage instance() {
		return instance;
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		ensureOpen();
		if (file != null) {
			set(ChunkPos.getX(chunkKey), ChunkPos.getZ(chunkKey), LAYER_SEEN, true);
		}
	}

	@Override
	public void onLevelChange() {
		save();
		file = null;
		regions.clear();
	}

	/** Her tick: değişiklik varsa arada bir diske yazar. */
	public void tick() {
		if (dirty && System.currentTimeMillis() - lastSave >= SAVE_INTERVAL_MILLIS) {
			save();
		}
	}

	/** Bu dünyanın kaydını açar (Base Haritası, Base Finder kapalıyken de okuyabilsin diye public). */
	public void ensureOpen() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return;
		}
		Path txt = WorldFiles.resolve(FOLDER, mc, mc.level);
		Path next = txt.resolveSibling(txt.getFileName().toString().replace(WorldFiles.EXTENSION, ".bin"));
		if (next.equals(file)) {
			return;
		}
		save();
		file = next;
		regions.clear();
		read(next);
	}

	// ---- Sorgular ----

	public boolean seen(int chunkX, int chunkZ) {
		return get(chunkX, chunkZ, LAYER_SEEN);
	}

	/** Bölgenin bit dizisi (katman ofsetleri LAYER_*); hiç görülmediyse null. Çizim için: diziyi değiştirmeyin. */
	public long @Nullable [] region(int regionX, int regionZ) {
		return regions.get(ChunkPos.pack(regionX, regionZ));
	}

	/** Bölgedeki bir katmanın kaç chunk'ı işaretli (0..1024). */
	public int count(int regionX, int regionZ, int layer) {
		long[] bits = region(regionX, regionZ);
		if (bits == null) {
			return 0;
		}
		int total = 0;
		for (int i = 0; i < WORDS; i++) {
			total += Long.bitCount(bits[layer + i]);
		}
		return total;
	}

	/** Bölge içindeki yerel chunk (0..31) bu katmanda işaretli mi? */
	public static boolean bit(long[] bits, int layer, int localX, int localZ) {
		int index = localZ << REGION_SHIFT | localX;
		return (bits[layer + (index >>> 6)] & 1L << (index & 63)) != 0;
	}

	public int regionCount() {
		return regions.size();
	}

	/** Toplam görülen chunk sayısı (HUD ve log için). */
	public long seenTotal() {
		long total = 0;
		for (long[] bits : regions.values()) {
			for (int i = 0; i < WORDS; i++) {
				total += Long.bitCount(bits[LAYER_SEEN + i]);
			}
		}
		return total;
	}

	private boolean get(int chunkX, int chunkZ, int layer) {
		long[] bits = regions.get(ChunkPos.pack(chunkX >> REGION_SHIFT, chunkZ >> REGION_SHIFT));
		return bits != null && bit(bits, layer, chunkX & REGION_CHUNKS - 1, chunkZ & REGION_CHUNKS - 1);
	}

	private void set(int chunkX, int chunkZ, int layer, boolean value) {
		long key = ChunkPos.pack(chunkX >> REGION_SHIFT, chunkZ >> REGION_SHIFT);
		long[] bits = regions.get(key);
		if (bits == null) {
			if (!value) {
				return;
			}
			bits = new long[REGION_LONGS];
			regions.put(key, bits);
		}
		int index = (chunkZ & REGION_CHUNKS - 1) << REGION_SHIFT | chunkX & REGION_CHUNKS - 1;
		int word = layer + (index >>> 6);
		long mask = 1L << (index & 63);
		long before = bits[word];
		bits[word] = value ? before | mask : before & ~mask;
		dirty |= before != bits[word];
	}

	// ---- Dosya ----

	public void save() {
		if (file == null || !dirty) {
			return;
		}
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		try {
			Files.createDirectories(file.getParent());
			try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(temporary))))) {
				out.writeInt(FILE_MAGIC);
				out.writeInt(FILE_VERSION);
				out.writeInt(regions.size());
				for (Long2ObjectMap.Entry<long[]> entry : regions.long2ObjectEntrySet()) {
					out.writeLong(entry.getLongKey());
					for (long word : entry.getValue()) {
						out.writeLong(word);
					}
				}
			}
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
			dirty = false;
			lastSave = System.currentTimeMillis();
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Kapsama haritası kaydedilemedi: {}", file, e);
		}
	}

	private void read(Path path) {
		if (!Files.exists(path)) {
			return;
		}
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(path))))) {
			if (in.readInt() != FILE_MAGIC || in.readInt() != FILE_VERSION) {
				BaseFinderClient.LOGGER.warn("Kapsama haritası tanınmadı, yok sayıldı: {}", path);
				return;
			}
			int count = in.readInt();
			for (int i = 0; i < count; i++) {
				long key = in.readLong();
				long[] bits = new long[REGION_LONGS];
				for (int j = 0; j < REGION_LONGS; j++) {
					bits[j] = in.readLong();
				}
				regions.put(key, bits);
			}
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Kapsama haritası okunamadı: {}", path, e);
		}
	}
}
