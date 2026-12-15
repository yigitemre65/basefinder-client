package com.emre.basefinder.scan;

import com.emre.basefinder.BaseFinderClient;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Sunucunun depoları ve spawner'ları kaç metreden gönderdiğini ölçer ([Menzil] log satırları). Yalnızca gelen paketleri
 * okur, sunucuya bir şey göndermez. Her konum boyut başına bir kez, ilk geldiği yolla sayılır:
 * - "blok": chunk paketinde bloğun kendisi de var,
 * - "liste": chunk paketinin blok varlığı listesinde var ama yerinde başka bir blok görünüyor (bkz. BlockEntityLedger),
 * - "güncelleme": chunk yüklendikten sonra tek blok güncellemesiyle geldi (oyuncu yaklaşınca gösteren sunucularda budur).
 * Görülen bir konumu sunucu sonradan başka bloğa çevirirse "kayboldu" yazılır.
 */
public final class SightLog {
	private static final int SUMMARY_INTERVAL_TICKS = 1200;
	/** Bir base'e yaklaşınca binlerce satır yazılmasın. */
	private static final int MAX_UPDATE_LINES_PER_SUMMARY = 200;

	private static final LongSet SEEN = new LongOpenHashSet();
	/** "kind kaynak" -> [adet, en uzak metre] */
	private static final Map<String, double[]> PERIOD = new TreeMap<>();
	private static int ticks;
	private static int chunks;
	private static double farthestChunk;
	private static int updateLines;

	private SightLog() {
	}

	public static void clear() {
		SEEN.clear();
		PERIOD.clear();
		chunks = 0;
		farthestChunk = 0;
		updateLines = 0;
	}

	/** Chunk'ın ilk yüklenişi; blok varlığı listesi bu sırada BlockEntityLedger'da hazırdır. */
	public static void onChunkLoad(LevelChunk chunk) {
		Vec3 player = playerPos();
		if (player == null) {
			return;
		}
		chunks++;
		double centerX = chunk.getPos().getMiddleBlockX() + 0.5 - player.x;
		double centerZ = chunk.getPos().getMiddleBlockZ() + 0.5 - player.z;
		farthestChunk = Math.max(farthestChunk, Math.sqrt(centerX * centerX + centerZ * centerZ));

		Map<BlockCategory, double[]> visible = new EnumMap<>(BlockCategory.class);
		Map<BlockCategory, double[]> listed = new EnumMap<>(BlockCategory.class);
		for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
			BlockCategory kind = kind(BlockClassifier.classify(blockEntity.getBlockState()));
			if (kind != null) {
				count(visible, kind, blockEntity.getBlockPos(), player);
			}
		}
		for (BlockEntityLedger.Entry entry : BlockEntityLedger.get(chunk.getPos().pack())) {
			BlockCategory kind = kind(BlockClassifier.classify(entry.type()));
			if (kind != null && chunk.getBlockEntity(entry.pos()) == null) {
				count(listed, kind, entry.pos(), player);
			}
		}
		report("blok", visible);
		report("liste", listed);
	}

	/** Sunucudan gelen tek blok güncellemesi. Blok gerçekten değişmeden önce çağrılır. */
	public static void onBlockUpdate(Level level, BlockPos pos, BlockState newState) {
		Vec3 player = playerPos();
		if (player == null) {
			return;
		}
		BlockCategory kind = kind(BlockClassifier.classify(newState));
		long key = pos.asLong();
		if (kind != null) {
			if (SEEN.add(key)) {
				double distance = distance(pos, player);
				add(kind.name() + " güncelleme", distance);
				line("güncelleme: {} {} m ({} {} {}); önceki blok {}, 6 komşunun {} tanesi dolu", kind.name(), Math.round(distance),
						pos.getX(), pos.getY(), pos.getZ(), level.getBlockState(pos).getBlock().getName().getString(), solidNeighbors(level, pos));
			}
		} else if (SEEN.remove(key)) {
			line("kayboldu: {} m'de yerine {} geldi ({} {} {})", Math.round(distance(pos, player)), newState.getBlock().getName().getString(),
					pos.getX(), pos.getY(), pos.getZ());
		}
	}

	/** Her tick: dakikada bir, o dakikanın özeti. Payda (kaç chunk geldi) olmadan "hiç sandık yok" yorumlanamaz. */
	public static void tick() {
		if (++ticks < SUMMARY_INTERVAL_TICKS) {
			return;
		}
		ticks = 0;
		if (chunks > 0 || !PERIOD.isEmpty()) {
			StringBuilder kinds = new StringBuilder();
			PERIOD.forEach((name, value) -> kinds.append(kinds.isEmpty() ? "" : ", ").append(name).append(' ').append((int) value[0])
					.append(" adet, en uzak ").append(Math.round(value[1])).append(" m"));
			BaseFinderClient.LOGGER.info("[Menzil] son 1 dk: {} chunk geldi, en uzağı {} m; {}", chunks, Math.round(farthestChunk),
					kinds.isEmpty() ? "depo/spawner yok" : kinds);
		}
		PERIOD.clear();
		chunks = 0;
		farthestChunk = 0;
		updateLines = 0;
	}

	private static void count(Map<BlockCategory, double[]> into, BlockCategory kind, BlockPos pos, Vec3 player) {
		if (!SEEN.add(pos.asLong())) {
			return;
		}
		double distance = distance(pos, player);
		double[] value = into.computeIfAbsent(kind, ignored -> new double[]{0, Double.MAX_VALUE, 0});
		value[0]++;
		value[1] = Math.min(value[1], distance);
		value[2] = Math.max(value[2], distance);
	}

	private static void report(String source, Map<BlockCategory, double[]> counted) {
		counted.forEach((kind, value) -> {
			add(kind.name() + " " + source, value[2]);
			double[] period = PERIOD.get(kind.name() + " " + source);
			period[0] += value[0] - 1;
			line("chunk paketi ({}): {} {} adet, {}-{} m", source, kind.name(), (int) value[0], Math.round(value[1]), Math.round(value[2]));
		});
	}

	private static void add(String name, double distance) {
		double[] value = PERIOD.computeIfAbsent(name, ignored -> new double[2]);
		value[0]++;
		value[1] = Math.max(value[1], distance);
	}

	private static void line(String format, Object... arguments) {
		if (updateLines++ < MAX_UPDATE_LINES_PER_SUMMARY) {
			BaseFinderClient.LOGGER.info("[Menzil] " + format, arguments);
		}
	}

	private static int solidNeighbors(Level level, BlockPos pos) {
		int solid = 0;
		for (Direction direction : Direction.values()) {
			if (level.getBlockState(pos.relative(direction)).isSolidRender()) {
				solid++;
			}
		}
		return solid;
	}

	private static double distance(BlockPos pos, Vec3 player) {
		return Math.sqrt(pos.distToCenterSqr(player));
	}

	private static @Nullable Vec3 playerPos() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null ? null : mc.player.position();
	}

	private static @Nullable BlockCategory kind(BlockClassifier.@Nullable Classification classification) {
		if (classification == null) {
			return null;
		}
		return switch (classification.category()) {
			case STORAGE, ENDER_CHEST, SHULKER, SPAWNER -> classification.category();
			default -> null;
		};
	}
}
