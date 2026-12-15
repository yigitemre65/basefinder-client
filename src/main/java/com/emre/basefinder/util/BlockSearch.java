package com.emre.basefinder.util;

import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * Yüklü chunk'larda belli blokları arar ve chunk başına sonuçları tutar (PortalESP, CaveFinder, MobSpawnESP).
 * Tarama sırasını ve süre bütçesini projenin ortak tarama kuyruğu yönetir (bkz. ChunkScanQueue); sunucu bir chunk'ta
 * blok değiştirince o chunk hemen yeniden taranır.
 *
 * {@code stateFilter} hızlı ön elemedir: bölümün paletinde eşleşen durum yoksa bölüm hiç gezilmez. {@code posFilter}
 * eşleşen her blok için ayrıca sorulur (ör. ışık seviyesi).
 */
public class BlockSearch implements ChunkTracker.Listener {
	private final ChunkTracker tracker;
	private final ChunkScanQueue queue;
	private final Predicate<BlockState> stateFilter;
	private final BiPredicate<BlockPos, BlockState> posFilter;
	private final Long2ObjectMap<List<BlockPos>> results = new Long2ObjectOpenHashMap<>();
	/** Hangi 16 bloklık bölümlerin taranacağı (bölümün en alt Y'si verilir); varsayılan hepsi. */
	private IntPredicate sectionFilter = baseY -> true;
	/** Bölümün yüksekliğine göre daraltılmış durum filtresi; varsayılan her bölümde stateFilter. */
	private IntFunction<Predicate<BlockState>> sectionStates;
	private boolean active;
	private int version;

	public BlockSearch(ChunkTracker tracker, int rescanIntervalTicks, Predicate<BlockState> stateFilter, BiPredicate<BlockPos, BlockState> posFilter) {
		this.tracker = tracker;
		this.queue = new ChunkScanQueue(tracker, rescanIntervalTicks);
		this.stateFilter = stateFilter;
		this.posFilter = posFilter;
		this.sectionStates = baseY -> stateFilter;
		tracker.addListener(this);
	}

	public BlockSearch(ChunkTracker tracker, int rescanIntervalTicks, Predicate<BlockState> stateFilter) {
		this(tracker, rescanIntervalTicks, stateFilter, (pos, state) -> true);
	}

	/** Yalnızca belli yükseklikteki bölümleri tara (ör. oyuncunun çevresi); geri kalanlar hiç gezilmez. */
	public void setSectionFilter(IntPredicate filter) {
		sectionFilter = filter;
	}

	/**
	 * Bölümün en alt Y'sine göre o bölümde aranacak durumlar (stateFilter'ın bir alt kümesi olmalı). Palet kontrolü de
	 * bununla yapılır: ör. Suspicious ESP'de Y 8 altındaki bölümlerde dik deepslate aranmaz, deepslate dolu bölümler gezilmez.
	 */
	public void setSectionStates(IntFunction<Predicate<BlockState>> filter) {
		sectionStates = filter;
	}

	/** Modül açılınca: yüklü bütün chunk'lar taranır. */
	public void start() {
		active = true;
		results.clear();
		queue.clear();
		queue.enqueueAll();
		version++;
	}

	public void stop() {
		active = false;
		results.clear();
		queue.clear();
		version++;
	}

	/** Her tick: kuyruktan süre bütçesi kadar chunk tara. */
	public void tick() {
		if (active && Minecraft.getInstance().level != null) {
			queue.tick(this::scan);
		}
	}

	/** Sonuçlar her değiştiğinde artar; çizim önbelleği tutan modüller bununla yeniler. */
	public int version() {
		return version;
	}

	public Collection<List<BlockPos>> chunks() {
		return results.values();
	}

	/** Oyuncuya en yakın chunk'lardan başlayarak, chunk mesafesi radius içindeki bütün sonuçlar. */
	public List<BlockPos> within(int chunkRadius) {
		Minecraft mc = Minecraft.getInstance();
		List<BlockPos> list = new ArrayList<>();
		if (mc.player == null) {
			return list;
		}
		int cx = mc.player.chunkPosition().x();
		int cz = mc.player.chunkPosition().z();
		for (Long2ObjectMap.Entry<List<BlockPos>> entry : results.long2ObjectEntrySet()) {
			long key = entry.getLongKey();
			if (Math.abs(ChunkPos.getX(key) - cx) <= chunkRadius && Math.abs(ChunkPos.getZ(key) - cz) <= chunkRadius) {
				list.addAll(entry.getValue());
			}
		}
		return list;
	}

	@FunctionalInterface
	public interface ChunkResults {
		void accept(long chunkKey, List<BlockPos> found);
	}

	/**
	 * Chunk mesafesi radius içindeki chunk'ların sonuçları, chunk chunk. Bir chunk yeniden tarandığında listesi yeni bir
	 * nesne olur: liste aynıysa içerik de aynıdır, çağıran chunk başına önbellek tutabilir.
	 */
	public void forEachChunkWithin(int chunkRadius, ChunkResults consumer) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		int cx = mc.player.chunkPosition().x();
		int cz = mc.player.chunkPosition().z();
		for (Long2ObjectMap.Entry<List<BlockPos>> entry : results.long2ObjectEntrySet()) {
			long key = entry.getLongKey();
			if (Math.abs(ChunkPos.getX(key) - cx) <= chunkRadius && Math.abs(ChunkPos.getZ(key) - cz) <= chunkRadius) {
				consumer.accept(key, entry.getValue());
			}
		}
	}

	private void scan(long key, LevelChunk chunk) {
		List<BlockPos> found = new ArrayList<>();
		LevelChunkSection[] sections = chunk.getSections();
		int minX = ChunkPos.getX(key) << 4;
		int minZ = ChunkPos.getZ(key) << 4;
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			int baseY = chunk.getMinY() + i * 16;
			// Palette bakılarak: bölümde eşleşen durum hiç yoksa 4096 bloğu gezmeye gerek yok
			if (!sectionFilter.test(baseY)) {
				continue;
			}
			Predicate<BlockState> states = sectionStates.apply(baseY);
			if (!section.getStates().maybeHas(states)) {
				continue;
			}
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						if (!states.test(state)) {
							continue;
						}
						BlockPos pos = new BlockPos(minX + x, baseY + y, minZ + z);
						if (posFilter.test(pos, state)) {
							found.add(pos);
						}
					}
				}
			}
		}
		List<BlockPos> old = found.isEmpty() ? results.remove(key) : results.put(key, found);
		if (old != null || !found.isEmpty()) {
			version++;
		}
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		if (results.remove(chunkKey) != null) {
			version++;
		}
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (active) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		if (active && (stateFilter.test(oldState) || stateFilter.test(newState))) {
			queue.enqueueUrgent(chunkKey);
		}
	}

	@Override
	public void onLevelChange() {
		results.clear();
		queue.clear();
		version++;
	}
}
