package com.emre.basefinder.donut;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DonutSMP'deki alışverişin defteri: sunucunun sohbete yazdığı açık artırma (/ah), teslim ve shard mesajlarını okuyup
 * gelir, gider ve eşya başına fiyatları biriktirir.
 *
 * Sunucu bu bilgiyi başka hiçbir yerde toplu vermez: bir satışın mesajı sohbette akıp gider. Defter o mesajları
 * yakalar. Kalıplar sunucunun gerçek mesajlarından alındı (İngilizce ve Türkçe dil seçeneğiyle); sunucu metinleri
 * değiştirirse ilgili satır sessizce tanınmaz olur, yanlış sayılmaz.
 *
 * Sayılmayanlar: "You earned $.. from auction" (satışın parasını toplama mesajı; satışın kendisi zaten sayıldı) ve
 * oyuncular arası ödemeler.
 */
public final class DonutLedger {
	public enum Kind {
		/** Açık artırmaya eşya kondu; para hareketi yok, sadece fiyat hatırlanır. */
		LISTED,
		/** Başka bir oyuncu eşyamızı aldı. */
		SOLD,
		/** Biz bir eşya aldık. */
		BOUGHT,
		/** Sunucuya eşya teslim edip para aldık. */
		DELIVERED,
		SHARD,
		NONE
	}

	/** Bir eşyanın bilinen fiyatları; alanlar deftere özel, dışarıdan sadece okunur. */
	public static final class Item {
		private final String name;
		private int listedCount;
		private long listedPrice;
		private int soldTimes;
		private long soldTotal;
		private int boughtUnits;
		private long boughtTotal;

		private Item(String name) {
			this.name = name;
		}

		public String name() {
			return name;
		}

		/** Son listelemedeki adet ve toplam fiyat; hiç listelenmediyse 0. */
		public int listedCount() {
			return listedCount;
		}

		public long listedPrice() {
			return listedPrice;
		}

		public int soldTimes() {
			return soldTimes;
		}

		public long soldTotal() {
			return soldTotal;
		}

		public int boughtUnits() {
			return boughtUnits;
		}

		public long boughtTotal() {
			return boughtTotal;
		}
	}

	/** Para miktarı: "12K", "2.7M", "672", arada boşluk olabilir. */
	private static final String AMOUNT = "([0-9][0-9.,]* ?[KMBT]?)";
	private static final Pattern LISTED_EN = Pattern.compile("^You listed (\\d+) (.+) for \\$ ?" + AMOUNT + "$");
	private static final Pattern LISTED_TR = Pattern.compile("^(\\d+) (.+) eşyasını \\$ ?" + AMOUNT + " karşılığında listelediniz$");
	private static final Pattern SOLD_EN = Pattern.compile("^(\\S+) bought your (.+) for \\$ ?" + AMOUNT + "(?: while you were away)?$");
	private static final Pattern SOLD_TR = Pattern.compile("^(\\S+) (.+) eşyanızı şu fiyata satın aldı: \\$ ?" + AMOUNT + "$");
	private static final Pattern BOUGHT_EN = Pattern.compile("^You bought (\\d+) (.+) for \\$ ?" + AMOUNT + "$");
	private static final Pattern BOUGHT_TR = Pattern.compile("^(\\d+) (.+) eşyasını \\$ ?" + AMOUNT + " karşılığında satın aldınız$");
	private static final Pattern DELIVERED_TR = Pattern.compile("^Teslim ettiniz (\\d+) (.+) ve aldınız \\$ ?" + AMOUNT + "$");
	private static final Pattern SHARD_EN = Pattern.compile("^You earned (\\d+) Shards? for playing the server$");
	/** Eski tip renk kodları (§ + bir karakter): bazı mesajlar onlarla gelir ve kalıpları bozar. */
	private static final Pattern FORMATTING = Pattern.compile("§.");
	private static final String FIELD_SEPARATOR = "\t";
	private static final String TOTALS_TAG = "toplam";
	private static final String ITEM_TAG = "esya";
	private static final long THOUSAND = 1_000L;

	private final Map<String, Item> items = new LinkedHashMap<>();
	private long salesTotal;
	private int salesCount;
	private long spentTotal;
	private int purchaseCount;
	private long deliveredTotal;
	private long shards;
	/** Bu oturumun (modül açıldığından beri) rakamları; saatlik hız bunlardan hesaplanır. */
	private long sessionIncome;
	private long sessionSpent;
	private long sessionShards;
	private boolean dirty;

