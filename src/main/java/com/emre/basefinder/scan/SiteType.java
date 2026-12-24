package com.emre.basefinder.scan;

import com.emre.basefinder.i18n.Lang;
import org.jspecify.annotations.Nullable;

/**
 * Bir kümedeki blok sayılarından çıkarılan "burada ne var" tahmini.
 *
 * Oyuncu yerleşimleri (kamp / base / büyük base) puanla derecelendirilir: puan, kümedeki her bloğun
 * BlockCategory ağırlığının toplamıdır. Diğer tipler (spawner, makine, tarla, köy) puana değil imzaya bakar.
 * Eşikler sezgiseldir: doğal yapılar (çöl tapınağı sandıkları, zindan spawner'ları) da bu kurallara
 * takılabilir, o yüzden sonuçlar kesin değil ipucudur.
 */
public enum SiteType {
	LARGE_BASE("Büyük base", 0xFFFF2E93, true),
	BASE("Base", 0xFFFFAA00, true),
	CAMP("Kamp / küçük base", 0xFFFFD166, true),
	IRON_FARM("Iron farm (olası)", 0xFFE0E0E0, false),
	VILLAGE("Köy", 0xFF9CA3AF, false),
	SPAWNER("Spawner", 0xFFFF3B3B, false),
	REDSTONE("Redstone makinesi", 0xFFFF6A00, false),
	CROP_FARM("Tarla", 0xFF4CD964, false),
	/** Yer altında çok sayıda doğal olmayan ışık: aydınlatılmış maden tüneli ya da gizlenmiş bir base'in çevresi. */
	LIT_AREA("Işıklı yer altı", 0xFFFFE066, false),
	/** Sadece büyüme izi: yakınında base görünmüyor ama chunk uzun süre yüklü kalmış (AFK noktası, yer altı base'i). */
	LOADED_AREA("Uzun süre yüklü alan", 0xFF22D3EE, false),
	/**
	 * Tekil iz: tek başına bir ender sandığı, tabela, tezgah ya da bir iki sandık. Eskiden "kamp" sayılıyordu ama
	 * DonutSMP'de çoğu RTP noktasında bırakılmış ender sandığı (kayıtlardaki kampların yarısı): base aramayı boğan gürültü.
	 * Varsayılan olarak bildirilmez ve haritada gizlidir; hafızaya yine yazılır ki büyüyüp base olursa aynı kayıt güncellensin.
	 */
	STRAY("Tekil iz", 0xFF8A8F98, false);

	private static final int LARGE_BASE_SCORE = 60;
	private static final int BASE_SCORE = 20;
	private static final int CAMP_SCORE = 8;
	private static final int MIN_VILLAGERS_FOR_IRON_FARM = 3;
	private static final int MIN_REDSTONE_FOR_MACHINE = 6;
	private static final int MIN_HOPPERS_FOR_MACHINE = 8;
	private static final int MIN_CROPS_FOR_FARM = 24;
	/** Birkaç meşale geçip giden birinin izi olabilir; bu kadarı bir yerin bilerek aydınlatıldığını gösterir. */
	private static final int MIN_LIGHTS_FOR_AREA = 8;

	private final String label;
	private final int color;
	private final boolean playerBase;

	SiteType(String label, int color, boolean playerBase) {
		this.label = label;
		this.color = color;
		this.playerBase = playerBase;
	}

	public String label() {
		return Lang.t(label);
	}

	public int color() {
		return color;
	}

	/** Puanla derecelendirilen oyuncu yerleşimi mi (kamp / base / büyük base)? */
	public boolean isPlayerBase() {
		return playerBase;
	}

	/**
	 * Verilen puanın karşılık geldiği yerleşim kademesi; kamp eşiğinin altındaysa null.
	 * Sadece puana bakar: classify'ın aksine "orada yaşanıyor mu" sorusunu sormaz.
	 */
	public static @Nullable SiteType tier(int score) {
		if (score >= LARGE_BASE_SCORE) {
			return LARGE_BASE;
		}
		if (score >= BASE_SCORE) {
			return BASE;
		}
		return score >= CAMP_SCORE ? CAMP : null;
	}

	/** @param counts BlockCategory.ordinal() ile indekslenen blok sayıları */
	public static int score(int[] counts) {
		double total = 0.0;
		for (BlockCategory category : BlockCategory.values()) {
			total += category.score(counts[category.ordinal()]);
		}
		return (int) Math.round(total);
	}

