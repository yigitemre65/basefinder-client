package com.emre.basefinder.scan;

import org.jspecify.annotations.Nullable;

/**
 * Av hedefi: Base Haritası'nda / Av listesinde seçilen yer ya da önerilen bölge. Base Finder ona yön çizgisi çizer
 * ve HUD listesinin en üstünde mesafesini gösterir. Oturum boyunca tutulur, diske yazılmaz.
 */
public final class HuntTarget {
	public enum Kind {
		/** Hatırlanan bir yer: oraya varınca hedef kalkar. */
		SITE,
		/** Önerilen bölge: içine girince yön çizgisi en yakın taranmamış chunk'a döner. */
		REGION
	}

	/**
	 * @param dimension hedefin boyutu (ör. "minecraft:overworld"); başka boyuttayken çizilmez
	 * @param cellX     REGION için hücre koordinatı (bkz. HuntPlanner)
	 */
	public record Target(Kind kind, String label, int x, int y, int z, int color, String dimension, int cellX, int cellZ) {
	}

	private static @Nullable Target current;

	private HuntTarget() {
	}

	public static @Nullable Target get() {
		return current;
	}

	public static void set(@Nullable Target target) {
		current = target;
	}

	public static void clear() {
		current = null;
	}
}
