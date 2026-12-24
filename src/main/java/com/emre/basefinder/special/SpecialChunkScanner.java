package com.emre.basefinder.special;

import com.emre.basefinder.special.ChunkEvidence.SignalResult;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.BuddingAmethystBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.TwistingVinesBlock;
import net.minecraft.world.level.block.WeepingVinesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Bir chunk'taki büyüme izlerini ayrıntılı sayar (bkz. {@link GrowthSignal}). Yalnızca istemcide zaten olan blok
 * durumları okunur, sunucuya bir şey gönderilmez.
 *
 * Eşikler doğal üretimle karışmayacak biçimde seçildi:
 * - Kelp / ametist / sarmaşık: Base Finder'daki büyüme izi eşikleriyle aynı (örneklerin %60'ı tam büyümüş).
 * - Şeker kamışı: doğada boyu 2 (%61), 3 (%28) ya da 4 (%11), yaşı 0. Boyu 3'ün altındaki uç her rastgele tick'te
 *   yaşlanır, 16 tick'te bir boy uzar; 3'e ulaşınca yaşı yeniden 0 olur. Bu yüzden hem "yaşlanmış uç" hem "boyu 3'e
 *   tamamlanmış sütun" iz sayılır; doğada bu oran ~%31'dir, iz için %80 istenir.
 * - Kaktüs: üstü boş uç her rastgele tick'te 15'e kadar yaşlanır; doğada yaş 0. Çiçekli doğal uç hiç tick almaz, sayılmaz.
 * - Nether siğili: kale yaş 0 koyar; yaşı 0'dan büyük siğil tick almıştır.
 */
public final class SpecialChunkScanner {
	/** Bir iz başına tutulan en çok konum (ESP kutuları için). */
	public static final int MAX_POSITIONS = 48;
	private static final int SECTION_SIZE = 16;
	private static final int GROWN_NUMERATOR = 6;
	private static final int GROWN_DENOMINATOR = 10;
	private static final int MIN_KELP_SAMPLES = 6;
	private static final int MIN_AMETHYST_CLUSTERS = 4;
	private static final int MIN_VINE_SAMPLES = 8;
	private static final int MIN_CANE_SAMPLES = 4;
	/** Kamışta iz payı: doğada boyu 3 olan sütunların payı ~%31 olduğu için bunun çok üstünde tutulur. */
	private static final int CANE_NUMERATOR = 8;
	private static final int CANE_DENOMINATOR = 10;
	private static final int CANE_FULL_HEIGHT = 3;
	/** Kamış 16 tick'te bir boy uzar: boyu 3'e tamamlanmış sütun en az bu kadar tick almıştır. */
	private static final int CANE_TICKS_PER_GROWTH = 16;
	private static final int MIN_CACTUS_SAMPLES = 3;
	private static final int MIN_WART_SAMPLES = 4;
	private static final int MIN_FAST_HITS = 2;
	/** Ortalama yaş bu sınırı geçince süre üst sınıra dayanmış sayılır (yaş 15'te durur ya da sıfırlanır). */
	private static final double CANE_CACTUS_SATURATED_AGE = 12.0;
	private static final double WART_SATURATED_AGE = 2.5;
	private static final double WART_GROWTH_CHANCE = 0.1;
	private static final int MIN_CAVE_VINE_SAMPLES = 8;
	/** Doğada uçların %33'ü zaten yaş 25: iz için bunun çok üstü (%80) istenir. */
	private static final int CAVE_VINE_NUMERATOR = 8;
	private static final int CAVE_VINE_DENOMINATOR = 10;
	private static final int MIN_BERRY_HITS = 2;
	private static final int MIN_CROP_HITS = 2;
	/** Ekin büyüme şansı tarlanın nemine göre değişir; nemli tarlada rastgele tick başına yaklaşık 1/3. */
	private static final double CROP_GROWTH_CHANCE = 0.3;
	/** Bal seviyesi başına kabaca dakika (arının çiçeğe gidip dönmesi). */
	private static final int MINUTES_PER_HONEY = 3;
	private static final int BERRY_MINUTES = 5;

	private SpecialChunkScanner() {
	}

	/** Bu blok taramada işe yarıyor mu? Palet kontrolü: hiçbiri yoksa bölüm hiç gezilmez. */
	private static boolean isSample(BlockState state) {
		return state.is(Blocks.KELP) || state.is(Blocks.BUDDING_AMETHYST) || state.is(Blocks.WEEPING_VINES) || state.is(Blocks.TWISTING_VINES)
				|| state.is(Blocks.SUGAR_CANE) || state.is(Blocks.CACTUS) || state.is(Blocks.NETHER_WART) || state.is(Blocks.CAVE_VINES)
				|| state.is(Blocks.BEE_NEST) || state.is(Blocks.BEEHIVE) || state.is(Blocks.SWEET_BERRY_BUSH) || isVillageCrop(state);
	}

