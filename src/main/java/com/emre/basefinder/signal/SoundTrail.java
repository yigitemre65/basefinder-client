package com.emre.basefinder.signal;

import com.emre.basefinder.i18n.Lang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.StringJoiner;

/**
 * Ses izi: anti-xray blokları gizler ama sunucu, başka bir oyuncunun yaptığı işin sesini (piston, sandık, kapı, blok
 * koyma) ve blok olaylarını (piston itmesi, sandık açılması, kırılan blok) konumuyla birlikte yine gönderir. Bu sınıf
 * ClientPacketListenerMixin'den gelen bu paketleri süzer ve son duyulanları saklar; modül onları yerlerine göre
 * kümeleyip gösterir.
 *
 * Yalnızca oyuncu işi olduğu bilinen sesler tutulur (doğada kendiliğinden çıkan sculk, damlataş, lav sesleri vb. hiçbir
 * türe uymadığı için düşer). Sunucu sesleri yaklaşık 16 blok, blok olaylarını 64 blok içindeki oyunculara gönderir;
 * duyma menzili bu kadardır. Oyuncunun kendi yakınındaki (6 blok) sesler sayılmaz: kendi açtığı sandığın olayı da
 * ona geri gelir.
 */
public final class SoundTrail {
	private static final int CAPACITY = 2048;
	private static final double IGNORE_NEAR_SQR = 6.0 * 6.0;
	/** Aynı işin hem sesi hem blok olayı gelir (sandık açılınca ikisi de): yakın ve eşzamanlı aynı tür tek sayılır. */
	private static final double DUPLICATE_DISTANCE_SQR = 1.5 * 1.5;
	private static final long DUPLICATE_MILLIS = 500L;
	private static final int DUPLICATE_LOOKBACK = 16;
	/** Kümeleme: aralarında bu kadar (blok) mesafe olan sesler aynı yerden sayılır. */
	public static final double LINK_DISTANCE = 6.0;

	public enum Kind {
		PISTON("piston"),
		STORAGE("sandık"),
		REDSTONE("redstone"),
		DOOR("kapı"),
		WORKSHOP("atölye"),
		BREAK("blok kırma"),
		BUILD("blok koyma"),
		PLAYER("oyuncu sesi");

		private final String label;

		Kind(String label) {
			this.label = label;
		}

		public String label() {
			return Lang.t(label);
		}
	}

	public record Heard(Vec3 pos, Kind kind, long millis) {
	}

	/**
	 * Aynı yerden duyulan seslerin kümesi.
	 *
	 * @param counts     türe göre sayılar ({@link Kind#ordinal()} sırasıyla)
	 * @param lastMillis en son sesin zamanı ({@link #now()} ölçeğinde)
	 */
	public record Spot(AABB bounds, int[] counts, int total, long lastMillis) {
		public int count(Kind kind) {
			return counts[kind.ordinal()];
		}

		/** "piston ×3, sandık ×1": en çok duyulan önce. */
		public String summary() {
			Integer[] order = new Integer[counts.length];
			for (int i = 0; i < order.length; i++) {
				order[i] = i;
			}
			java.util.Arrays.sort(order, (a, b) -> Integer.compare(counts[b], counts[a]));
			StringJoiner joiner = new StringJoiner(", ");
			for (int index : order) {
				if (counts[index] > 0) {
					joiner.add(Kind.values()[index].label() + " ×" + counts[index]);
				}
			}
			return joiner.toString();
		}
	}

	private static final ArrayDeque<Heard> heard = new ArrayDeque<>();
	private static boolean listening;
	private static int maxY;

	private SoundTrail() {
	}

	/** Modül her tick'te çağırır: kapalıyken paketler hiç işlenmez ve eski kayıtlar silinir. */
	public static void configure(boolean enabled, int highestY) {
		if (listening && !enabled) {
			heard.clear();
		}
		listening = enabled;
		maxY = highestY;
	}

	public static void clear() {
		heard.clear();
	}

	public static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	public static void onSound(Holder<SoundEvent> sound, SoundSource source, double x, double y, double z) {
		if (!listening) {
			return;
		}
		Kind kind = classifySound(sound.value().location().getPath(), source);
		if (kind != null) {
			record(new Vec3(x, y, z), kind);
		}
	}

	public static void onBlockEvent(BlockPos pos, Block block) {
		if (!listening) {
			return;
		}
		Kind kind = classifyBlockEvent(block);
		if (kind != null) {
			record(Vec3.atCenterOf(pos), kind);
		}
	}

	public static void onLevelEvent(int type, BlockPos pos, int data) {
		if (!listening) {
			return;
		}
		Kind kind = classifyLevelEvent(type, data);
		if (kind != null) {
			record(Vec3.atCenterOf(pos), kind);
		}
	}

