package com.emre.basefinder.bastion;

import com.emre.basefinder.config.WorldFiles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Bastion Bulucu'nun kalıcı hafızası, dünya başına config/basefinder/bastions/ altında. Bir bastion ilk kez
 * görülünce kaydedilir; sonra tekrar yüklendiğinde "eski" (daha önce bulunmuş) olduğu bilinir.
 *
 * Satır biçimi: "x y z ilkGörülme sonGörülme enÇokSandık" (zamanlar epoch milisaniye).
 */
public final class BastionMemory {
	public record Entry(int x, int y, int z, long firstSeen, long lastSeen, int maxChests) {
	}

	private static final String FOLDER = "bastions";
	/** Merkezi bu kadar yakın (yatay) iki bastion aynıdır: chunk'lar yüklendikçe küme merkezi kayar. */
	public static final int SAME_BASTION_DISTANCE = 96;
	private static final long SAVE_INTERVAL_MILLIS = 10_000L;
	private static final int FIELDS = 6;

	private final List<Entry> entries = new ArrayList<>();
	private @Nullable Path file;
	private boolean dirty;
	private long lastSave;

	public void open(Minecraft mc, ClientLevel level) {
		Path next = WorldFiles.resolve(FOLDER, mc, level);
		if (next.equals(file)) {
			return;
		}
		save();
		file = next;
		entries.clear();
		entries.addAll(read(next));
	}

	public void close() {
		save();
		file = null;
		entries.clear();
	}

	public boolean isOpen() {
		return file != null;
	}

	public List<Entry> entries() {
		return entries;
	}

	/** Bu merkeze yakın kayıt; yoksa null. */
	public @Nullable Entry find(int x, int z) {
		int index = indexOf(x, z);
		return index < 0 ? null : entries.get(index);
	}

	/**
	 * Bastionu kaydeder ya da kaydını günceller (son görülme, en çok sandık). Kayıt öncekinden varsa onu, yoksa
	 * null döner: null "yeni bastion" demektir.
	 */
	public @Nullable Entry remember(int x, int y, int z, int chests) {
		long now = System.currentTimeMillis();
		int index = indexOf(x, z);
		if (index < 0) {
			entries.add(new Entry(x, y, z, now, now, chests));
			dirty = true;
			return null;
		}
		Entry old = entries.get(index);
		boolean moreChests = chests > old.maxChests();
		entries.set(index, new Entry(old.x(), old.y(), old.z(), old.firstSeen(), now, Math.max(chests, old.maxChests())));
		dirty |= moreChests || now - old.lastSeen() > SAVE_INTERVAL_MILLIS;
		return old;
	}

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
			lines.add(entry.x() + " " + entry.y() + " " + entry.z() + " " + entry.firstSeen() + " " + entry.lastSeen() + " " + entry.maxChests());
		}
		WorldFiles.writeLines(file, lines);
		dirty = false;
		lastSave = System.currentTimeMillis();
	}

	private int indexOf(int x, int z) {
		long limit = (long) SAME_BASTION_DISTANCE * SAME_BASTION_DISTANCE;
		int best = -1;
		long bestDistance = Long.MAX_VALUE;
		for (int i = 0; i < entries.size(); i++) {
			Entry entry = entries.get(i);
			long dx = entry.x() - x;
			long dz = entry.z() - z;
			long distance = dx * dx + dz * dz;
			if (distance <= limit && distance < bestDistance) {
				bestDistance = distance;
				best = i;
			}
		}
		return best;
	}

	private static List<Entry> read(Path file) {
		List<Entry> read = new ArrayList<>();
		for (String line : WorldFiles.readLines(file)) {
			String[] parts = line.trim().split("\\s+");
			if (parts.length < FIELDS) {
				continue;
			}
			try {
				read.add(new Entry(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
						Long.parseLong(parts[3]), Long.parseLong(parts[4]), Integer.parseInt(parts[5])));
			} catch (NumberFormatException ignored) {
				// Bozuk satır: atla
			}
		}
		return read;
	}
}
