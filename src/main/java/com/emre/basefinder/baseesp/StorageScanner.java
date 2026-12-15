package com.emre.basefinder.baseesp;

import com.emre.basefinder.scan.BlockCategory;
import com.emre.basefinder.scan.BlockClassifier;
import com.emre.basefinder.scan.BlockEntityLedger;
import com.emre.basefinder.scan.StorageMemory;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;

/**
 * Base ESP'nin chunk taraması. Blokları tek tek gezmez: depolama blokları (sandık, fıçı, shulker, huni, dağıtıcı)
 * birer blok varlığıdır ve chunk zaten onları ayrı bir listede tutar; tarama o listeyi okumaktan ibarettir.
 * Sunucunun gizleyip yalnızca blok varlığı listesinde gönderdiği bloklar da (bkz. BlockEntityLedger) eklenir.
 * Önce görülüp sonra sunucunun yaklaşan oyuncudan gizlediği depolar da (bkz. StorageMemory) eklenir.
 */
public final class StorageScanner {
	/** Kümede ne sayıldığı. Ender sandığı sayılmaz: herkesin üstünde taşıdığı kişisel bir sandıktır, base göstermez. */
	public enum Kind {
		CONTAINER,
		HOPPER,
		/** Dağıtıcı ve bırakıcı: redstone makinelerinin parçası. */
		MACHINE,
		/** Yanan fırın, tütsülük ya da maden ocağı: şu an (ya da çok yakın zamanda) biri onu kullanıyor. */
		LIT_FURNACE
	}

	/** @param pos BlockPos.asLong ile paketlenmiş konum */
	public record Entry(long pos, Kind kind) {
	}

	private StorageScanner() {
	}

	/**
	 * @param maxY bu yüksekliğin üstündeki bloklar sayılmaz (yer altı base'lerine odaklanmak için)
	 * @return chunk'taki sayılan bloklar; hiç yoksa boş liste
	 */
	public static List<Entry> scan(LevelChunk chunk, int maxY) {
		List<Entry> entries = new ArrayList<>();
		for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
			BlockPos pos = blockEntity.getBlockPos();
			if (pos.getY() > maxY) {
				continue;
			}
			Kind kind = kind(blockEntity.getBlockState());
			if (kind != null) {
				entries.add(new Entry(pos.asLong(), kind));
			}
		}
		LongSet hiddenPositions = new LongOpenHashSet();
		for (BlockEntityLedger.Entry hidden : BlockEntityLedger.get(chunk.getPos().pack())) {
			BlockPos pos = hidden.pos();
			// Yerinde zaten görünüyorsa yukarıda sayıldı; sadece yerinde başka bir şey görünenler eklenir
			if (pos.getY() > maxY || chunk.getBlockEntity(pos) != null) {
				continue;
			}
			hiddenPositions.add(pos.asLong());
			BlockClassifier.Classification classification = BlockClassifier.classify(hidden.type());
			Kind kind = classification == null ? null : kind(classification.category());
			if (kind != null) {
				entries.add(new Entry(pos.asLong(), kind));
			}
		}
		// Görülüp sonra sunucunun yaklaşan oyuncudan gizlediği depolar (bkz. StorageMemory)
		for (Long2ObjectMap.Entry<BlockState> remembered : StorageMemory.get(chunk.getPos().pack()).long2ObjectEntrySet()) {
			long pos = remembered.getLongKey();
			if (BlockPos.getY(pos) > maxY || hiddenPositions.contains(pos) || chunk.getBlockEntity(BlockPos.of(pos)) != null) {
				continue;
			}
			Kind kind = kind(remembered.getValue());
			if (kind != null) {
				entries.add(new Entry(pos, kind));
			}
		}
		return entries;
	}

	private static Kind kind(BlockState state) {
		if (state.getBlock() instanceof AbstractFurnaceBlock) {
			return state.getValue(AbstractFurnaceBlock.LIT) ? Kind.LIT_FURNACE : null;
		}
		BlockClassifier.Classification classification = BlockClassifier.classify(state);
		return classification == null ? null : kind(classification.category());
	}

	private static Kind kind(BlockCategory category) {
		return switch (category) {
			case STORAGE, SHULKER -> Kind.CONTAINER;
			case HOPPER -> Kind.HOPPER;
			case REDSTONE -> Kind.MACHINE;
			default -> null;
		};
	}
}