	/** Ses kimliğinin yolundan ("block.piston.extend") tür; oyuncu işi olduğu bilinmiyorsa null. */
	public static @Nullable Kind classifySound(String path, SoundSource source) {
		if (source == SoundSource.PLAYERS) {
			return Kind.PLAYER;
		}
		if (source != SoundSource.BLOCKS) {
			return null;
		}
		if (path.contains("piston")) {
			return Kind.PISTON;
		}
		if (path.contains("chest") || path.contains("barrel") || path.contains("shulker_box")) {
			return Kind.STORAGE;
		}
		if (path.contains("door") || path.contains("fence_gate")) {
			return Kind.DOOR;
		}
		if (path.contains("button") || path.contains("lever") || path.contains("pressure_plate") || path.contains("comparator")
				|| path.contains("note_block") || path.contains("dispenser") || path.contains("crafter") || path.contains("tripwire")
				|| path.contains("copper_bulb")) {
			return Kind.REDSTONE;
		}
		if (path.contains("anvil") || path.contains("grindstone") || path.contains("smithing") || path.contains("brewing")
				|| path.contains("enchantment_table") || path.contains("composter") || path.contains("respawn_anchor")) {
			return Kind.WORKSHOP;
		}
		if (path.startsWith("block.") && path.endsWith(".place")) {
			return Kind.BUILD;
		}
		if (path.startsWith("block.") && path.endsWith(".break")) {
			return Kind.BREAK;
		}
		return null;
	}

	private static @Nullable Kind classifyBlockEvent(Block block) {
		if (block instanceof PistonBaseBlock) {
			return Kind.PISTON;
		}
		if (block instanceof ChestBlock || block instanceof EnderChestBlock || block instanceof ShulkerBoxBlock) {
			return Kind.STORAGE;
		}
		if (block instanceof NoteBlock || block instanceof BellBlock) {
			return Kind.REDSTONE;
		}
		return null;
	}

	private static @Nullable Kind classifyLevelEvent(int type, int data) {
		return switch (type) {
			case LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK -> {
				// Gümüşçün taşı (doğal, derin taş katmanında bol) kırarak çıkar; o oyuncu işi değil
				BlockState state = Block.stateById(data);
				yield state.isAir() || state.getBlock() instanceof InfestedBlock ? null : Kind.BREAK;
			}
			case LevelEvent.SOUND_DISPENSER_DISPENSE, LevelEvent.SOUND_DISPENSER_FAIL, LevelEvent.SOUND_DISPENSER_PROJECTILE_LAUNCH,
					LevelEvent.SOUND_CRAFTER_CRAFT -> Kind.REDSTONE;
			case LevelEvent.SOUND_ANVIL_USED, LevelEvent.SOUND_GRINDSTONE_USED, LevelEvent.SOUND_SMITHING_TABLE_USED,
					LevelEvent.SOUND_BREWING_STAND_BREW -> Kind.WORKSHOP;
			default -> null;
		};
	}

	private static void record(Vec3 pos, Kind kind) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || Mth.floor(pos.y) > maxY || pos.distanceToSqr(player.position()) < IGNORE_NEAR_SQR) {
			return;
		}
		long millis = now();
		Iterator<Heard> recent = heard.descendingIterator();
		for (int i = 0; i < DUPLICATE_LOOKBACK && recent.hasNext(); i++) {
			Heard previous = recent.next();
			if (millis - previous.millis() > DUPLICATE_MILLIS) {
				break;
			}
			if (previous.kind() == kind && previous.pos().distanceToSqr(pos) <= DUPLICATE_DISTANCE_SQR) {
				return;
			}
		}
		heard.addLast(new Heard(pos, kind, millis));
		if (heard.size() > CAPACITY) {
			heard.removeFirst();
		}
	}

	/**
	 * Son {@code maxAgeMillis} içinde duyulanların kümeleri; {@code minEvents} altında ses içerenler atılır.
	 * Daha eskiler bu sırada silinir.
	 */
	public static List<Spot> spots(long maxAgeMillis, int minEvents) {
		long cutoff = now() - maxAgeMillis;
		while (!heard.isEmpty() && heard.peekFirst().millis() < cutoff) {
			heard.removeFirst();
		}
		List<Heard> events = new ArrayList<>(heard);
		List<Vec3> points = new ArrayList<>(events.size());
		for (Heard event : events) {
			points.add(event.pos());
		}
		int[] ids = PointClusters.group(points, LINK_DISTANCE);
		int groups = PointClusters.groupCount(ids);
		AABB[] bounds = new AABB[groups];
		int[][] counts = new int[groups][Kind.values().length];
		int[] totals = new int[groups];
		long[] last = new long[groups];
		for (int i = 0; i < events.size(); i++) {
			Heard event = events.get(i);
			int id = ids[i];
			AABB block = new AABB(BlockPos.containing(event.pos()));
			bounds[id] = bounds[id] == null ? block : bounds[id].minmax(block);
			counts[id][event.kind().ordinal()]++;
			totals[id]++;
			last[id] = Math.max(last[id], event.millis());
		}
		List<Spot> spots = new ArrayList<>();
		for (int id = 0; id < groups; id++) {
			if (totals[id] >= minEvents) {
				spots.add(new Spot(bounds[id], counts[id], totals[id], last[id]));
			}
		}
		return spots;
	}
}