	private static boolean isVillageCrop(BlockState state) {
		return state.is(Blocks.CARROTS) || state.is(Blocks.POTATOES) || state.is(Blocks.BEETROOTS);
	}

	/** Bir izin sayımı. */
	private static final class Tally {
		private final GrowthSignal signal;
		private final LongList positions = new LongArrayList();
		private int samples;
		private int hits;
		/** Hızlı izlerde örneklerin toplam yaşı (tick cinsinden ilerleme). */
		private long ageSum;
		private long sumY;
		/** Kamış: boyu 3'e tamamlanmış sütunlar. */
		private int completed;

		private Tally(GrowthSignal signal) {
			this.signal = signal;
		}

		private void sample(boolean hit, int x, int y, int z) {
			samples++;
			if (hit) {
				hits++;
				sumY += y;
				if (positions.size() < MAX_POSITIONS) {
					positions.add(BlockPos.asLong(x, y, z));
				}
			}
		}

		private @Nullable SignalResult result() {
			if (samples == 0) {
				return null;
			}
			boolean trace;
			int minutes;
			boolean saturated;
			switch (signal) {
				case KELP -> {
					trace = samples >= MIN_KELP_SAMPLES && grown();
					minutes = signal.typicalMinutes();
					saturated = true;
				}
				case AMETHYST -> {
					trace = hits >= MIN_AMETHYST_CLUSTERS && grown();
					minutes = signal.typicalMinutes();
					saturated = true;
				}
				case VINES -> {
					trace = samples >= MIN_VINE_SAMPLES && grown();
					minutes = signal.typicalMinutes();
					saturated = true;
				}
				case SUGAR_CANE -> {
					trace = samples >= MIN_CANE_SAMPLES && hits * CANE_DENOMINATOR >= samples * CANE_NUMERATOR;
					// Boyunu tamamlamış sütun en az 16 tick almıştır; yaşlanan uçlar yaşları kadar
					double meanAge = (ageSum + (long) completed * CANE_TICKS_PER_GROWTH) / (double) samples;
					minutes = toMinutes(meanAge, 1.0);
					saturated = meanAge >= CANE_CACTUS_SATURATED_AGE;
				}
				case CACTUS -> {
					trace = samples >= MIN_CACTUS_SAMPLES && hits >= MIN_FAST_HITS && hits * 2 >= samples;
					double meanAge = ageSum / (double) samples;
					minutes = toMinutes(meanAge, 1.0);
					saturated = meanAge >= CANE_CACTUS_SATURATED_AGE;
				}
				case NETHER_WART -> {
					trace = samples >= MIN_WART_SAMPLES && hits >= MIN_FAST_HITS;
					double meanAge = ageSum / (double) samples;
					minutes = toMinutes(meanAge, WART_GROWTH_CHANCE);
					saturated = meanAge >= WART_SATURATED_AGE;
				}
				case CAVE_VINES -> {
					trace = samples >= MIN_CAVE_VINE_SAMPLES && hits * CAVE_VINE_DENOMINATOR >= samples * CAVE_VINE_NUMERATOR;
					minutes = signal.typicalMinutes();
					saturated = true;
				}
				case BEE_NEST -> {
					// Bal yalnızca arılar işlenirken birikir: tek ballı yuva bile yakında oyuncu olduğunu gösterir
					trace = hits >= 1;
					minutes = (int) Math.max(1, Math.round(ageSum * (double) MINUTES_PER_HONEY / Math.max(1, hits)));
					saturated = ageSum >= 5L * Math.max(1, hits);
				}
				case SWEET_BERRY -> {
					trace = hits >= MIN_BERRY_HITS;
					minutes = BERRY_MINUTES;
					saturated = false;
				}
				case CROPS -> {
					trace = hits >= MIN_CROP_HITS;
					minutes = toMinutes(ageSum / (double) samples, CROP_GROWTH_CHANCE);
					saturated = hits == samples;
				}
				default -> throw new IllegalStateException(signal.name());
			}
			return new SignalResult(signal, samples, hits, minutes, saturated, trace, positions);
		}

		private boolean grown() {
			return hits * GROWN_DENOMINATOR >= samples * GROWN_NUMERATOR;
		}

		private static int toMinutes(double meanAge, double growthChance) {
			return (int) Math.round(meanAge / (GrowthSignal.RANDOM_TICKS_PER_MINUTE * growthChance));
		}
	}

