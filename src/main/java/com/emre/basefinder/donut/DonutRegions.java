package com.emre.basefinder.donut;

import net.minecraft.util.Mth;

import java.util.Locale;

/**
 * DonutSMP'nin overworld bölge haritası: dünya 9 x 9 = 81 kareye bölünür, her kare 50.000 blok kenarlıdır ve
 * altı sunucu bölgesinden (EU Central, NA East, ...) birine aittir. Hangi bölgede olduğun ping'i belirler.
 *
 * Numaralar ve renkler bir tanıtım videosundaki haritadan okundu, sunucunun kendisinden doğrulanmadı;
 * sunucu düzeni değiştirirse aşağıdaki iki tablo güncellenmeli.
 */
public final class DonutRegions {
	/** Haritanın bir kenarındaki kare sayısı. */
	public static final int SIZE = 9;
	/** Bir karenin kenarı (blok). */
	public static final int CELL_BLOCKS = 50_000;
	/** Haritanın merkezden kenara uzaklığı: kareler 0,0 noktasına göre simetriktir. */
	private static final int HALF_SPAN = SIZE * CELL_BLOCKS / 2;
	private static final int BLOCKS_PER_K = 1000;

	/** Sunucu bölgeleri; renkler haritadaki hücre renkleridir. */
	public enum Zone {
		EU_CENTRAL("EU Central", 0xFF8FBC62),
		EU_WEST("EU West", 0xFF14A25D),
		NA_EAST("NA East", 0xFF529BC7),
		NA_WEST("NA West", 0xFF3463A0),
		ASIA("Asia", 0xFFCCAB45),
		OCEANIA("Oceania", 0xFFCE7815);

		private final String label;
		private final int color;

		Zone(String label, int color) {
			this.label = label;
			this.color = color;
		}

		public String label() {
			return label;
		}

		public int color() {
			return color;
		}

		/** /rtp komutunda yazıldığı hali: "eu central". */
		public String commandName() {
			return label.toLowerCase(Locale.ROOT);
		}
	}

	/** Karelerin numaraları, satır satır (kuzey üstte, batı solda). */
	private static final int[][] NUMBERS = {
			{82, 100, 101, 102, 103, 104, 105, 106, 91},
			{83, 44, 75, 42, 41, 40, 39, 38, 92},
			{84, 45, 14, 13, 12, 11, 10, 37, 93},
			{85, 46, 74, 3, 2, 1, 25, 36, 94},
			{86, 47, 72, 71, 5, 4, 24, 35, 95},
			{87, 51, 17, 9, 8, 7, 23, 34, 96},
			{88, 54, 18, 61, 62, 21, 22, 33, 97},
			{89, 26, 27, 28, 29, 30, 59, 32, 98},
			{90, 107, 108, 109, 110, 111, 112, 113, 99}};

	/** Karelerin bölgeleri, NUMBERS ile aynı düzende. O = Oceania, W = NA West, E = NA East, A = Asia, w = EU West, c = EU Central. */
	private static final String[] ZONES = {
			"OWWWEEEEE",
			"OWWWEEEEE",
			"OWWWEEEEE",
			"OOOWEEEEE",
			"AAAAEEEEE",
			"AwwcccccE",
			"Awwcccccc",
			"cwccccccc",
			"cwwwwwwwc"};

	private DonutRegions() {
	}

	/**
	 * Koordinatın (x ya da z) haritadaki sütun / satır sırası.
	 *
	 * @return 0..SIZE-1; koordinat haritanın dışındaysa -1
	 */
	public static int index(double coordinate) {
		int index = Math.floorDiv(Mth.floor(coordinate) + HALF_SPAN, CELL_BLOCKS);
		return index >= 0 && index < SIZE ? index : -1;
	}

	public static int number(int column, int row) {
		return NUMBERS[row][column];
	}

	public static Zone zone(int column, int row) {
		return switch (ZONES[row].charAt(column)) {
			case 'O' -> Zone.OCEANIA;
			case 'W' -> Zone.NA_WEST;
			case 'E' -> Zone.NA_EAST;
			case 'A' -> Zone.ASIA;
			case 'w' -> Zone.EU_WEST;
			default -> Zone.EU_CENTRAL;
		};
	}

	/** Karenin bir eksendeki sınırları, bin blok cinsinden: "75k..125k". */
	public static String range(int index) {
		int start = (index * CELL_BLOCKS - HALF_SPAN) / BLOCKS_PER_K;
		return start + "k.." + (start + CELL_BLOCKS / BLOCKS_PER_K) + "k";
	}
}
