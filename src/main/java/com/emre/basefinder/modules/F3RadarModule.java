package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.BlockEntityLedger;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * F3 Radar: F3 pasta grafiğindeki (Shift+F3 → tick → blockEntities) "minecraft:chest", "minecraft:shulker_box",
 * "minecraft:mob_spawner" dilimlerinin gösterdiği bilginin kendisi.
 *
 * Pasta grafiği client'ın her tick'te çalıştırdığı blok varlıklarını türüne göre ölçer (Level.tickBlockEntities,
 * LevelChunk.BoundTickingBlockEntity profiler.push(getType)). Yani bir dilim görünüyorsa o türden blok varlığı
 * yüklü chunk'larda vardır, ama grafik sadece yüzde verir: ne kadar, nerede, hangi yönde söylemez. Bu modül aynı
 * listeyi (yüklü chunk'ların blok varlıkları) doğrudan okur ve sayıyı, en yakınının mesafesini, yönünü ve
 * koordinatını gösterir. Chunk paketinin listesinde olup yerinde başka blok görünenler (BlockEntityLedger) de sayılır.
 *
 * Hız: yarım saniyede bir yalnızca chunk'ların hazır blok varlığı haritaları gezilir, blok taranmaz.
 */
public class F3RadarModule extends Module {
	private static final String TITLE = "F3 Radar";
	private static final int REFRESH_INTERVAL_TICKS = 10;
	private static final int MAX_BOXES = 400;
	private static final int MAX_ALERTS_PER_REFRESH = 3;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP = 100;
	private static final String[] DIRECTIONS = {"önde", "sağ önde", "sağda", "sağ arkada", "arkada", "sol arkada", "solda", "sol önde"};

	public enum Kind {
		CHEST("Sandık", 0xFFFFAA00),
		SHULKER("Shulker", 0xFFD35BFF),
		SPAWNER("Spawner", 0xFFFF5555),
		ENDER_CHEST("Ender sandığı", 0xFF2DD4BF);

		final String label;
		final int color;

		Kind(String label, int color) {
			this.label = label;
			this.color = color;
		}
	}

	/** Bir türün son taramadaki durumu; nearest yoksa sayı 0'dır. */
	public record Summary(int count, int chunks, @Nullable BlockPos nearest, double nearestDistance) {
	}

	private record Target(AABB box, Kind kind) {
	}

	private final IntSetting range = addSetting(new IntSetting("range", "Menzil (0 = tüm yüklü chunk'lar)", 0, 0, 512, 16));
	private final BooleanSetting chests = addSetting(new BooleanSetting("chests", "Sandıklar", true));
	private final BooleanSetting shulkers = addSetting(new BooleanSetting("shulkers", "Shulker kutuları", true));
	private final BooleanSetting spawners = addSetting(new BooleanSetting("spawners", "Spawner'lar", true));
	private final BooleanSetting enderChests = addSetting(new BooleanSetting("enderchests", "Ender sandıkları", false));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD paneli", true));
	private final BooleanSetting esp = addSetting(new BooleanSetting("esp", "Kutularla göster", true));
	private final BooleanSetting tracer = addSetting(new BooleanSetting("tracer", "En yakınına çizgi", true));
	private final BooleanSetting alert = addSetting(new BooleanSetting("alert", "Yeni bulununca haber ver", true));
	private final IntSetting minChests = addSetting(new IntSetting("minchests", "Haber için chunk'ta en az sandık", 2, 1, 32, 1));

	private final ChunkTracker tracker;
	private static Map<Kind, Summary> summaries = Map.of();
	private List<Target> targets = List.of();
	private List<HudList.Line> hudLines = List.of();
	private final Map<Kind, BlockPos> nearest = new EnumMap<>(Kind.class);
	/** Bu dünyada haber verilmiş chunk'lar (tür başına), aynı yer tekrar tekrar bildirilmesin. */
	private final Map<Kind, LongSet> alerted = new EnumMap<>(Kind.class);
	private @Nullable ClientLevel alertedLevel;
	private int ticksSinceRefresh = REFRESH_INTERVAL_TICKS;

	public F3RadarModule(ChunkTracker tracker) {
		super("f3radar", TITLE, "F3 pasta grafiğinde görünen sandık, shulker ve spawner'ları sayar; yerini, mesafesini ve yönünü gösterir",
				Category.FINDER, NO_KEY);
		this.tracker = tracker;
	}

	/** Testler için: son taramanın tür başına özeti. */
	public static Map<Kind, Summary> summaries() {
		return summaries;
	}

	@Override
	protected void onEnable() {
		ticksSinceRefresh = REFRESH_INTERVAL_TICKS;
	}

	@Override
	protected void onDisable() {
		targets = List.of();
		hudLines = List.of();
		nearest.clear();
		summaries = Map.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || ++ticksSinceRefresh < REFRESH_INTERVAL_TICKS) {
			return;
		}
		ticksSinceRefresh = 0;
		if (mc.level != alertedLevel) {
			alertedLevel = mc.level;
			alerted.clear();
		}

		Vec3 origin = player.position();
		int radius = range.get();
		double limit = radius == 0 ? Double.MAX_VALUE : (double) radius * radius;
		int[] counts = new int[Kind.values().length];
		int[] chunkCounts = new int[Kind.values().length];
		double[] bestDistance = new double[Kind.values().length];
		java.util.Arrays.fill(bestDistance, Double.MAX_VALUE);
		BlockPos[] best = new BlockPos[Kind.values().length];
		List<Target> found = new ArrayList<>();
		List<String> alerts = new ArrayList<>();

		LongIterator keys = tracker.loadedKeys().iterator();
		while (keys.hasNext()) {
			long key = keys.nextLong();
			LevelChunk chunk = tracker.get(key);
			if (chunk == null) {
				continue;
			}
			int[] inChunk = new int[Kind.values().length];
			BlockPos[] firstInChunk = new BlockPos[Kind.values().length];
			for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
				count(kindOf(blockEntity.getType()), blockEntity.getBlockPos(), origin, limit, counts, inChunk, firstInChunk, bestDistance, best, found);
			}
			// Chunk paketinde gelip yerinde başka blok görünenler (gizleme eklentileri); pasta grafiği bunları göremez
			for (BlockEntityLedger.Entry hidden : BlockEntityLedger.get(key)) {
				if (chunk.getBlockEntity(hidden.pos()) == null) {
					count(kindOf(hidden.type()), hidden.pos(), origin, limit, counts, inChunk, firstInChunk, bestDistance, best, found);
				}
			}
			for (Kind kind : Kind.values()) {
				int n = inChunk[kind.ordinal()];
				if (n == 0) {
					continue;
				}
				chunkCounts[kind.ordinal()]++;
				if (alert.get() && n >= (kind == Kind.CHEST ? minChests.get() : 1)
						&& alerted.computeIfAbsent(kind, k -> new LongOpenHashSet()).add(key)) {
					alerts.add(describe(kind, n, firstInChunk[kind.ordinal()], origin));
				}
			}
		}

		Map<Kind, Summary> result = new EnumMap<>(Kind.class);
		nearest.clear();
		for (Kind kind : Kind.values()) {
			int i = kind.ordinal();
			result.put(kind, new Summary(counts[i], chunkCounts[i], best[i], best[i] == null ? 0 : Math.sqrt(bestDistance[i])));
			if (best[i] != null) {
				nearest.put(kind, best[i]);
			}
		}
		summaries = result;
		targets = found;
		hudLines = hud.get() ? buildHud(result, player) : List.of();

		for (int i = 0; i < alerts.size(); i++) {
			BaseFinderClient.LOGGER.info("[F3 Radar] {}", alerts.get(i));
			if (i < MAX_ALERTS_PER_REFRESH) {
				Toasts.show(TITLE, alerts.get(i), 0xFFFFAA00);
			}
		}
		if (alerts.size() > MAX_ALERTS_PER_REFRESH) {
			Toasts.show(TITLE, Lang.f("ve %d yer daha (log'da)", alerts.size() - MAX_ALERTS_PER_REFRESH), 0xFFFFAA00);
		}
	}

	private void count(@Nullable Kind kind, BlockPos pos, Vec3 origin, double limit, int[] counts, int[] inChunk, BlockPos[] firstInChunk,
			double[] bestDistance, BlockPos[] best, List<Target> found) {
		if (kind == null) {
			return;
		}
		double distance = pos.distToCenterSqr(origin);
		if (distance > limit) {
			return;
		}
		int i = kind.ordinal();
		counts[i]++;
		inChunk[i]++;
		if (firstInChunk[i] == null) {
			firstInChunk[i] = pos;
		}
		if (distance < bestDistance[i]) {
			bestDistance[i] = distance;
			best[i] = pos;
		}
		if (found.size() < MAX_BOXES) {
			found.add(new Target(new AABB(pos), kind));
		}
	}

	/** Blok varlığı türünün radar türü; kapalıysa ya da izlenmiyorsa null. Bakır sandıklar CHEST tipini paylaşır. */
	private @Nullable Kind kindOf(BlockEntityType<?> type) {
		if (type == BlockEntityTypes.CHEST || type == BlockEntityTypes.TRAPPED_CHEST) {
			return chests.get() ? Kind.CHEST : null;
		}
		if (type == BlockEntityTypes.SHULKER_BOX) {
			return shulkers.get() ? Kind.SHULKER : null;
		}
		if (type == BlockEntityTypes.MOB_SPAWNER) {
			return spawners.get() ? Kind.SPAWNER : null;
		}
		if (type == BlockEntityTypes.ENDER_CHEST) {
			return enderChests.get() ? Kind.ENDER_CHEST : null;
		}
		return null;
	}

	private static String describe(Kind kind, int count, BlockPos pos, Vec3 origin) {
		int distance = (int) Math.round(Math.sqrt(pos.distToCenterSqr(origin)));
		String mob = "";
		if (kind == Kind.SPAWNER) {
			for (BlockEntityLedger.Entry entry : BlockEntityLedger.get(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4))) {
				if (entry.pos().equals(pos) && entry.mob() != null) {
					mob = " (" + entry.mob().replace("minecraft:", "") + ")";
					break;
				}
			}
		}
		return count + "x " + Lang.t(kind.label) + mob + ": §e" + pos.getX() + " " + pos.getY() + " " + pos.getZ() + "§r, " + distance + " m";
	}

	private List<HudList.Line> buildHud(Map<Kind, Summary> result, LocalPlayer player) {
		List<HudList.Line> lines = new ArrayList<>();
		for (Kind kind : Kind.values()) {
			if (!enabledKind(kind)) {
				continue;
			}
			Summary summary = result.get(kind);
			// Bulunmayan tür satır kaplamaz; satırda sadece sayı, en yakının mesafesi ve yönü
			if (summary.nearest() == null) {
				continue;
			}
			lines.add(new HudList.Line(Lang.t(kind.label) + " " + summary.count() + " · " + Math.round(summary.nearestDistance()) + " m "
					+ arrow(player, summary.nearest()), kind.color));
		}
		return lines;
	}

	/** Hedefin oyuncunun baktığı yöne göre hangi tarafta kaldığı (8 yön). */
	private static String arrow(LocalPlayer player, BlockPos pos) {
		double dx = pos.getX() + 0.5 - player.getX();
		double dz = pos.getZ() + 0.5 - player.getZ();
		float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
		float relative = Mth.wrapDegrees(targetYaw - player.getYRot());
		int index = Math.floorMod(Math.round(relative / 45.0F), 8);
		return Lang.t(DIRECTIONS[index]);
	}

	private boolean enabledKind(Kind kind) {
		return switch (kind) {
			case CHEST -> chests.get();
			case SHULKER -> shulkers.get();
			case SPAWNER -> spawners.get();
			case ENDER_CHEST -> enderChests.get();
		};
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		if (esp.get()) {
			for (Target target : targets) {
				EspDraw.box(target.box(), target.kind().color, 1.5F, 50, cameraPos);
			}
		}
		if (tracer.get() && !nearest.isEmpty()) {
			Vec3 start = EspDraw.tracerStart(context.camera());
			for (Map.Entry<Kind, BlockPos> entry : nearest.entrySet()) {
				EspDraw.tracer(start, Vec3.atCenterOf(entry.getValue()), entry.getKey().color, 1.5F, cameraPos);
			}
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "f3radar.list", Lang.t(TITLE), HUD_LEFT, HUD_TOP, false);
		}
	}
}