	/** @return chunk'ta hiçbir izin örneği yoksa null */
	public static @Nullable ChunkEvidence scan(LevelChunk chunk) {
		ChunkPos chunkPos = chunk.getPos();
		int minX = chunkPos.getMinBlockX();
		int minZ = chunkPos.getMinBlockZ();
		Tally[] tallies = new Tally[GrowthSignal.values().length];
		for (GrowthSignal signal : GrowthSignal.values()) {
			tallies[signal.ordinal()] = new Tally(signal);
		}
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		LevelChunkSection[] sections = chunk.getSections();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			if (section.hasOnlyAir() || !section.maybeHas(SpecialChunkScanner::isSample)) {
				continue;
			}
			int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			for (int y = 0; y < SECTION_SIZE; y++) {
				for (int z = 0; z < SECTION_SIZE; z++) {
					for (int x = 0; x < SECTION_SIZE; x++) {
						BlockState state = section.getBlockState(x, y, z);
						if (!isSample(state)) {
							continue;
						}
						int wx = minX + x;
						int wy = minY + y;
						int wz = minZ + z;
						if (state.is(Blocks.KELP)) {
							kelp(chunk, cursor, tallies[GrowthSignal.KELP.ordinal()], wx, wy, wz, state);
						} else if (state.is(Blocks.BUDDING_AMETHYST)) {
							amethyst(chunk, cursor, tallies[GrowthSignal.AMETHYST.ordinal()], wx, wy, wz);
						} else if (state.getBlock() instanceof WeepingVinesBlock) {
							vine(chunk, cursor, tallies[GrowthSignal.VINES.ordinal()], wx, wy, wz, state, -1);
						} else if (state.getBlock() instanceof TwistingVinesBlock) {
							vine(chunk, cursor, tallies[GrowthSignal.VINES.ordinal()], wx, wy, wz, state, 1);
						} else if (state.is(Blocks.SUGAR_CANE)) {
							sugarCane(chunk, cursor, tallies[GrowthSignal.SUGAR_CANE.ordinal()], wx, wy, wz, state);
						} else if (state.is(Blocks.CACTUS)) {
							cactus(chunk, cursor, tallies[GrowthSignal.CACTUS.ordinal()], wx, wy, wz, state);
						} else if (state.is(Blocks.CAVE_VINES)) {
							caveVine(chunk, cursor, tallies[GrowthSignal.CAVE_VINES.ordinal()], wx, wy, wz, state);
						} else if (state.is(Blocks.BEE_NEST) || state.is(Blocks.BEEHIVE)) {
							int honey = state.getValue(BeehiveBlock.HONEY_LEVEL);
							Tally bee = tallies[GrowthSignal.BEE_NEST.ordinal()];
							bee.ageSum += honey;
							bee.sample(honey > 0, wx, wy, wz);
						} else if (state.is(Blocks.SWEET_BERRY_BUSH)) {
							tallies[GrowthSignal.SWEET_BERRY.ordinal()].sample(state.getValue(SweetBerryBushBlock.AGE) < SweetBerryBushBlock.MAX_AGE, wx, wy, wz);
						} else if (isVillageCrop(state)) {
							int age = state.getBlock() instanceof CropBlock crop ? crop.getAge(state) : 0;
							Tally crops = tallies[GrowthSignal.CROPS.ordinal()];
							crops.ageSum += age;
							crops.sample(age > 0, wx, wy, wz);
						} else {
							int age = state.getValue(NetherWartBlock.AGE);
							Tally wart = tallies[GrowthSignal.NETHER_WART.ordinal()];
							wart.ageSum += age;
							wart.sample(age > 0, wx, wy, wz);
						}
					}
				}
			}
		}

