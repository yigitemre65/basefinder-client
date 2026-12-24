package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.scan.CavityScanner;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.scan.DescentScanner;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Render Ölçümü: sunucunun yer altını hangi mesafeye kadar gerçek gönderdiğini ölçer (DonutSMP testi).
 *
 * Her gelen chunk, geldiği anki oyuncu mesafesine göre 32 bloklık bir banda yazılır ve yüzeyin 4 blok altından aşağısı
 * sayılır: Y ≥ 0 ve Y &lt; 0 katmanlarında hava, sıvı, cevher, deepslate oranı ve aşağı kazı sayısı. Gerçek dünyada yer
 * altının birkaç yüzdesi mağaradır; uzak bantta hava %0'a düşüyorsa sunucu orayı dolduruyor demektir.
 *
 * Ayrıca: yer altında sunucunun blok güncellemesiyle açtığı (katı → hava) ve kapattığı hücreler mesafeye göre sayılır;
 * uzaktan alınmış bir chunk oyuncu 24 bloğa yaklaşınca yeniden ölçülür ("yaklaşınca" satırı) ve sunucu bir chunk'ı
 * yeniden gönderirse o da sayılır. Sonuç her dakika `[Render Ölçümü]` log satırlarına ve HUD'a yazılır.
 */
public class RenderProbeModule extends Module implements ChunkTracker.Listener {
	private static final String TITLE = "Render Ölçümü";
	private static final int BAND = 32;
	private static final int BANDS = 8;
	private static final int UNDER_SURFACE = 4;
	private static final int LOG_INTERVAL_TICKS = 1200;
	private static final int APPROACH_CHECK_TICKS = 20;
	private static final double APPROACH_FROM = 64;
	private static final double APPROACH_TO = 24;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP = 280;

	/** Bir chunk'ın yer altı sayımı. */
	private record Sample(long upper, long upperAir, long upperFluid, long upperOre, long lower, long lowerAir, long lowerDeepslate,
			long lowerOre, int descents, long upperLit, long upperSky, long lowerLit, long lowerSky) {
	}

	/** Bir mesafe bandının toplamı. */
	private static final class Band {
		int chunks;
		long upper, upperAir, upperFluid, upperOre, lower, lowerAir, lowerDeepslate, lowerOre;
		long upperLit, upperSky, lowerLit, lowerSky;
		int descents;
		int opened;
		int closed;

		void add(Sample s) {
			chunks++;
			upper += s.upper;
			upperAir += s.upperAir;
			upperFluid += s.upperFluid;
			upperOre += s.upperOre;
			lower += s.lower;
			lowerAir += s.lowerAir;
			lowerDeepslate += s.lowerDeepslate;
			lowerOre += s.lowerOre;
			descents += s.descents;
			upperLit += s.upperLit;
			upperSky += s.upperSky;
			lowerLit += s.lowerLit;
			lowerSky += s.lowerSky;
		}
	}

	private final ChunkScanQueue queue;
	private final ChunkTracker tracker;
	private final Long2DoubleOpenHashMap loadDistance = new Long2DoubleOpenHashMap();
	private final Long2ObjectOpenHashMap<Sample> first = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectOpenHashMap<Boolean> approached = new Long2ObjectOpenHashMap<>();
	private Band[] minute = newBands();
	private Band[] total = newBands();
	private int resent;
	/** Bu dakika yer altında açılan/kapanan blok geçişleri ("deepslate → air, Y<0"). */
	private final it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<String> transitions = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<>();
	private int approachCount;
	private long approachAirBefore, approachAirAfter, approachCellsBefore, approachCellsAfter;
	private int approachDescentsBefore, approachDescentsAfter;
	private int ticksSinceLog;
	private int ticksSinceApproach;
	private List<HudList.Line> hudLines = List.of();

	public RenderProbeModule(ChunkTracker tracker) {
		super("renderprobe", TITLE, "Sunucunun yer altını kaç bloğa kadar gerçek gönderdiğini ölçer: mesafeye göre hava / cevher / deepslate oranı, yaklaşınca açılan bloklar",
				Category.MISC, NO_KEY);
		this.tracker = tracker;
		this.queue = new ChunkScanQueue(tracker, Integer.MAX_VALUE).setMinChunksPerTick(1);
		tracker.addListener(this);
	}

