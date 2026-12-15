package com.emre.basefinder.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Blok listesini çizilecek kutulara çevirir: aynı satırda (aynı Y ve Z) yan yana duran bloklar tek bir uzun kutu olur.
 * Mağara havası, portal gibi binlerce bloğun her biri ayrı kutu çizilse kare hızı düşer.
 */
public final class BlockBoxes {
	private BlockBoxes() {
	}

	public static List<AABB> mergeRows(List<BlockPos> blocks) {
		List<BlockPos> sorted = new ArrayList<>(blocks);
		sorted.sort(Comparator.comparingInt((BlockPos p) -> p.getY()).thenComparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getX));
		List<AABB> boxes = new ArrayList<>();
		BlockPos start = null;
		BlockPos last = null;
		for (BlockPos pos : sorted) {
			if (last != null && pos.getY() == last.getY() && pos.getZ() == last.getZ() && pos.getX() == last.getX() + 1) {
				last = pos;
				continue;
			}
			if (start != null) {
				boxes.add(new AABB(start.getX(), start.getY(), start.getZ(), last.getX() + 1, last.getY() + 1, last.getZ() + 1));
			}
			start = pos;
			last = pos;
		}
		if (start != null) {
			boxes.add(new AABB(start.getX(), start.getY(), start.getZ(), last.getX() + 1, last.getY() + 1, last.getZ() + 1));
		}
		return boxes;
	}
}
