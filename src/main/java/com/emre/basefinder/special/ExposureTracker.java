package com.emre.basefinder.special;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ChunkPos;

/**
 * Oyuncunun kendisinin her chunk'ı bu oturumda kaç saniye simülasyon mesafesinde tuttuğunu sayar. Büyüme izlerini
 * oyuncu da oluşturur (yakında beklerken kamış birkaç dakikada yaşlanır); modül bu süreyle kendi etkisini ayıklar.
 * Önceki oturumlarda orada durduysan bu bilinemez.
 */
public final class ExposureTracker {
	/** Sunucunun bildirdiği simülasyon mesafesine eklenen pay (chunk): tick alan alanın kenarı yaklaşık bilinir. */
	private static final int MARGIN = 1;
	private static final int MAX_DISTANCE = 32;
	/** Çok uzun oturumda harita sınırsız büyümesin; dolunca baştan sayılır. */
	private static final int MAX_ENTRIES = 200_000;

	private final Long2IntMap seconds = new Long2IntOpenHashMap();

	/** Saniyede bir çağrılır. */
	public void tick(ClientLevel level, LocalPlayer player) {
		if (seconds.size() > MAX_ENTRIES) {
			seconds.clear();
		}
		int radius = Math.min(MAX_DISTANCE, level.getServerSimulationDistance() + MARGIN);
		ChunkPos center = player.chunkPosition();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				seconds.mergeInt(ChunkPos.pack(center.x() + dx, center.z() + dz), 1, Integer::sum);
			}
		}
	}

	public int seconds(long chunkKey) {
		return seconds.get(chunkKey);
	}

	public void clear() {
		seconds.clear();
	}
}
