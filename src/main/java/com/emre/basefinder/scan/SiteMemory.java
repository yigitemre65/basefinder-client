package com.emre.basefinder.scan;

import com.emre.basefinder.config.WorldFiles;
import com.emre.basefinder.i18n.Lang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Base Finder'ın bulduğu yerlerin kalıcı hafızası, dünya ve boyut başına config/basefinder/sites/ altında.
 * Chunk görüş mesafesinden çıkınca da, oyun kapanıp açılınca da kaybolmaz; Base Haritası buradan çizilir.
 *
 * Aynı yer chunk'ları yüklendikçe birkaç kez (merkezi biraz kayarak) bulunur; aynı türden ve yakın kayıt varsa yenisi
 * eklenmez, o kayıt güncellenir. Puan en yüksek görüleniyle kalır: base yarım görünürken düşük puan alabilir.
 *
 * Satır biçimi: "TÜR puan x y z ilkGörülme sonGörülme özet" (zamanlar epoch milisaniye, özet satırın geri kalanı).
 */
public final class SiteMemory {
	public record Entry(SiteType type, int score, int x, int y, int z, long firstSeen, long lastSeen, String summary) {
		public Vec3 center() {
			return new Vec3(x + 0.5, y + 0.5, z + 0.5);
		}

		public double horizontalDistanceSq(double px, double pz) {
			double dx = x + 0.5 - px;
			double dz = z + 0.5 - pz;
			return dx * dx + dz * dz;
		}
	}

	private static final String FOLDER = "sites";
	/** Merkezi bu kadar yakın, aynı türden iki kayıt aynı yerdir (merkez chunk'lar yüklendikçe kayar). */
	private static final double SAME_SITE_DISTANCE = 48.0;
	/** Değişiklik bu sıklıkla diske yazılır; her bulguda yazmak gereksiz. */
	private static final long SAVE_INTERVAL_MILLIS = 10_000L;
	private static final int FIELDS_BEFORE_SUMMARY = 7;

	private final List<Entry> entries = new ArrayList<>();
	private @Nullable Path file;
	private boolean dirty;
	private long lastSave;

	/** Bu dünyanın ve boyutun kaydını açar; başka bir kayıt açıksa önce onu yazar. */
	public void open(Minecraft mc, ClientLevel level) {
		Path next = WorldFiles.resolve(FOLDER, mc, level);
		if (next.equals(file)) {
			return;
		}
		save();
		file = next;
		entries.clear();
		entries.addAll(read(next));
		readMarks(next);
		// Eski kayıtlardaki "kamp"ların çoğu tek ender sandığı: tekil ize çevrilir (bir kez; dosyaya da öyle yazılır)
		for (int i = 0; i < entries.size(); i++) {
			Entry entry = entries.get(i);
			if (entry.type() == SiteType.CAMP && SiteType.isStraySummary(entry.summary())) {
				entries.set(i, new Entry(SiteType.STRAY, entry.score(), entry.x(), entry.y(), entry.z(), entry.firstSeen(),
						entry.lastSeen(), entry.summary()));
				dirty = true;
			}
		}
	}

	/** Dünyadan çıkınca: kayıt yazılır ve kapanır. */
	public void close() {
		save();
		saveMarks();
		file = null;
		entries.clear();
		marks.clear();
	}

	/** Açık kaydın dosyası (dünya ve boyut); kapalıysa null. Kapsama haritası aynı adı kullanır. */
	public @Nullable Path file() {
		return file;
	}

	public List<Entry> entries() {
		return entries;
	}

	public boolean isOpen() {
		return file != null;
	}

	/** Hatırlamaya değer mi? Köyler ve doğal spawner'lar oyuncu izi değildir. */
	public static boolean worthRemembering(SiteType type) {
		return type != SiteType.VILLAGE && type != SiteType.SPAWNER;
	}

	/** Bulunan yeri hafızaya ekler ya da aynı yerin kaydını günceller. */
	public void remember(Site site) {
		if (file == null || !worthRemembering(site.type())) {
			return;
		}
		long now = System.currentTimeMillis();
		Vec3 center = site.center();
		int x = (int) Math.floor(center.x);
		int y = (int) Math.floor(center.y);
		int z = (int) Math.floor(center.z);
		for (int i = 0; i < entries.size(); i++) {
			Entry old = entries.get(i);
			if (!sameFamily(old.type(), site.type()) || old.horizontalDistanceSq(center.x, center.z) > SAME_SITE_DISTANCE * SAME_SITE_DISTANCE) {
				continue;
			}
			// En yüksek puanlı görünüş kalır; ama son görülme zamanı her seferinde ilerler
			boolean better = site.score() > old.score();
			Entry updated = better
					? new Entry(site.type(), site.score(), x, y, z, old.firstSeen(), now, site.summary())
					: new Entry(old.type(), old.score(), old.x(), old.y(), old.z(), old.firstSeen(), now, old.summary());
			// Zaman damgası her görülmede değişir; yalnızca içerik değiştiyse hemen kaydetmeye değer
			dirty |= better || now - old.lastSeen() > SAVE_INTERVAL_MILLIS;
			entries.set(i, updated);
			return;
		}
		entries.add(new Entry(site.type(), site.score(), x, y, z, now, now, site.summary()));
		dirty = true;
	}

	public void forget(Entry entry) {
		dirty |= entries.remove(entry);
	}