	private static Band[] newBands() {
		Band[] bands = new Band[BANDS];
		for (int i = 0; i < BANDS; i++) {
			bands[i] = new Band();
		}
		return bands;
	}

	@Override
	protected void onEnable() {
		reset();
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			for (long key : tracker.loadedKeys()) {
				loadDistance.put(key, distance(player, key));
			}
		}
		queue.enqueueAll();
	}

	@Override
	protected void onDisable() {
		reset();
	}

	private void reset() {
		queue.clear();
		loadDistance.clear();
		first.clear();
		approached.clear();
		minute = newBands();
		total = newBands();
		resent = 0;
		approachCount = 0;
		approachAirBefore = approachAirAfter = approachCellsBefore = approachCellsAfter = 0;
		approachDescentsBefore = approachDescentsAfter = 0;
		hudLines = List.of();
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (!isEnabled() || player == null) {
			return;
		}
		if (first.containsKey(chunkKey)) {
			// Sunucu aynı chunk'ı yeniden gönderdi (yaklaşınca açma yöntemi olabilir)
			resent++;
			BaseFinderClient.LOGGER.info("[Render Ölçümü] chunk yeniden geldi: {} {} ({} m)", ChunkPos.getX(chunkKey), ChunkPos.getZ(chunkKey),
					(int) distance(player, chunkKey));
			first.remove(chunkKey);
			approached.remove(chunkKey);
		}
		loadDistance.put(chunkKey, distance(player, chunkKey));
		queue.enqueue(chunkKey);
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		loadDistance.remove(chunkKey);
		first.remove(chunkKey);
		approached.remove(chunkKey);
	}

	@Override
	public void onLevelChange() {
		reset();
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		Minecraft mc = Minecraft.getInstance();
		BlockPos pos = ChunkTracker.lastChangedPos();
		if (!isEnabled() || pos == null || mc.level == null || mc.player == null) {
			return;
		}
		boolean wasOpen = CavityScanner.isOpen(oldState);
		boolean isOpen = CavityScanner.isOpen(newState);
		if (wasOpen == isOpen || pos.getY() > mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - UNDER_SURFACE) {
			return;
		}
		double dx = pos.getX() + 0.5 - mc.player.getX();
		double dz = pos.getZ() + 0.5 - mc.player.getZ();
		int band = band(Math.sqrt(dx * dx + dz * dz));
		transitions.addTo(BuiltInRegistries.BLOCK.getKey(oldState.getBlock()).getPath() + " → " + BuiltInRegistries.BLOCK.getKey(newState.getBlock()).getPath()
				+ (pos.getY() < 0 ? " (Y<0)" : " (Y≥0)"), 1);
		if (isOpen) {
			minute[band].opened++;
			total[band].opened++;
		} else {
			minute[band].closed++;
			total[band].closed++;
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (mc.level == null || player == null) {
			return;
		}
		queue.tick((key, chunk) -> {
			if (first.containsKey(key)) {
				return;
			}
			Sample sample = sample(mc, chunk);
			first.put(key, sample);
			int band = band(loadDistance.getOrDefault(key, distance(player, key)));
			minute[band].add(sample);
			total[band].add(sample);
		});
		if (++ticksSinceApproach >= APPROACH_CHECK_TICKS) {
			ticksSinceApproach = 0;
			checkApproach(mc, player);
		}
		if (++ticksSinceLog >= LOG_INTERVAL_TICKS) {
			ticksSinceLog = 0;
			writeLog();
			minute = newBands();
		}
		hudLines = buildHud();
	}

	/** Uzaktan alınmış chunk'lara yaklaşılınca yeniden say: sunucu yaklaşınca gerçeğini mi gönderiyor. */
	private void checkApproach(Minecraft mc, LocalPlayer player) {
		for (var entry : first.long2ObjectEntrySet()) {
			long key = entry.getLongKey();
			if (approached.containsKey(key) || loadDistance.getOrDefault(key, 0) < APPROACH_FROM || distance(player, key) > APPROACH_TO) {
				continue;
			}
			LevelChunk chunk = tracker.get(key);
			if (chunk == null) {
				continue;
			}
			approached.put(key, Boolean.TRUE);
			Sample before = entry.getValue();
			Sample after = sample(mc, chunk);
			approachCount++;
			approachCellsBefore += before.upper + before.lower;
			approachAirBefore += before.upperAir + before.lowerAir;
			approachCellsAfter += after.upper + after.lower;
			approachAirAfter += after.upperAir + after.lowerAir;
			approachDescentsBefore += before.descents;
			approachDescentsAfter += after.descents;
			BaseFinderClient.LOGGER.info("[Render Ölçümü] yaklaşınca {} {} ({} m'den alınmıştı): Y≥0 hava {} → {}, Y<0 hava {} → {}, iniş {} → {}",
					ChunkPos.getX(key), ChunkPos.getZ(key), (int) loadDistance.get(key), percent(before.upperAir, before.upper),
					percent(after.upperAir, after.upper), percent(before.lowerAir, before.lower), percent(after.lowerAir, after.lower),
					before.descents, after.descents);
		}
	}

	private static Sample sample(Minecraft mc, LevelChunk chunk) {
		long upper = 0, upperAir = 0, upperFluid = 0, upperOre = 0, lower = 0, lowerAir = 0, lowerDeepslate = 0, lowerOre = 0;
		long upperLit = 0, upperSky = 0, lowerLit = 0, lowerSky = 0;
		LevelChunkSection[] sections = chunk.getSections();
		LayerLightEventListener blockLight = mc.level.getLightEngine().getLayerListener(LightLayer.BLOCK);
		LayerLightEventListener skyLight = mc.level.getLightEngine().getLayerListener(LightLayer.SKY);
		DataLayer[] blockLayers = new DataLayer[sections.length];
		DataLayer[] skyLayers = new DataLayer[sections.length];
		for (int i = 0; i < sections.length; i++) {
			SectionPos sectionPos = SectionPos.of(chunk.getPos(), chunk.getSectionYFromSectionIndex(i));
			blockLayers[i] = blockLight.getDataLayerData(sectionPos);
			skyLayers[i] = skyLight.getDataLayerData(sectionPos);
		}
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - UNDER_SURFACE;
				for (int y = chunk.getMinY(); y <= top; y++) {
					int index = chunk.getSectionIndex(y);
					LevelChunkSection section = sections[index];
					BlockState state = section.getBlockState(x, y & 15, z);
					boolean air = CavityScanner.isOpen(state);
					boolean ore = isOre(state);
					// Opak blokta ışık olmaz: ışıklı "katı" hücre aslında hava (sunucu bloğu gizlemiş ama ışığı gerçek dünyadan gelmiş)
					boolean opaque = !air && state.canOcclude() && state.getLightEmission() == 0;
					boolean lit = opaque && blockLayers[index] != null && blockLayers[index].get(x, y & 15, z) > 0;
					boolean sky = opaque && skyLayers[index] != null && skyLayers[index].get(x, y & 15, z) > 0;
					if (y >= 0) {
						upperLit += lit ? 1 : 0;
						upperSky += sky ? 1 : 0;
					} else {
						lowerLit += lit ? 1 : 0;
						lowerSky += sky ? 1 : 0;
					}
					if (y >= 0) {
						upper++;
						if (air) {
							upperAir++;
						} else if (!state.getFluidState().isEmpty()) {
							upperFluid++;
						} else if (ore) {
							upperOre++;
						}
					} else {
						lower++;
						if (air) {
							lowerAir++;
						} else if (state.is(Blocks.DEEPSLATE)) {
							lowerDeepslate++;
						} else if (ore) {
							lowerOre++;
						}
					}
				}
			}
		}
		int descents = DescentScanner.scan(mc.level, chunk).size();
		return new Sample(upper, upperAir, upperFluid, upperOre, lower, lowerAir, lowerDeepslate, lowerOre, descents, upperLit, upperSky, lowerLit, lowerSky);
	}

	private static boolean isOre(BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore");
	}

	private static double distance(LocalPlayer player, long key) {
		double dx = ChunkPos.getX(key) * 16 + 8 - player.getX();
		double dz = ChunkPos.getZ(key) * 16 + 8 - player.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	private static int band(double distance) {
		return Math.min(BANDS - 1, (int) (distance / BAND));
	}

	private static String bandName(int band) {
		return band == BANDS - 1 ? (band * BAND) + "+ m" : (band * BAND) + "-" + ((band + 1) * BAND) + " m";
	}

	private static String percent(long part, long whole) {
		return whole == 0 ? "-" : String.format(Locale.ROOT, "%%%.2f", 100.0 * part / whole);
	}

	private static String perMille(long part, long whole) {
		return whole == 0 ? "-" : String.format(Locale.ROOT, "‰%.2f", 1000.0 * part / whole);
	}

	private void writeLog() {
		boolean any = false;
		for (int i = 0; i < BANDS; i++) {
			Band b = minute[i];
			if (b.chunks == 0 && b.opened == 0 && b.closed == 0) {
				continue;
			}
			any = true;
			BaseFinderClient.LOGGER.info("[Render Ölçümü] {}: {} chunk; Y≥0 hava {} sıvı {} cevher {}; Y<0 hava {} deepslate {} cevher {}; aşağı kazı {}; güncellemeyle açılan {} kapanan {}; ışıklı katı Y≥0 {} (gök {}) Y<0 {} (gök {})",
					bandName(i), b.chunks, percent(b.upperAir, b.upper), percent(b.upperFluid, b.upper), perMille(b.upperOre, b.upper),
					percent(b.lowerAir, b.lower), percent(b.lowerDeepslate, b.lower), perMille(b.lowerOre, b.lower), b.descents, b.opened, b.closed,
					b.upperLit, b.upperSky, b.lowerLit, b.lowerSky);
		}
		if (!transitions.isEmpty()) {
			StringBuilder text = new StringBuilder();
			transitions.object2IntEntrySet().stream().sorted((a, b) -> Integer.compare(b.getIntValue(), a.getIntValue())).limit(8)
					.forEach(e -> text.append(text.isEmpty() ? "" : ", ").append(e.getKey()).append(' ').append(e.getIntValue()));
			BaseFinderClient.LOGGER.info("[Render Ölçümü] güncelleme geçişleri: {}", text);
			transitions.clear();
		}
		if (any || approachCount > 0 || resent > 0) {
			BaseFinderClient.LOGGER.info("[Render Ölçümü] toplam: yaklaşılan {} chunk, yer altı hava {} → {}, iniş {} → {}; yeniden gönderilen chunk {}",
					approachCount, percent(approachAirBefore, approachCellsBefore), percent(approachAirAfter, approachCellsAfter),
					approachDescentsBefore, approachDescentsAfter, resent);
		}
	}

	private List<HudList.Line> buildHud() {
		List<HudList.Line> lines = new ArrayList<>();
		for (int i = 0; i < BANDS; i++) {
			Band b = total[i];
			if (b.chunks == 0) {
				continue;
			}
			lines.add(new HudList.Line(bandName(i) + ": " + b.chunks + " · " + Lang.t("hava") + " " + percent(b.upperAir, b.upper) + " / "
					+ percent(b.lowerAir, b.lower) + " · " + Lang.t("kazı") + " " + b.descents + " · " + Lang.t("ışık") + " " + (b.upperLit + b.upperSky + b.lowerLit + b.lowerSky), 0xFFE0E6EE));
		}
		if (approachCount > 0) {
			lines.add(new HudList.Line(Lang.t("yaklaşınca") + ": " + approachCount + " · " + percent(approachAirBefore, approachCellsBefore) + " → "
					+ percent(approachAirAfter, approachCellsAfter), 0xFFFFD23C));
		}
		return lines;
	}

	/** Testler için: bant bant toplam satırları (HUD ile aynı). */
	public List<String> summary() {
		return buildHud().stream().map(HudList.Line::text).toList();
	}

	/** Testler için: kuyrukta bekleyen chunk kalmadı mı. */
	public boolean idle() {
		return !tracker.loadedKeys().isEmpty() && tracker.loadedKeys().longStream().allMatch(first::containsKey);
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "renderprobe.list", Lang.t(TITLE), HUD_LEFT, HUD_TOP, false);
		}
	}
}
