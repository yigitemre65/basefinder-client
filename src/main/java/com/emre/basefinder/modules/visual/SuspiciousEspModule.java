package com.emre.basefinder.modules.visual;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.BlockBoxes;
import com.emre.basefinder.util.BlockSearch;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.List;

/**
 * Bir oyuncunun yakında vakit geçirdiğini ya da bir şey yaptığını düşündüren işaretler:
 * <ul>
 * <li>Yan yatırılmış deepslate (doğada hep dik oluşur) ve Y 8'in üstündeki deepslate (orada hiç oluşmaz). Yalnızca
 * havaya ya da suya açık olanlar sayılır: anti-xray gömülü bloklara rastgele dolgu (deepslate dahil) gönderebilir,
 * oyuncunun koyduğu deepslate ise bir yapının parçası olarak hep açıkta durur.</li>
 * <li>Tam büyümüş kelp: yalnızca yakında oyuncu varken büyür, doğal oluşumda en üst yaşa ulaşmaz.</li>
 * <li>Uzun sarmaşık sütunları: sarmaşık aşağı doğru yalnızca chunk yüklüyken uzar. Kütüğe yaslanan sütunlar (büyük orman
 * ağaçlarının gövdesi, doğal olarak 30 bloğa varır) sayılmaz.</li>
 * <li>Ametist kümeleri: geode oluşurken de çıkar, bu yüzden zayıf bir iz; varsayılan kapalı.</li>
 * <li>Gezgin tüccar, köylü, lama ve yağmacı: yakında oyuncu olduğunda doğar ya da bir base'in parçasıdır.</li>
 * </ul>
 */
public class SuspiciousEspModule extends Module {
	/** Overworld'de deepslate en çok bu yüksekliğe kadar doğal olarak oluşur (0-8 arası geçiş). */
	private static final int DEEPSLATE_TOP = 8;
	private static final int COLOR_DEEPSLATE = 0xFFB040FF;
	private static final int COLOR_KELP = 0xFF30E0A0;
	private static final int COLOR_VINE = 0xFF60D040;
	private static final int COLOR_AMETHYST = 0xFFE070FF;
	private static final int COLOR_ENTITY = 0xFFFFA030;

	private final BooleanSetting deepslate = addSetting(new BooleanSetting("deepslate", "Y 8 üstündeki deepslate", true));
	private final BooleanSetting rotated = addSetting(new BooleanSetting("rotated", "Yan yatırılmış deepslate", true));
	private final BooleanSetting kelp = addSetting(new BooleanSetting("kelp", "Tam büyümüş kelp", true));
	private final BooleanSetting vines = addSetting(new BooleanSetting("vines", "Uzun sarmaşıklar", true));
	private final IntSetting vineLength = addSetting(new IntSetting("vinelength", "Sarmaşık en az uzunluğu (blok)", 12, 4, 40, 1));
	private final BooleanSetting amethyst = addSetting(new BooleanSetting("amethyst", "Ametist kümeleri (zayıf iz)", false));
	private final BooleanSetting traders = addSetting(new BooleanSetting("traders", "Gezgin tüccarlar ve lamaları", true));
	private final BooleanSetting villagers = addSetting(new BooleanSetting("villagers", "Köylüler", true));
	private final BooleanSetting llamas = addSetting(new BooleanSetting("llamas", "Lamalar", true));
	private final BooleanSetting pillagers = addSetting(new BooleanSetting("pillagers", "Yağmacılar", true));
	private final BooleanSetting tracers = addSetting(new BooleanSetting("tracers", "Yön çizgileri", false));
	private final IntSetting area = addSetting(new IntSetting("area", "Arama alanı (chunk yarıçapı)", 8, 1, 32, 1));

	/** Sonuç değişse de çizim listesi en sık bu kadar tick'te bir kurulur: chunk yüklenirken sürüm her tick artıyor. */
	private static final int REBUILD_INTERVAL_TICKS = 10;

	private final BlockSearch search;
	private int cachedVersion = -1;
	private List<Group> groups = List.of();
	/** Taramayı etkileyen ayarların son hali; değişince tarama baştan başlar. */
	private int scanSettings = -1;
	/** Ekrana etki eden ama taramayı değiştirmeyen ayarlar (sarmaşık uzunluğu); değişince önbellek atılır. */
	private int markSettings = -1;
	private long lastPlayerChunk = Long.MIN_VALUE;
	private int ticksSinceRebuild;
	/** Chunk başına hazır kutular; chunk'ın sonuç listesi aynı nesne kaldıkça yeniden hesaplanmaz. */
	private final Long2ObjectMap<ChunkMarks> marksCache = new Long2ObjectOpenHashMap<>();

