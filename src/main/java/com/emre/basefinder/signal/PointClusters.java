package com.emre.basefinder.signal;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Noktaları tek bağlantılı kümelere ayırır: aralarındaki mesafe sınırın altındaki iki nokta aynı kümededir (zincirleme
 * de olur). Varlık sinyali ve ses izi birkaç yüz noktadan fazlasıyla çalışmadığı için düz O(n²) birleşim yeterli.
 */
final class PointClusters {
	private PointClusters() {
	}

	/** Her noktanın küme numarası; numaralar 0'dan başlar ve ardışıktır. */
	static int[] group(List<Vec3> points, double link) {
		int count = points.size();
		int[] parent = new int[count];
		for (int i = 0; i < count; i++) {
			parent[i] = i;
		}
		double limit = link * link;
		for (int i = 0; i < count; i++) {
			Vec3 a = points.get(i);
			for (int j = i + 1; j < count; j++) {
				if (a.distanceToSqr(points.get(j)) <= limit) {
					parent[find(parent, i)] = find(parent, j);
				}
			}
		}
		int[] ids = new int[count];
		int[] idOfRoot = new int[count];
		java.util.Arrays.fill(idOfRoot, -1);
		int next = 0;
		for (int i = 0; i < count; i++) {
			int root = find(parent, i);
			if (idOfRoot[root] < 0) {
				idOfRoot[root] = next++;
			}
			ids[i] = idOfRoot[root];
		}
		return ids;
	}

	/** Küme sayısı: {@link #group} sonucundaki en büyük numara + 1. */
	static int groupCount(int[] ids) {
		int max = -1;
		for (int id : ids) {
			max = Math.max(max, id);
		}
		return max + 1;
	}

	private static int find(int[] parent, int index) {
		while (parent[index] != index) {
			parent[index] = parent[parent[index]];
			index = parent[index];
		}
		return index;
	}
}
