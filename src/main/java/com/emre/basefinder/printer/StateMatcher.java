package com.emre.basefinder.printer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Konan bloğun şemadakiyle "aynı" sayılıp sayılmadığı.
 *
 * Yalnızca koyarken belirlenen özellikler karşılaştırılır: yön, eksen, üst/alt yarı, basamak tipi, duvara/yere
 * bağlılık, tabela dönüşü, çift sandığın hangi yarısı olduğu. Komşulara göre kendiliğinden değişenler (merdiven
 * köşesi, çit/duvar bağlantıları, kızıltaş gücü, su dolu olma, ...) sayılmaz: onları koyarak düzeltmek mümkün değil,
 * karşılaştırılsa her biri sonsuza dek "yanlış" görünürdü. Koyduktan sonra sağ tıkla ayarlananlar (karşılaştırıcı
 * modu, tekrarlayıcı gecikmesi) ayrıca {@link #needsAdjust} ile bulunur.
 */
public final class StateMatcher {
	private StateMatcher() {
	}

	/** {@code actual}, {@code target} yerine geçer mi? */
	public static boolean matches(BlockState actual, BlockState target) {
		if (actual.getBlock() != target.getBlock()) {
			// Çim, üstüne blok gelince oyun tarafından toprağa çevrilir; şemadaki çim toprakla karşılanmış sayılır
			return target.is(Blocks.GRASS_BLOCK) && actual.is(Blocks.DIRT);
		}
		if (target.getBlock() instanceof LiquidBlock) {
			// Akan su da aynı blok; şemadaki kaynak ancak kaynakla karşılanır
			return actual.getFluidState().isSource() == target.getFluidState().isSource();
		}
		for (Property<?> property : target.getProperties()) {
			if (isPlacementProperty(property) && !actual.getValue(property).equals(target.getValue(property))) {
				return false;
			}
		}
		return true;
	}

	/**
	 * {@code pos}'a bir tıkla konan {@code actual} kabul edilir mi? Tam eşleşmenin yanında iki ara adım da olur: çift
	 * basamağın ilk yarısı (ikinci tık tamamlar) ve çift sandığın ilk yarısı olan tek sandık (eşi konunca oyun ikisini
	 * birleştirir).
	 */
	public static boolean matchesStep(Level level, BlockPos pos, BlockState actual, BlockState target) {
		if (target.hasProperty(BlockStateProperties.SLAB_TYPE) && target.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE
				&& actual.getBlock() == target.getBlock() && actual.hasProperty(BlockStateProperties.SLAB_TYPE)) {
			return true;
		}
		return awaitsPartner(level, pos, actual, target) || matches(actual, target);
	}

	/**
	 * Şemada çift sandığın bir yarısı var, yerde aynı yöne bakan tek sandık duruyor ve eşinin yeri henüz boş: eşi
	 * konunca birleşecek, şimdilik yapılacak bir şey yok (yanlış da sayılmaz). Eşinin yerinde zaten sandık varsa
	 * ikisi birleşmemiş demektir; o zaman bu tek sandık yanlıştır.
	 */
	public static boolean awaitsPartner(Level level, BlockPos pos, BlockState actual, BlockState target) {
		return awaitsPartner(actual, target) && !level.getBlockState(pos.relative(ChestBlock.getConnectedDirection(target))).is(target.getBlock());
	}

	private static boolean awaitsPartner(BlockState actual, BlockState target) {
		if (actual.getBlock() != target.getBlock() || !target.hasProperty(BlockStateProperties.CHEST_TYPE)
				|| target.getValue(BlockStateProperties.CHEST_TYPE) == ChestType.SINGLE) {
			return false;
		}
		return actual.getValue(BlockStateProperties.CHEST_TYPE) == ChestType.SINGLE
				&& actual.getValue(BlockStateProperties.HORIZONTAL_FACING) == target.getValue(BlockStateProperties.HORIZONTAL_FACING);
	}

	/** Blok doğru konmuş ama sağ tıkla ayarlanan bir özelliği (karşılaştırıcı modu, tekrarlayıcı gecikmesi) şemadakinden farklı. */
	public static boolean needsAdjust(BlockState actual, BlockState target) {
		if (!matches(actual, target)) {
			return false;
		}
		if (target.hasProperty(BlockStateProperties.MODE_COMPARATOR)
				&& actual.getValue(BlockStateProperties.MODE_COMPARATOR) != target.getValue(BlockStateProperties.MODE_COMPARATOR)) {
			return true;
		}
		return target.hasProperty(BlockStateProperties.DELAY)
				&& !actual.getValue(BlockStateProperties.DELAY).equals(target.getValue(BlockStateProperties.DELAY));
	}

	private static boolean isPlacementProperty(Property<?> property) {
		if (property == BlockStateProperties.ROTATION_16 || property == BlockStateProperties.HANGING) {
			return true;
		}
		Class<?> type = property.getValueClass();
		return type == Direction.class || type == Direction.Axis.class || type == Half.class || type == SlabType.class
				|| type == AttachFace.class || type == FrontAndTop.class || type == ChestType.class;
	}
}