	private record Group(int color, List<AABB> boxes) {
	}

	private record ChunkMarks(List<BlockPos> source, List<AABB> deepslate, List<AABB> kelp, List<AABB> amethyst, List<AABB> vines) {
	}

	public SuspiciousEspModule(ChunkTracker tracker) {
		super("suspiciousesp", "Suspicious ESP", "Oyuncu izi olan blokları ve varlıkları gösterir: yan deepslate, büyümüş kelp, uzun sarmaşık, köylü",
				Category.FINDER, NO_KEY);
		search = new BlockSearch(tracker, 100, this::candidate, this::suspicious);
		// Y 8 altında dik deepslate doğaldır: o bölümlerde aranmaz, deepslate dolu bölümler paletten elenir
		search.setSectionStates(baseY -> baseY + 15 <= DEEPSLATE_TOP ? this::candidateLow : this::candidate);
	}

	/** Yalnızca açık ayarların blokları aranır: kapalı bir iz için hiçbir bölüm gezilmez. */
	private boolean candidate(BlockState state) {
		if (state.is(Blocks.DEEPSLATE)) {
			return deepslate.get() || (rotated.get() && state.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y);
		}
		return candidateOther(state);
	}

	private boolean candidateLow(BlockState state) {
		if (state.is(Blocks.DEEPSLATE)) {
			return rotated.get() && state.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y;
		}
		return candidateOther(state);
	}

	private boolean candidateOther(BlockState state) {
		if (state.is(Blocks.KELP)) {
			return kelp.get() && ((GrowingPlantHeadBlock) state.getBlock()).isMaxAge(state);
		}
		if (state.is(Blocks.VINE)) {
			return vines.get();
		}
		return state.is(Blocks.AMETHYST_CLUSTER) && amethyst.get();
	}

	private boolean suspicious(BlockPos pos, BlockState state) {
		if (state.is(Blocks.DEEPSLATE)) {
			return (deepslate.get() && pos.getY() > DEEPSLATE_TOP) || (rotated.get() && state.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y);
		}
		return true;
	}

	private int scanSettingsNow() {
		return (deepslate.get() ? 1 : 0) | (rotated.get() ? 2 : 0) | (kelp.get() ? 4 : 0) | (vines.get() ? 8 : 0) | (amethyst.get() ? 16 : 0);
	}

	/** Testler için: bu blok işaretlendi mi? */
	public boolean marks(BlockPos pos) {
		Vec3 center = Vec3.atCenterOf(pos);
		return groups.stream().flatMap(group -> group.boxes.stream()).anyMatch(box -> box.contains(center));
	}

	@Override
	protected void onEnable() {
		scanSettings = scanSettingsNow();
		search.start();
		resetMarks();
	}

	@Override
	protected void onDisable() {
		search.stop();
		resetMarks();
		groups = List.of();
	}

	private void resetMarks() {
		marksCache.clear();
		cachedVersion = -1;
		ticksSinceRebuild = REBUILD_INTERVAL_TICKS;
	}

	@Override
	public void onTick(Minecraft mc) {
		int settingsNow = scanSettingsNow();
		if (settingsNow != scanSettings) {
			scanSettings = settingsNow;
			search.start();
			resetMarks();
		}
		if (vineLength.get() != markSettings) {
			markSettings = vineLength.get();
			resetMarks();
		}
		search.tick();
		ticksSinceRebuild++;
		if (mc.level == null || mc.player == null) {
			return;
		}
		long playerChunk = mc.player.chunkPosition().pack();
		boolean moved = playerChunk != lastPlayerChunk;
		if ((search.version() == cachedVersion && !moved) || ticksSinceRebuild < REBUILD_INTERVAL_TICKS) {
			return;
		}
		cachedVersion = search.version();
		lastPlayerChunk = playerChunk;
		ticksSinceRebuild = 0;
		Level level = mc.level;
		List<AABB> deepslateBoxes = new ArrayList<>();
		List<AABB> kelpBoxes = new ArrayList<>();
		List<AABB> amethystBoxes = new ArrayList<>();
		List<AABB> vineBoxes = new ArrayList<>();
		Long2ObjectMap<ChunkMarks> used = new Long2ObjectOpenHashMap<>();
		search.forEachChunkWithin(area.get(), (key, found) -> {
			ChunkMarks marks = marksCache.get(key);
			if (marks == null || marks.source() != found) {
				marks = computeMarks(level, found);
			}
			used.put(key, marks);
			deepslateBoxes.addAll(marks.deepslate());
			kelpBoxes.addAll(marks.kelp());
			amethystBoxes.addAll(marks.amethyst());
			vineBoxes.addAll(marks.vines());
		});
		// Alandan çıkan ve unload olan chunk'ların kutuları atılır
		marksCache.clear();
		marksCache.putAll(used);
		List<Group> list = new ArrayList<>();
		list.add(new Group(COLOR_DEEPSLATE, deepslateBoxes));
		list.add(new Group(COLOR_KELP, kelpBoxes));
		list.add(new Group(COLOR_AMETHYST, amethystBoxes));
		list.add(new Group(COLOR_VINE, vineBoxes));
		groups = list;
	}

