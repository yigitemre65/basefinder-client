package com.emre.basefinder.scan;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Bir chunk'a oyuncu dokunmuş mu: blok koyulmuş, kazılmış ya da yıkılmış mı. Sadece client'ın elindeki bloklara bakılır.
 *
 * İzler:
 * <ul>
 * <li>Güçlü: doğada ve hiçbir yapıda oluşmayan bloklar (shulker, hopper, piston, beton, beacon...). Tek tanesi yeter.</li>
 * <li>Yapı bloğu: tahta, basamak, cam, meşale, sandık, tarla toprağı, toprak yol, kalıcı yaprak (elle koyulan yaprak
 * {@code persistent=true} olur), yan yatırılmış ya da Y 8 üstündeki açıkta deepslate...</li>
 * <li>Kazı: aşağı inen dar geçit, yani kuyu ya da merdiven ({@link DescentScanner}).</li>
 * <li>Yıkım: gökyüzüne açık düz toprak. Çimen kazılınca ya da üstüne bir şey koyulup kaldırılınca altındaki toprak açıkta
 * kalır; doğada en üst blok çimen, kum, kar ya da taştır.</li>
 * </ul>
 * Doğal yapılar (köy, maden ocağı, zindan, harabe portal...) da yapı bloğu içerir. İşaret blokları (çan, örümcek ağı,
 * spawner, yosunlu kırık taş, çatlak obsidyen...) bulunan chunk "yapı" sayılır; köy çanının çevresi modülde ayrıca ele
 * alınır. Güçlü iz varsa yapı içinde de "değişmiş" denir.
 */
public final class NaturalChunkAnalyzer {
	public enum Kind {
		STRONG, BUILT, MARKER
	}

	/**
	 * Tek chunk'ın ham tarama sonucu. Son karar (köy çevresi dahil) modülde verilir.
	 *
	 * @param surfaceY chunk'ın tipik yüzey yüksekliği (renkli kare buraya çizilir)
	 * @param mineshaft maden ocağı (yer altında yalnız tahta, çit, ray, zincir) ya da köy kenarı (yalnız yol, tarla)
	 * @param bell      chunk'ta köy çanı var
	 * @param reasons   en çok bulunan izlerin kısa özeti (log için)
	 */
	public record Result(int surfaceY, int strong, int built, int dirt, int cavities, int shafts, boolean marker,
			boolean mineshaft, boolean bell, String reasons, java.util.List<DescentScanner.Descent> descents,
			long upperCells, long upperAir, long lowerCells, long lowerAir, int waterColumns) {
		/** Yüzeyi çoğunlukla su olan chunk (deniz, göl): altı görülemez, yüzeyinde iz olamaz. */
		public boolean water() {
			return waterColumns >= WATER_COLUMNS;
		}

		/** Yüzeyin altı, Y 0 üstü neredeyse hiç boşluk içermiyor: sunucu mağaraları doldurmuş, kazı görünmez. */
		public boolean upperMasked() {
			return upperCells >= MIN_CELLS && upperAir < upperCells * MASKED_AIR;
		}

		/** Y 0 altı neredeyse hiç boşluk içermiyor (DonutSMP uzakta tamamen deepslate gönderir). */
		public boolean lowerMasked() {
			return lowerCells >= MIN_CELLS && lowerAir < lowerCells * MASKED_AIR;
		}

		/** Aşağı kazı kesin mi: ağzı gökyüzüne açık ya da {@link #DEEP_DESCENT} kattan derin iniş. */
		public boolean dugDown() {
			return descents.stream().anyMatch(d -> d.skyMouth() || d.depth() >= DEEP_DESCENT);
		}

		/** Güçlü iz hariç, zayıf izlerin toplam puanı. */
		public int weakScore() {
			return built + dirt / DIRT_PER_POINT + CAVITY_WEIGHT * (cavities + shafts);
		}
	}

	public static final int DIRT_PER_POINT = 2;
	public static final int CAVITY_WEIGHT = 1;
	public static final int DEEP_DESCENT = 12;
	/** Yer altında bundan az hava varsa (vanilla'da %13-23) veri maskelenmiş sayılır. */
	public static final double MASKED_AIR = 0.003;
	private static final int MIN_CELLS = 2048;
	/** Bu kadar sütunun (256'dan) en üstü sıvıysa chunk deniz/göl sayılır. */
	public static final int WATER_COLUMNS = 160;
	private static final int UNDER_SURFACE = 4;
	private static final int DEEPSLATE_MAX_Y = 8;
	private static final int MIN_CAVITY_COLUMNS = 10;
	private static final int REASON_COUNT = 4;
	private static final int[][] NEIGHBOURS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	private static final Map<Block, Kind> OVERWORLD = build(Level.OVERWORLD);
	private static final Map<Block, Kind> NETHER = build(Level.NETHER);
	private static final Map<Block, Kind> END = build(Level.END);

