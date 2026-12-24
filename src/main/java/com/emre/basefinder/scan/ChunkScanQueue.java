package com.emre.basefinder.scan;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Taranacak chunk'ların kuyruğu. Amaç, oyuncunun yakınındaki değişikliklerin ekrana en kısa sürede yansıması:
 *
 * - Acil kuyruk: sunucunun az önce blok değiştirdiği chunk'lar. Hemen bir sonraki tick'te, bütçeye bakılmadan taranır.
 *   (Bazı sunucular sandıkları ancak yaklaşınca blok güncellemesiyle gönderir; bu sayede anında görünürler.)
 * - Normal kuyruk: yeni yüklenen ve periyodik olarak yeniden taranan chunk'lar. Geliş sırasıyla değil,
 *   oyuncuya en yakın olandan başlanarak taranır; hızlı giderken ufuktaki chunk'lar ayağının dibindekileri bekletmez.
 *
 * Her tick sabit sayıda chunk yerine sabit süre harcanır: taramaların çoğu palet kontrolünde bittiği için
 * (mikrosaniyeler) tek tick'te onlarca chunk işlenebilir; pahalı chunk'lar ise tick'i kilitleyemez.
 */
public class ChunkScanQueue {
	@FunctionalInterface
	public interface ChunkConsumer {
		void accept(long chunkKey, LevelChunk chunk);
	}

	/** Bir tick'te normal kuyruğa harcanacak en fazla süre. Bir tick 50 ms'dir; bu onun %4'ü. */
	private static final long TICK_BUDGET_NANOS = 2_000_000L;
	/** Süre dolsa bile her tick en az bu kadar chunk taranır ki kuyruk yavaş makinede de erisin. */
	private static final int MIN_CHUNKS_PER_TICK = 2;
	/** Ağır tarama yapan modüller için (bkz. setMinChunksPerTick). */
	private int minChunksPerTick = MIN_CHUNKS_PER_TICK;
	private static final int MAX_CHUNKS_PER_TICK = 64;
	/**
	 * Periyodik yeniden tarama yalnızca son taramadan beri değişen chunk'ları (bkz. ChunkTracker.version) alır; arada
	 * bir de hepsini: tarama sonucunu bloklar dışındaki şeyler de etkileyebilir (ör. Base Finder'ın köylü sayımı).
	 */
	private static final int FULL_RESCAN_TICKS = 1200;

	private final ChunkTracker tracker;
	private final int rescanIntervalTicks;

	private final LongArrayFIFOQueue urgent = new LongArrayFIFOQueue();
	private final LongSet urgentQueued = new LongOpenHashSet();

	/** Uzaktan yakına sıralı: en yakın chunk listenin sonundadır ve oradan alınır (sondan silmek ucuzdur). */
	private final LongArrayList pending = new LongArrayList();
	/** Aynı chunk'ın kuyruğa iki kez girmesini engeller. */
	private final LongSet pendingQueued = new LongOpenHashSet();
	private boolean needsSort;
	private int sortedAroundX;
	private int sortedAroundZ;
	private int ticksSinceRescan;
	private int ticksSinceFullRescan;
	/** Chunk'ın son tarandığı andaki değişiklik sayacı. */
	private final Long2IntMap scannedVersions = new Long2IntOpenHashMap();

	public ChunkScanQueue(ChunkTracker tracker, int rescanIntervalTicks) {
		this.tracker = tracker;
		this.rescanIntervalTicks = rescanIntervalTicks;
		scannedVersions.defaultReturnValue(-1);
	}

	/** Süre dolsa da her tick taranacak en az chunk sayısı (chunk başına pahalı taramalarda 1). */
	public ChunkScanQueue setMinChunksPerTick(int count) {
		minChunksPerTick = count;
		return this;
	}

	public void enqueue(long chunkKey) {
		if (pendingQueued.add(chunkKey)) {
			pending.add(chunkKey);
			needsSort = true;
		}
	}

	/** İçeriği az önce değişen chunk: sıradaki tick'te, diğerlerinden önce taranır. */
	public void enqueueUrgent(long chunkKey) {
		if (urgentQueued.add(chunkKey)) {
			urgent.enqueue(chunkKey);
		}
	}

	public void enqueueAll() {
		tracker.loadedKeys().forEach(this::enqueue);
	}

	/** Son taramadan beri değişen (ya da hiç taranmamış) chunk'ları kuyruğa alır. */
	private void enqueueChanged() {
		for (long key : tracker.loadedKeys()) {
			if (scannedVersions.get(key) != tracker.version(key)) {
				enqueue(key);
			}
		}
	}

	public void clear() {
		urgent.clear();
		urgentQueued.clear();
		pending.clear();
		pendingQueued.clear();
		ticksSinceRescan = 0;
		ticksSinceFullRescan = 0;
		scannedVersions.clear();
	}

	/** Önce acil chunk'ları, sonra süre bütçesi dolana kadar oyuncuya en yakın bekleyenleri consumer'a verir. */
	public void tick(ChunkConsumer consumer) {
		while (!urgent.isEmpty()) {
			long key = urgent.dequeueLong();
			urgentQueued.remove(key);
			// Normal kuyrukta da bekliyorsa orada bırakılır: tekrar taranması zararsızdır, listeden aramak pahalıdır
			scan(key, consumer);
		}

		sortIfNeeded();
		long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
		for (int scanned = 0; !pending.isEmpty() && scanned < MAX_CHUNKS_PER_TICK; scanned++) {
			if (scanned >= minChunksPerTick && System.nanoTime() >= deadline) {
				break;
			}
			long key = pending.removeLong(pending.size() - 1);
			pendingQueued.remove(key);
			scan(key, consumer);
		}

		ticksSinceFullRescan++;
		if (pending.isEmpty() && ++ticksSinceRescan >= rescanIntervalTicks) {
			ticksSinceRescan = 0;
			if (ticksSinceFullRescan >= FULL_RESCAN_TICKS) {
				ticksSinceFullRescan = 0;
				// Boşalan chunk'ların kaydı da burada atılır
				scannedVersions.keySet().removeIf(key -> !tracker.isLoaded(key));
				enqueueAll();
			} else {
				enqueueChanged();
			}
		}
	}

	private void scan(long key, ChunkConsumer consumer) {
		LevelChunk chunk = tracker.get(key);
		if (chunk != null) { // null: kuyruktayken unload olmuş
			// Sayaç taramadan önce okunur: tarama sırasında gelen değişiklik bir sonraki turda yine yakalanır
			scannedVersions.put(key, tracker.version(key));
			consumer.accept(key, chunk);
		}
	}

	/** Kuyruğa yeni chunk girdiyse ya da oyuncu başka chunk'a geçtiyse listeyi uzaktan yakına yeniden sıralar. */
	private void sortIfNeeded() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || pending.size() < 2) {
			return;
		}
		int centerX = SectionPos.blockToSectionCoord(player.getBlockX());
		int centerZ = SectionPos.blockToSectionCoord(player.getBlockZ());
		if (!needsSort && centerX == sortedAroundX && centerZ == sortedAroundZ) {
			return;
		}
		needsSort = false;
		sortedAroundX = centerX;
		sortedAroundZ = centerZ;
		pending.sort((a, b) -> Long.compare(distanceSqr(b, centerX, centerZ), distanceSqr(a, centerX, centerZ)));
	}

	private static long distanceSqr(long chunkKey, int centerX, int centerZ) {
		long dx = ChunkPos.getX(chunkKey) - centerX;
		long dz = ChunkPos.getZ(chunkKey) - centerZ;
		return dx * dx + dz * dz;
	}
}
