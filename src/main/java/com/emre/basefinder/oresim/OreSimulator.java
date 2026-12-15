package com.emre.basefinder.oresim;

import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.feature.AbstractOreFeature;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bir chunk'ın cevherlerini dünya seed'inden yeniden üretir. Oyunun kendi süslemesi taklit edilir
 * (ChunkGenerator.applyBiomeDecoration): dekorasyon seed'i, 3x3 chunk'ın biyomlarındaki özelliklerin sıra numaraları,
 * her özelliğin kendi tohumu ve yerleştirme kuralları birebir aynıdır; yalnızca cevher özellikleri (AbstractOreFeature:
 * OreFeature ve ScatteredOreFeature) çalıştırılır. Biyom ve özellik tanımları oyunun içindeki varsayılan dünya ayarlarından alınır,
 * yani sunucu özel bir dünya üretimi kullanıyorsa sonuç tutmaz.
 *
 * Arazi istemcinin gördüğü chunk'lardan gelir: 3x3 chunk'ın bölümleri kopyalanır, içlerindeki bütün cevherler (gerçek
 * ya da anti-xray'in sahte koyduğu) taşa çevrilir ve oyunun cevher kodu bu kopyaya yazar. Kopyada beliren cevherler
 * sonuçtur. Kopyalama ana thread'de ({@link #snapshot}), simülasyon bir iş thread'inde ({@link #simulate}) yapılır.
 */
public final class OreSimulator {
	/** Simülasyonun ürettiği bir cevher bloğu. */
	public record Ore(BlockPos pos, Block block) {
	}

	/** Ana thread'de alınmış 3x3 chunk kopyası; iş thread'i yalnızca buna dokunur. */
	public record Snapshot(ChunkPos center, Long2ObjectMap<LevelChunkSection[]> sections) {
	}

	/** Bir cevherin yerine kopyada konacak taş: taş, deepslate ya da netherrack. */
	private static final Map<Block, Block> BASE = Map.ofEntries(
			Map.entry(Blocks.COAL_ORE, Blocks.STONE), Map.entry(Blocks.IRON_ORE, Blocks.STONE),
			Map.entry(Blocks.COPPER_ORE, Blocks.STONE), Map.entry(Blocks.GOLD_ORE, Blocks.STONE),
			Map.entry(Blocks.REDSTONE_ORE, Blocks.STONE), Map.entry(Blocks.EMERALD_ORE, Blocks.STONE),
			Map.entry(Blocks.LAPIS_ORE, Blocks.STONE), Map.entry(Blocks.DIAMOND_ORE, Blocks.STONE),
			Map.entry(Blocks.DEEPSLATE_COAL_ORE, Blocks.DEEPSLATE), Map.entry(Blocks.DEEPSLATE_IRON_ORE, Blocks.DEEPSLATE),
			Map.entry(Blocks.DEEPSLATE_COPPER_ORE, Blocks.DEEPSLATE), Map.entry(Blocks.DEEPSLATE_GOLD_ORE, Blocks.DEEPSLATE),
			Map.entry(Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.DEEPSLATE), Map.entry(Blocks.DEEPSLATE_EMERALD_ORE, Blocks.DEEPSLATE),
			Map.entry(Blocks.DEEPSLATE_LAPIS_ORE, Blocks.DEEPSLATE), Map.entry(Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.DEEPSLATE),
			Map.entry(Blocks.NETHER_GOLD_ORE, Blocks.NETHERRACK), Map.entry(Blocks.NETHER_QUARTZ_ORE, Blocks.NETHERRACK),
			Map.entry(Blocks.ANCIENT_DEBRIS, Blocks.NETHERRACK));

	private static HolderLookup.@Nullable Provider lookup;

	private final long seed;
	private final HolderLookup.RegistryLookup<Biome> biomes;
	private final BiomeSource biomeSource;
	private final ChunkGenerator generator;
	private final List<FeatureSorter.StepFeatureData> steps;
	private final LevelHeightAccessor height;
	private final PalettedContainerFactory containers;

	private OreSimulator(long seed, HolderLookup.Provider lookup, ResourceKey<NoiseGeneratorSettings> noise,
			ResourceKey<net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList> parameters, LevelHeightAccessor height,
			PalettedContainerFactory containers) {
		this.seed = seed;
		this.biomes = lookup.lookupOrThrow(Registries.BIOME);
		this.biomeSource = MultiNoiseBiomeSource.createFromPreset(lookup.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(parameters));
		this.generator = new NoiseBasedChunkGenerator(biomeSource, lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(noise));
		// ChunkGenerator'ın kendi sıralamasıyla aynı girdi: biyom kaynağının olası biyomları
		this.steps = FeatureSorter.buildFeaturesPerStep(List.copyOf(biomeSource.possibleBiomes()),
				biome -> biome.value().getGenerationSettings().features(), true);
		this.height = height;
		this.containers = containers;
	}

	/**
	 * İş thread'inde çağrılmalı: ilk çağrıda oyunun bütün varsayılan dünya tanımları kurulur (bir iki saniye sürer).
	 *
	 * @return boyutta cevher üretimi yoksa (End) null
	 */
	public static @Nullable OreSimulator create(long seed, ResourceKey<Level> dimension, LevelHeightAccessor height, PalettedContainerFactory containers) {
		ResourceKey<NoiseGeneratorSettings> noise;
		ResourceKey<net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList> parameters;
		if (dimension == Level.OVERWORLD) {
			noise = NoiseGeneratorSettings.OVERWORLD;
			parameters = MultiNoiseBiomeSourceParameterLists.OVERWORLD;
		} else if (dimension == Level.NETHER) {
			noise = NoiseGeneratorSettings.NETHER;
			parameters = MultiNoiseBiomeSourceParameterLists.NETHER;
		} else {
			return null;
		}
		synchronized (OreSimulator.class) {
			if (lookup == null) {
				lookup = VanillaRegistries.createWorldLookup();
			}
		}
		return new OreSimulator(seed, lookup, noise, parameters, height, containers);
	}

	/** Seed metni: sayıysa kendisi, değilse oyunun yaptığı gibi metnin hash'i. */
	public static long parseSeed(String text) {
		String trimmed = text.trim();
		try {
			return Long.parseLong(trimmed);
		} catch (NumberFormatException e) {
			return trimmed.hashCode();
		}
	}

	/** Ana thread'de: merkez chunk ile sekiz komşusunun bölümlerinin kopyası; biri yüklü değilse null. */
	public static @Nullable Snapshot snapshot(Level level, ChunkPos center) {
		Long2ObjectMap<LevelChunkSection[]> copies = new Long2ObjectOpenHashMap<>();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				int x = center.x() + dx;
				int z = center.z() + dz;
				if (!level.hasChunk(x, z)) {
					return null;
				}
				LevelChunkSection[] sections = level.getChunk(x, z).getSections();
				LevelChunkSection[] copy = new LevelChunkSection[sections.length];
				for (int i = 0; i < sections.length; i++) {
					copy[i] = sections[i].copy();
				}
				copies.put(ChunkPos.pack(x, z), copy);
			}
		}
		return new Snapshot(center, copies);
	}

	/** İş thread'inde: merkez chunk'ın cevher özelliklerini çalıştırır, kopyalarda beliren cevherleri döndürür. */
	public List<Ore> simulate(Snapshot snapshot) {
		Long2ObjectMap<ProtoChunk> chunks = new Long2ObjectOpenHashMap<>();
		for (Long2ObjectMap.Entry<LevelChunkSection[]> entry : snapshot.sections().long2ObjectEntrySet()) {
			ProtoChunk chunk = new ProtoChunk(ChunkPos.unpack(entry.getLongKey()), UpgradeData.EMPTY, height, containers, null);
			LevelChunkSection[] target = chunk.getSections();
			LevelChunkSection[] source = entry.getValue();
			for (int i = 0; i < target.length && i < source.length; i++) {
				target[i] = source[i];
				removeOres(target[i]);
			}
			chunks.put(entry.getLongKey(), chunk);
		}
		SimLevel sim = new SimLevel(chunks, snapshot.center());
		WorldGenLevel level = sim.proxy();

		ChunkPos center = snapshot.center();
		BlockPos origin = SectionPos.of(center, height.getMinSectionY()).origin();
		WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(RandomSupport.generateUniqueSeed()));
		long decorationSeed = random.setDecorationSeed(seed, origin.getX(), origin.getZ());

		// Oyun 3x3 chunk'taki bütün biyomların özelliklerini toplar, biyom kaynağının olası biyomlarıyla sınırlar
		Set<Holder<Biome>> present = new HashSet<>();
		for (ProtoChunk chunk : chunks.values()) {
			for (LevelChunkSection section : chunk.getSections()) {
				section.getBiomes().getAll(biome -> present.add(sim.toLookup(biome)));
			}
		}
		present.retainAll(biomeSource.possibleBiomes());

		FeaturePlacer placer = new FeaturePlacer(level, generator);
		for (int step = 0; step < steps.size(); step++) {
			FeatureSorter.StepFeatureData data = steps.get(step);
			IntSet indices = new IntArraySet();
			for (Holder<Biome> biome : present) {
				List<HolderSet<PlacedFeature>> features = biome.value().getGenerationSettings().features();
				if (step < features.size()) {
					for (Holder<PlacedFeature> feature : features.get(step)) {
						indices.add(data.indexMapping().applyAsInt(feature.value()));
					}
				}
			}
			int[] sorted = indices.toIntArray();
			Arrays.sort(sorted);
			for (int index : sorted) {
				PlacedFeature feature = data.features().get(index);
				// OreFeature ve ScatteredOreFeature (antik kalıntı); diğer özellikler gerçek dünyaya ihtiyaç duyar
				if (!(feature.feature().value() instanceof AbstractOreFeature)) {
					continue;
				}
				random.setFeatureSeed(decorationSeed, index, step);
				placer.placeWithBiomeCheck(feature, random, origin);
			}
		}
		return collect(chunks);
	}

	private static void removeOres(LevelChunkSection section) {
		if (!section.maybeHas(state -> BASE.containsKey(state.getBlock()))) {
			return;
		}
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					Block base = BASE.get(section.getBlockState(x, y, z).getBlock());
					if (base != null) {
						section.setBlockState(x, y, z, base.defaultBlockState(), false);
					}
				}
			}
		}
	}

	private List<Ore> collect(Long2ObjectMap<ProtoChunk> chunks) {
		List<Ore> ores = new ArrayList<>();
		for (ProtoChunk chunk : chunks.values()) {
			LevelChunkSection[] sections = chunk.getSections();
			for (int i = 0; i < sections.length; i++) {
				LevelChunkSection section = sections[i];
				if (!section.maybeHas(state -> BASE.containsKey(state.getBlock()))) {
					continue;
				}
				int baseY = height.getSectionYFromSectionIndex(i) << 4;
				for (int y = 0; y < 16; y++) {
					for (int z = 0; z < 16; z++) {
						for (int x = 0; x < 16; x++) {
							Block block = section.getBlockState(x, y, z).getBlock();
							if (BASE.containsKey(block)) {
								ores.add(new Ore(new BlockPos(chunk.getPos().getMinBlockX() + x, baseY + y, chunk.getPos().getMinBlockZ() + z), block));
							}
						}
					}
				}
			}
		}
		return ores;
	}

	/**
	 * Oyunun cevher kodunun gördüğü sahte dünya: bloklar kopya chunk'lardan okunur ve onlara yazılır, biyom oyunun
	 * biyom yakınlaştırmasıyla (aynı seed'le) bulunur. Arayüzün geri kalanı cevher üretiminde kullanılmaz.
	 */
	private final class SimLevel implements InvocationHandler {
		private final Long2ObjectMap<ProtoChunk> chunks;
		private final BiomeManager biomeManager;
		/** Okyanus tabanı yüksekliği (sütun başına bir kez hesaplanır). */
		private final Long2IntOpenHashMap floor = new Long2IntOpenHashMap();

		private final ChunkPos center;

		SimLevel(Long2ObjectMap<ProtoChunk> chunks, ChunkPos center) {
			this.chunks = chunks;
			this.center = center;
			this.biomeManager = new BiomeManager(this::noiseBiome, BiomeManager.obfuscateSeed(seed));
			floor.defaultReturnValue(Integer.MIN_VALUE);
		}

		WorldGenLevel proxy() {
			return (WorldGenLevel) Proxy.newProxyInstance(OreSimulator.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class}, this);
		}

		/** İstemcinin biyom kaydındaki biyomun, varsayılan dünya tanımlarındaki karşılığı. */
		Holder<Biome> toLookup(Holder<Biome> client) {
			return client.unwrapKey().flatMap(biomes::get).map(holder -> (Holder<Biome>) holder)
					.orElseGet(() -> biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS));
		}

		private Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
			// Biyom yakınlaştırması bir quart dışarı bakabilir; 3x3'ün dışı en yakın kopyadan okunur
			int chunkX = Math.clamp(quartX >> 2, center.x() - 1, center.x() + 1);
			int chunkZ = Math.clamp(quartZ >> 2, center.z() - 1, center.z() + 1);
			// ProtoChunk biyom sormaya izin vermez (durumu "biyomlar hazır" değil); bölümden doğrudan okunur
			int minQuart = QuartPos.fromBlock(height.getMinY());
			int y = Math.clamp(quartY, minQuart, minQuart + QuartPos.fromBlock(height.getHeight()) - 1);
			LevelChunkSection section = chunks.get(ChunkPos.pack(chunkX, chunkZ)).getSection(height.getSectionIndex(QuartPos.toBlock(y)));
			return toLookup(section.getNoiseBiome(quartX & 3, y & 3, quartZ & 3));
		}

		private @Nullable ProtoChunk chunkAt(int blockX, int blockZ) {
			return chunks.get(ChunkPos.pack(blockX >> 4, blockZ >> 4));
		}

		private BlockState blockState(BlockPos pos) {
			ProtoChunk chunk = chunkAt(pos.getX(), pos.getZ());
			if (chunk == null || height.isOutsideBuildHeight(pos.getY())) {
				return Blocks.AIR.defaultBlockState();
			}
			return chunk.getSection(height.getSectionIndex(pos.getY())).getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		}

		private boolean setBlock(BlockPos pos, BlockState state) {
			ProtoChunk chunk = chunkAt(pos.getX(), pos.getZ());
			if (chunk == null || height.isOutsideBuildHeight(pos.getY())) {
				return false;
			}
			chunk.getSection(height.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
			return true;
		}

		/**
		 * Üretim anındaki okyanus tabanı (OCEAN_FLOOR_WG): hareketi engelleyen en üst bloğun bir üstü. Ağaçlar cevherden
		 * sonra konduğu için yapraklar ve kütükler sayılmaz.
		 */
		private int oceanFloor(int x, int z) {
			long key = BlockPos.asLong(x, 0, z);
			int cached = floor.get(key);
			if (cached != Integer.MIN_VALUE) {
				return cached;
			}
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, height.getMaxY(), z);
			int result = height.getMinY();
			for (; pos.getY() >= height.getMinY(); pos.move(0, -1, 0)) {
				BlockState state = blockState(pos);
				if (Heightmap.Types.OCEAN_FLOOR_WG.isOpaque().test(state) && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) {
					result = pos.getY() + 1;
					break;
				}
			}
			floor.put(key, result);
			return result;
		}

		private ProtoChunk emptyChunk(int chunkX, int chunkZ) {
			// 3x3'ün dışına taşan bir cevher boş (hava) bir chunk'a yazar; sonuca girmez
			return chunks.computeIfAbsent(ChunkPos.pack(chunkX, chunkZ),
					key -> new ProtoChunk(ChunkPos.unpack(key), UpgradeData.EMPTY, height, containers, null));
		}

		@Override
		public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
			String name = method.getName();
			int count = args == null ? 0 : args.length;
			switch (name) {
				case "getBlockState":
					if (count == 1) {
						return blockState((BlockPos) args[0]);
					}
					break;
				case "getFluidState":
					if (count == 1) {
						return blockState((BlockPos) args[0]).getFluidState();
					}
					break;
				case "setBlock":
					if (count >= 3) {
						return setBlock((BlockPos) args[0], (BlockState) args[1]);
					}
					break;
				case "getChunk":
					if (count >= 2 && args[0] instanceof Integer x && args[1] instanceof Integer z) {
						ProtoChunk chunk = chunks.get(ChunkPos.pack(x, z));
						return chunk != null ? chunk : emptyChunk(x, z);
					}
					break;
				case "hasChunk":
					return true;
				case "getBiome":
					if (count == 1) {
						return biomeManager.getBiome((BlockPos) args[0]);
					}
					break;
				case "getNoiseBiome":
					if (count == 3) {
						return noiseBiome((Integer) args[0], (Integer) args[1], (Integer) args[2]);
					}
					break;
				case "getBiomeManager":
					return biomeManager;
				case "getHeight":
					if (count == 0) {
						return height.getHeight();
					}
					if (count == 3) {
						// Cevher kodu yalnızca OCEAN_FLOOR_WG sorar
						return oceanFloor((Integer) args[1], (Integer) args[2]);
					}
					break;
				case "getMinY":
					return height.getMinY();
				case "getSeed":
					return seed;
				case "ensureCanWrite":
					return true;
				case "setCurrentlyGenerating":
					return null;
				case "getLevel":
					return null;
				case "hashCode":
					return System.identityHashCode(proxy);
				case "equals":
					return proxy == args[0];
				case "toString":
					return "OreSimulator.SimLevel";
				default:
					break;
			}
			if (method.isDefault()) {
				return InvocationHandler.invokeDefault(proxy, method, args);
			}
			throw new UnsupportedOperationException("Cevher simülasyonunda desteklenmeyen çağrı: " + method);
		}
	}
}
