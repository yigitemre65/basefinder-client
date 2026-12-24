package com.emre.basefinder.scan;

import it.unimi.dsi.fastutil.longs.Long2DoubleMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Nereye uçmalı? Bulunan base'lerin yoğun olduğu ama henüz taranmamış bölgeleri önerir.
 *
 * Gözlem (DonutSMP kayıtları, 2026-11): büyük base'ler kümelenir; ör. 168k / -153k çevresinde 330 m içinde 5 büyük base.
 * Oyuncular birbirine yakın yerleşiyor ya da aynı bölgeye RTP ile düşüyor. Bu yüzden bir bölgenin "ödülü" çevresinde
 * (3x3 hücre) bulunmuş base'lerin ağırlığı, "maliyeti" de zaten taranmış olmasıdır. Sezgisel bir sıralamadır:
 * base'in orada olduğunu garanti etmez, yalnızca şansı daha yüksek yeri öne alır.
 *
 * Hücre 2048 blok (128 chunk, 4x4 kapsama bölgesi): sunucunun ~13 chunk görüş mesafesiyle bir hücre ~5 geçişte taranır.
 */
public final class HuntPlanner {
	public static final int CELL_REGIONS = 4;
	public static final int CELL_CHUNKS = CELL_REGIONS * ChunkCoverage.REGION_CHUNKS;
	public static final int CELL_BLOCKS = CELL_CHUNKS * 16;
	private static final double CELL_CHUNK_COUNT = (double) CELL_CHUNKS * CELL_CHUNKS;
	/** Bundan fazla taranmış hücre önerilmez: kalan şeritler için uçmaya değmez. */
	public static final double MAX_COVERAGE = 0.6;
	private static final double WEIGHT_LARGE = 3.0;
	private static final double WEIGHT_BASE = 1.0;
	private static final double WEIGHT_CAMP = 0.2;
	private static final double NEIGHBOR_SHARE = 0.5;

	/**
	 * @param cellX     hücre koordinatı (blok / CELL_BLOCKS)
	 * @param bases     hücre ve komşularındaki base sayısı (büyük base dahil)
	 * @param large     bunların kaçı büyük base
	 * @param coverage  hücrenin taranmış oranı (0..1)
	 */
	public record Suggestion(int cellX, int cellZ, double score, int bases, int large, double coverage) {
		public int centerX() {
			return cellX * CELL_BLOCKS + CELL_BLOCKS / 2;
		}

		public int centerZ() {
			return cellZ * CELL_BLOCKS + CELL_BLOCKS / 2;
		}

		public boolean contains(double x, double z) {
			return Math.floorDiv((long) Math.floor(x), CELL_BLOCKS) == cellX && Math.floorDiv((long) Math.floor(z), CELL_BLOCKS) == cellZ;
		}
	}

	private HuntPlanner() {
	}

	public static int cellOf(double blockCoordinate) {
		return (int) Math.floorDiv((long) Math.floor(blockCoordinate), CELL_BLOCKS);
	}

