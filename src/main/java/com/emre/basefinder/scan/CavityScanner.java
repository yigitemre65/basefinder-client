package com.emre.basefinder.scan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bir chunk'ın yer altındaki boşluklarını (hava ve içinden geçilen bloklar) bulur; X-Ray bunları duvar arkasından
 * çizer.
 *
 * İki kip var:
 * <ul>
 * <li>{@link #MODE_DUG}: kazılmış gibi duran boşluklar. Elle kazılan yerin imzası düz zemin ve sabit tavandır: aynı
 * zemin ve aynı yükseklikte (2-5 blok) yan yana sütunlar. Doğal mağaranın zemini ve tavanı sütundan sütuna değişir;
 * düz bir parça bulunsa bile kenarlarından başka yüksekliklerdeki boşluğa "sızar". Sızıntısı az olan, yeterince büyük
 * düz gruplar kazılmış sayılır. 1x1 dikey kuyular da ({@link TunnelScanner}) eklenir.</li>
 * <li>{@link #MODE_ALL}: yüzeyin altındaki bütün bağlı boşluklar (mağaralar dahil).</li>
 * </ul>
 * Chunk dışına bakılmaz; kenara dayanan grup için eşik yarıya iner ki chunk sınırını kesen tünel kaybolmasın.
 */
public final class CavityScanner {
	public static final int MODE_DUG = 0;
	public static final int MODE_ALL = 1;

	private static final int SIZE = 16;
	private static final byte SOLID = 0;
	private static final byte OPEN = 1;
	private static final byte FLUID = 2;
	private static final int MIN_DUG_HEIGHT = 2;
	private static final int MAX_DUG_HEIGHT = 5;
	/** Kazılmış grubun kenar yüzlerinden en fazla bu oranı başka bir boşluğa açılabilir. */
	private static final double MAX_LEAK = 0.2;
	private static final int MIN_SHAFT_LENGTH = 8;

	/** Bulunan bir boşluk grubu: çizilecek kutular ve grubun sınırı. */
	public record Group(AABB bounds, int cells, List<AABB> boxes) {
	}

	private CavityScanner() {
	}

	/**
	 * @param top      bu Y'nin altı taranır (dahil değil)
	 * @param minCells kazılmış kipte en az sütun, bütün kipte en az hücre sayısı
	 */
	public static List<Group> scan(Level level, LevelChunk chunk, int mode, int top, int minCells) {
		int minY = chunk.getMinY();
		int yTop = Math.min(top, chunk.getMaxY() + 1);
		int height = yTop - minY;
		List<Group> groups = new ArrayList<>();
		if (height <= MIN_DUG_HEIGHT) {
			return groups;
		}
		byte[] cells = read(chunk, minY, height);
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		if (mode == MODE_ALL) {
			findAll(cells, height, minY, baseX, baseZ, minCells, groups);
		} else {
			findDug(cells, height, minY, baseX, baseZ, minCells, groups);
			for (AABB shaft : TunnelScanner.scan(level, chunk, MIN_SHAFT_LENGTH)) {
				if (shaft.minY < yTop) {
					AABB box = shaft.setMaxY(Math.min(shaft.maxY, yTop));
					groups.add(new Group(box, (int) (box.maxY - box.minY), List.of(box)));
				}
			}
		}
		return groups;
	}

	private static int index(int x, int y, int z, int height) {
		return (x * SIZE + z) * height + y;
	}

	/** Hücreleri sınıflandırır; yüzeyin (en üst blok) üstündeki hücreler gökyüzüdür, boşluk sayılmaz (dolu yazılır). */
	private static byte[] read(LevelChunk chunk, int minY, int height) {
		byte[] cells = new byte[SIZE * SIZE * height];
		LevelChunkSection[] sections = chunk.getSections();
		int[] surface = new int[SIZE * SIZE];
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				surface[x * SIZE + z] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
			}
		}
		for (int index = 0; index < sections.length; index++) {
			int sectionMinY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			if (sectionMinY >= minY + height || sectionMinY + SIZE <= minY) {
				continue;
			}
			LevelChunkSection section = sections[index];
			boolean onlyAir = section.hasOnlyAir();
			for (int ly = 0; ly < SIZE; ly++) {
				int y = sectionMinY + ly - minY;
				if (y < 0 || y >= height) {
					continue;
				}
				for (int x = 0; x < SIZE; x++) {
					for (int z = 0; z < SIZE; z++) {
						byte kind;
						if (y + minY >= surface[x * SIZE + z]) {
							kind = SOLID;
						} else if (onlyAir) {
							kind = OPEN;
						} else {
							kind = classify(section.getBlockState(x, ly, z));
						}
						cells[index(x, y, z, height)] = kind;
					}
				}
			}
		}
		return cells;
	}

	private static final Map<BlockState, Byte> KINDS = new ConcurrentHashMap<>();

	private static byte classify(BlockState state) {
		if (state.isAir()) {
			return OPEN;
		}
		return KINDS.computeIfAbsent(state, s -> {
			if (!s.getFluidState().isEmpty()) {
				return FLUID;
			}
			try {
				return s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? OPEN : SOLID;
			} catch (RuntimeException e) {
				return s.isSolid() ? SOLID : OPEN;
			}
		});
	}

	// ---- Bütün boşluklar ----

	private static void findAll(byte[] cells, int height, int minY, int baseX, int baseZ, int minCells, List<Group> out) {
		int[] label = new int[cells.length];
		int[] stack = new int[cells.length];
		int next = 0;
		for (int start = 0; start < cells.length; start++) {
			if (cells[start] != OPEN || label[start] != 0) {
				continue;
			}
			next++;
			int size = 0;
			boolean edge = false;
			int top = 0;
			stack[top++] = start;
			label[start] = next;
			while (top > 0) {
				int cell = stack[--top];
				size++;
				int y = cell % height;
				int column = cell / height;
				int x = column / SIZE;
				int z = column % SIZE;
				if (x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1) {
					edge = true;
				}
				int[][] neighbours = {{x + 1, y, z}, {x - 1, y, z}, {x, y + 1, z}, {x, y - 1, z}, {x, y, z + 1}, {x, y, z - 1}};
				for (int[] n : neighbours) {
					if (n[0] < 0 || n[0] >= SIZE || n[2] < 0 || n[2] >= SIZE || n[1] < 0 || n[1] >= height) {
						continue;
					}
					int other = index(n[0], n[1], n[2], height);
					if (cells[other] == OPEN && label[other] == 0) {
						label[other] = next;
						stack[top++] = other;
					}
				}
			}
			if (size >= threshold(minCells, edge)) {
				out.add(group(label, next, height, minY, baseX, baseZ, size));
			}
		}
	}

	private static int threshold(int min, boolean edge) {
		return edge ? Math.max(2, min / 2) : min;
	}

	/** Etiketi verilen hücrelerden dikey sütun parçaları çıkarır, X yönünde aynı parçaları birleştirir. */
	private static Group group(int[] label, int id, int height, int minY, int baseX, int baseZ, int size) {
		List<AABB> boxes = new ArrayList<>();
		double minX = Double.MAX_VALUE, minYb = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE, maxYb = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
		for (int z = 0; z < SIZE; z++) {
			// (y0, y1) -> başladığı x; aynı parça sonraki x'te de varsa kutu uzar
			Map<Long, Integer> open = new java.util.HashMap<>();
			for (int x = 0; x <= SIZE; x++) {
				Map<Long, Integer> current = new java.util.HashMap<>();
				if (x < SIZE) {
					int y = 0;
					while (y < height) {
						if (label[index(x, y, z, height)] != id) {
							y++;
							continue;
						}
						int y0 = y;
						while (y < height && label[index(x, y, z, height)] == id) {
							y++;
						}
						long key = (long) y0 << 32 | y;
						current.put(key, open.getOrDefault(key, x));
					}
				}
				for (Map.Entry<Long, Integer> entry : open.entrySet()) {
					if (!current.containsKey(entry.getKey())) {
						int y0 = (int) (entry.getKey() >> 32);
						int y1 = (int) (long) entry.getKey();
						AABB box = new AABB(baseX + entry.getValue(), minY + y0, baseZ + z, baseX + x, minY + y1, baseZ + z + 1);
						boxes.add(box);
						minX = Math.min(minX, box.minX);
						minYb = Math.min(minYb, box.minY);
						minZ = Math.min(minZ, box.minZ);
						maxX = Math.max(maxX, box.maxX);
						maxYb = Math.max(maxYb, box.maxY);
						maxZ = Math.max(maxZ, box.maxZ);
					}
				}
				open = current;
			}
		}
		return new Group(new AABB(minX, minYb, minZ, maxX, maxYb, maxZ), size, boxes);
	}

	// ---- Kazılmış gibi ----

	private static void findDug(byte[] cells, int height, int minY, int baseX, int baseZ, int minColumns, List<Group> out) {
		// Her sütundaki düz parçalar: alt ve üstü dolu, yüksekliği 2-5 olan boşluk
		List<int[]> runs = new ArrayList<>(); // {x, z, y0, h}
		int[][] runAt = new int[SIZE * SIZE][];
		List<List<Integer>> byColumn = new ArrayList<>(SIZE * SIZE);
		for (int i = 0; i < SIZE * SIZE; i++) {
			byColumn.add(new ArrayList<>(1));
		}
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				int y = 0;
				while (y < height) {
					if (cells[index(x, y, z, height)] != OPEN) {
						y++;
						continue;
					}
					int y0 = y;
					while (y < height && cells[index(x, y, z, height)] == OPEN) {
						y++;
					}
					int h = y - y0;
					boolean floor = y0 == 0 || cells[index(x, y0 - 1, z, height)] == SOLID;
					boolean ceiling = y < height && cells[index(x, y, z, height)] == SOLID;
					if (floor && ceiling && h >= MIN_DUG_HEIGHT && h <= MAX_DUG_HEIGHT) {
						byColumn.get(x * SIZE + z).add(runs.size());
						runs.add(new int[] {x, z, y0, h});
					}
				}
			}
		}
		if (runs.isEmpty()) {
			return;
		}
		int[] parent = new int[runs.size()];
		for (int i = 0; i < parent.length; i++) {
			parent[i] = i;
		}
		for (int i = 0; i < runs.size(); i++) {
			int[] run = runs.get(i);
			// Yalnızca +x ve +z komşusu: her çift bir kez bakılır
			for (int[] d : new int[][] {{1, 0}, {0, 1}}) {
				int nx = run[0] + d[0];
				int nz = run[1] + d[1];
				if (nx >= SIZE || nz >= SIZE) {
					continue;
				}
				for (int j : byColumn.get(nx * SIZE + nz)) {
					if (connects(run, runs.get(j))) {
						union(parent, i, j);
					}
				}
			}
		}
		Map<Integer, List<Integer>> components = new java.util.HashMap<>();
		for (int i = 0; i < runs.size(); i++) {
			components.computeIfAbsent(find(parent, i), k -> new ArrayList<>()).add(i);
		}
		int[] label = new int[cells.length];
		int id = 0;
		for (List<Integer> members : components.values()) {
			boolean edge = false;
			int sides = 0;
			int leaks = 0;
			java.util.Set<Integer> memberSet = new java.util.HashSet<>(members);
			for (int m : members) {
				int[] run = runs.get(m);
				if (run[0] == 0 || run[1] == 0 || run[0] == SIZE - 1 || run[1] == SIZE - 1) {
					edge = true;
				}
				for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					int nx = run[0] + d[0];
					int nz = run[1] + d[1];
					if (nx < 0 || nz < 0 || nx >= SIZE || nz >= SIZE) {
						continue;
					}
					boolean inGroup = false;
					for (int j : byColumn.get(nx * SIZE + nz)) {
						if (memberSet.contains(j) && connects(run, runs.get(j))) {
							inGroup = true;
							break;
						}
					}
					if (inGroup) {
						continue;
					}
					sides++;
					for (int y = run[2]; y < run[2] + run[3]; y++) {
						if (cells[index(nx, y, nz, height)] == OPEN) {
							leaks++;
							break;
						}
					}
				}
			}
			if (members.size() < threshold(minColumns, edge) || sides > 0 && (double) leaks / sides > MAX_LEAK) {
				continue;
			}
			id++;
			int size = 0;
			for (int m : members) {
				int[] run = runs.get(m);
				for (int y = run[2]; y < run[2] + run[3]; y++) {
					label[index(run[0], y, run[1], height)] = id;
					size++;
				}
			}
			out.add(group(label, id, height, minY, baseX, baseZ, size));
		}
	}

	/** Yan yana iki düz parça aynı gruba girer mi: aynı yükseklik, aynı zemin (alçak koridorda bir basamak olabilir). */
	private static boolean connects(int[] a, int[] b) {
		if (a[3] != b[3]) {
			return false;
		}
		int step = Math.abs(a[2] - b[2]);
		return step == 0 || step == 1 && a[3] <= 3;
	}

	private static int find(int[] parent, int i) {
		while (parent[i] != i) {
			parent[i] = parent[parent[i]];
			i = parent[i];
		}
		return i;
	}

	private static void union(int[] parent, int a, int b) {
		parent[find(parent, a)] = find(parent, b);
	}

	/** Grup merkezinin 4 bloklık ızgaradaki anahtarı: aynı grubu tekrar taramada yeniden saymamak için. */
	public static long key(Group group) {
		var c = group.bounds().getCenter();
		return BlockPos.asLong((int) Math.floor(c.x / 4), (int) Math.floor(c.y / 4), (int) Math.floor(c.z / 4));
	}

	public static boolean isOpen(BlockState state) {
		return classify(state) == OPEN;
	}
}