	/**
	 * Bir sohbet satırını işler.
	 *
	 * @return satırın ne olduğu; defterle ilgili değilse NONE
	 */
	public Kind accept(String rawMessage) {
		String message = FORMATTING.matcher(rawMessage).replaceAll("").trim();
		Matcher matcher;
		if ((matcher = firstMatch(message, LISTED_EN, LISTED_TR)) != null) {
			Item item = item(matcher.group(2));
			item.listedCount = Integer.parseInt(matcher.group(1));
			item.listedPrice = parseMoney(matcher.group(3));
			dirty = true;
			return Kind.LISTED;
		}
		if ((matcher = firstMatch(message, SOLD_EN, SOLD_TR)) != null) {
			long amount = parseMoney(matcher.group(3));
			Item item = item(matcher.group(2));
			item.soldTimes++;
			item.soldTotal += amount;
			salesTotal += amount;
			salesCount++;
			sessionIncome += amount;
			dirty = true;
			return Kind.SOLD;
		}
		if ((matcher = firstMatch(message, BOUGHT_EN, BOUGHT_TR)) != null) {
			long amount = parseMoney(matcher.group(3));
			Item item = item(matcher.group(2));
			item.boughtUnits += Integer.parseInt(matcher.group(1));
			item.boughtTotal += amount;
			spentTotal += amount;
			purchaseCount++;
			sessionSpent += amount;
			dirty = true;
			return Kind.BOUGHT;
		}
		if ((matcher = firstMatch(message, DELIVERED_TR)) != null) {
			long amount = parseMoney(matcher.group(3));
			deliveredTotal += amount;
			sessionIncome += amount;
			dirty = true;
			return Kind.DELIVERED;
		}
		if ((matcher = firstMatch(message, SHARD_EN)) != null) {
			long earned = Long.parseLong(matcher.group(1));
			shards += earned;
			sessionShards += earned;
			dirty = true;
			return Kind.SHARD;
		}
		return Kind.NONE;
	}

	private static Matcher firstMatch(String message, Pattern... patterns) {
		for (Pattern pattern : patterns) {
			Matcher matcher = pattern.matcher(message);
			if (matcher.matches()) {
				return matcher;
			}
		}
		return null;
	}

	/** Eşya adları büyük/küçük harf ayırmadan tek kayıtta toplanır; ilk görülen yazılış gösterilir. */
	private Item item(String name) {
		return items.computeIfAbsent(name.trim().toLowerCase(Locale.ROOT), key -> new Item(name.trim()));
	}

	/** Adında verilen metin geçen eşyalar, en çok gelir getiren başta. */
	public List<Item> find(String text) {
		String needle = text.trim().toLowerCase(Locale.ROOT);
		List<Item> found = new ArrayList<>();
		for (Map.Entry<String, Item> entry : items.entrySet()) {
			if (entry.getKey().contains(needle)) {
				found.add(entry.getValue());
			}
		}
		found.sort(Comparator.comparingLong(Item::soldTotal).reversed());
		return found;
	}

	/** En çok gelir getiren eşyalar. */
	public List<Item> topSellers(int limit) {
		List<Item> sold = new ArrayList<>();
		for (Item item : items.values()) {
			if (item.soldTimes > 0) {
				sold.add(item);
			}
		}
		sold.sort(Comparator.comparingLong(Item::soldTotal).reversed());
		return sold.size() > limit ? sold.subList(0, limit) : sold;
	}

	public long salesTotal() {
		return salesTotal;
	}

	public int salesCount() {
		return salesCount;
	}

	public long spentTotal() {
		return spentTotal;
	}

	public int purchaseCount() {
		return purchaseCount;
	}

	public long deliveredTotal() {
		return deliveredTotal;
	}

	public long shards() {
		return shards;
	}

	/** Toplam kâr: satışlar ve teslimler eksi alımlar. */
	public long net() {
		return salesTotal + deliveredTotal - spentTotal;
	}

	public long sessionNet() {
		return sessionIncome - sessionSpent;
	}

	public long sessionShards() {
		return sessionShards;
	}

