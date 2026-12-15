package com.emre.basefinder.bastion;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Yan yana (köşe komşuları dahil) bastion izli chunk'ları tek bastion olarak birleştirir. */
public final class BastionSites {
	/**
	 * Bir kümenin bastion sayılması için gereken en az tuğla. En küçük bastion parçası bile binlerce tuğladır;
	 * Nether yıkık portalının taş tuğlaları karataş tuğlaya dönüşür ama en büyüğünde bile birkaç düzinedir.
	 */
	public static final int MIN_BRICKS = 150;

	/** Yüklü bir bastion: sınır kutusu ve içindeki sayılar. */
	public record Cluster(AABB box, int bricks, int gilded, int gold, LongList chests, BastionScanner.ChestSources sources, int chunks) {
		public int centerX() {
			return (int) Math.floor((box.minX + box.maxX) * 0.5);
		}

		public int centerY() {
			return (int) Math.floor((box.minY + box.maxY) * 0.5);
		}

		public int centerZ() {
			return (int) Math.floor((box.minZ + box.maxZ) * 0.5);
		}
	}

	private BastionSites() {
	}

	public static List<Cluster> cluster(Long2ObjectMap<BastionScanner.ChunkSummary> summaries) {
		List<Cluster> clusters = new ArrayList<>();
		LongSet visited = new LongOpenHashSet();
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
		for (long start : summaries.keySet()) {
			if (!visited.add(start)) {
				continue;
			}
			int bricks = 0;
			int gilded = 0;
			int gold = 0;
			LongList chests = new LongArrayList();
			BastionScanner.ChestSources sources = BastionScanner.ChestSources.NONE;
			int chunks = 0;
			double minX = Double.MAX_VALUE;
			double minY = Double.MAX_VALUE;
			double minZ = Double.MAX_VALUE;
			double maxX = -Double.MAX_VALUE;
			double maxY = -Double.MAX_VALUE;
			double maxZ = -Double.MAX_VALUE;
			queue.enqueue(start);
			while (!queue.isEmpty()) {
				long key = queue.dequeueLong();
				BastionScanner.ChunkSummary summary = summaries.get(key);
				bricks += summary.bricks();
				gilded += summary.gilded();
				gold += summary.gold();
				chests.addAll(summary.chests());
				sources = sources.plus(summary.sources());
				chunks++;
				minX = Math.min(minX, summary.minX());
				minY = Math.min(minY, summary.minY());
				minZ = Math.min(minZ, summary.minZ());
				maxX = Math.max(maxX, summary.maxX() + 1);
				maxY = Math.max(maxY, summary.maxY() + 1);
				maxZ = Math.max(maxZ, summary.maxZ() + 1);
				int chunkX = ChunkPos.getX(key);
				int chunkZ = ChunkPos.getZ(key);
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						long neighbour = ChunkPos.pack(chunkX + dx, chunkZ + dz);
						if (summaries.containsKey(neighbour) && visited.add(neighbour)) {
							queue.enqueue(neighbour);
						}
					}
				}
			}
			if (bricks >= MIN_BRICKS) {
				clusters.add(new Cluster(new AABB(minX, minY, minZ, maxX, maxY, maxZ), bricks, gilded, gold, chests, sources, chunks));
			}
		}
		return clusters;
	}
}