	/** En çok max öneri, iyiden kötüye. Yağmalanmış / boş base'ler de sayılır: orada oyuncu yaşadığını yine gösterir. */
	public static List<Suggestion> suggest(List<SiteMemory.Entry> entries, ChunkCoverage coverage, int max) {
		Long2DoubleMap own = new Long2DoubleOpenHashMap();
		Long2IntOpenHashMap baseCount = new Long2IntOpenHashMap();
		Long2IntOpenHashMap largeCount = new Long2IntOpenHashMap();
		for (SiteMemory.Entry entry : entries) {
			double weight = switch (entry.type()) {
				case LARGE_BASE -> WEIGHT_LARGE;
				case BASE -> WEIGHT_BASE;
				case CAMP -> WEIGHT_CAMP;
				default -> 0.0;
			};
			if (weight <= 0.0) {
				continue;
			}
			long cell = ChunkPos.pack(cellOf(entry.x()), cellOf(entry.z()));
			own.mergeDouble(cell, weight, Double::sum);
			if (entry.type() != SiteType.CAMP) {
				baseCount.addTo(cell, 1);
				if (entry.type() == SiteType.LARGE_BASE) {
					largeCount.addTo(cell, 1);
				}
			}
		}

		Long2DoubleMap reward = new Long2DoubleOpenHashMap();
		for (Long2DoubleMap.Entry entry : own.long2DoubleEntrySet()) {
			int cellX = ChunkPos.getX(entry.getLongKey());
			int cellZ = ChunkPos.getZ(entry.getLongKey());
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					double share = dx == 0 && dz == 0 ? 1.0 : NEIGHBOR_SHARE;
					reward.mergeDouble(ChunkPos.pack(cellX + dx, cellZ + dz), entry.getDoubleValue() * share, Double::sum);
				}
			}
		}

		List<Suggestion> suggestions = new ArrayList<>();
		for (Long2DoubleMap.Entry entry : reward.long2DoubleEntrySet()) {
			int cellX = ChunkPos.getX(entry.getLongKey());
			int cellZ = ChunkPos.getZ(entry.getLongKey());
			double covered = coverage(coverage, cellX, cellZ);
			if (covered >= MAX_COVERAGE) {
				continue;
			}
			int bases = 0;
			int large = 0;
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					long key = ChunkPos.pack(cellX + dx, cellZ + dz);
					bases += baseCount.get(key);
					large += largeCount.get(key);
				}
			}
			// Çevresinde yalnızca kamp olan bölge önerilmez: tek tük sandık yerleşim yoğunluğu göstermez
			if (bases == 0) {
				continue;
			}
			double open = 1.0 - covered;
			suggestions.add(new Suggestion(cellX, cellZ, entry.getDoubleValue() * open * open, bases, large, covered));
		}
		suggestions.sort(Comparator.comparingDouble(Suggestion::score).reversed());
		return suggestions.size() > max ? List.copyOf(suggestions.subList(0, max)) : suggestions;
	}

	/** Hücrenin taranmış oranı. */
	public static double coverage(ChunkCoverage coverage, int cellX, int cellZ) {
		int seen = 0;
		for (int rx = 0; rx < CELL_REGIONS; rx++) {
			for (int rz = 0; rz < CELL_REGIONS; rz++) {
				seen += coverage.count(cellX * CELL_REGIONS + rx, cellZ * CELL_REGIONS + rz, ChunkCoverage.LAYER_SEEN);
			}
		}
		return seen / CELL_CHUNK_COUNT;
	}

	/**
	 * Hücre içinde oyuncuya en yakın taranmamış chunk (blok merkezi olarak x, z); hücre tamamen taranmışsa null.
	 * Aranan halkalar en çok maxRadius chunk; bulunamazsa hücrenin en yakın taranmamış köşesine bakılmaz, null döner.
	 */
	public static int @Nullable [] nearestUnseen(ChunkCoverage coverage, int cellX, int cellZ, double playerX, double playerZ, int maxRadius) {
		int minX = cellX * CELL_CHUNKS;
		int minZ = cellZ * CELL_CHUNKS;
		int maxX = minX + CELL_CHUNKS - 1;
		int maxZ = minZ + CELL_CHUNKS - 1;
		int startX = Math.clamp(Math.floorDiv((long) Math.floor(playerX), 16), minX, maxX);
		int startZ = Math.clamp(Math.floorDiv((long) Math.floor(playerZ), 16), minZ, maxZ);
		for (int radius = 0; radius <= maxRadius; radius++) {
			int best = Integer.MAX_VALUE;
			int bestX = 0;
			int bestZ = 0;
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
						continue;
					}
					int x = startX + dx;
					int z = startZ + dz;
					if (x < minX || x > maxX || z < minZ || z > maxZ || coverage.seen(x, z)) {
						continue;
					}
					int distance = dx * dx + dz * dz;
					if (distance < best) {
						best = distance;
						bestX = x;
						bestZ = z;
					}
				}
			}
			if (best != Integer.MAX_VALUE) {
				return new int[] {bestX * 16 + 8, bestZ * 16 + 8};
			}
		}
		return null;
	}
}
