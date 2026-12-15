package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BlockListSetting;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Kullanıcının seçtiği blokları (varsayılan: elmas ve antik kalıntı) duvar arkasından kutuyla işaretler.
 * Base Finder'dan farkı: sınıflandırma yapmaz, sadece listedeki blokları arar.
 * Liste ClickGUI'deki blok seçiciyle ya da /blockesp add|remove|list|clear komutuyla düzenlenir.
 */
public class BlockEspModule extends Module implements ChunkTracker.Listener {
	private static final int RESCAN_INTERVAL_TICKS = 100;
	private static final int SECTION_SIZE = 16;
	/** Listeye taş gibi yaygın bir blok eklenirse belleği ve FPS'i korur. */
	private static final int MAX_HITS_PER_CHUNK = 512;
	private static final int MAX_BOXES_PER_FRAME = 1000;

	/** Blok adında geçen anahtar kelimeye göre kutu rengi; eşleşme yoksa bloğun harita rengi kullanılır. */
	private static final Map<String, Integer> KEYWORD_COLORS = Map.ofEntries(
			Map.entry("diamond", 0xFF4DE8E8),
			Map.entry("emerald", 0xFF2ECC71),
			Map.entry("gold", 0xFFFFD700),
			Map.entry("iron", 0xFFD8AF93),
			Map.entry("copper", 0xFFE0734D),
			Map.entry("redstone", 0xFFFF2A2A),
			Map.entry("lapis", 0xFF3B6CFF),
			Map.entry("coal", 0xFF7A7A7A),
			Map.entry("quartz", 0xFFF2EDE4),
			Map.entry("debris", 0xFFFF8A3D));

	private final BlockListSetting blocks = addSetting(new BlockListSetting("blocks", "Bloklar",
			List.of(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.ANCIENT_DEBRIS)));
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 96, 32, 256, 32));
	private final BooleanSetting tracers = addSetting(new BooleanSetting("tracers", "Yön çizgileri", false));

	private final ChunkScanQueue queue;
	private final Long2ObjectMap<List<Hit>> hits = new Long2ObjectOpenHashMap<>();
	/** Blok -> kutu rengi önbelleği; 0 "henüz hesaplanmadı" demektir (hesaplanan renkler hep opaktır, 0 olamaz). */
	private final Reference2IntMap<Block> colors = new Reference2IntOpenHashMap<>();

	/**
	 * Kutu ve merkezi taramada bir kez hesaplanır: çizim her karede binlerce isabetin üzerinden geçer,
	 * her biri için yeniden nesne üretmek gereksiz çöp olurdu.
	 */
	private record Hit(AABB box, Vec3 center, int color) {
		private Hit(BlockPos pos, int color) {
			this(new AABB(pos), Vec3.atCenterOf(pos), color);
		}
	}

	public BlockEspModule(ChunkTracker tracker) {
		super("blockesp", "Block ESP", "Seçtiğin blokları duvar arkasından işaretler (sağ tık > Bloklar ile seç)",
				Category.FINDER, InputConstants.KEY_N);
		this.queue = new ChunkScanQueue(tracker, RESCAN_INTERVAL_TICKS);
		tracker.addListener(this);
		blocks.setChangeListener(this::rescan);
	}

	public Set<Block> blocks() {
		return blocks.get();
	}

	public boolean addBlock(Block block) {
		return blocks.add(block);
	}

	public boolean removeBlock(Block block) {
		return blocks.remove(block);
	}

	public void clearBlocks() {
		blocks.clear();
	}

	/** Liste değişti (komut ya da blok seçici): eski sonuçlar geçersizdir, hepsini at ve baştan tara. */
	private void rescan() {
		hits.clear();
		if (isEnabled()) {
			queue.enqueueAll();
		}
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled()) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		if (isEnabled() && (blocks.contains(oldState.getBlock()) || blocks.contains(newState.getBlock()))) {
			queue.enqueueUrgent(chunkKey);
		}
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		hits.remove(chunkKey);
	}

	@Override
	public void onLevelChange() {
		hits.clear();
		queue.clear();
	}

	@Override
	protected void onEnable() {
		queue.enqueueAll();
	}

	@Override
	protected void onDisable() {
		hits.clear();
		queue.clear();
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.level == null) {
			return;
		}
		queue.tick((key, chunk) -> {
			List<Hit> found = scan(chunk);
			if (found.isEmpty()) {
				hits.remove(key);
			} else {
				hits.put(key, found);
			}
		});
	}

	private List<Hit> scan(LevelChunk chunk) {
		Set<Block> targets = blocks.get();
		List<Hit> found = new ArrayList<>();
		if (targets.isEmpty()) {
			return found;
		}

		ChunkPos chunkPos = chunk.getPos();
		LevelChunkSection[] sections = chunk.getSections();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			// Palet kontrolü: aranan bloklardan hiçbiri yoksa section'ın 4096 bloğunu gezme
			if (section.hasOnlyAir() || !section.maybeHas(state -> targets.contains(state.getBlock()))) {
				continue;
			}

			int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			for (int y = 0; y < SECTION_SIZE; y++) {
				for (int z = 0; z < SECTION_SIZE; z++) {
					for (int x = 0; x < SECTION_SIZE; x++) {
						Block block = section.getBlockState(x, y, z).getBlock();
						if (!targets.contains(block)) {
							continue;
						}
						found.add(new Hit(
								new BlockPos(chunkPos.getMinBlockX() + x, minY + y, chunkPos.getMinBlockZ() + z),
								colorOf(block)));
						if (found.size() >= MAX_HITS_PER_CHUNK) {
							return found;
						}
					}
				}
			}
		}
		return found;
	}

	/** Bloğun rengi; ad araması ve kayıt sorgusu blok başına bir kez yapılır (zengin bir chunk yüzlerce isabet verir). */
	private int colorOf(Block block) {
		int cached = colors.getInt(block);
		if (cached == 0) {
			cached = computeColor(block);
			colors.put(block, cached);
		}
		return cached;
	}

	private static int computeColor(Block block) {
		String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
		for (Map.Entry<String, Integer> entry : KEYWORD_COLORS.entrySet()) {
			if (path.contains(entry.getKey())) {
				return entry.getValue();
			}
		}
		int mapColor = block.defaultMapColor().col;
		return mapColor == 0 ? 0xFFFFFFFF : 0xFF000000 | mapColor;
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Camera camera = context.camera();
		Vec3 cameraPos = camera.position();
		Vec3 tracerStart = EspDraw.tracerStart(camera);
		double maxDistance = range.get();
		double maxDistanceSqr = maxDistance * maxDistance;
		boolean drawTracers = tracers.get();
		int drawn = 0;

		for (Long2ObjectMap.Entry<List<Hit>> entry : hits.long2ObjectEntrySet()) {
			if (!EspDraw.chunkInRange(entry.getLongKey(), cameraPos, maxDistance)) {
				continue;
			}
			for (Hit hit : entry.getValue()) {
				if (hit.center().distanceToSqr(cameraPos) > maxDistanceSqr) {
					continue;
				}
				// Ekran dışındaki kutu üretilmez ve sınıra sayılmaz; arkadaki blokların çizgisi ise çizilmeye devam eder:
				// hangi yöne dönüleceğini o gösterir
				boolean boxDrawn = EspDraw.box(hit.box(), hit.color(), cameraPos);
				if (drawTracers) {
					EspDraw.tracer(tracerStart, hit.center(), hit.color(), 1.0F, cameraPos);
				} else if (!boxDrawn) {
					continue;
				}
				if (++drawn >= MAX_BOXES_PER_FRAME) {
					return;
				}
			}
		}
	}
}
