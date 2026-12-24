package com.emre.basefinder.modules.visual;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.oresim.OreSimulator;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Ore Sim: dünyanın seed'i biliniyorsa anti-xray'in sakladığı cevherleri hesaplar (bkz. {@link OreSimulator}). Oyuncunun
 * çevresindeki her chunk bir kez, arka planda simüle edilir; sonuç çizilirken o blok kazılmış ya da açıkta (hava, sıvı)
 * ise gösterilmez. Tam (64 bit) seed gerekir; yalnızca alt 48 biti bilinen bir seed işe yaramaz. Sunucu özel bir dünya
 * üretimi kullanıyorsa sonuç tutmaz.
 */
public class OreSimModule extends Module {
	private static final int PER_TICK = 2;
	private static final int MAX_IN_FLIGHT = 4;

	private final StringSetting seed = addSetting(new StringSetting("seed", "Dünya seed'i (tam sayı)", "", 32));
	private final IntSetting area = addSetting(new IntSetting("area", "Alan (chunk yarıçapı)", 4, 1, 8, 1));
	private final BooleanSetting diamond = addSetting(new BooleanSetting("diamond", "Elmas", true));
	private final BooleanSetting debris = addSetting(new BooleanSetting("debris", "Antik kalıntı", true));
	private final BooleanSetting gold = addSetting(new BooleanSetting("gold", "Altın", false));
	private final BooleanSetting emerald = addSetting(new BooleanSetting("emerald", "Zümrüt", false));
	private final BooleanSetting iron = addSetting(new BooleanSetting("iron", "Demir", false));
	private final BooleanSetting redstone = addSetting(new BooleanSetting("redstone", "Kızıltaşı", false));
	private final BooleanSetting lapis = addSetting(new BooleanSetting("lapis", "Lapis", false));
	private final BooleanSetting copper = addSetting(new BooleanSetting("copper", "Bakır", false));
	private final BooleanSetting coal = addSetting(new BooleanSetting("coal", "Kömür", false));
	private final BooleanSetting quartz = addSetting(new BooleanSetting("quartz", "Nether kuvarsı ve altını", false));

	private record Kind(BooleanSetting setting, int color) {
	}

	private record Result(String key, long chunk, List<OreSimulator.Ore> ores) {
	}

	private record Group(int color, List<AABB> boxes) {
	}

	private final Map<Block, Kind> kinds;
	private final Long2ObjectMap<List<OreSimulator.Ore>> results = new Long2ObjectOpenHashMap<>();
	private final LongSet inFlight = new LongOpenHashSet();
	private final Queue<Result> finished = new ConcurrentLinkedQueue<>();
	private @Nullable ExecutorService worker;
	private volatile @Nullable OreSimulator simulator;
	private volatile String simulatorKey = "";
	private boolean warnedEmpty;
	private boolean warnedFailure;
	private List<Group> groups = List.of();

	public OreSimModule() {
		super("oresim", "Ore Sim", "Seed'den cevherlerin yerini hesaplar; anti-xray'in sakladığı elmas ve kalıntıyı gösterir", Category.FINDER, NO_KEY);
		Kind diamondKind = new Kind(diamond, 0xFF40E0FF);
		Kind goldKind = new Kind(gold, 0xFFFFD700);
		Kind emeraldKind = new Kind(emerald, 0xFF30E060);
		Kind ironKind = new Kind(iron, 0xFFD8AF93);
		Kind redstoneKind = new Kind(redstone, 0xFFFF2020);
		Kind lapisKind = new Kind(lapis, 0xFF3050FF);
		Kind copperKind = new Kind(copper, 0xFFE07040);
		Kind coalKind = new Kind(coal, 0xFF505050);
		Kind netherKind = new Kind(quartz, 0xFFF0F0F0);
		kinds = Map.ofEntries(
				Map.entry(Blocks.DIAMOND_ORE, diamondKind), Map.entry(Blocks.DEEPSLATE_DIAMOND_ORE, diamondKind),
				Map.entry(Blocks.ANCIENT_DEBRIS, new Kind(debris, 0xFFA0603A)),
				Map.entry(Blocks.GOLD_ORE, goldKind), Map.entry(Blocks.DEEPSLATE_GOLD_ORE, goldKind),
				Map.entry(Blocks.EMERALD_ORE, emeraldKind), Map.entry(Blocks.DEEPSLATE_EMERALD_ORE, emeraldKind),
				Map.entry(Blocks.IRON_ORE, ironKind), Map.entry(Blocks.DEEPSLATE_IRON_ORE, ironKind),
				Map.entry(Blocks.REDSTONE_ORE, redstoneKind), Map.entry(Blocks.DEEPSLATE_REDSTONE_ORE, redstoneKind),
				Map.entry(Blocks.LAPIS_ORE, lapisKind), Map.entry(Blocks.DEEPSLATE_LAPIS_ORE, lapisKind),
				Map.entry(Blocks.COPPER_ORE, copperKind), Map.entry(Blocks.DEEPSLATE_COPPER_ORE, copperKind),
				Map.entry(Blocks.COAL_ORE, coalKind), Map.entry(Blocks.DEEPSLATE_COAL_ORE, coalKind),
				Map.entry(Blocks.NETHER_QUARTZ_ORE, netherKind), Map.entry(Blocks.NETHER_GOLD_ORE, netherKind));
	}

	/** Testler için: simüle edilmiş ve yerinde duran (kazılmamış) cevherler. */
	public List<OreSimulator.Ore> visibleOres() {
		List<OreSimulator.Ore> list = new ArrayList<>();
		ClientLevel level = Minecraft.getInstance().level;
		for (List<OreSimulator.Ore> ores : results.values()) {
			for (OreSimulator.Ore ore : ores) {
				if (level != null && stillThere(level, ore)) {
					list.add(ore);
				}
			}
		}
		return list;
	}