	public void clear() {
		dirty |= !entries.isEmpty();
		entries.clear();
	}

	/** Değişiklik varsa ve son yazmadan beri yeterince zaman geçtiyse diske yazar. */
	public void saveIfDue() {
		if (dirty && System.currentTimeMillis() - lastSave >= SAVE_INTERVAL_MILLIS) {
			save();
		}
	}

	public void save() {
		if (file == null || !dirty) {
			return;
		}
		List<String> lines = new ArrayList<>(entries.size());
		for (Entry entry : entries) {
			lines.add(entry.type().name() + " " + entry.score() + " " + entry.x() + " " + entry.y() + " " + entry.z() + " "
					+ entry.firstSeen() + " " + entry.lastSeen() + " " + entry.summary());
		}
		WorldFiles.writeLines(file, lines);
		dirty = false;
		lastSave = System.currentTimeMillis();
	}

	private static List<Entry> read(Path file) {
		List<Entry> read = new ArrayList<>();
		for (String line : WorldFiles.readLines(file)) {
			String[] parts = line.trim().split("\\s+", FIELDS_BEFORE_SUMMARY + 1);
			if (parts.length < FIELDS_BEFORE_SUMMARY) {
				continue;
			}
			try {
				read.add(new Entry(SiteType.valueOf(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
						Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), Long.parseLong(parts[5]), Long.parseLong(parts[6]),
						parts.length > FIELDS_BEFORE_SUMMARY ? parts[FIELDS_BEFORE_SUMMARY] : ""));
			} catch (IllegalArgumentException ignored) {
				// Bozuk ya da bilinmeyen türde satır: atla, gerisini oku
			}
		}
		return read;
	}

	/** Oyuncu yerleşimleri (kamp / base / büyük base) aynı ailedir: kamp büyüyüp base olunca yeni kayıt açılmaz. */
	private static boolean sameFamily(SiteType a, SiteType b) {
		return a == b || inBaseFamily(a) && inBaseFamily(b);
	}

	/** Tekil iz de aileye girer: tek ender sandığının yanına sonradan base kurulursa kayıt yükselir, ikinci kayıt açılmaz. */
	private static boolean inBaseFamily(SiteType type) {
		return type.isPlayerBase() || type == SiteType.STRAY;
	}

	// ---- Av durumu: "gidildi / boş / yağmalanmış" ----

	/** Kullanıcının bir yer için verdiği karar; Av listesi ve harita bununla soluklaştırır ya da gizler. */
	public enum Status {
		NONE("", 0),
		VISITED("Gidildi", 0xFF60A5FA),
		EMPTY("Boş", 0xFF9CA3AF),
		RAIDED("Yağmalanmış", 0xFFEF4444);

		private final String label;
		private final int color;

		Status(String label, int color) {
			this.label = label;
			this.color = color;
		}

		public String label() {
			return Lang.t(label);
		}

		public int color() {
			return color;
		}
	}

	private record Mark(int x, int z, Status status) {
	}

	/** Durum kaydı bir yere bu kadar yakınsa ona aittir (yer güncellenince merkezi kayabilir). */
	private static final double STATUS_DISTANCE = 64.0;
	private static final String STATUS_SUFFIX = ".durum";
	private final List<Mark> marks = new ArrayList<>();
	private boolean marksDirty;

	public Status status(Entry entry) {
		return statusAt(entry.x(), entry.z());
	}

	public Status statusAt(int x, int z) {
		Mark best = null;
		double bestDistance = STATUS_DISTANCE * STATUS_DISTANCE;
		for (Mark mark : marks) {
			double dx = mark.x() - x;
			double dz = mark.z() - z;
			double distance = dx * dx + dz * dz;
			if (distance <= bestDistance) {
				bestDistance = distance;
				best = mark;
			}
		}
		return best == null ? Status.NONE : best.status();
	}

	/** Yerin durumunu değiştirir (NONE kaldırır) ve hemen diske yazar: tek tuşluk bir karar kaybolmasın. */
	public void setStatus(Entry entry, Status status) {
		marks.removeIf(mark -> {
			double dx = mark.x() - entry.x();
			double dz = mark.z() - entry.z();
			return dx * dx + dz * dz <= STATUS_DISTANCE * STATUS_DISTANCE;
		});
		if (status != Status.NONE) {
			marks.add(new Mark(entry.x(), entry.z(), status));
		}
		marksDirty = true;
		saveMarks();
	}

	private void readMarks(Path siteFile) {
		marks.clear();
		marksDirty = false;
		for (String line : WorldFiles.readLines(WorldFiles.sibling(siteFile, STATUS_SUFFIX))) {
			String[] parts = line.trim().split("\\s+");
			if (parts.length < 3) {
				continue;
			}
			try {
				marks.add(new Mark(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Status.valueOf(parts[2])));
			} catch (IllegalArgumentException ignored) {
				// Bozuk satır: atla
			}
		}
	}

	private void saveMarks() {
		if (file == null || !marksDirty) {
			return;
		}
		List<String> lines = new ArrayList<>(marks.size());
		for (Mark mark : marks) {
			lines.add(mark.x() + " " + mark.z() + " " + mark.status().name());
		}
		WorldFiles.writeLines(WorldFiles.sibling(file, STATUS_SUFFIX), lines);
		marksDirty = false;
	}
}
