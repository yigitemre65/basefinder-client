package com.emre.basefinder.scan;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Client'ta o an yüklü olan chunk'ların tek kaynağı.
 * Tarama yapan her modül kendi listesini tutmak yerine bunu dinler; böylece chunk event'leri
 * tek yerde işlenir ve modüller kapalıyken de liste güncel kalır.
 */
public class ChunkTracker {
	public interface Listener {
		default void onChunkLoad(long chunkKey) {
		}

		default void onChunkUnload(long chunkKey) {
		}

		/**
		 * Sunucu yüklü bir chunk'taki tek bir bloğu değiştirdi (chunk'ın ilk yüklenişi buraya düşmez).
		 * Tarama yapan modüller, ilgilendikleri bir blok eklendiyse ya da kalktıysa chunk'ı hemen yeniden tarar.
		 */
		default void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		}

		/** Boyut değişti veya dünyadan çıkıldı: eski dünyaya ait her şey geçersiz. */
		default void onLevelChange() {
		}
	}

	private final Long2ObjectMap<LevelChunk> loaded = new Long2ObjectOpenHashMap<>();
	/**
	 * Chunk başına değişiklik sayacı: yüklenince ve sunucu her blok gönderdiğinde artar. Tarama kuyrukları periyodik
	 * yeniden taramada yalnızca sayacı değişen chunk'ları tarar; değişmemiş yüzlerce chunk'ı baştan taramak boşa CPU'dur.
	 */
	private final Long2IntOpenHashMap versions = new Long2IntOpenHashMap();
	private final List<Listener> listeners = new ArrayList<>();
	/** Görülmüş depo hafızası (StorageMemory) bu aralıkla uzaktakilerden temizlenir. */
	private static final int PRUNE_INTERVAL_TICKS = 20;
	private int ticksSincePrune;
	private @Nullable ClientLevel level;

	/** Sunucudan gelen blok güncellemeleri mixin üzerinden buraya yönlendirilir. */
	private static @Nullable ChunkTracker instance;

	public ChunkTracker() {
		ClientChunkEvents.CHUNK_LOAD.register(this::onChunkLoad);
		ClientChunkEvents.CHUNK_UNLOAD.register(this::onChunkUnload);
		instance = this;
	}

	private static @Nullable BlockPos lastChangedPos;

	/** Şu an dinleyicilere bildirilen blok değişikliğinin konumu (onBlockChange içinde geçerli). */
	public static @Nullable BlockPos lastChangedPos() {
		return lastChangedPos;
	}

	/** ClientLevelMixin'den, blok değişmeden hemen ÖNCE çağrılır: eski hali dünyadan hâlâ okunabilir. */
	public static void onServerBlockUpdate(ClientLevel level, BlockPos pos, BlockState newState) {
		BlockEntityLedger.forgetBlock(pos, newState);
		StorageMemory.see(pos, newState);
		SightLog.onBlockUpdate(level, pos, newState);
		ChunkTracker tracker = instance;
		if (tracker == null) {
			return;
		}
		long key = ChunkPos.pack(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
		if (!tracker.loaded.containsKey(key)) {
			return;
		}
		// Durum aynı olsa da sayılır: oyuncunun koyduğu blok önce tahminle dünyaya girer (bu metottan geçmez), sunucu
		// onu aynı durumla onaylar; sayaç artmazsa periyodik tarama o bloğu hiç görmezdi
		tracker.versions.addTo(key, 1);
		BlockState oldState = level.getBlockState(pos);
		if (oldState == newState) {
			return;
		}
		lastChangedPos = pos.immutable();
		for (Listener listener : tracker.listeners) {
			listener.onBlockChange(key, oldState, newState);
		}
	}

	public void addListener(Listener listener) {
		listeners.add(listener);
	}

	/** Dünyadan çıkışı yakalamak için her tick çağrılır (çıkışta chunk event'i gelmeyebilir). */
	public void tick(Minecraft mc) {
		trackLevel(mc.level);
		SightLog.tick();
		if (mc.player != null && ++ticksSincePrune >= PRUNE_INTERVAL_TICKS) {
			ticksSincePrune = 0;
			// Unutulan deposu olan chunk yeniden taranacak sayılır ki ESP'lerden hayalet kutusu da düşsün
			StorageMemory.prune(mc.player.position(), key -> versions.addTo(key, 1));
		}
	}

	public @Nullable LevelChunk get(long chunkKey) {
		return loaded.get(chunkKey);
	}

	public boolean isLoaded(long chunkKey) {
		return loaded.containsKey(chunkKey);
	}

	public LongSet loadedKeys() {
		return loaded.keySet();
	}

	/** Chunk'ın değişiklik sayacı; yüklü değilse 0. Sayaç değişmediyse chunk'ın içeriği son okunduğundan beri aynıdır. */
	public int version(long chunkKey) {
		return versions.get(chunkKey);
	}

	private void onChunkLoad(ClientLevel chunkLevel, LevelChunk chunk) {
		trackLevel(chunkLevel);
		long key = chunk.getPos().pack();
		StorageMemory.seeChunk(chunk);
		SightLog.onChunkLoad(chunk);
		loaded.put(key, chunk);
		versions.addTo(key, 1);
		for (Listener listener : listeners) {
			listener.onChunkLoad(key);
		}
	}

	private void onChunkUnload(ClientLevel chunkLevel, LevelChunk chunk) {
		long key = chunk.getPos().pack();
		BlockEntityLedger.forgetChunk(key);
		versions.remove(key);
		if (loaded.remove(key) != null) {
			for (Listener listener : listeners) {
				listener.onChunkUnload(key);
			}
		}
	}

	private void trackLevel(@Nullable ClientLevel current) {
		if (current == level) {
			return;
		}
		level = current;
		loaded.clear();
		StorageMemory.clear();
		SightLog.clear();
		versions.clear();
		for (Listener listener : listeners) {
			listener.onLevelChange();
		}
	}
}