	/** Testler için: bekleyen simülasyon yoksa ve en az bir chunk bittiyse true. */
	public boolean idle() {
		return simulator != null && inFlight.isEmpty() && !results.isEmpty();
	}

	@Override
	protected void onEnable() {
		worker = Executors.newSingleThreadExecutor(runnable -> {
			Thread thread = new Thread(runnable, "BaseFinder Ore Sim");
			thread.setDaemon(true);
			thread.setPriority(Thread.MIN_PRIORITY);
			return thread;
		});
		simulatorKey = "";
		warnedEmpty = false;
	}

	@Override
	protected void onDisable() {
		if (worker != null) {
			worker.shutdownNow();
			worker = null;
		}
		simulator = null;
		simulatorKey = "";
		results.clear();
		inFlight.clear();
		finished.clear();
		groups = List.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		ExecutorService executor = worker;
		if (player == null || level == null || executor == null) {
			return;
		}
		String seedText = seed.get().trim();
		if (seedText.isEmpty()) {
			if (!warnedEmpty) {
				warnedEmpty = true;
				player.sendOverlayMessage(Component.literal(Lang.t("§eOre Sim: önce ayarlara dünya seed'ini yaz")));
			}
			return;
		}
		String key = seedText + "|" + level.dimension().identifier();
		if (!key.equals(simulatorKey)) {
			restart(executor, key, OreSimulator.parseSeed(seedText), level);
		}
		Result result;
		while ((result = finished.poll()) != null) {
			inFlight.remove(result.chunk);
			if (result.key.equals(simulatorKey)) {
				results.put(result.chunk, result.ores);
			}
		}
		OreSimulator sim = simulator;
		if (sim != null) {
			submitNearby(level, player, executor, sim, key);
		}
		if (player.tickCount % 10 == 0) {
			rebuild(level, player);
		}
	}

	private void restart(ExecutorService executor, String key, long seedValue, ClientLevel level) {
		simulatorKey = key;
		simulator = null;
		results.clear();
		inFlight.clear();
		finished.clear();
		groups = List.of();
		executor.submit(() -> {
			try {
				OreSimulator created = OreSimulator.create(seedValue, level.dimension(), level, level.palettedContainerFactory());
				if (key.equals(simulatorKey)) {
					simulator = created;
				}
			} catch (Throwable e) {
				BaseFinderClient.LOGGER.warn("Ore Sim kurulamadı", e);
			}
		});
	}

	/** Oyuncunun chunk'ından dışa doğru, henüz simüle edilmemiş chunk'ları iş thread'ine verir. */
	private void submitNearby(ClientLevel level, LocalPlayer player, ExecutorService executor, OreSimulator sim, String key) {
		ChunkPos center = player.chunkPosition();
		int radius = area.get();
		int submitted = 0;
		for (int ring = 0; ring <= radius && submitted < PER_TICK && inFlight.size() < MAX_IN_FLIGHT; ring++) {
			for (int dx = -ring; dx <= ring && submitted < PER_TICK && inFlight.size() < MAX_IN_FLIGHT; dx++) {
				for (int dz = -ring; dz <= ring && submitted < PER_TICK && inFlight.size() < MAX_IN_FLIGHT; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
						continue;
					}
					ChunkPos chunk = new ChunkPos(center.x() + dx, center.z() + dz);
					long chunkKey = chunk.pack();
					if (results.containsKey(chunkKey) || inFlight.contains(chunkKey)) {
						continue;
					}
					OreSimulator.Snapshot snapshot = OreSimulator.snapshot(level, chunk);
					if (snapshot == null) {
						continue;
					}
					inFlight.add(chunkKey);
					submitted++;
					executor.submit(() -> finished.add(new Result(key, chunkKey, simulate(sim, snapshot))));
				}
			}
		}
		// Uzakta kalan sonuçlar unutulur; geri dönülürse yeniden hesaplanır
		results.keySet().removeIf(chunkKey -> Math.max(Math.abs(ChunkPos.getX(chunkKey) - center.x()), Math.abs(ChunkPos.getZ(chunkKey) - center.z())) > radius + 2);
	}

	private List<OreSimulator.Ore> simulate(OreSimulator sim, OreSimulator.Snapshot snapshot) {
		try {
			return sim.simulate(snapshot);
		} catch (Throwable e) {
			if (!warnedFailure) {
				warnedFailure = true;
				BaseFinderClient.LOGGER.warn("Ore Sim chunk simülasyonu başarısız", e);
			}
			return List.of();
		}
	}

	private static boolean stillThere(ClientLevel level, OreSimulator.Ore ore) {
		BlockState state = level.getBlockState(ore.pos());
		return !state.isAir() && state.getFluidState().isEmpty();
	}

	private void rebuild(ClientLevel level, LocalPlayer player) {
		Map<Kind, List<AABB>> byKind = new HashMap<>();
		for (List<OreSimulator.Ore> ores : results.values()) {
			for (OreSimulator.Ore ore : ores) {
				Kind kind = kinds.get(ore.block());
				if (kind == null || !kind.setting.get() || !stillThere(level, ore)) {
					continue;
				}
				byKind.computeIfAbsent(kind, k -> new ArrayList<>()).add(new AABB(ore.pos()));
			}
		}
		List<Group> list = new ArrayList<>();
		byKind.forEach((kind, boxes) -> list.add(new Group(kind.color, boxes)));
		groups = list;
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		for (Group group : groups) {
			for (AABB box : group.boxes) {
				EspDraw.box(box, group.color, 1.5F, 0x40, cameraPos);
			}
		}
	}
}
