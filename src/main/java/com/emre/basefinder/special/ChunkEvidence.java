package com.emre.basefinder.special;

import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Bir chunk'taki büyüme izlerinin ayrıntısı. Örneği olan her iz için bir sonuç tutulur (izi eşiği geçmese de): modül
 * "şu an iz yok" ile "bu iz hiç bakılmadı" farkını bilir ve oyuncunun kendi etkisiyle bozulan sonuçları eskisiyle değiştirir.
 *
 * @param y izli blokların ortalama yüksekliği; çerçeve bu hizada çizilir
 */
public record ChunkEvidence(long chunkKey, List<SignalResult> signals, int y) {
	/**
	 * @param samples   bakılan örnek (büyüyebilecek durumdaki uç, tomurcuk yüzü, kamış/kaktüs ucu, siğil)
	 * @param hits      iz veren örnek (tam büyümüş ya da yaşlanmış)
	 * @param minutes   chunk'ın yüklü kaldığı tahmini en az süre (dakika)
	 * @param saturated süre üst sınıra dayandı: gerçek süre daha uzun olabilir ("+" ile gösterilir)
	 * @param positions iz veren blokların konumları (en çok {@link SpecialChunkScanner#MAX_POSITIONS})
	 */
	public record SignalResult(GrowthSignal signal, int samples, int hits, int minutes, boolean saturated, boolean trace, LongList positions) {
		/** İz eşiği geçildi ve süre en az minMinutes mi? */
		public boolean passes(int minMinutes) {
			return trace && minutes >= minMinutes;
		}
	}

	public int chunkX() {
		return ChunkPos.getX(chunkKey);
	}

	public int chunkZ() {
		return ChunkPos.getZ(chunkKey);
	}

	public int centerX() {
		return (chunkX() << 4) + 8;
	}

	public int centerZ() {
		return (chunkZ() << 4) + 8;
	}

	public @Nullable SignalResult result(GrowthSignal signal) {
		for (SignalResult result : signals) {
			if (result.signal() == signal) {
				return result;
			}
		}
		return null;
	}
}