	/**
	 * @param counts    BlockCategory.ordinal() ile indekslenen blok sayıları
	 * @param villagers kümedeki köylü sayısı
	 * @param score     score(counts) sonucu
	 * @return en olası yapı tipi; küme dikkate değer değilse null
	 */
	public static @Nullable SiteType classify(int[] counts, int villagers, int score) {
		int hoppers = counts[BlockCategory.HOPPER.ordinal()];
		// Sadece oyuncuların koyabildiği bloklar: bunlardan biri varsa yapı doğal olamaz
		boolean playerOnly = counts[BlockCategory.SHULKER.ordinal()] > 0 || counts[BlockCategory.ENDER_CHEST.ordinal()] > 0
				|| counts[BlockCategory.VALUABLE.ordinal()] > 0 || counts[BlockCategory.PORTAL.ordinal()] > 0
				|| counts[BlockCategory.PLAYER_SPAWNER.ordinal()] > 0 || counts[BlockCategory.HIDDEN_LIGHT.ordinal()] > 0;

		// Iron farm'ın blok imzası yok; ayırt edici olan köylülerin hopper'lı bir toplama sisteminin yanında durması
		if (villagers >= MIN_VILLAGERS_FOR_IRON_FARM && hoppers > 0) {
			return IRON_FARM;
		}
		// Köyde yatak, sandık, tezgah boldur ve puanı base kadar yüksek çıkar; çan onu ele verir
		if (counts[BlockCategory.BELL.ordinal()] > 0 && !playerOnly) {
			return VILLAGE;
		}
		// Depo, yatak ya da oyuncuya özgü blok yoksa orada yaşanmıyordur: salt redstone/hopper yığını base değil makinedir
		boolean livedIn = playerOnly || counts[BlockCategory.STORAGE.ordinal()] > 0 || counts[BlockCategory.BED.ordinal()] > 0;
		if (livedIn && score >= CAMP_SCORE && isStray(counts, score)) {
			return STRAY;
		}
		if (livedIn && score >= LARGE_BASE_SCORE) {
			return LARGE_BASE;
		}
		if (livedIn && score >= BASE_SCORE) {
			return BASE;
		}
		if (livedIn && score >= CAMP_SCORE) {
			return CAMP;
		}
		if (counts[BlockCategory.SPAWNER.ordinal()] > 0) {
			return SPAWNER;
		}
		if (counts[BlockCategory.REDSTONE.ordinal()] >= MIN_REDSTONE_FOR_MACHINE || hoppers >= MIN_HOPPERS_FOR_MACHINE) {
			return REDSTONE;
		}
		if (counts[BlockCategory.CROP.ordinal()] >= MIN_CROPS_FOR_FARM) {
			return CROP_FARM;
		}
		if (counts[BlockCategory.LIGHT.ordinal()] >= MIN_LIGHTS_FOR_AREA) {
			return LIT_AREA;
		}
		// Büyüme izi sayısı ayrıca eşiklenmez: chunk iz sayılmak için zaten istatistik eşiğini geçmiş olmalı (ChunkScanner),
		// yani tek bir izli chunk bile kendi başına sinyaldir
		if (growthCount(counts) > 0) {
			return LOADED_AREA;
		}
		return null;
	}

	/** Tekil izde en fazla bu kadar sandık olabilir; daha çoğu biri buraya eşya bırakmış demektir. */
	private static final int MAX_STRAY_STORAGE = 2;
	/** Tekil izde sayılmayan, tek başına bile "burada biri yaşıyor / çalışıyor" diyen gruplar. */
	private static final BlockCategory[] STRONG = {BlockCategory.SHULKER, BlockCategory.VALUABLE, BlockCategory.PLAYER_SPAWNER,
			BlockCategory.HIDDEN_LIGHT, BlockCategory.PORTAL, BlockCategory.BED, BlockCategory.HOPPER, BlockCategory.REDSTONE};
	/** Tekil iz olabilen gruplar (özet metninden eski kayıtları ayırmak için, bkz. isStraySummary). */
	private static final BlockCategory[] WEAK = {BlockCategory.ENDER_CHEST, BlockCategory.SIGN, BlockCategory.CRAFTING_TABLE,
			BlockCategory.UTILITY, BlockCategory.STORAGE, BlockCategory.CROP, BlockCategory.LIGHT, BlockCategory.KELP_GROWTH,
			BlockCategory.AMETHYST_GROWTH, BlockCategory.VINE_GROWTH, BlockCategory.SPAWNER, BlockCategory.BELL};

	/**
	 * Kamp kademesinde ve içinde güçlü işaret (shulker, yatak, hopper...) olmayan, en fazla iki sandıklı küme: tek
	 * ender sandığı, tabela, tezgah. Base kademesine ulaşan küme (ör. yan yana 3 ender sandığı) tekil sayılmaz.
	 */
	public static boolean isStray(int[] counts, int score) {
		if (score >= BASE_SCORE || counts[BlockCategory.STORAGE.ordinal()] > MAX_STRAY_STORAGE) {
			return false;
		}
		for (BlockCategory category : STRONG) {
			if (counts[category.ordinal()] > 0) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Eski bir kamp kaydı tekil iz mi? Eski kayıtlarda blok sayıları yok, yalnızca "3 ender sandığı, 1 tabela" gibi
	 * özet var; özet o anki dilde yazıldığı için hem Türkçe hem çevrilmiş adlar tanınır. Tanınmayan bir ad varsa
	 * (dil değişmiş, yeni grup) kayıt olduğu gibi kalır.
	 */
	public static boolean isStraySummary(String summary) {
		int[] counts = new int[BlockCategory.values().length];
		for (String part : summary.split(",\\s*")) {
			String text = part.trim();
			int space = text.indexOf(' ');
			if (space <= 0) {
				return false;
			}
			int count;
			try {
				count = Integer.parseInt(text.substring(0, space));
			} catch (NumberFormatException e) {
				return false;
			}
			String name = text.substring(space + 1);
			BlockCategory matched = null;
			for (BlockCategory category : BlockCategory.values()) {
				if (name.equals(category.rawLabel()) || name.equals(category.label())) {
					matched = category;
					break;
				}
			}
			if (matched == null) {
				return false;
			}
			boolean weak = false;
			for (BlockCategory category : WEAK) {
				weak |= category == matched;
			}
			if (!weak) {
				return false;
			}
			counts[matched.ordinal()] += count;
		}
		return isStray(counts, score(counts));
	}

	/** Kümedeki büyüme izi bloklarının toplamı (kelp + ametist + sarmaşık). */
	public static int growthCount(int[] counts) {
		int total = 0;
		for (BlockCategory category : BlockCategory.values()) {
			if (category.isGrowth()) {
				total += counts[category.ordinal()];
			}
		}
		return total;
	}
}
