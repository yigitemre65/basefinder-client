package com.emre.basefinder.scan;

import com.emre.basefinder.scan.ChunkScanResult.ChunkFinding;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BuddingAmethystBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.TwistingVinesBlock;
import net.minecraft.world.level.block.WeepingVinesBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Client'ın bellekte tuttuğu bir chunk'ı tarar. Sunucuya hiçbir şey gönderilmez; sadece zaten gelmiş veri okunur,
 * yani görüş mesafesinin dışı taranamaz.
 *
 * Üç kaynak birleştirilir:
 * 1. Chunk'ın blokları (asıl kaynak).
 * 2. Sunucunun chunk paketinde gönderdiği blok varlığı listesi (bkz. BlockEntityLedger). Blokları gizleyen
 *    sunucularda (ör. belli bir Y'nin altını taş gösterenler) blok yerinde görünmez ama listede adı geçebilir;
 *    böyle "gizli" bloklar da sayılır ve işaretlenir.
 * 3. Büyüme izleri: sadece chunk uzun süre bir oyuncunun yakınında yüklü kalırsa oluşan bitki ve kristal durumları.
 *    Base'in kendisi görünmese de (yerin altında, gizlenmiş) orada birinin uzun süre durduğunu ele verir.
 *    Kelp, tomurcuklanan ametist ve Nether sarmaşıkları (ağlayan / kıvrımlı) kullanılır; chunk ancak istatistik
 *    eşiğini geçerse iz sayılır, yani tek tük tam büyümüş bitki doğal üretimle karışmaz.
 */
public final class ChunkScanner {
	private static final int SECTION_SIZE = 16;
	/** Dev depolama sistemlerinde tek chunk'ın sınırsız blok biriktirmesini engeller (birleştirmeden önceki ham sayı). */
	private static final int MAX_MARKERS_PER_CHUNK = 2048;
	private static final int COLOR_UNMARKED = 0xFFFFFFFF;
	private static final BlockClassifier.Classification KELP_GROWTH = new BlockClassifier.Classification(BlockCategory.KELP_GROWTH, COLOR_UNMARKED);
	private static final BlockClassifier.Classification AMETHYST_GROWTH =
			new BlockClassifier.Classification(BlockCategory.AMETHYST_GROWTH, COLOR_UNMARKED);
	private static final BlockClassifier.Classification VINE_GROWTH = new BlockClassifier.Classification(BlockCategory.VINE_GROWTH, COLOR_UNMARKED);
	/**
	 * Büyüme izi ancak yeterince örnek varsa ve çoğu sonuna kadar büyümüşse sayılır. Doğal üretimde kelp ucu hiç
	 * son yaşta (25) olmaz (20-23 arası üretilir), jeoddaki tomurcukların ise yaklaşık dörtte biri küme olarak üretilir;
	 * bu yüzden "yarıdan fazlası tam büyümüş" doğal üretimle karışmaz.
	 */
	private static final int MIN_KELP_SAMPLES = 6;
	private static final int MIN_AMETHYST_CLUSTERS = 4;
	/**
	 * Nether sarmaşığı ucu doğada 17-25 arası eşit dağılımla üretilir, yani dokuzda biri zaten son yaştadır. Örnek
	 * sayısı yüksek tutulur ki birkaç doğal uç tesadüfen "çoğu tam büyümüş" görünmesin.
	 */
	private static final int MIN_VINE_SAMPLES = 8;
	private static final int GROWN_NUMERATOR = 6;
	private static final int GROWN_DENOMINATOR = 10;
	private static final BlockClassifier.Classification SPAWNER = new BlockClassifier.Classification(BlockCategory.SPAWNER, 0xFFFF3B3B);
	private static final BlockClassifier.Classification PLAYER_SPAWNER =
			new BlockClassifier.Classification(BlockCategory.PLAYER_SPAWNER, 0xFFFF00E5);
	private static final BlockClassifier.Classification LIGHT = new BlockClassifier.Classification(BlockCategory.LIGHT, 0xFFFFE066);
	private static final BlockClassifier.Classification HIDDEN_LIGHT = new BlockClassifier.Classification(BlockCategory.HIDDEN_LIGHT, 0xFFFF8A00);

	/** Spawner'lar hemen sayılmaz: doğal mı oyuncu işi mi olduğu, chunk'taki bütün spawner'lar toplanınca kararlaştırılır. */
	private record SpawnerSpot(BlockPos pos, @Nullable String mob, boolean hidden) {
	}

	private ChunkScanner() {
	}

	/** Tarama boyunca bulunan blokların toplamları; bütün kaynaklar aynı yere yazar. */
	private static final class Accumulator {
		private final BoxMerger markers = new BoxMerger();
		private final int[] counts = new int[BlockCategory.values().length];
		private final Set<BlockCategory> disabled;
		private long sumX;
		private long sumY;
		private long sumZ;
		private int total;
		private int lowX = Integer.MAX_VALUE;
		private int lowY = Integer.MAX_VALUE;
		private int lowZ = Integer.MAX_VALUE;
		private int highX = Integer.MIN_VALUE;
		private int highY = Integer.MIN_VALUE;
		private int highZ = Integer.MIN_VALUE;

		private Accumulator(Set<BlockCategory> disabled) {
			this.disabled = disabled;
		}

		/** @return blok sayıldıysa true (kategorisi ayarlardan kapalıysa false) */
		private boolean add(int x, int y, int z, BlockClassifier.Classification classification) {
			BlockCategory category = classification.category();
			if (disabled.contains(category)) {
				return false;
			}
			counts[category.ordinal()]++;
			sumX += x;
			sumY += y;
			sumZ += z;
			total++;
			lowX = Math.min(lowX, x);
			lowY = Math.min(lowY, y);
			lowZ = Math.min(lowZ, z);
			highX = Math.max(highX, x);
			highY = Math.max(highY, y);
			highZ = Math.max(highZ, z);
			if (category.marked() && markers.size() < MAX_MARKERS_PER_CHUNK) {
				markers.add(x, y, z, classification.color());
			}
			return true;
		}
	}

	/** Chunk'taki büyüme örnekleri: kaçı sonuna kadar büyümüş, kaçı hâlâ büyüyebilir durumda. */
	private static final class Growth {
		private final LongList grownKelp = new LongArrayList();
		private int kelpSamples;
		private final LongList clusters = new LongArrayList();
		private int amethystFaces;
		private final LongList grownVines = new LongArrayList();
		private int vineSamples;
		private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		/** Kelp ucu: son yaşa ulaşmışsa tam büyümüştür; üstünde su olduğu halde ulaşmamışsa "henüz büyümemiş" örnektir. */
		private void kelp(LevelChunk chunk, int x, int y, int z, BlockState state) {
			if (state.getValue(GrowingPlantHeadBlock.AGE) == GrowingPlantHeadBlock.MAX_AGE) {
				grownKelp.add(BlockPos.asLong(x, y, z));
				kelpSamples++;
			} else if (chunk.getBlockState(cursor.set(x, y + 1, z)).is(Blocks.WATER)) {
				// Su yüzeyine dayanmış kelp yaşı ne olursa olsun büyüyemez; o hiçbir şey söylemez ve sayılmaz
				kelpSamples++;
			}
		}

		/**
		 * Nether sarmaşığı ucu: son yaştaysa tam büyümüştür; değilse ve büyüme yönündeki (ağlayan aşağı, kıvrımlı yukarı)
		 * blok havaysa "hâlâ büyüyebilir" örnektir. Önü kapalı uç yaşı ne olursa olsun büyüyemez ve sayılmaz.
		 */
		private void vine(LevelChunk chunk, int x, int y, int z, BlockState state, int step) {
			if (state.getValue(GrowingPlantHeadBlock.AGE) == GrowingPlantHeadBlock.MAX_AGE) {
				grownVines.add(BlockPos.asLong(x, y, z));
				vineSamples++;
			} else if (chunk.getBlockState(cursor.set(x, y + step, z)).isAir()) {
				vineSamples++;
			}
		}

		/** Tomurcuklanan ametistin her açık yüzü bir örnektir; yüzde tam büyümüş küme varsa o yüz büyümesini bitirmiştir. */
		private void buddingAmethyst(LevelChunk chunk, int x, int y, int z) {
			for (Direction direction : Direction.values()) {
				int nx = x + direction.getStepX();
				int nz = z + direction.getStepZ();
				// Komşu chunk'taki yüzler atlanır: o chunk yüklü olmayabilir
				if (nx >> 4 != x >> 4 || nz >> 4 != z >> 4) {
					continue;
				}
				int ny = y + direction.getStepY();
				BlockState neighbor = chunk.getBlockState(cursor.set(nx, ny, nz));
				if (neighbor.is(Blocks.AMETHYST_CLUSTER)) {
					clusters.add(BlockPos.asLong(nx, ny, nz));
					amethystFaces++;
				} else if (neighbor.is(Blocks.SMALL_AMETHYST_BUD) || neighbor.is(Blocks.MEDIUM_AMETHYST_BUD)
						|| neighbor.is(Blocks.LARGE_AMETHYST_BUD) || BuddingAmethystBlock.canClusterGrowAtState(neighbor)) {
					amethystFaces++;
				}
			}
		}

		/** Eşiği geçen büyüme izlerini bulgulara ekler. */
		private void addTo(Accumulator found) {
			if (kelpSamples >= MIN_KELP_SAMPLES && grownKelp.size() * GROWN_DENOMINATOR >= kelpSamples * GROWN_NUMERATOR) {
				addAll(found, grownKelp, KELP_GROWTH);
			}
			if (clusters.size() >= MIN_AMETHYST_CLUSTERS && clusters.size() * GROWN_DENOMINATOR >= amethystFaces * GROWN_NUMERATOR) {
				addAll(found, clusters, AMETHYST_GROWTH);
			}
			if (vineSamples >= MIN_VINE_SAMPLES && grownVines.size() * GROWN_DENOMINATOR >= vineSamples * GROWN_NUMERATOR) {
				addAll(found, grownVines, VINE_GROWTH);
			}
		}

		private static void addAll(Accumulator found, LongList positions, BlockClassifier.Classification classification) {
			for (int i = 0; i < positions.size(); i++) {
				long pos = positions.getLong(i);
				found.add(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos), classification);
			}
		}
	}

	/** Bu blok taramada bir işe yarıyor mu? Palet kontrolünde kullanılır: hiçbiri yoksa bölüm hiç gezilmez. */
	private static boolean isScanned(BlockState state) {
		return BlockClassifier.isInteresting(state) || isGrowthSample(state);
	}

	private static boolean isGrowthSample(BlockState state) {
		return state.is(Blocks.KELP) || state.is(Blocks.BUDDING_AMETHYST) || state.is(Blocks.WEEPING_VINES) || state.is(Blocks.TWISTING_VINES);
	}

	/**
	 * @param disabled ayarlardan kapatılmış kategoriler; bu bloklar hiç yokmuş gibi davranılır: sayılmaz, işaretlenmez,
	 *                 base sınırlarını ve sınıflandırmayı etkilemez
	 * @return chunk'ta ilgi çekici hiçbir blok yoksa null
	 */
	public static @Nullable ChunkScanResult scan(ClientLevel level, LevelChunk chunk, Set<BlockCategory> disabled) {
		ChunkPos chunkPos = chunk.getPos();
		int minX = chunkPos.getMinBlockX();
		int minZ = chunkPos.getMinBlockZ();
		Accumulator found = new Accumulator(disabled);
		boolean growthEnabled = !disabled.contains(BlockCategory.KELP_GROWTH) || !disabled.contains(BlockCategory.AMETHYST_GROWTH)
				|| !disabled.contains(BlockCategory.VINE_GROWTH);
		Growth growth = new Growth();
		List<SpawnerSpot> spawners = new ArrayList<>();
		long chunkKey = chunkPos.pack();

		LevelChunkSection[] sections = chunk.getSections();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			// maybeHas sadece section'ın paletine bakar (genelde birkaç blok tipi), 4096 bloğu gezmez.
			// Section'ların çoğu burada elendiği için tarama ucuz kalır.
			if (section.hasOnlyAir() || !section.maybeHas(growthEnabled ? ChunkScanner::isScanned : BlockClassifier::isInteresting)) {
				continue;
			}

			int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			for (int y = 0; y < SECTION_SIZE; y++) {
				for (int z = 0; z < SECTION_SIZE; z++) {
					for (int x = 0; x < SECTION_SIZE; x++) {
						BlockState state = section.getBlockState(x, y, z);
						BlockClassifier.Classification classification = BlockClassifier.classify(state);
						if (classification != null && classification.category() == BlockCategory.SPAWNER) {
							BlockPos pos = new BlockPos(minX + x, minY + y, minZ + z);
							spawners.add(new SpawnerSpot(pos, spawnerMob(level, chunkKey, pos), false));
						} else if (classification != null) {
							found.add(minX + x, minY + y, minZ + z, classification);
						} else if (growthEnabled && state.is(Blocks.KELP)) {
							growth.kelp(chunk, minX + x, minY + y, minZ + z, state);
						} else if (growthEnabled && state.is(Blocks.BUDDING_AMETHYST)) {
							growth.buddingAmethyst(chunk, minX + x, minY + y, minZ + z);
						} else if (growthEnabled && state.getBlock() instanceof WeepingVinesBlock) {
							growth.vine(chunk, minX + x, minY + y, minZ + z, state, -1);
						} else if (growthEnabled && state.getBlock() instanceof TwistingVinesBlock) {
							growth.vine(chunk, minX + x, minY + y, minZ + z, state, 1);
						}
					}
				}
			}
		}

		int hidden = addHiddenBlocks(chunk, found, spawners);
		resolveSpawners(level, spawners, found);
		hidden += addLights(level, chunk, found);
		growth.addTo(found);
		if (found.total == 0) {
			return null;
		}

		AABB bounds = new AABB(found.lowX, found.lowY, found.lowZ, found.highX + 1, found.highY + 1, found.highZ + 1);
		ChunkFinding finding = new ChunkFinding(found.counts, countVillagers(level, chunkPos, found.counts),
				found.sumX, found.sumY, found.sumZ, found.total, bounds);
		return new ChunkScanResult(found.markers.merge(), finding, hidden);
	}

	/**
	 * Sunucunun blok varlığı listesinde olup yerinde başka bir blok (taş, hava...) görünenleri ekler.
	 * Yerinde zaten kendisi duran bloklar yukarıdaki döngüde sayıldığı için atlanır.
	 *
	 * @return eklenen gizli blok sayısı
	 */
	private static int addHiddenBlocks(LevelChunk chunk, Accumulator found, List<SpawnerSpot> spawners) {
		int hidden = 0;
		LongSet ledgerPositions = new LongOpenHashSet();
		for (BlockEntityLedger.Entry entry : BlockEntityLedger.get(chunk.getPos().pack())) {
			BlockPos pos = entry.pos();
			if (BlockClassifier.isInteresting(chunk.getBlockState(pos))) {
				continue;
			}
			ledgerPositions.add(pos.asLong());
			BlockClassifier.Classification classification = BlockClassifier.classify(entry.type());
			if (classification != null && classification.category() == BlockCategory.SPAWNER) {
				if (!found.disabled.contains(BlockCategory.SPAWNER)) {
					spawners.add(new SpawnerSpot(pos, entry.mob(), true));
					hidden++;
				}
			} else if (classification != null && found.add(pos.getX(), pos.getY(), pos.getZ(), classification)) {
				hidden++;
			}
		}
		// Görülüp sonra sunucunun yaklaşan oyuncudan gizlediği depolar (bkz. StorageMemory)
		for (Long2ObjectMap.Entry<BlockState> remembered : StorageMemory.get(chunk.getPos().pack()).long2ObjectEntrySet()) {
			long pos = remembered.getLongKey();
			if (ledgerPositions.contains(pos) || BlockClassifier.isInteresting(chunk.getBlockState(BlockPos.of(pos)))) {
				continue;
			}
			BlockClassifier.Classification classification = BlockClassifier.classify(remembered.getValue());
			if (classification != null && found.add(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos), classification)) {
				hidden++;
			}
		}
		return hidden;
	}

	/**
	 * Spawner'ın mobu: önce chunk paketindeki kayıttan, yoksa (spawner sonradan değiştiyse) istemcinin spawner'ın
	 * içinde döndürdüğü mobdan.
	 */
	private static @Nullable String spawnerMob(ClientLevel level, long chunkKey, BlockPos pos) {
		for (BlockEntityLedger.Entry entry : BlockEntityLedger.get(chunkKey)) {
			if (entry.pos().equals(pos) && entry.mob() != null) {
				return entry.mob();
			}
		}
		if (level.getBlockEntity(pos) instanceof SpawnerBlockEntity spawner) {
			Entity display = spawner.getSpawner().getOrCreateDisplayEntity(level, pos);
			if (display != null) {
				return BuiltInRegistries.ENTITY_TYPE.getKey(display.getType()).toString();
			}
		}
		return null;
	}

	/** Toplanan spawner'ları doğal (SPAWNER) ya da oyuncu işi (PLAYER_SPAWNER) olarak sayar (bkz. TraceRules). */
	private static void resolveSpawners(ClientLevel level, List<SpawnerSpot> spawners, Accumulator found) {
		int cluster = TraceRules.SPAWNER_CLUSTER_DISTANCE;
		for (SpawnerSpot spot : spawners) {
			boolean clustered = false;
			for (SpawnerSpot other : spawners) {
				if (other != spot && other.pos.distManhattan(spot.pos) <= cluster * 2 && other.pos.closerThan(spot.pos, cluster + 0.5)) {
					clustered = true;
					break;
				}
			}
			boolean player = TraceRules.isPlayerSpawner(level, spot.pos, spot.mob, spot.hidden, clustered);
			found.add(spot.pos.getX(), spot.pos.getY(), spot.pos.getZ(), player ? PLAYER_SPAWNER : SPAWNER);
		}
	}

	/**
	 * Işık izleri: sunucunun gönderdiği blok ışığı verisi okunur. Işık bölümü boşsa (çoğu yer altı bölümü) hiç
	 * gezilmez. Bir hücrede ışık parlaksa iki durum vardır: orada görünen blok bu ışığı veriyordur (doğal değilse
	 * LIGHT), ya da orada ışık vermeyen ve ışık geçirmeyen bir blok (taş) görünüyordur. İkincisi doğada olamaz:
	 * ışık geçirmeyen bloğun içinde ışık bulunmaz. Sunucu oradaki asıl bloğu gizlemiş ama ışığını gizlememiştir.
	 *
	 * @return gizli ışık kaynağı sayısı
	 */
	private static int addLights(ClientLevel level, LevelChunk chunk, Accumulator found) {
		boolean wantLight = !found.disabled.contains(BlockCategory.LIGHT);
		boolean wantHidden = !found.disabled.contains(BlockCategory.HIDDEN_LIGHT);
		if (!wantLight && !wantHidden) {
			return 0;
		}
		LayerLightEventListener blockLight = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
		ChunkPos chunkPos = chunk.getPos();
		int minX = chunkPos.getMinBlockX();
		int minZ = chunkPos.getMinBlockZ();
		int maxY = TraceRules.lightMaxY(level);
		int hidden = 0;
		LevelChunkSection[] sections = chunk.getSections();
		for (int index = 0; index < sections.length; index++) {
			int sectionY = chunk.getSectionYFromSectionIndex(index);
			int minY = SectionPos.sectionToBlockCoord(sectionY);
			if (minY > maxY) {
				continue;
			}
			DataLayer light = blockLight.getDataLayerData(SectionPos.of(chunkPos, sectionY));
			if (light == null || light.isEmpty() || light.isDefinitelyHomogenous() && !light.isDefinitelyFilledWith(15)) {
				continue;
			}
			LevelChunkSection section = sections[index];
			for (int y = 0; y < SECTION_SIZE && minY + y <= maxY; y++) {
				for (int z = 0; z < SECTION_SIZE; z++) {
					for (int x = 0; x < SECTION_SIZE; x++) {
						if (light.get(x, y, z) < TraceRules.MIN_LIGHT) {
							continue;
						}
						BlockState state = section.getBlockState(x, y, z);
						int emission = state.getLightEmission();
						if (emission >= TraceRules.MIN_LIGHT) {
							if (wantLight && !TraceRules.isNaturalLight(state, level.dimension(), section)) {
								found.add(minX + x, minY + y, minZ + z, LIGHT);
							}
						} else if (wantHidden && emission == 0 && state.isSolidRender()
								&& isPointSource(blockLight, minX + x, minY + y, minZ + z, light.get(x, y, z))) {
							if (found.add(minX + x, minY + y, minZ + z, HIDDEN_LIGHT)) {
								hidden++;
							}
						}
					}
				}
			}
		}
		return hidden;
	}

	/**
	 * Hücre noktasal bir ışık kaynağı mı (meşale, fener)? Hiçbir komşusu ondan parlak değil ve en fazla bir komşusu
	 * aynı parlaklıkta. Sunucu derin katmanı tamamen sahte taşla dolduruyorsa lav gölleri de taşın içinde ışık
	 * gibi görünür; ama lav yan yana duran çok sayıda 15'lik hücredir ve buradan geçmez.
	 */
	private static boolean isPointSource(LayerLightEventListener blockLight, int x, int y, int z, int value) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		int equal = 0;
		for (Direction direction : Direction.values()) {
			int neighbor = blockLight.getLightValue(cursor.set(x + direction.getStepX(), y + direction.getStepY(), z + direction.getStepZ()));
			if (neighbor > value) {
				return false;
			}
			if (neighbor == value && ++equal > 1) {
				return false;
			}
		}
		return true;
	}

	private static int countVillagers(ClientLevel level, ChunkPos chunkPos, int[] counts) {
		// Köylü sayısı sadece hopper varsa anlamlı; yoksa entity sorgusunu hiç yapma
		if (counts[BlockCategory.HOPPER.ordinal()] == 0) {
			return 0;
		}
		AABB bounds = new AABB(
				chunkPos.getMinBlockX(), level.getMinY(), chunkPos.getMinBlockZ(),
				chunkPos.getMaxBlockX() + 1, level.getMaxY() + 1, chunkPos.getMaxBlockZ() + 1);
		return level.getEntitiesOfClass(Villager.class, bounds).size();
	}
}
