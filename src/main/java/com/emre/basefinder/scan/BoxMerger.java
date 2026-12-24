package com.emre.basefinder.scan;

import com.emre.basefinder.scan.ChunkScanResult.Marker;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Yan yana duran aynı renkli blokları tek kutuda birleştirir.
 * Bir depo odasındaki 200 sandık 200 kutu (2400 çizgi + 1200 yüzey) yerine birkaç büyük kutu olarak çizilir:
 * hem her karede işlenen gizmo sayısı düşer hem de üst üste binen çizgiler uzaktan tek bir leke gibi görünmez.
 *
 * Yöntem: önce X ekseninde bitişik bloklar şeritlere, sonra aynı uzunluktaki şeritler Z ekseninde levhalara,
 * en son aynı tabanlı levhalar Y ekseninde kutulara birleştirilir. En az kutuyu garanti etmez ama
 * düzenli dizilmiş sandıklar (gerçek base'lerdeki durum) için çok iyi sonuç verir ve tarama başına bir kez çalışır.
 */
final class BoxMerger {
	private static final int AXES = 3;
	// Kutu dizisinin düzeni: [minX, minY, minZ, maxX, maxY, maxZ, renk]; max değerler dahildir
	private static final int MAX = 3;
	private static final int COLOR = 6;
	private static final int FIELDS = 7;
	private static final int AXIS_X = 0;
	private static final int AXIS_Y = 1;
	private static final int AXIS_Z = 2;

	private final List<int[]> boxes = new ArrayList<>();

	void add(int x, int y, int z, int color) {
		boxes.add(new int[] {x, y, z, x, y, z, color});
	}

	int size() {
		return boxes.size();
	}

	List<Marker> merge() {
		List<int[]> merged = boxes;
		for (int axis : new int[] {AXIS_X, AXIS_Z, AXIS_Y}) {
			merged = mergeAlong(merged, axis);
		}

		List<Marker> markers = new ArrayList<>(merged.size());
		for (int[] box : merged) {
			markers.add(new Marker(
					new AABB(box[AXIS_X], box[AXIS_Y], box[AXIS_Z], box[MAX + AXIS_X] + 1, box[MAX + AXIS_Y] + 1, box[MAX + AXIS_Z] + 1),
					box[COLOR]));
		}
		return List.copyOf(markers);
	}

	/**
	 * Verilen eksende uç uca gelen kutuları birleştirir. Birleşebilecek kutular (aynı renk, diğer iki eksende
	 * aynı kesit) sıralamada art arda gelir; böylece tek geçiş yeter.
	 */
	private static List<int[]> mergeAlong(List<int[]> input, int axis) {
		List<int[]> sorted = new ArrayList<>(input);
		sorted.sort(comparator(axis));

		List<int[]> output = new ArrayList<>();
		int[] current = null;
		for (int[] box : sorted) {
			if (current != null && sameCrossSection(current, box, axis) && current[MAX + axis] + 1 == box[axis]) {
				current[MAX + axis] = box[MAX + axis];
			} else {
				current = box.clone();
				output.add(current);
			}
		}
		return output;
	}

	private static Comparator<int[]> comparator(int axis) {
		Comparator<int[]> comparator = Comparator.comparingInt(box -> box[COLOR]);
		for (int other = 0; other < AXES; other++) {
			if (other != axis) {
				int field = other;
				comparator = comparator.thenComparingInt(box -> box[field]).thenComparingInt(box -> box[MAX + field]);
			}
		}
		return comparator.thenComparingInt(box -> box[axis]);
	}

	private static boolean sameCrossSection(int[] a, int[] b, int axis) {
		for (int field = 0; field < FIELDS; field++) {
			if (field != axis && field != MAX + axis && a[field] != b[field]) {
				return false;
			}
		}
		return true;
	}
}