		List<SignalResult> results = new ArrayList<>();
		long sumY = 0;
		int hits = 0;
		for (Tally tally : tallies) {
			SignalResult result = tally.result();
			if (result != null) {
				results.add(result);
				if (result.trace()) {
					sumY += tally.sumY;
					hits += tally.hits;
				}
			}
		}
		if (results.isEmpty()) {
			return null;
		}
		int y = hits == 0 ? 0 : (int) Math.floorDiv(sumY, hits);
		return new ChunkEvidence(chunkPos.pack(), List.copyOf(results), y);
	}

	/** Kelp ucu: son yaştaysa tam büyümüştür; üstü su olduğu halde değilse büyüyebilir örnektir. Su yüzüne dayanan uç bir şey söylemez. */
	private static void kelp(LevelChunk chunk, BlockPos.MutableBlockPos cursor, Tally tally, int x, int y, int z, BlockState state) {
		if (state.getValue(GrowingPlantHeadBlock.AGE) == GrowingPlantHeadBlock.MAX_AGE) {
			tally.sample(true, x, y, z);
		} else if (chunk.getBlockState(cursor.set(x, y + 1, z)).is(Blocks.WATER)) {
			tally.sample(false, x, y, z);
		}
	}

	/** Tomurcuklanan ametistin chunk içindeki her açık yüzü bir örnek; yüzde küme varsa iz. */
	private static void amethyst(LevelChunk chunk, BlockPos.MutableBlockPos cursor, Tally tally, int x, int y, int z) {
		for (Direction direction : Direction.values()) {
			int nx = x + direction.getStepX();
			int nz = z + direction.getStepZ();
			if (nx >> 4 != x >> 4 || nz >> 4 != z >> 4) {
				continue;
			}
			int ny = y + direction.getStepY();
			BlockState neighbor = chunk.getBlockState(cursor.set(nx, ny, nz));
			if (neighbor.is(Blocks.AMETHYST_CLUSTER)) {
				tally.sample(true, nx, ny, nz);
			} else if (neighbor.is(Blocks.SMALL_AMETHYST_BUD) || neighbor.is(Blocks.MEDIUM_AMETHYST_BUD)
					|| neighbor.is(Blocks.LARGE_AMETHYST_BUD) || BuddingAmethystBlock.canClusterGrowAtState(neighbor)) {
				tally.sample(false, nx, ny, nz);
			}
		}
	}

	/** Sarmaşık ucu: son yaştaysa iz; değilse ve büyüme yönü havaysa büyüyebilir örnek. Gövde blokları atlanır. */
	private static void vine(LevelChunk chunk, BlockPos.MutableBlockPos cursor, Tally tally, int x, int y, int z, BlockState state, int step) {
		if (state.getValue(GrowingPlantHeadBlock.AGE) == GrowingPlantHeadBlock.MAX_AGE) {
			tally.sample(true, x, y, z);
		} else if (chunk.getBlockState(cursor.set(x, y + step, z)).isAir()) {
			tally.sample(false, x, y, z);
		}
	}

	/**
	 * Şeker kamışı: yalnızca üstü hava olan uçlara bakılır (sütun başına bir kez). Boyu 3'ün altında ve yaşı 0 ise
	 * taze örnek, yaşı 0'dan büyükse yaşlanmış iz, boyu tam 3 ise tamamlanmış iz. Boyu 4 ve üstü yalnızca doğada olur, sayılmaz.
	 */
	private static void sugarCane(LevelChunk chunk, BlockPos.MutableBlockPos cursor, Tally tally, int x, int y, int z, BlockState state) {
		if (!chunk.getBlockState(cursor.set(x, y + 1, z)).isAir()) {
			return;
		}
		int height = 1;
		while (height <= CANE_FULL_HEIGHT && chunk.getBlockState(cursor.set(x, y - height, z)).is(Blocks.SUGAR_CANE)) {
			height++;
		}
		if (height > CANE_FULL_HEIGHT) {
			return;
		}
		if (height == CANE_FULL_HEIGHT) {
			tally.completed++;
			tally.sample(true, x, y, z);
			return;
		}
		int age = state.getValue(SugarCaneBlock.AGE);
		tally.ageSum += age;
		tally.sample(age > 0, x, y, z);
	}

	/**
	 * Mağara sarmaşığı ucu: yalnızca altı hava olan (büyüyebilecek) uçlar örnek; yaşı 25 ise iz. Doğada bu uçların
	 * üçte biri zaten 25'tir, bu yüzden eşik yüksektir.
	 */
	private static void caveVine(LevelChunk chunk, BlockPos.MutableBlockPos cursor, Tally tally, int x, int y, int z, BlockState state) {
		if (chunk.getBlockState(cursor.set(x, y - 1, z)).isAir()) {
			tally.sample(state.getValue(GrowingPlantHeadBlock.AGE) == GrowingPlantHeadBlock.MAX_AGE, x, y, z);
		}
	}

	/** Kaktüs ucu: üstü hava ise örnek; üstünde çiçek varsa yalnızca yaşlanmışsa (çiçeği tick ile açmışsa) sayılır. */
	private static void cactus(LevelChunk chunk, BlockPos.MutableBlockPos cursor, Tally tally, int x, int y, int z, BlockState state) {
		BlockState above = chunk.getBlockState(cursor.set(x, y + 1, z));
		int age = state.getValue(CactusBlock.AGE);
		if (above.isAir() || above.is(Blocks.CACTUS_FLOWER) && age > 0) {
			tally.ageSum += age;
			tally.sample(age > 0, x, y, z);
		}
	}
}
