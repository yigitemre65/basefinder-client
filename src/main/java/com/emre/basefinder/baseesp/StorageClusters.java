package com.emre.basefinder.baseesp;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Yüklü chunk'lardaki depolama bloklarını birbirine yakınlığa göre kümeler. Chunk sınırı önemsenmez: aralarında en
 * fazla LINK_DISTANCE blok olan iki blok aynı kümededir ve bu zincirleme yayılır (sandık duvarı, huni hattı, oda).
 *
 * Komşu arama için uzay LINK_DISTANCE boyutlu hücrelere bölünür; her blok yalnızca kendi ve komşu 26 hücreye bakar.
 * Birleştirme union-find ile yapılır: binlerce blokta da tick başına milisaniyenin altında kalır.
 */
public final class StorageClusters {
	/** İki blok arasında (her eksende) en fazla bu kadar blok varsa aynı yapıya aittir. */
	static final int LINK_DISTANCE = 6;
	private static final int CONTAINER_POINTS = 5;
	private static final int HOPPER_POINTS = 2;
	private static final int MACHINE_POINTS = 1;
	private static final int REDSTONE_PART_POINTS = 1;
	private static final int MAX_REDSTONE_PART_POINTS = 40;
	private static final int LIT_FURNACE_POINTS = 3;
	private static final int MAX_SCORE = 999;

	/**
	 * Bir depolama kümesi.
	 *
	 * @param containers sandık, fıçı ve shulker konumları (kutularla işaretlenir)
	 * @param score      kümedeki blokların ağırlıklı toplamı; karşılaştırma içindir, olasılık değildir
	 */
	public record Cluster(AABB bounds, LongList containers, int hoppers, int machines, int litFurnaces, int score) {
		public int containerCount() {
			return containers.size();
		}
	}

	private StorageClusters() {
	}

	/**
	 * @param minBlocks bir kümenin gösterilmesi için gereken en az sandık + huni sayısı (içinde en az bir sandık olmalı)
	 */
	public static List<Cluster> cluster(Collection<List<StorageScanner.Entry>> chunks, int minBlocks) {
		List<StorageScanner.Entry> entries = new ArrayList<>();
		for (List<StorageScanner.Entry> chunk : chunks) {
			entries.addAll(chunk);
		}
		int count = entries.size();
		if (count == 0) {
			return List.of();
		}

		int[] parent = new int[count];
		Long2ObjectMap<LongArrayList> cells = new Long2ObjectOpenHashMap<>();
		for (int i = 0; i < count; i++) {
			parent[i] = i;
			long pos = entries.get(i).pos();
			cells.computeIfAbsent(cell(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos)), key -> new LongArrayList()).add(i);
		}

		for (int i = 0; i < count; i++) {
			long pos = entries.get(i).pos();
			int x = BlockPos.getX(pos);
			int y = BlockPos.getY(pos);
			int z = BlockPos.getZ(pos);
			int cellX = Math.floorDiv(x, LINK_DISTANCE);
			int cellY = Math.floorDiv(y, LINK_DISTANCE);
			int cellZ = Math.floorDiv(z, LINK_DISTANCE);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						LongArrayList neighbours = cells.get(cellKey(cellX + dx, cellY + dy, cellZ + dz));
						if (neighbours == null) {
							continue;
						}
						for (int n = 0; n < neighbours.size(); n++) {
							int j = (int) neighbours.getLong(n);
							if (j > i && close(pos, entries.get(j).pos())) {
								union(parent, i, j);
							}
						}
					}
				}
			}
		}

		Long2ObjectMap<Builder> builders = new Long2ObjectOpenHashMap<>();
		for (int i = 0; i < count; i++) {
			builders.computeIfAbsent(find(parent, i), key -> new Builder()).add(entries.get(i));
		}
		List<Cluster> clusters = new ArrayList<>();
		for (Builder builder : builders.values()) {
			if (builder.containers.size() > 0 && builder.containers.size() + builder.hoppers >= minBlocks) {
				clusters.add(builder.build());
			}
		}
		return clusters;
	}

	private static boolean close(long a, long b) {
		return Math.abs(BlockPos.getX(a) - BlockPos.getX(b)) <= LINK_DISTANCE
				&& Math.abs(BlockPos.getY(a) - BlockPos.getY(b)) <= LINK_DISTANCE
				&& Math.abs(BlockPos.getZ(a) - BlockPos.getZ(b)) <= LINK_DISTANCE;
	}

	private static long cell(int x, int y, int z) {
		return cellKey(Math.floorDiv(x, LINK_DISTANCE), Math.floorDiv(y, LINK_DISTANCE), Math.floorDiv(z, LINK_DISTANCE));
	}

	private static long cellKey(int cellX, int cellY, int cellZ) {
		return BlockPos.asLong(cellX, cellY, cellZ);
	}

	private static int find(int[] parent, int i) {
		while (parent[i] != i) {
			parent[i] = parent[parent[i]];
			i = parent[i];
		}
		return i;
	}

	private static void union(int[] parent, int a, int b) {
		int rootA = find(parent, a);
		int rootB = find(parent, b);
		if (rootA != rootB) {
			parent[rootB] = rootA;
		}
	}

	private static final class Builder {
		private final LongList containers = new LongArrayList();
		private int hoppers;
		private int machines;
		private int litFurnaces;
		private int minX = Integer.MAX_VALUE;
		private int minY = Integer.MAX_VALUE;
		private int minZ = Integer.MAX_VALUE;
		private int maxX = Integer.MIN_VALUE;
		private int maxY = Integer.MIN_VALUE;
		private int maxZ = Integer.MIN_VALUE;

		private void add(StorageScanner.Entry entry) {
			long pos = entry.pos();
			switch (entry.kind()) {
				case CONTAINER -> containers.add(pos);
				case HOPPER -> hoppers++;
				case MACHINE -> machines++;
				case LIT_FURNACE -> litFurnaces++;
			}
			int x = BlockPos.getX(pos);
			int y = BlockPos.getY(pos);
			int z = BlockPos.getZ(pos);
			minX = Math.min(minX, x);
			minY = Math.min(minY, y);
			minZ = Math.min(minZ, z);
			maxX = Math.max(maxX, x);
			maxY = Math.max(maxY, y);
			maxZ = Math.max(maxZ, z);
		}

		private Cluster build() {
			int score = containers.size() * CONTAINER_POINTS + hoppers * HOPPER_POINTS + machines * MACHINE_POINTS
					+ litFurnaces * LIT_FURNACE_POINTS;
			AABB bounds = new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
			return new Cluster(bounds, containers, hoppers, machines, litFurnaces, Math.min(MAX_SCORE, score));
		}
	}

	/** Kümenin puanına türlerin katkısı (kartta gösterilir). */
	static int containerPoints(int count) {
		return count * CONTAINER_POINTS;
	}

	static int hopperPoints(int count) {
		return count * HOPPER_POINTS;
	}

	static int machinePoints(int count) {
		return count * MACHINE_POINTS;
	}

	static int redstonePartPoints(int count) {
		return Math.min(MAX_REDSTONE_PART_POINTS, count * REDSTONE_PART_POINTS);
	}

	static int litFurnacePoints(int count) {
		return count * LIT_FURNACE_POINTS;
	}
}