	/** Yeni oturum: toplamlar kalır, saatlik hız sıfırdan ölçülür. */
	public void startSession() {
		sessionIncome = 0;
		sessionSpent = 0;
		sessionShards = 0;
	}

	public void clear() {
		items.clear();
		salesTotal = 0;
		salesCount = 0;
		spentTotal = 0;
		purchaseCount = 0;
		deliveredTotal = 0;
		shards = 0;
		startSession();
		dirty = true;
	}

	/** Son kayıttan beri değişti mi? Çağrı bayrağı sıfırlar. */
	public boolean consumeDirty() {
		boolean wasDirty = dirty;
		dirty = false;
		return wasDirty;
	}

	/** Dosyaya yazılacak satırlar: bir toplam satırı, ardından eşya başına bir satır (alanlar sekmeyle ayrılır). */
	public List<String> serialize() {
		List<String> lines = new ArrayList<>(items.size() + 1);
		lines.add(String.join(FIELD_SEPARATOR, TOTALS_TAG, Long.toString(salesTotal), Integer.toString(salesCount), Long.toString(spentTotal),
				Integer.toString(purchaseCount), Long.toString(deliveredTotal), Long.toString(shards)));
		for (Item item : items.values()) {
			lines.add(String.join(FIELD_SEPARATOR, ITEM_TAG, item.name, Integer.toString(item.listedCount), Long.toString(item.listedPrice),
					Integer.toString(item.soldTimes), Long.toString(item.soldTotal), Integer.toString(item.boughtUnits), Long.toString(item.boughtTotal)));
		}
		return lines;
	}

	public void deserialize(List<String> lines) {
		for (String line : lines) {
			String[] parts = line.split(FIELD_SEPARATOR);
			try {
				if (parts.length == 7 && TOTALS_TAG.equals(parts[0])) {
					salesTotal = Long.parseLong(parts[1]);
					salesCount = Integer.parseInt(parts[2]);
					spentTotal = Long.parseLong(parts[3]);
					purchaseCount = Integer.parseInt(parts[4]);
					deliveredTotal = Long.parseLong(parts[5]);
					shards = Long.parseLong(parts[6]);
				} else if (parts.length == 8 && ITEM_TAG.equals(parts[0])) {
					Item item = item(parts[1]);
					item.listedCount = Integer.parseInt(parts[2]);
					item.listedPrice = Long.parseLong(parts[3]);
					item.soldTimes = Integer.parseInt(parts[4]);
					item.soldTotal = Long.parseLong(parts[5]);
					item.boughtUnits = Integer.parseInt(parts[6]);
					item.boughtTotal = Long.parseLong(parts[7]);
				}
			} catch (NumberFormatException ignored) {
				// Bozuk satır: atla, gerisini oku
			}
		}
		dirty = false;
	}

	/** "12K" -> 12000, "2.7M" -> 2700000, "672" -> 672. Tanınmayan metin 0 sayılır. */
	public static long parseMoney(String text) {
		String cleaned = text.replace(",", "").replace(" ", "").toUpperCase(Locale.ROOT);
		if (cleaned.isEmpty()) {
			return 0;
		}
		long multiplier = switch (cleaned.charAt(cleaned.length() - 1)) {
			case 'K' -> THOUSAND;
			case 'M' -> THOUSAND * THOUSAND;
			case 'B' -> THOUSAND * THOUSAND * THOUSAND;
			case 'T' -> THOUSAND * THOUSAND * THOUSAND * THOUSAND;
			default -> 1L;
		};
		String number = multiplier == 1L ? cleaned : cleaned.substring(0, cleaned.length() - 1);
		try {
			return Math.round(Double.parseDouble(number) * multiplier);
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** 2700000 -> "$2.7M", 12000 -> "$12K", -500 -> "-$500"; sunucunun yazış biçimiyle aynı. */
	public static String formatMoney(long amount) {
		long absolute = Math.abs(amount);
		String sign = amount < 0 ? "-" : "";
		String[] suffixes = {"", "K", "M", "B", "T"};
		int index = 0;
		double value = absolute;
		while (value >= THOUSAND && index < suffixes.length - 1) {
			value /= THOUSAND;
			index++;
		}
		// Bir ondalık basamak; ".0" yazılmaz
		String number = value == Math.floor(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.1f", value);
		return sign + "$" + number + suffixes[index];
	}
}
