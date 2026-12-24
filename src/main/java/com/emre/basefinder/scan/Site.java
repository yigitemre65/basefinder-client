package com.emre.basefinder.scan;

import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Bulunan bir base/farm: birbirine komşu chunk'lardaki bulguların birleşimi.
 *
 * @param score   oyuncu yerleşimi puanı (bkz. SiteType.score); kamp / base / büyük base ayrımı buna göre yapılır
 * @param center  ilgili blokların ağırlık merkezi (waypoint'in konumu)
 * @param bounds  ilgili blokların tamamını saran kutu (Base ESP çerçevesi)
 * @param summary "12 depo, 3 shulker" gibi içerik özeti
 * @param chunks  base'in yayıldığı chunk'lar (ChunkPos.pack)
 * @param reasons puanın hangi bloklardan geldiği, en çok katkı yapandan aza doğru ("neden işaretlendi")
 */
public record Site(SiteType type, int score, Vec3 center, AABB bounds, String summary, LongList chunks, List<Reason> reasons) {
	/**
	 * @param text   "12 depo" gibi: kaç blok ve hangi tür
	 * @param points bu blokların puana katkısı (yuvarlanmış; katkısı olmayan işaretlerde 0)
	 */
	public record Reason(String text, int points) {
	}
}
