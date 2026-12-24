package com.emre.basefinder.scan;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Sunucunun chunk paketlerinde gönderdiği blok varlığı (sandık, shulker, hopper, spawner...) listelerinin kaydı.
 *
 * Neden gerekli: chunk paketi iki ayrı parça taşır, blokların kendisi ve blok varlıklarının listesi.
 * Blokları gizleyen sunucular (anti-xray; "şu Y'nin altını aşağı inene kadar taş göster" türü eklentiler) çoğu zaman
 * sadece birinci parçayı değiştirir. Oyun ise listedeki bir varlığı ancak yerinde uygun blok varsa oluşturur; yerinde
 * taş görünüyorsa kaydı sessizce atar. Burada o atılan bilgi saklanır ve tarayıcı (ChunkScanner) tarafından kullanılır.
 *
 * Sunucu listeyi de temizliyorsa burada hiçbir şey birikmez ve gizlenen bloklar client'tan görülemez:
 * bilgisayara hiç gelmemiş veri hiçbir yöntemle okunamaz.
 */
public final class BlockEntityLedger {
	/**
	 * @param mob spawner ise içinde dönen mobun kimliği ("minecraft:skeleton"); diğer bloklarda ve bilinmiyorsa null
	 */
	public record Entry(BlockPos pos, BlockEntityType<?> type, @Nullable String mob) {
	}

	private static final Long2ObjectMap<List<Entry>> ENTRIES = new Long2ObjectOpenHashMap<>();
	private static @Nullable ClientLevel currentLevel;

	private BlockEntityLedger() {
	}

	/** ClientChunkCacheMixin'den, chunk verisi dünyaya uygulanmadan hemen önce çağrılır. */
	public static void record(ClientLevel level, int chunkX, int chunkZ, ClientboundLevelChunkPacketData data) {
		// Boyut değişti ya da başka dünyaya girildi: eski kayıtlar başka bir dünyanın koordinatlarına ait
		if (level != currentLevel) {
			currentLevel = level;
			ENTRIES.clear();
		}

		List<Entry> entries = new ArrayList<>();
		data.forEachBlockEntityTag(chunkX, chunkZ, (pos, type, tag) -> entries.add(new Entry(pos.immutable(), type, spawnerMob(type, tag))));
		long key = ChunkPos.pack(chunkX, chunkZ);
		if (entries.isEmpty()) {
			ENTRIES.remove(key);
		} else {
			ENTRIES.put(key, entries);
		}
	}

	/** Spawner'ın sıradaki mobu: istemci bunu spawner'ın içinde döndürmek için alır, gizlenmiş spawner'da da gelir. */
	private static @Nullable String spawnerMob(BlockEntityType<?> type, @Nullable CompoundTag tag) {
		if (type != BlockEntityTypes.MOB_SPAWNER || tag == null) {
			return null;
		}
		String id = tag.getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity").getStringOr("id", "");
		return id.isEmpty() ? null : id;
	}

	public static List<Entry> get(long chunkKey) {
		List<Entry> entries = ENTRIES.get(chunkKey);
		return entries == null ? List.of() : entries;
	}

	public static void forgetChunk(long chunkKey) {
		ENTRIES.remove(chunkKey);
	}

	/**
	 * Sunucu bu konumdaki bloğun güncel halini bildirdi. Hava, sıvı ya da gerçek bir blok geldiyse chunk paketindeki
	 * eski kayıt artık geçerli sayılmaz (blok gerçekten bir sandıksa zaten bloğun kendisinden bulunur; kırıldıysa
	 * hayalet kutu kalmamış olur).
	 *
	 * Sıradan bir dolgu bloğu (taş, derin kayrak...) geldiyse kayıt silinmez: blokları gizleyen eklentiler yaklaşan
	 * oyuncuya gizli blokları yeniden "taş" olarak gönderir. Bunu gerçek sayınca uzaktan bulunan sandık yaklaşınca
	 * kayboluyordu. Sandığı kırıp yerine taş koymak çok nadirdir; o işaret de chunk yeniden yüklenince temizlenir.
	 */
	public static void forgetBlock(BlockPos pos, BlockState newState) {
		if (isFiller(newState)) {
			return;
		}
		long key = ChunkPos.pack(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
		List<Entry> entries = ENTRIES.get(key);
		if (entries != null) {
			entries.removeIf(entry -> entry.pos().equals(pos));
		}
	}

	/** Gizleme eklentilerinin yerine koyduğu türden sıradan, ışık geçirmeyen, blok varlığı olmayan blok. */
	private static boolean isFiller(BlockState state) {
		return !state.hasBlockEntity() && state.isSolidRender() && !BlockClassifier.isInteresting(state);
	}
}
