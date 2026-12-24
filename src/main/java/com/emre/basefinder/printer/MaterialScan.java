package com.emre.basefinder.printer;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Şemanın tamamında kalan iş: kaç blok eksik, kaçının yerinde başka bir blok var, hangi eşyadan kaç tane gerekiyor,
 * en alttaki bitmemiş katman hangisi.
 *
 * Şema büyük olabileceği için tarama tick'lere bölünür (her tick en çok {@code budget} konum); bir tur bitince
 * sonuç yayınlanır ve baştan başlanır. Litematica şema bloklarını yalnızca yakındaki chunk'lar için yüklediğinden
 * uzak kısımlar sayıma girmez.
 */
public final class MaterialScan {
	/** Bitmemiş katman yok. */
	public static final int NO_LAYER = Integer.MAX_VALUE;

	/**
	 * Bir turun sonucu.
	 *
	 * @param needed       eksik bloklar için gereken eşya sayıları
	 * @param openLayer    işi kalan en alttaki katmanın Y'si ({@link #NO_LAYER}: hiç yok)
	 * @param layerMissing o katmanda kalan iş (eksik blok + ayarlanacak blok)
	 * @param layerNearest o katmanda oyuncuya en yakın işin yeri
	 * @param lowestSolidWork su dışında eksik blok olan en alt Y ({@link #NO_LAYER}: yok); su ancak bunun altına dökülür
	 * @param floating        şemada da hiçbir şeye tutunmayan (havada duran) eksik blok sayısı: yazıcı koyamaz, elle konmalı;
	 *                        katman sırasını kilitlemez
	 * @param floatingNearest oyuncuya en yakın havada duran eksik blok
	 */
	public record Result(int missing, int wrong, Map<Item, Integer> needed, int openLayer, int layerMissing, @Nullable BlockPos layerNearest,
			int lowestSolidWork, int floating, @Nullable BlockPos floatingNearest) {
		public static final Result EMPTY = new Result(0, 0, Map.of(), NO_LAYER, 0, null, NO_LAYER, 0, null);
	}

	private List<BoundingBox> boxes = List.of();
	private int boxIndex;
	private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
	private boolean started;
	private int missing;
	private int wrong;
	private Map<Item, Integer> needed = new HashMap<>();
	/** Katman Y → o katmanda kalan iş. */
	private final Int2IntOpenHashMap perLayer = new Int2IntOpenHashMap();
	private final Map<Integer, BlockPos> nearestPerLayer = new HashMap<>();
	private Vec3 viewer = Vec3.ZERO;
	private boolean includeWater = true;
	private int lowestSolid = NO_LAYER;
	private int floating;
	private @Nullable BlockPos floatingNearest;
	private Result result = Result.EMPTY;
	private boolean hasResult;

	public Result result() {
		return result;
	}

	/** En az bir tur tamamlandı mı (sonuç gerçek mi, yoksa henüz boş mu)? */
	public boolean hasResult() {
		return hasResult;
	}

	/** Su kaynakları sayılsın mı? Yazıcı su koymayacaksa onlar katmanı sonsuza dek açık tutmasın. */
	public void setIncludeWater(boolean includeWater) {
		this.includeWater = includeWater;
	}

	public void reset() {
		boxes = List.of();
		started = false;
		result = Result.EMPTY;
		hasResult = false;
	}

	/** @param viewer oyuncunun yeri: katmandaki en yakın iş buna göre seçilir */
	public void step(Level level, SchematicSource source, int budget, Vec3 viewer) {
		if (!started) {
			boxes = source.boxes();
			boxIndex = 0;
			missing = 0;
			wrong = 0;
			needed = new HashMap<>();
			perLayer.clear();
			lowestSolid = NO_LAYER;
			floating = 0;
			floatingNearest = null;
			nearestPerLayer.clear();
			this.viewer = viewer;
			started = true;
			if (!boxes.isEmpty()) {
				BoundingBox first = boxes.getFirst();
				cursor.set(first.minX(), first.minY(), first.minZ());
			}
		}
		for (int i = 0; i < budget; i++) {
			if (boxIndex >= boxes.size()) {
				publish();
				return;
			}
			count(level, source, cursor);
			advance();
		}
	}

