package com.emre.basefinder.scan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Bir chunk'taki aşağı doğru kazılmış kuyuları bulur.
 *
 * Kuyunun imzası şeklidir: bir blok genişliğinde, dört yanı sağlam, dümdüz aşağı inen boşluk. Doğal mağaralar geniş ve
 * düzensizdir; bu kadar dar ve dik bir boşluk ancak birkaç blok sürer. Bu yüzden tek tek hücrelere değil, aynı sütunda
 * art arda gelen hücrelerin sayısına bakılır: yeterince derin bir sütun tesadüf olamaz. Yatay tüneller (iki yanı açık)
 * ve geniş çukurlar bu imzaya uymaz. Kuyunun ağzı açık havaya, dibi bir mağaraya açılabilir; uçlar aranmaz.
 */
public final class TunnelScanner {
	private static final int CHUNK_SIZE = 16;
	private static final int SECTION_SIZE = 16;

	private TunnelScanner() {
	}

	/**
	 * @param minLength bir sütunun kuyu sayılması için gereken en az derinlik (blok)
	 * @return chunk'taki kuyuları saran kutular
	 */
	public static List<AABB> scan(Level level, LevelChunk chunk, int minLength) {
		List<AABB> shafts = new ArrayList<>();
		ChunkPos chunkPos = chunk.getPos();
		int minX = chunkPos.getMinBlockX();
		int minZ = chunkPos.getMinBlockZ();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		LevelChunkSection[] sections = chunk.getSections();

		for (int dx = 0; dx < CHUNK_SIZE; dx++) {
			for (int dz = 0; dz < CHUNK_SIZE; dz++) {
				int x = minX + dx;
				int z = minZ + dz;
				// Sütun yukarıdan aşağı tek geçişte okunur; kuyu section sınırını aşabilir, sayaç section'lar arası sürer
				int top = Integer.MIN_VALUE;
				for (int index = sections.length - 1; index >= 0; index--) {
					int sectionMinY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
					// Tamamen hava olan section'da duvar yoktur, kuyu orada olamaz (yer üstündeki section'ların çoğu)
					if (sections[index].hasOnlyAir()) {
						top = close(shafts, x, z, top, sectionMinY + SECTION_SIZE, minLength);
						continue;
					}
					for (int y = sectionMinY + SECTION_SIZE - 1; y >= sectionMinY; y--) {
						if (isShaftCell(level, cursor, x, y, z)) {
							if (top == Integer.MIN_VALUE) {
								top = y + 1;
							}
						} else {
							top = close(shafts, x, z, top, y + 1, minLength);
						}
					}
				}
				close(shafts, x, z, top, chunk.getMinY(), minLength);
			}
		}
		return shafts;
	}

	/**
	 * Açık bir sütun parçasını bitirir: yeterince derinse kuyu olarak ekler.
	 *
	 * @param top    parçanın tavanı (dahil değil); açık parça yoksa Integer.MIN_VALUE
	 * @param bottom parçanın en alt hücresi
	 * @return yeni tavan değeri (her zaman açık parça yok)
	 */
	private static int close(List<AABB> out, int x, int z, int top, int bottom, int minLength) {
		if (top != Integer.MIN_VALUE && top - bottom >= minLength) {
			out.add(new AABB(x, bottom, z, x + 1.0, top, z + 1.0));
		}
		return Integer.MIN_VALUE;
	}

	/** Hücre boş ve dört yanı sağlam mı: bir bloklık dikey kuyunun kesiti. */
	private static boolean isShaftCell(Level level, BlockPos.MutableBlockPos cursor, int x, int y, int z) {
		// En sık elenen durum önce: hücrenin kendisi dolu (yer altının çoğu)
		return isOpen(level, cursor, x, y, z)
				&& isSolid(level, cursor, x + 1, y, z) && isSolid(level, cursor, x - 1, y, z)
				&& isSolid(level, cursor, x, y, z + 1) && isSolid(level, cursor, x, y, z - 1);
	}

	/** İçinden geçilebilen yer: hava, tırmanılan blok (merdiven, sarmaşık) ya da çarpışması olmayan blok (meşale); sıvı değil. */
	private static boolean isOpen(Level level, BlockPos.MutableBlockPos cursor, int x, int y, int z) {
		BlockState state = level.getBlockState(cursor.set(x, y, z));
		return state.isAir() || state.getFluidState().isEmpty()
				&& (state.is(BlockTags.CLIMBABLE) || state.getCollisionShape(level, cursor).isEmpty());
	}

	private static boolean isSolid(Level level, BlockPos.MutableBlockPos cursor, int x, int y, int z) {
		BlockState state = level.getBlockState(cursor.set(x, y, z));
		return !state.isAir() && state.isCollisionShapeFullBlock(level, cursor);
	}
}
