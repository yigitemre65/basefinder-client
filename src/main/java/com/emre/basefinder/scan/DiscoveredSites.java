package com.emre.basefinder.scan;

import com.emre.basefinder.scan.ChunkScanResult.ChunkFinding;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * Bu oturumda bulunanların hafızası ve chunk bulgularını base'lere çeviren yer.
 *
 * Bir base çoğu zaman chunk sınırına denk gelir; chunk'ları tek tek değerlendirmek onu ya ikiye böler
 * ya da (her yarı eşiğin altında kaldığı için) hiç görmez. Bu yüzden komşu chunk'lardaki (köşeler dahil)
 * bulgular, blokları birbirine yeterince yakınsa bir kümede toplanır; sınıflandırma kümenin toplamına göre yapılır.
 *
 * Chunk görüş mesafesinden çıkınca bulgusu da silinir: ESP, waypoint ve HUD sadece o an yüklü
 * chunk'lardaki yerleri gösterir, uzaklaşınca ekranda asılı kalmaz.
 * Base Finder yazar ve okur.
 */
public class DiscoveredSites implements ChunkTracker.Listener {
	/**
	 * İki komşu chunk'ın bulguları aralarında en fazla bu kadar blok boşluk varsa aynı yapıya aittir.
	 * Sadece chunk komşuluğuna bakmak yetmez: base'in 30 blok ötesindeki alakasız bir tarla da komşu chunk'ta olabilir.
	 */
	private static final double MERGE_DISTANCE = 8.0;

	private final Long2ObjectMap<ChunkFinding> findings = new Long2ObjectOpenHashMap<>();
	private List<Site> sites = List.of();
	/** Bulgular değişti, kümeler bir sonraki okumada yeniden hesaplanmalı. */
	private boolean dirty;

	public DiscoveredSites(ChunkTracker tracker) {
		tracker.addListener(this);
	}

	/** Chunk'ın güncel tarama sonucunu işler; finding == null ise eski kayıt silinir. */
	public void update(long chunkKey, @Nullable ChunkFinding finding) {
		if (finding == null) {
			dirty |= findings.remove(chunkKey) != null;
		} else {
			findings.put(chunkKey, finding);
			dirty = true;
		}
	}

	/**
	 * Tek bir chunk'ın oyuncu yerleşimi puanı (bkz. SiteType.score); chunk'ta ilgili blok yoksa ya da chunk yüklü
	 * değilse 0. Base'ler komşu chunk'ların toplamıdır; bu ham puan, toplamın hangi chunk'lardan geldiğini gösterir.
	 */
	public int chunkScore(long chunkKey) {
		ChunkFinding finding = findings.get(chunkKey);
		return finding == null ? 0 : SiteType.score(finding.counts());
	}

	/** Chunk'ta büyüme izi var mı (uzun süre yüklü kalmış chunk)? Harita bu chunk'ları ayrı renkle gösterir. */
	public boolean chunkHasGrowth(long chunkKey) {
		ChunkFinding finding = findings.get(chunkKey);
		return finding != null && SiteType.growthCount(finding.counts()) > 0;
	}

	public List<Site> sites() {
		rebuildIfDirty();
		return sites;
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		update(chunkKey, null);
	}

	@Override
	public void onLevelChange() {
		findings.clear();
		dirty = true;
	}

	private void rebuildIfDirty() {
		if (!dirty) {
			return;
		}
		dirty = false;

		List<Site> rebuilt = new ArrayList<>();
		LongSet visited = new LongOpenHashSet();
		for (long start : findings.keySet()) {
			if (!visited.add(start)) {
				continue;
			}
			Site site = buildCluster(start, visited);
			if (site != null) {
				rebuilt.add(site);
			}
		}
		sites = rebuilt;
	}

	/** start'tan başlayıp komşudan komşuya yayılarak (flood fill) bir kümeyi toplar ve sınıflandırır. */
	private @Nullable Site buildCluster(long start, LongSet visited) {
		int[] counts = new int[BlockCategory.values().length];
		int villagers = 0;
		long sumX = 0;
		long sumY = 0;
		long sumZ = 0;
		int total = 0;
		AABB bounds = null;
		LongArrayList chunks = new LongArrayList();

		LongArrayList pending = new LongArrayList();
		pending.add(start);
		while (!pending.isEmpty()) {
			long key = pending.removeLong(pending.size() - 1);
			ChunkFinding finding = findings.get(key);
			chunks.add(key);

			for (int i = 0; i < counts.length; i++) {
				counts[i] += finding.counts()[i];
			}
			villagers += finding.villagers();
			sumX += finding.sumX();
			sumY += finding.sumY();
			sumZ += finding.sumZ();
			total += finding.total();
			bounds = bounds == null ? finding.bounds() : bounds.minmax(finding.bounds());

			int chunkX = ChunkPos.getX(key);
			int chunkZ = ChunkPos.getZ(key);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					long neighbor = ChunkPos.pack(chunkX + dx, chunkZ + dz);
					ChunkFinding other = findings.get(neighbor);
					if (other != null && gap(finding.bounds(), other.bounds()) <= MERGE_DISTANCE && visited.add(neighbor)) {
						pending.add(neighbor);
					}
				}
			}
		}

		int score = SiteType.score(counts);
		SiteType type = SiteType.classify(counts, villagers, score);
		if (type == null) {
			return null;
		}
		// +0.5: blok köşesinden blok merkezine
		Vec3 center = new Vec3((double) sumX / total + 0.5, (double) sumY / total + 0.5, (double) sumZ / total + 0.5);
		return new Site(type, score, center, bounds, summarize(counts), chunks, reasons(counts));
	}

	/** İki kutu arasındaki en kısa mesafe; iç içe ya da değiyorlarsa 0. */
	private static double gap(AABB a, AABB b) {
		double dx = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
		double dy = Math.max(0.0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
		double dz = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** Puanın dökümü: her blok türünün katkısı, büyükten küçüğe. Katkısı sıfır olan türler (spawner, çan) sona kalır. */
	private static List<Site.Reason> reasons(int[] counts) {
		List<Site.Reason> reasons = new ArrayList<>();
		for (BlockCategory category : BlockCategory.values()) {
			int count = counts[category.ordinal()];
			if (count > 0) {
				reasons.add(new Site.Reason(count + " " + category.label(), (int) Math.round(category.score(count))));
			}
		}
		reasons.sort((a, b) -> Integer.compare(b.points(), a.points()));
		return List.copyOf(reasons);
	}

	private static String summarize(int[] counts) {
		StringJoiner joiner = new StringJoiner(", ");
		for (BlockCategory category : BlockCategory.values()) {
			int count = counts[category.ordinal()];
			if (count > 0) {
				joiner.add(count + " " + category.label());
			}
		}
		return joiner.toString();
	}
}
