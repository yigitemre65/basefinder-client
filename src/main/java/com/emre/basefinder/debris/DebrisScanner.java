package com.emre.basefinder.debris;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Bir chunk'ta sunucunun gerçekten gönderdiği (yerinde duran) antik kalıntıların konumlarını çıkarır. */
public final class DebrisScanner {
	private static final int SECTION_SIZE = 16;

	private DebrisScanner() {
	}

	/** @return kalıntı konumları (BlockPos.asLong); aynı chunk için sıra her taramada aynıdır */
	public static LongList scan(LevelChunk chunk) {
		LongList found = new LongArrayList();
		ChunkPos chunkPos = chunk.getPos();
		LevelChunkSection[] sections = chunk.getSections();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			// Palet yalnızca hız için: kalıntı içermeyen bölümlerin (neredeyse hepsi) 4096 bloğu hiç gezilmez.
			// İşaretlenen her şey aşağıda bloğun kendisine bakılarak bulunur; paletteki kayıt tek başına işaret sayılmaz.
			if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.ANCIENT_DEBRIS))) {
				continue;
			}

			int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			for (int y = 0; y < SECTION_SIZE; y++) {
				for (int z = 0; z < SECTION_SIZE; z++) {
					for (int x = 0; x < SECTION_SIZE; x++) {
						if (section.getBlockState(x, y, z).is(Blocks.ANCIENT_DEBRIS)) {
							found.add(BlockPos.asLong(chunkPos.getMinBlockX() + x, minY + y, chunkPos.getMinBlockZ() + z));
						}
					}
				}
			}
		}
		return found;
	}
}
