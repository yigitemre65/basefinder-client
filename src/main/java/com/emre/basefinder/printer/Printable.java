package com.emre.basefinder.printer;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.jspecify.annotations.Nullable;

/** Şemadaki bir bloğun yazıcıyla konup konamayacağı ve hangi eşyayla konacağı. */
public final class Printable {
	private Printable() {
	}

	/**
	 * Bu bloğu koyan eşya: blok eşyası ya da su kaynağı için su kovası. Yazıcının koymadığı bloklarda null: hava,
	 * akan su (kaynaktan kendisi akar), lav, eşyası olmayan bloklar (portal, ateş) ve başka parçası konunca
	 * kendiliğinden gelen parçalar.
	 */
	public static @Nullable Item item(BlockState state) {
		if (isWaterSource(state)) {
			return Items.WATER_BUCKET;
		}
		if (state.isAir() || state.getBlock() instanceof LiquidBlock || isSecondaryPart(state)) {
			return null;
		}
		if (state.is(Blocks.GRASS_BLOCK)) {
			// Çim eşyası hayatta kalmada zor bulunur ve üstü kapanınca zaten toprağa döner
			return Items.DIRT;
		}
		Item item = state.getBlock().asItem();
		return item instanceof BlockItem ? item : null;
	}

	public static boolean isWaterSource(BlockState state) {
		return state.is(Blocks.WATER) && state.getFluidState().isSource();
	}

	/**
	 * Bu blok kendi başına konmaz, başka bir parçası konunca oyun onu da yerleştirir: kapının ve uzun bitkinin üst
	 * yarısı, yatağın baş kısmı.
	 */
	public static boolean isSecondaryPart(BlockState state) {
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
			return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
		}
		return state.hasProperty(BlockStateProperties.BED_PART) && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD;
	}
}