	private void publish() {
		int openLayer = NO_LAYER;
		for (int y : perLayer.keySet()) {
			openLayer = Math.min(openLayer, y);
		}
		result = new Result(missing, wrong, Map.copyOf(needed), openLayer, openLayer == NO_LAYER ? 0 : perLayer.get(openLayer),
				openLayer == NO_LAYER ? null : nearestPerLayer.get(openLayer), lowestSolid,
				floating, floatingNearest);
		hasResult = true;
		started = false;
	}

	private void count(Level level, SchematicSource source, BlockPos pos) {
		BlockState target = source.target(pos);
		if (target == null) {
			return;
		}
		Item item = Printable.item(target);
		if (item == null || (!includeWater && Printable.isWaterSource(target))) {
			return;
		}
		BlockState actual = level.getBlockState(pos);
		if (StateMatcher.matches(actual, target)) {
			if (StateMatcher.needsAdjust(actual, target)) {
				addLayerWork(pos);
			}
			return;
		}
		if (StateMatcher.awaitsPartner(level, pos, actual, target)) {
			return;
		}
		if (actual.is(target.getBlock()) && !actual.canBeReplaced()) {
			// Aynı blok ama yönü yanlış (çift basamağın yarısı hariç: o tamamlanabilir)
			if (!StateMatcher.matchesStep(level, pos, actual, target)) {
				wrong++;
				return;
			}
		} else if (!actual.isAir() && !actual.canBeReplaced()) {
			wrong++;
			return;
		}
		missing++;
		needed.merge(item, 1, Integer::sum);
		if (Printable.isWaterSource(target)) {
			addLayerWork(pos);
			return;
		}
		lowestSolid = Math.min(lowestSolid, pos.getY());
		if (isFloating(level, source, pos)) {
			floating++;
			if (floatingNearest == null || Vec3.atCenterOf(pos).distanceToSqr(viewer) < Vec3.atCenterOf(floatingNearest).distanceToSqr(viewer)) {
				floatingNearest = pos.immutable();
			}
			return;
		}
		addLayerWork(pos);
	}

	/**
	 * Şemada da hiçbir şeye tutunmayan blok: komşularının hiçbiri şemada konacak bir blok değil ve dünyada da şu an
	 * tutunulacak bir blok yok. Böyle bir bloğu Minecraft'ta havaya / suya tıklayarak koymak mümkün değil (şemayı yapan
	 * geçici bir blok koyup sonra kırmıştır); elle konması gerekir. Katman sırası bunu beklerse sonsuza dek takılır.
	 */
	public static boolean isFloating(Level level, SchematicSource source, BlockPos pos) {
		for (Direction side : Direction.values()) {
			BlockPos neighbor = pos.relative(side);
			if (PlacementPlanner.isSolidSupport(level.getBlockState(neighbor))) {
				return false;
			}
			BlockState neighborTarget = source.target(neighbor);
			if (neighborTarget != null && !Printable.isWaterSource(neighborTarget) && Printable.item(neighborTarget) != null) {
				return false;
			}
		}
		return true;
	}

	private void addLayerWork(BlockPos pos) {
		perLayer.addTo(pos.getY(), 1);
		BlockPos best = nearestPerLayer.get(pos.getY());
		if (best == null || Vec3.atCenterOf(pos).distanceToSqr(viewer) < Vec3.atCenterOf(best).distanceToSqr(viewer)) {
			nearestPerLayer.put(pos.getY(), pos.immutable());
		}
	}

	private void advance() {
		BoundingBox box = boxes.get(boxIndex);
		if (cursor.getX() < box.maxX()) {
			cursor.move(1, 0, 0);
			return;
		}
		if (cursor.getZ() < box.maxZ()) {
			cursor.set(box.minX(), cursor.getY(), cursor.getZ() + 1);
			return;
		}
		if (cursor.getY() < box.maxY()) {
			cursor.set(box.minX(), cursor.getY() + 1, box.minZ());
			return;
		}
		boxIndex++;
		if (boxIndex < boxes.size()) {
			BoundingBox next = boxes.get(boxIndex);
			cursor.set(next.minX(), next.minY(), next.minZ());
		}
	}
}
