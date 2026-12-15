package com.emre.basefinder.enchant;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Büyü masasının üç satırından hangisine tıklanacağına karar veren saf hesaplar (oyuna dokunmaz, test edilebilir).
 *
 * Masa her satır için yalnızca bir "ipucu" gösterir: çıkacak büyülerden biri ve seviyesi. Gerçek sonuçta ipucuna ek
 * büyüler de gelebilir, ama ipucundaki büyü kesin gelir. Tohum çözüldüyse ({@link EnchantSeedCracker}) satırın bütün
 * sonucu {@link Offer#result()} içindedir ve karşılaştırma onunla, çözülmediyse ipucuyla yapılır.
 */
public final class EnchantPlanner {
	public static final int NONE = -1;
	/** Masa satırı sayısı; satır i, i+1 lapis ve i+1 XP seviyesi harcar. */
	public static final int ROWS = 3;
	/** Oyunun hesabında raf sayısı 15'te kesilir. */
	public static final int MAX_SHELVES = 15;

	/**
	 * @param row       0, 1 ya da 2
	 * @param cost      satırın gerektirdiği XP seviyesi (0 = satır kapalı)
	 * @param clue      ipucu büyüsünün kayıt adı ("minecraft:efficiency"); bilinmiyorsa boş
	 * @param clueLevel ipucu büyüsünün seviyesi
	 * @param result    tohum çözüldüyse satırın büyülerinin tamamı (kısa ad → seviye); çözülmediyse null
	 */
	public record Offer(int row, int cost, String clue, int clueLevel, @Nullable Map<String, Integer> result) {
		public Offer(int row, int cost, String clue, int clueLevel) {
			this(row, cost, clue, clueLevel, null);
		}

		public boolean open() {
			return cost > 0;
		}

		/** Bu satıra tıklayınca harcanan lapis ve XP seviyesi. */
		public int spend() {
			return row + 1;
		}
	}

	/**
	 * @param levels     oyuncunun XP seviyesi
	 * @param lapis      masadaki lapis sayısı
	 * @param keepLevels harcamadan sonra en az kalması istenen seviye
	 * @param infinite   yaratıcı mod: bedel ödenmez
	 */
	public record Budget(int levels, int lapis, int keepLevels, boolean infinite) {
		public boolean canAfford(Offer offer) {
			if (!offer.open()) {
				return false;
			}
			if (infinite) {
				return true;
			}
			int spend = offer.spend();
			return lapis >= spend && levels >= offer.cost() && levels >= spend && levels - spend >= keepLevels;
		}
	}

	private EnchantPlanner() {
	}

	/**
	 * Hedefe uyan en yüksek satır; bedeli ödenebilir mi ona bakılmaz (ödenemiyorsa yenilemek boşa harcama olur,
	 * çağıran durur).
	 *
	 * @param minCost bu seviyenin altındaki satırlar hedefe uysa da alınmaz
	 */
	public static int bestMatch(List<Offer> offers, EnchantTargets targets, int minCost) {
		for (int i = offers.size() - 1; i >= 0; i--) {
			Offer offer = offers.get(i);
			if (offer.open() && offer.cost() >= minCost && offersTarget(offer, targets)) {
				return offer.row();
			}
		}
		return NONE;
	}

	/**
	 * Satırdan hedef listesinden bir büyü çıkacak mı? Tohum çözüldüyse satırın bütün büyülerine, çözülmediyse yalnızca
	 * ipucuna bakılır.
	 */
	public static boolean offersTarget(Offer offer, EnchantTargets targets) {
		if (offer.result() != null) {
			for (Map.Entry<String, Integer> entry : offer.result().entrySet()) {
				if (targets.accepts(entry.getKey(), entry.getValue())) {
					return true;
				}
			}
			return false;
		}
		return !offer.clue().isEmpty() && targets.accepts(offer.clue(), offer.clueLevel());
	}

	/**
	 * Sonucu setin bütün büyülerini içeren en ucuz satır (tohum çözülmemiş satırlar sayılmaz). Bedeli ödenebilir mi
	 * ona bakılmaz.
	 */
	public static int cheapestComplete(List<Offer> offers, EnchantTargets set) {
		int best = NONE;
		int bestCost = Integer.MAX_VALUE;
		for (Offer offer : offers) {
			if (offer.open() && offer.result() != null && set.satisfiedBy(offer.result()) && offer.cost() < bestCost) {
				best = offer.row();
				bestCost = offer.cost();
			}
		}
		return best;
	}

	/** Açık her satırın tam sonucu biliniyor mu (tohum çözüldü mü)? */
	public static boolean resultsKnown(List<Offer> offers) {
		boolean anyOpen = false;
		for (Offer offer : offers) {
			if (offer.open()) {
				anyOpen = true;
				if (offer.result() == null) {
					return false;
				}
			}
		}
		return anyOpen;
	}

	/** Bedeli ödenebilen ve en az minCost isteyen en yüksek satır. */
	public static int highestAffordable(List<Offer> offers, Budget budget, int minCost) {
		for (int i = offers.size() - 1; i >= 0; i--) {
			Offer offer = offers.get(i);
			if (offer.cost() >= minCost && budget.canAfford(offer)) {
				return offer.row();
			}
		}
		return NONE;
	}

	/** Yenileme için: bedeli ödenebilen en ucuz satır (en az lapis ve XP harcar). */
	public static int cheapestAffordable(List<Offer> offers, Budget budget) {
		int best = NONE;
		int bestCost = Integer.MAX_VALUE;
		for (Offer offer : offers) {
			if (budget.canAfford(offer) && offer.cost() < bestCost) {
				best = offer.row();
				bestCost = offer.cost();
			}
		}
		return best;
	}

	public static boolean anyOpen(List<Offer> offers) {
		for (Offer offer : offers) {
			if (offer.open()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Bu kadar rafla en alt satırın ulaşabileceği en yüksek seviye: oyun 1-8 arası zarın üstüne raf/2 ve 0..raf arası
	 * bir zar ekler, sonucu raf*2'nin altına düşürmez. 15 rafta 30 eder.
	 */
	public static int maxCost(int shelves) {
		int capped = Math.max(0, Math.min(MAX_SHELVES, shelves));
		return Math.max(8 + (capped >> 1) + capped, capped * 2);
	}
}
