package com.emre.basefinder.scan;

import com.emre.basefinder.i18n.Lang;
/**
 * Base Finder'ın ilgilendiği blok grupları: sayım, özet ve base tespiti bu gruplar üzerinden yapılır.
 * Kutu rengi gruba değil bloğa göre seçilir (bkz. BlockClassifier).
 *
 * marked = true olanlar ESP kutusuyla işaretlenir; diğerleri (ekin, yatak, tabela...) çok sayıda ya da
 * tek başına anlamsız olduğu için sadece sayılır ve base puanına katkı yapar.
 *
 * Puanlama: her blok "burada bir oyuncu yaşıyor" ihtimalini weight kadar artırır. Doğada hiç oluşmayan bloklar
 * (shulker, beacon) yüksek, doğal yapılarda da bulunanlar (sandık, yatak) düşük ağırlıklıdır. Bir grubun toplam
 * katkısı maxScore ile sınırlanır ki tek tip blok (ör. 500 hopper'lı bir farm) tek başına "dev base" üretmesin.
 */
public enum BlockCategory {
	STORAGE("depo", true, 2.0, 60.0),
	/** Ayrı kategori: Base Finder ayarlarından kapatılabilir (her oyuncu yanında taşıdığı için çok yanıltıcı olabiliyor). */
	ENDER_CHEST("ender sandığı", true, 8.0, 24.0),
	SHULKER("shulker", true, 12.0, 120.0),
	SPAWNER("spawner", true, 0.0, 0.0),
	HOPPER("hopper", true, 1.0, 15.0),
	REDSTONE("redstone", true, 1.0, 15.0),
	/** Beacon, büyü masası, conduit, lodestone: sadece oyuncuların koyduğu pahalı bloklar. */
	VALUABLE("değerli blok", true, 10.0, 50.0),
	/** Aktif Nether portalı. Yıkık portallar aktif değildir, yani portal bloğu her zaman oyuncu işaretidir. */
	PORTAL("portal", true, 1.0, 6.0),
	BED("yatak", false, 3.0, 15.0),
	/** Ayrı kategori: kutuyla işaretlenir ve Base Finder ayarlarından kapatılabilir. */
	CRAFTING_TABLE("çalışma masası", true, 1.5, 6.0),
	/** Fırınlar, örs, demirci masası, iksir standı vb. */
	UTILITY("fırın/örs", false, 1.5, 15.0),
	/** Tabela ve sancak. */
	SIGN("tabela", false, 2.0, 12.0),
	/** Köy işareti: puana katkısı yok, köyleri base'lerden ayırmak için sayılır. */
	BELL("çan", false, 0.0, 0.0),
	CROP("ekin", false, 0.05, 3.0),
	/**
	 * Büyüme izleri: sadece chunk uzun süre bir oyuncunun yakınında yüklü kalınca oluşur (bkz. ChunkScanner).
	 * Tek başına base değildir ama "burada biri uzun süre durdu" der; puana sınırlı katkı yapar.
	 */
	KELP_GROWTH("tam büyümüş kelp", false, 0.25, 10.0),
	AMETHYST_GROWTH("tam büyümüş ametist", false, 0.5, 15.0),
	/** Nether'daki ağlayan / kıvrımlı sarmaşık uçları: doğada 17-25 yaşında üretilir, uzun süre yüklü kalınca 25'e dayanır. */
	VINE_GROWTH("tam büyümüş sarmaşık", false, 0.25, 10.0),
	/**
	 * Oyuncunun koyduğu spawner (bkz. ChunkScanner.resolveSpawners): doğada o boyutta çıkmayan bir mob, yan yana birden
	 * fazla spawner ya da çevresinde zindan / maden / kale izi olmayan spawner. Doğal olanlar SPAWNER'da kalır.
	 */
	PLAYER_SPAWNER("oyuncu spawner'ı", true, 10.0, 100.0),
	/** Doğal olmayan ışık kaynağı (meşale, fener, ışık taşı...): biri buraya gelip aydınlatmış. Yalnızca yer altında aranır. */
	LIGHT("ışık kaynağı", true, 0.5, 10.0),
	/**
	 * Gizli ışık kaynağı: sunucunun gönderdiği ışık verisi parlak ama yerinde ışık geçirmeyen sıradan bir blok (taş)
	 * görünüyor. Sunucu oradaki asıl bloğu gizlemiş demektir; ışık verisi gizlenmediği için ele verir.
	 */
	HIDDEN_LIGHT("gizli ışık kaynağı", true, 4.0, 40.0);

	private final String label;
	private final boolean marked;
	private final double weight;
	private final double maxScore;

	BlockCategory(String label, boolean marked, double weight, double maxScore) {
		this.label = label;
		this.marked = marked;
		this.weight = weight;
		this.maxScore = maxScore;
	}

	public String label() {
		return Lang.t(label);
	}

	/** "3 shulker" gibi; İngilizcede ad sayıya göre tekil ya da çoğul olur. */
	public String count(int count) {
		return count + " " + Lang.form(count, label);
	}

	/** Çevrilmemiş (Türkçe) ad: kayıt dosyalarındaki eski özetleri tanımak için. */
	public String rawLabel() {
		return label;
	}

	/** Büyüme izi mi (bkz. ChunkScanner)? Bunlar base değil, "burada biri uzun süre durdu" sinyalidir. */
	public boolean isGrowth() {
		return this == KELP_GROWTH || this == AMETHYST_GROWTH || this == VINE_GROWTH;
	}

	public boolean marked() {
		return marked;
	}

	/** Bu gruptan count adet bloğun base puanına katkısı. */
	public double score(int count) {
		return Math.min(maxScore, count * weight);
	}
}
