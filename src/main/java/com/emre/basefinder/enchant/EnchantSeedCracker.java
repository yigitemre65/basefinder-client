package com.emre.basefinder.enchant;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.IdMap;
import net.minecraft.core.Registry;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Büyü masasının tohumunu çözüp her satırın büyülerinin TAMAMINI önceden hesaplar.
 *
 * Masa ekranında yalnızca satır başına tek ipucu görünür. Sunucu ise oyuncunun büyü tohumunu (32 bit) menü verisiyle
 * istemciye yollar; veri paketi değeri 16 bite kırptığı için istemciye tohumun yalnızca alt yarısı ulaşır. Kalan 65.536
 * ihtimalin her biri için oyunun kendi hesabı (EnchantmentMenu.slotsChanged) tekrarlanır: üç satırın maliyeti ve
 * ipuçları ekrandakiyle tutan tohum gerçek tohumdur. Sonra satırın büyüleri, sunucunun tıklamada kullandığı
 * hesapla (EnchantmentMenu.getEnchantmentList) birebir üretilir.
 *
 * Tohum yalnızca bir büyüleme yapılınca değişir; çözülen tohum o zamana kadar masaya konan her eşya için geçerlidir.
 * Hesaplar oyunun kendi sınıflarıyla yapılır; büyü havuzu ve sırası sunucunun gönderdiği kayıttan gelir.
 * Tek bir masa ekranı için ana thread'de kullanılır (içindeki rastgele sayı üreticisi paylaşılır).
 */
public final class EnchantSeedCracker {
	public static final int UNKNOWN_SHELVES = -1;
	private static final int LOW_MASK = 0xFFFF;
	private static final int HIGH_VALUES = 1 << 16;
	private static final int ROWS = EnchantPlanner.ROWS;

	/** Ekranda görülenler: satır başına maliyet, ipucu büyüsünün kayıt numarası ve seviyesi (-1 = yok). */
	public record Observation(int[] costs, int[] clueIds, int[] clueLevels) {
		/** Karşılaştırma anahtarı: kayıt dizileri equals ile içerik karşılaştırmaz. */
		public String key() {
			StringBuilder key = new StringBuilder();
			for (int row = 0; row < ROWS; row++) {
				key.append(costs[row]).append('/').append(clueIds[row]).append('/').append(clueLevels[row]).append(';');
			}
			return key.toString();
		}

		/** Açık her satırın ipucu gelmiş mi? Veri paketleri tek tek geldiğinden yarım görüntüyle çözüm aranmaz. */
		public boolean complete() {
			boolean anyOpen = false;
			for (int row = 0; row < ROWS; row++) {
				if (costs[row] > 0) {
					anyOpen = true;
					if (clueIds[row] < 0) {
						return false;
					}
				}
			}
			return anyOpen;
		}
	}

	/** Çözülen tohum ve (bilinmiyorsa birlikte bulunan) raf sayısı. */
	public record Solution(int seed, int shelves) {
	}

	private final List<Holder<Enchantment>> pool;
	private final IdMap<Holder<Enchantment>> ids;
	private final RandomSource random = RandomSource.create(0L);

	public EnchantSeedCracker(Registry<Enchantment> registry) {
		this.pool = registry.get(EnchantmentTags.IN_ENCHANTING_TABLE)
				.map(HolderSet.Named::stream)
				.map(stream -> stream.toList())
				.orElse(List.of());
		this.ids = registry.asHolderIdMap();
	}

	/**
	 * Ekrandakiyle tutan tohumları arar.
	 *
	 * @param lowBits istemciye gelen tohum değeri (alt 16 bit)
	 * @param shelves masanın raf sayısı; bilinmiyorsa {@link #UNKNOWN_SHELVES} (0-15 hepsi denenir)
	 * @param limit   bu kadar çözüm bulununca durulur
	 */
	public List<Solution> crack(int lowBits, ItemStack item, int shelves, Observation observation, int limit) {
		List<Solution> found = new ArrayList<>();
		if (pool.isEmpty()) {
			return found;
		}
		int low = lowBits & LOW_MASK;
		int fromShelves = shelves < 0 ? 0 : Math.min(shelves, EnchantPlanner.MAX_SHELVES);
		int toShelves = shelves < 0 ? EnchantPlanner.MAX_SHELVES : fromShelves;
		for (int shelf = fromShelves; shelf <= toShelves; shelf++) {
			for (int high = 0; high < HIGH_VALUES; high++) {
				int seed = (high << 16) | low;
				// Önce ucuz maliyet karşılaştırması; ipucu hesabı yalnızca maliyeti tutan birkaç tohum için yapılır
				if (costsMatch(seed, item, shelf, observation.costs()) && cluesMatch(seed, item, observation)) {
					found.add(new Solution(seed, shelf));
					if (found.size() >= limit) {
						return found;
					}
				}
			}
		}
		return found;
	}

	/** Daha önce çözülen tohum bu eşyanın ekrandaki maliyet ve ipuçlarını da veriyor mu? */
	public boolean matches(Solution solution, ItemStack item, Observation observation) {
		return costsMatch(solution.seed(), item, solution.shelves(), observation.costs())
				&& cluesMatch(solution.seed(), item, observation);
	}

	/** Satıra tıklanınca eşyaya gelecek büyüler: kısa kayıt adı ("efficiency") → seviye, oyunun seçtiği sırayla. */
	public Map<String, Integer> predict(int seed, ItemStack item, int row, int cost) {
		Map<String, Integer> result = new LinkedHashMap<>();
		for (EnchantmentInstance instance : enchantments(seed, item, row, cost)) {
			result.put(EnchantTargets.path(instance.enchantment().getRegisteredName()), instance.level());
		}
		return result;
	}

	private boolean costsMatch(int seed, ItemStack item, int shelves, int[] observed) {
		random.setSeed(seed);
		for (int row = 0; row < ROWS; row++) {
			int cost = EnchantmentHelper.getEnchantmentCost(random, row, shelves, item);
			if (cost < row + 1) {
				cost = 0;
			}
			if (cost != observed[row]) {
				return false;
			}
		}
		return true;
	}

	private boolean cluesMatch(int seed, ItemStack item, Observation observation) {
		for (int row = 0; row < ROWS; row++) {
			int cost = observation.costs()[row];
			int clueId = -1;
			int clueLevel = -1;
			if (cost > 0) {
				List<EnchantmentInstance> list = enchantments(seed, item, row, cost);
				if (!list.isEmpty()) {
					// Oyun ipucunu, listeyi ürettiği rastgele sayı dizisinin devamıyla seçer
					EnchantmentInstance clue = list.get(random.nextInt(list.size()));
					clueId = ids.getId(clue.enchantment());
					clueLevel = clue.level();
				}
			}
			if (clueId != observation.clueIds()[row] || clueLevel != observation.clueLevels()[row]) {
				return false;
			}
		}
		return true;
	}

	/** EnchantmentMenu.getEnchantmentList'in aynısı: kitaplarda büyülerden biri rastgele düşürülür. */
	private List<EnchantmentInstance> enchantments(int seed, ItemStack item, int row, int cost) {
		random.setSeed(seed + row);
		List<EnchantmentInstance> list = EnchantmentHelper.selectEnchantment(random, item, cost, pool.stream());
		if (item.is(Items.BOOK) && list.size() > 1) {
			list.remove(random.nextInt(list.size()));
		}
		return list;
	}
}
