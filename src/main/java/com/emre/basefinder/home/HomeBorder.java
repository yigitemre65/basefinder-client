package com.emre.basefinder.home;

import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Home alanının kenarı: sabit bir yükseklikte, chunk kenarı uzunluğunda parçalara bölünmüş dört çizgi.
 * Parçalı olması bilinçli: kameraya çekilerek çizilen uzun yüzeyler near plane'e takılır (bkz. EspDraw.highlightQuad).
 */
public final class HomeBorder {
	private static final int PIECE = 16;

	private HomeBorder() {
	}

	/** Kenarın bir parçası: (x0, z0) ile (x1, z1) arasında düz çizgi. */
	public record Run(double x0, double z0, double x1, double z1) {
	}

	/** Alanın dört kenarının parçaları, saat yönünde (kuzey, doğu, güney, batı). */
	public static List<Run> build(AABB area) {
		List<Run> runs = new ArrayList<>();
		for (double x = area.minX; x < area.maxX; x += PIECE) {
			runs.add(new Run(x, area.minZ, Math.min(x + PIECE, area.maxX), area.minZ));
		}
		for (double z = area.minZ; z < area.maxZ; z += PIECE) {
			runs.add(new Run(area.maxX, z, area.maxX, Math.min(z + PIECE, area.maxZ)));
		}
		for (double x = area.minX; x < area.maxX; x += PIECE) {
			runs.add(new Run(x, area.maxZ, Math.min(x + PIECE, area.maxX), area.maxZ));
		}
		for (double z = area.minZ; z < area.maxZ; z += PIECE) {
			runs.add(new Run(area.minX, z, area.minX, Math.min(z + PIECE, area.maxZ)));
		}
		return runs;
	}
}
