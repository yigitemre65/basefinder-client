package com.emre.basefinder.bastion;

import com.emre.basefinder.scan.BlockEntityLedger;
import com.emre.basefinder.scan.StorageMemory;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

/**
 * Bir chunk'taki bastion izlerini sayar. Cilalı karataş tuğla ailesi Nether'da doğal olarak yalnızca bastionlarda ve
 * (az miktarda) Nether yıkık portallarında üretilir; ikisini ayırmak {@link BastionSites}'in eşiğinin işidir.
 */
public final class BastionScanner {
	private static final int SECTION_SIZE = 16;

	/**
	 * Sandıkların hangi kaynaktan bulunduğu (teşhis için; bir sandık birden çok kaynakta olabilir).
	 *
	 * @param entity yerinde blok varlığı olan sandık
	 * @param block yerinde sandık bloğu var ama blok varlığı yok (sunucu varlık listesini silmiş)
	 * @param hidden chunk paketinin varlık listesinde var, yerinde başka blok görünüyor (anti-xray)
	 * @param remembered önce görülüp sonra gizlenen (anti-ESP)
	 * @param packetEntities chunk paketlerindeki tüm blok varlıkları (her tür); 0 ise sunucu listeyi hiç göndermiyor
	 */
	public record ChestSources(int entity, int block, int hidden, int remembered, int packetEntities) {
		public static final ChestSources NONE = new ChestSources(0, 0, 0, 0, 0);

		public ChestSources plus(ChestSources other) {
			return new ChestSources(entity + other.entity, block + other.block, hidden + other.hidden, remembered + other.remembered,
					packetEntities + other.packetEntities);
		}
	}

	/** Bir chunk'ın bastion özeti; sınırlar yalnızca imza bloklarını (tuğla + yaldızlı karataş) kapsar. */
	public record ChunkSummary(int bricks, int gilded, int gold, LongList chests, ChestSources sources,
			int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
	}

	private BastionScanner() {
	}

	public static boolean isBrick(BlockState state) {
		return state.is(Blocks.POLISHED_BLACKSTONE_BRICKS) || state.is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)
				|| state.is(Blocks.CHISELED_POLISHED_BLACKSTONE) || state.is(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS)
				|| state.is(Blocks.POLISHED_BLACKSTONE_BRICK_SLAB) || state.is(Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
	}

	private static boolean isInteresting(BlockState state) {
		return isBrick(state) || state.is(Blocks.GILDED_BLACKSTONE) || state.is(Blocks.GOLD_BLOCK) || state.is(Blocks.CHEST);
	}

	/** @return chunk'ta hiç tuğla ya da yaldızlı karataş yoksa null */
	public static @Nullable ChunkSummary scan(LevelChunk chunk) {
		ChunkPos chunkPos = chunk.getPos();
		int originX = chunkPos.getMinBlockX();
		int originZ = chunkPos.getMinBlockZ();
		int bricks = 0;
		int gilded = 0;
		int gold = 0;
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		int maxZ = Integer.MIN_VALUE;
		// Sandık blokları blok varlığına bakmadan da toplanır: varlık listesini silen sunucuda sandık yine de bloktur
		LongSet chestBlocks = new LongLinkedOpenHashSet();
		LevelChunkSection[] sections = chunk.getSections();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			// Palet kontrolü: bastion bloğu içermeyen bölümlerin 4096 bloğu hiç gezilmez
			if (section.hasOnlyAir() || !section.maybeHas(BastionScanner::isInteresting)) {
				continue;
			}
			int originY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			for (int y = 0; y < SECTION_SIZE; y++) {
				for (int z = 0; z < SECTION_SIZE; z++) {
					for (int x = 0; x < SECTION_SIZE; x++) {
						BlockState state = section.getBlockState(x, y, z);
						boolean signature;
						if (isBrick(state)) {
							bricks++;
							signature = true;
						} else if (state.is(Blocks.GILDED_BLACKSTONE)) {
							gilded++;
							signature = true;
						} else {
							if (state.is(Blocks.GOLD_BLOCK)) {
								gold++;
							} else if (state.is(Blocks.CHEST)) {
								chestBlocks.add(BlockPos.asLong(originX + x, originY + y, originZ + z));
							}
							signature = false;
						}
						if (signature) {
							minX = Math.min(minX, originX + x);
							minY = Math.min(minY, originY + y);
							minZ = Math.min(minZ, originZ + z);
							maxX = Math.max(maxX, originX + x);
							maxY = Math.max(maxY, originY + y);
							maxZ = Math.max(maxZ, originZ + z);
						}
					}
				}
			}
		}
		if (bricks == 0 && gilded == 0) {
			return null;
		}

		// Sandıklar üç kaynaktan birleştirilir: anti-xray sunucular (DonutSMP) sandığı başka blok gösterip blok varlığını
		// chunk paketinde yine gönderir (BlockEntityLedger), anti-ESP ise yaklaşan oyuncuya sandığı sonradan gizler (StorageMemory)
		LongSet chests = new LongLinkedOpenHashSet();
		int entity = 0;
		for (BlockPos pos : chunk.getBlockEntitiesPos()) {
			if (chunk.getBlockState(pos).is(Blocks.CHEST)) {
				chests.add(pos.asLong());
				entity++;
			}
		}
		int block = 0;
		for (long pos : chestBlocks) {
			if (chests.add(pos)) {
				block++;
			}
		}
		long key = chunkPos.pack();
		int hidden = 0;
		for (BlockEntityLedger.Entry entry : BlockEntityLedger.get(key)) {
			if (entry.type() == BlockEntityTypes.CHEST && chests.add(entry.pos().asLong())) {
				hidden++;
			}
		}
		int remembered = 0;
		for (Long2ObjectMap.Entry<BlockState> entry : StorageMemory.get(key).long2ObjectEntrySet()) {
			if (entry.getValue().is(Blocks.CHEST) && chests.add(entry.getLongKey())) {
				remembered++;
			}
		}
		return new ChunkSummary(bricks, gilded, gold, new LongArrayList(chests), new ChestSources(entity, block, hidden, remembered, BlockEntityLedger.get(key).size()),
				minX, minY, minZ, maxX, maxY, maxZ);
	}
}