	/** Bir chunk'ın tarama sonucundan kutular; taramada bulunan her blok burada açık ayarlara göre ayrılır. */
	private ChunkMarks computeMarks(Level level, List<BlockPos> found) {
		List<BlockPos> deepslateBlocks = new ArrayList<>();
		List<BlockPos> kelpBlocks = new ArrayList<>();
		List<BlockPos> amethystBlocks = new ArrayList<>();
		List<AABB> vineColumns = new ArrayList<>();
		for (BlockPos pos : found) {
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.DEEPSLATE)) {
				boolean sideways = state.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y;
				if (((sideways && rotated.get()) || (pos.getY() > DEEPSLATE_TOP && deepslate.get())) && exposed(level, pos)) {
					deepslateBlocks.add(pos);
				}
			} else if (state.is(Blocks.KELP) && kelp.get()) {
				kelpBlocks.add(pos);
			} else if (state.is(Blocks.AMETHYST_CLUSTER) && amethyst.get()) {
				amethystBlocks.add(pos);
			} else if (state.is(Blocks.VINE) && vines.get() && !level.getBlockState(pos.above()).is(Blocks.VINE)) {
				// Sütunun tepesinden aşağı sayılır; her sütun bir kez
				BlockPos bottom = pos;
				while (level.getBlockState(bottom.below()).is(Blocks.VINE) && pos.getY() - bottom.getY() < 256) {
					bottom = bottom.below();
				}
				if (pos.getY() - bottom.getY() + 1 >= vineLength.get() && !onTrunk(level, bottom, pos)) {
					vineColumns.add(new AABB(bottom.getX(), bottom.getY(), bottom.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
				}
			}
		}
		return new ChunkMarks(found, BlockBoxes.mergeRows(deepslateBlocks), BlockBoxes.mergeRows(kelpBlocks),
				BlockBoxes.mergeRows(amethystBlocks), vineColumns);
	}

	/** Bir yüzü havaya ya da sıvıya açık mı? Anti-xray yalnızca tamamen gömülü blokları değiştirir. */
	private static boolean exposed(Level level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			BlockState neighbor = level.getBlockState(pos.relative(side));
			if (neighbor.isAir() || !neighbor.getFluidState().isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** Sarmaşık sütunu boyunca yanında kütük var mı (ağaç gövdesine tırmanan doğal sarmaşık)? */
	private static boolean onTrunk(Level level, BlockPos bottom, BlockPos top) {
		for (BlockPos pos = bottom; pos.getY() <= top.getY(); pos = pos.above()) {
			for (Direction side : Direction.Plane.HORIZONTAL) {
				if (level.getBlockState(pos.relative(side)).is(BlockTags.LOGS)) {
					return true;
				}
			}
		}
		return false;
	}

	private boolean suspiciousEntity(Entity entity) {
		if (entity instanceof WanderingTrader) {
			return traders.get();
		}
		if (entity instanceof Llama llama) {
			// Gezgin tüccarın lamaları TraderLlama'dır (Llama'nın alt sınıfı)
			return llama instanceof TraderLlama ? traders.get() : llamas.get();
		}
		if (entity instanceof Villager) {
			return villagers.get();
		}
		return entity instanceof Pillager && pillagers.get();
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		Vec3 tracerStart = EspDraw.tracerStart(context.camera());
		for (Group group : groups) {
			for (AABB box : group.boxes) {
				EspDraw.box(box, group.color, 1.5F, 0x40, cameraPos);
				if (tracers.get()) {
					EspDraw.tracer(tracerStart, box.getCenter(), group.color, 1.0F, cameraPos);
				}
			}
		}
		float partialTick = context.deltaTracker().getGameTimeDeltaPartialTick(false);
		for (Entity entity : context.level().entitiesForRendering()) {
			if (!suspiciousEntity(entity)) {
				continue;
			}
			AABB box = EspDraw.interpolatedBox(entity, partialTick);
			EspDraw.box(box, COLOR_ENTITY, 1.5F, 0x30, cameraPos);
			if (tracers.get()) {
				EspDraw.tracer(tracerStart, box.getCenter(), COLOR_ENTITY, 1.0F, cameraPos);
			}
		}
	}
}
