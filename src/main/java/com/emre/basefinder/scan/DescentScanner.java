package com.emre.basefinder.scan;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Aşağı doğru kazılmış geçitleri bulur: dümdüz kuyu (1x1, 1x2, 2x2...) ya da merdiven gibi her katta bir blok kayan iniş.
 *
 * Her Y katmanında açık hücreler bağlı gruplara ayrılır. Dört yanı sağlam, küçük (en fazla {@link #MAX_AREA} hücre) bir
 * grup "dar geçit kesiti" sayılır; açık hava, mağara ve vadi kesitleri büyük olduğu için elenir. Bir alt katta, öncekine
 * en fazla bir blok kayarak değen dar kesit zinciri sürdürür. Zincir {@link #MIN_DEPTH} kat sürerse iniş sayılır.
 * Kenar komşu chunk'tan da okunur ki chunk sınırındaki kuyu yarım kalmasın.
 */
public final class DescentScanner {
	public static final int MAX_AREA = 6;
	public static final int MIN_DEPTH = 8;
	private static final int SIZE = 18;

	/**
	 * @param box     inişi saran kutu
	 * @param skyMouth ağzı gökyüzüne açık (yüzeyden kazılmış)
	 */
	public record Descent(AABB box, int depth, boolean skyMouth) {
	}

	private record Section(int[] cells, int minX, int minZ, int maxX, int maxZ) {
	}

	/** Süren zincir: son kesiti, başladığı Y ve şimdiye kadarki sınırları. */
	private static final class Chain {
		Section last;
		int topY;
		int minX;
		int minZ;
		int maxX;
		int maxZ;
		boolean skyMouth;

		Chain(Section start, int y, boolean skyMouth) {
			last = start;
			topY = y;
			minX = start.minX;
			minZ = start.minZ;
			maxX = start.maxX;
			maxZ = start.maxZ;
			this.skyMouth = skyMouth;
		}
	}

	private DescentScanner() {
	}

	public static List<Descent> scan(Level level, LevelChunk chunk) {
		int baseX = chunk.getPos().getMinBlockX() - 1;
		int baseZ = chunk.getPos().getMinBlockZ() - 1;
		int top = Integer.MIN_VALUE;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				top = Math.max(top, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
			}
		}
		List<Descent> found = new ArrayList<>();
		List<Chain> chains = new ArrayList<>();
		LevelChunk[] around = new LevelChunk[9];
		int cx = chunk.getPos().x();
		int cz = chunk.getPos().z();
		for (int i = 0; i < 9; i++) {
			around[i] = i == 4 ? chunk : level.getChunkSource().getChunkNow(cx + i % 3 - 1, cz + i / 3 - 1);
		}
		LevelChunkSection[] chunkSections = chunk.getSections();
		boolean[] open = new boolean[SIZE * SIZE];
		int[] label = new int[SIZE * SIZE];
		int[] stack = new int[SIZE * SIZE];
		int skipSection = Integer.MIN_VALUE;
		for (int y = top; y > chunk.getMinY(); y--) {
			int sectionIndex = chunk.getSectionIndex(y);
			List<Section> sections;
			if (sectionIndex == skipSection || isClosedOrOpen(chunkSections, sectionIndex)) {
				// Section tamamen hava (açık hava, kesit kapalı olamaz) ya da hiç açık hücre yok: dar geçit olamaz
				skipSection = sectionIndex;
				sections = List.of();
			} else {
				for (int i = 0; i < SIZE * SIZE; i++) {
					open[i] = isOpenAt(around, i % SIZE - 1, y, i / SIZE - 1);
				}
				sections = narrowSections(open, label, stack);
			}
			List<Chain> next = new ArrayList<>();
			for (Section section : sections) {
				Chain best = null;
				for (Chain chain : chains) {
					if (touches(chain.last, section) && (best == null || best.topY < chain.topY)) {
						best = chain;
					}
				}
				if (best != null && !next.contains(best)) {
					best.last = section;
					best.minX = Math.min(best.minX, section.minX);
					best.minZ = Math.min(best.minZ, section.minZ);
					best.maxX = Math.max(best.maxX, section.maxX);
					best.maxZ = Math.max(best.maxZ, section.maxZ);
					next.add(best);
				} else {
					next.add(new Chain(section, y, isSkyMouth(chunk, section, y, baseX, baseZ)));
				}
			}
			for (Chain chain : chains) {
				if (!next.contains(chain)) {
					close(found, chain, y + 1, baseX, baseZ);
				}
			}
			chains = next;
		}
		for (Chain chain : chains) {
			close(found, chain, chunk.getMinY() + 1, baseX, baseZ);
		}
		return found;
	}

	private static boolean isClosedOrOpen(LevelChunkSection[] sections, int index) {
		if (index < 0 || index >= sections.length) {
			return true;
		}
		LevelChunkSection section = sections[index];
		return section.hasOnlyAir() || !section.maybeHas(CavityScanner::isOpen);
	}

	/** Yüklü olmayan komşu chunk açık sayılır: kesit kenara değer ve elenir (bilinmeyen alan kapalı sanılmasın). */
	private static boolean isOpenAt(LevelChunk[] around, int lx, int y, int lz) {
		int ix = lx < 0 ? 0 : lx > 15 ? 2 : 1;
		int iz = lz < 0 ? 0 : lz > 15 ? 2 : 1;
		LevelChunk target = around[iz * 3 + ix];
		if (target == null) {
			return true;
		}
		int index = target.getSectionIndex(y);
		LevelChunkSection[] sections = target.getSections();
		if (index < 0 || index >= sections.length) {
			return true;
		}
		return CavityScanner.isOpen(sections[index].getBlockState(lx & 15, y & 15, lz & 15));
	}

	private static void close(List<Descent> found, Chain chain, int bottomY, int baseX, int baseZ) {
		int depth = chain.topY - bottomY + 1;
		// Kesit tamamen komşu chunk'taysa (yalnız kenar şeridinde) o chunk sayar
		boolean inside = chain.maxX >= 1 && chain.minX <= 16 && chain.maxZ >= 1 && chain.minZ <= 16;
		if (depth >= MIN_DEPTH && inside) {
			found.add(new Descent(new AABB(baseX + chain.minX, bottomY, baseZ + chain.minZ, baseX + chain.maxX + 1, chain.topY + 1,
					baseZ + chain.maxZ + 1), depth, chain.skyMouth));
		}
	}

	/** Kesitin üstünde gökyüzüne kadar katı blok yok mu (yüzeyden kazılmış ağız). */
	private static boolean isSkyMouth(LevelChunk chunk, Section section, int y, int baseX, int baseZ) {
		for (int cell : section.cells) {
			int lx = cell % SIZE - 1;
			int lz = cell / SIZE - 1;
			if (lx >= 0 && lx < 16 && lz >= 0 && lz < 16 && chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz) <= y) {
				return true;
			}
		}
		return false;
	}

	/** İki kesit en fazla bir blok kaymayla değiyor mu. */
	private static boolean touches(Section a, Section b) {
		if (a.maxX + 1 < b.minX || b.maxX + 1 < a.minX || a.maxZ + 1 < b.minZ || b.maxZ + 1 < a.minZ) {
			return false;
		}
		for (int i : a.cells) {
			for (int j : b.cells) {
				if (Math.abs(i % SIZE - j % SIZE) <= 1 && Math.abs(i / SIZE - j / SIZE) <= 1) {
					return true;
				}
			}
		}
		return false;
	}

	/** Katmandaki küçük, kapalı açık grupları (dar geçit kesitleri); 18x18 alanın kenarına değenler elenir. */
	private static List<Section> narrowSections(boolean[] open, int[] label, int[] stack) {
		java.util.Arrays.fill(label, 0);
		List<Section> out = new ArrayList<>();
		int next = 1;
		for (int start = 0; start < SIZE * SIZE; start++) {
			if (!open[start] || label[start] != 0) {
				continue;
			}
			int size = 0;
			boolean edge = false;
			int top = 0;
			stack[top++] = start;
			label[start] = next;
			int[] cells = new int[MAX_AREA];
			int minX = SIZE, minZ = SIZE, maxX = -1, maxZ = -1;
			while (top > 0) {
				int cell = stack[--top];
				int x = cell % SIZE;
				int z = cell / SIZE;
				if (size < MAX_AREA) {
					cells[size] = cell;
				}
				size++;
				minX = Math.min(minX, x);
				minZ = Math.min(minZ, z);
				maxX = Math.max(maxX, x);
				maxZ = Math.max(maxZ, z);
				if (x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1) {
					edge = true;
				}
				int[] neighbours = {x > 0 ? cell - 1 : -1, x < SIZE - 1 ? cell + 1 : -1, z > 0 ? cell - SIZE : -1, z < SIZE - 1 ? cell + SIZE : -1};
				for (int n : neighbours) {
					if (n >= 0 && open[n] && label[n] == 0) {
						label[n] = next;
						stack[top++] = n;
					}
				}
			}
			next++;
			if (!edge && size <= MAX_AREA) {
				out.add(new Section(java.util.Arrays.copyOf(cells, size), minX, minZ, maxX, maxZ));
			}
		}
		return out;
	}
}