	private NaturalChunkAnalyzer() {
	}

	public static @Nullable Kind kind(ResourceKey<Level> dimension, Block block) {
		return table(dimension).get(block);
	}

	private static Map<Block, Kind> table(ResourceKey<Level> dimension) {
		return dimension == Level.NETHER ? NETHER : dimension == Level.END ? END : OVERWORLD;
	}

	/**
	 * @param dig kazı izleri de aransın mı (oyulmuş boşluk ve kuyu; en pahalı kısım)
	 */
	/** Test ölçümü: blok taraması en uzun/toplam, iniş taraması en uzun/toplam (ns). */
	public static final long[] PROFILE = new long[4];
	public static final long[] PROFILE_COUNT = new long[1];

	public static Result analyze(Level level, LevelChunk chunk, boolean dig) {
		long t0 = System.nanoTime();
		Map<Block, Kind> table = table(level.dimension());
		boolean overworld = level.dimension() == Level.OVERWORLD;
		Predicate<BlockState> interesting = state -> table.containsKey(state.getBlock()) || isPlacedLeaves(state)
				|| overworld && state.is(Blocks.DEEPSLATE);
		Object2IntOpenHashMap<Block> counts = new Object2IntOpenHashMap<>();
		int strong = 0;
		int built = 0;
		boolean marker = false;
		boolean bell = false;
		int mineshaftUnder = 0;
		int villagePath = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		LevelChunkSection[] sections = chunk.getSections();
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		int[] heights = new int[256];
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				heights[z * 16 + x] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
			}
		}
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			if (section.hasOnlyAir() || !section.maybeHas(interesting)) {
				continue;
			}
			int sectionY = chunk.getSectionYFromSectionIndex(index) << 4;
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						Block block = state.getBlock();
						Kind kind = table.get(block);
						if (kind == null) {
							if (isPlacedLeaves(state)) {
								kind = Kind.BUILT;
							} else if (overworld && block == Blocks.DEEPSLATE && isOddDeepslate(chunk, state, pos.set(baseX + x, sectionY + y, baseZ + z))) {
								kind = Kind.BUILT;
							} else {
								continue;
							}
						}
						counts.addTo(block, 1);
						switch (kind) {
							case STRONG -> strong++;
							case BUILT -> built++;
							case MARKER -> {
								marker = true;
								bell |= block == Blocks.BELL;
							}
						}
						if (block == Blocks.DIRT_PATH || block == Blocks.FARMLAND) {
							villagePath++;
						}
						if (kind == Kind.BUILT && isMineshaftBlock(block) && sectionY + y < heights[z * 16 + x] - 2) {
							mineshaftUnder++;
						}
					}
				}
			}
		}

		long t1 = System.nanoTime();
		PROFILE[0] = Math.max(PROFILE[0], t1 - t0);
		PROFILE[1] += t1 - t0;
		PROFILE_COUNT[0]++;
		int dirt = overworld ? exposedDirt(chunk, heights, baseX, baseZ) : 0;
		long upperCells = 0, upperAir = 0, lowerCells = 0, lowerAir = 0;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int top = heights[z * 16 + x] - UNDER_SURFACE;
				for (int y = chunk.getMinY(); y <= top; y++) {
					boolean air = CavityScanner.isOpen(sections[chunk.getSectionIndex(y)].getBlockState(x, y & 15, z));
					if (y >= 0) {
						upperCells++;
						upperAir += air ? 1 : 0;
					} else {
						lowerCells++;
						lowerAir += air ? 1 : 0;
					}
				}
			}
		}
		int waterColumns = 0;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int y = heights[z * 16 + x] - 1;
				if (y >= chunk.getMinY() && !sections[chunk.getSectionIndex(y)].getFluidState(x, y & 15, z).isEmpty()) {
					waterColumns++;
				}
			}
		}
		int[] tops = heights.clone();
		Arrays.sort(tops);
		int surfaceY = tops[tops.length / 2] + 1;

		int cavities = 0;
		java.util.List<DescentScanner.Descent> descents = java.util.List.of();
		if (dig) {
			long c1 = System.nanoTime();
			descents = DescentScanner.scan(level, chunk);
			long took = System.nanoTime() - c1;
			PROFILE[2] = Math.max(PROFILE[2], took);
			PROFILE[3] += took;
		}
		int shafts = descents.size();
		// Maden ocağı: yapı bloklarının (neredeyse) hepsi yerin altındaki tahta, çit, ray, zincir
		// Köy kenarı: çanın uzağında kalan köy yolları ve tarlalar, başka yapı bloğu yokken
		boolean mineshaft = mineshaftUnder >= 3 && mineshaftUnder >= built * 0.9 || villagePath >= 8 && villagePath >= built * 0.9;
		return new Result(surfaceY, strong, built, dirt, cavities, shafts, marker, mineshaft, bell,
				reasons(counts, dirt, cavities, shafts), descents, upperCells, upperAir, lowerCells, lowerAir, waterColumns);
	}

	private static boolean isMineshaftBlock(Block block) {
		String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
		return id.endsWith("_planks") || id.endsWith("_fence") || id.endsWith("rail") || id.endsWith("chain") || id.endsWith("torch");
	}

	/**
	 * Gökyüzüne açık düz toprak: yanında aynı yükseklikte en az bir çimen bloğu olanlar. Çimen kazılınca açılan toprak
	 * düz zeminde, çimenin hizasında kalır; dağ yamaçlarındaki doğal açık toprak ise basamaklıdır, sayılmaz.
	 */
	private static int exposedDirt(LevelChunk chunk, int[] heights, int baseX, int baseZ) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int count = 0;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int top = heights[z * 16 + x];
				if (!chunk.getBlockState(pos.set(baseX + x, top, baseZ + z)).is(Blocks.DIRT)) {
					continue;
				}
				for (int[] d : NEIGHBOURS) {
					int nx = x + d[0];
					int nz = z + d[1];
					if (nx >= 0 && nx < 16 && nz >= 0 && nz < 16 && heights[nz * 16 + nx] == top
							&& chunk.getBlockState(pos.set(baseX + nx, top, baseZ + nz)).is(Blocks.GRASS_BLOCK)) {
						count++;
						break;
					}
				}
			}
		}
		return count;
	}

	/** Elle koyulan yaprak kalıcıdır; ağaçla oluşan yaprak değil. */
	private static boolean isPlacedLeaves(BlockState state) {
		return state.getBlock() instanceof LeavesBlock && state.getValue(BlockStateProperties.PERSISTENT);
	}

	/**
	 * Deepslate doğada hep dik oluşur ve Y 8'in üstüne çıkmaz. Yalnızca havaya açık olanlar sayılır: sunucunun anti-xray
	 * dolgusu gömülü yerlere rastgele blok koyabilir, oyuncunun koyduğu ise bir yapının yüzünde durur.
	 */
	private static boolean isOddDeepslate(LevelChunk chunk, BlockState state, BlockPos pos) {
		boolean rotated = state.hasProperty(RotatedPillarBlock.AXIS) && state.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y;
		if (!rotated && pos.getY() <= DEEPSLATE_MAX_Y) {
			return false;
		}
		BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			next.setWithOffset(pos, direction);
			if ((next.getX() >> 4) == chunk.getPos().x() && (next.getZ() >> 4) == chunk.getPos().z() && chunk.getBlockState(next).isAir()) {
				return true;
			}
		}
		return false;
	}

	private static String reasons(Object2IntOpenHashMap<Block> counts, int dirt, int cavities, int shafts) {
		StringBuilder text = new StringBuilder();
		counts.object2IntEntrySet().stream()
				.sorted((a, b) -> Integer.compare(b.getIntValue(), a.getIntValue()))
				.limit(REASON_COUNT)
				.forEach(entry -> text.append(text.isEmpty() ? "" : ", ")
						.append(BuiltInRegistries.BLOCK.getKey(entry.getKey()).getPath()).append(' ').append(entry.getIntValue()));
		if (dirt > 0) {
			text.append(text.isEmpty() ? "" : ", ").append("açık toprak ").append(dirt);
		}
		if (cavities > 0) {
			text.append(text.isEmpty() ? "" : ", ").append("oyulmuş boşluk ").append(cavities);
		}
		if (shafts > 0) {
			text.append(text.isEmpty() ? "" : ", ").append("aşağı kazı ").append(shafts);
		}
		return text.toString();
	}

	private static Map<Block, Kind> build(ResourceKey<Level> dimension) {
		Map<Block, Kind> map = new Reference2ObjectOpenHashMap<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			Kind kind = classify(BuiltInRegistries.BLOCK.getKey(block).getPath(), dimension);
			if (kind != null) {
				map.put(block, kind);
			}
		}
		return map;
	}

	private static @Nullable Kind classify(String id, ResourceKey<Level> dimension) {
		boolean nether = dimension == Level.NETHER;
		boolean end = dimension == Level.END;
		// Boyutun kendi doğal blokları ve yapıları
		if (nether && (id.contains("nether_brick") || id.contains("blackstone") || id.equals("gold_block") || id.equals("chain")
				|| id.equals("iron_chain") || id.equals("lantern") || id.equals("soul_lantern") || id.equals("basalt") || id.equals("polished_basalt"))) {
			return id.equals("basalt") ? null : Kind.MARKER;
		}
		if (nether && (id.equals("glowstone") || id.equals("shroomlight") || id.equals("netherrack") || id.equals("magma_block"))) {
			return null;
		}
		if (end && (id.startsWith("purpur") || id.equals("end_stone_bricks") || id.endsWith("end_stone_brick_slab") || id.endsWith("end_stone_brick_stairs")
				|| id.endsWith("end_stone_brick_wall") || id.equals("end_rod") || id.equals("magenta_stained_glass") || id.equals("ender_chest")
				|| id.equals("brewing_stand") || id.equals("dragon_head") || id.equals("dragon_wall_head") || id.equals("bedrock") || id.equals("end_gateway")
				|| id.equals("iron_bars") || id.equals("obsidian"))) {
			return Kind.MARKER;
		}
		if (id.equals("bell") || id.equals("cobweb") || id.equals("spawner") || id.equals("mossy_cobblestone") || id.equals("end_portal_frame")
				|| id.startsWith("suspicious_") || id.equals("crying_obsidian") || id.equals("reinforced_deepslate") || id.equals("trial_spawner")
				|| id.equals("vault") || id.equals("sea_lantern") || id.startsWith("prismarine") || id.equals("dark_prismarine")
				|| id.equals("decorated_pot") || id.equals("sculk_shrieker")
				|| !nether && (id.equals("netherrack") || id.equals("gold_block") || id.equals("nether_bricks"))) {
			return Kind.MARKER;
		}
		if (id.endsWith("shulker_box") || id.equals("hopper") || id.equals("observer") || id.equals("piston") || id.equals("sticky_piston")
				|| id.equals("piston_head") || id.equals("repeater") || id.equals("comparator") || id.endsWith("_concrete") || id.endsWith("_concrete_powder")
				|| id.equals("beacon") || id.equals("netherite_block") || id.equals("diamond_block") || id.equals("emerald_block")
				|| id.equals("enchanting_table") || id.endsWith("anvil") || id.equals("respawn_anchor") || id.equals("lodestone")
				|| id.equals("scaffolding") || id.equals("target") || id.equals("crafter") || id.equals("daylight_detector")
				|| id.equals("note_block") || id.equals("jukebox") || id.equals("redstone_lamp") || id.equals("redstone_block")
				|| id.equals("slime_block") || id.equals("honey_block") || id.contains("copper_bulb") || id.equals("glowstone")
				|| !end && id.equals("ender_chest") || !end && id.equals("end_rod") || id.equals("conduit") || id.equals("beehive")) {
			return Kind.STRONG;
		}
		if (id.endsWith("_planks") || id.endsWith("_slab") || id.endsWith("_stairs") || id.endsWith("_fence") || id.endsWith("_fence_gate")
				|| id.endsWith("_door") || id.endsWith("_trapdoor") || id.endsWith("_button") || id.endsWith("_pressure_plate")
				|| id.endsWith("_carpet") || id.endsWith("_wool") || id.endsWith("_bed") || id.endsWith("banner") || id.endsWith("sign")
				|| id.endsWith("candle") || id.contains("stained_glass") || id.endsWith("glazed_terracotta") || id.endsWith("_wall")
				|| id.contains("brick") || id.startsWith("polished_") || id.startsWith("chiseled_") || id.startsWith("cut_")
				|| id.startsWith("smooth_") && !id.equals("smooth_basalt") || id.startsWith("stripped_") || id.startsWith("potted_")
				|| id.equals("glass") || id.equals("glass_pane") || id.equals("tinted_glass") || id.endsWith("torch") || id.endsWith("lantern")
				|| id.equals("chest") || id.equals("trapped_chest") || id.equals("barrel") || id.equals("furnace") || id.equals("smoker")
				|| id.equals("blast_furnace") || id.equals("crafting_table") || id.equals("ladder") || id.endsWith("rail")
				|| id.equals("farmland") || id.equals("dirt_path") || id.endsWith("bookshelf") || id.equals("hay_block")
				|| id.equals("iron_bars") || id.equals("chain") || id.equals("iron_chain") || id.equals("lever") || id.equals("composter")
				|| id.equals("lectern") || id.equals("cartography_table") || id.equals("fletching_table") || id.equals("smithing_table")
				|| id.equals("stonecutter") || id.equals("grindstone") || id.equals("loom") || id.endsWith("cauldron") || id.equals("brewing_stand")
				|| id.equals("flower_pot") || id.equals("cobblestone") || id.equals("tnt") || id.endsWith("campfire") || id.equals("bricks")
				|| id.equals("iron_block") || id.endsWith("_tiles") || id.equals("packed_mud")) {
			return Kind.BUILT;
		}
		return null;
	}
}
