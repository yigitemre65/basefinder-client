package com.emre.basefinder.waypoint;

import net.minecraft.world.phys.Vec3;

/**
 * Oyuncunun kaydettiği bir yer.
 *
 * @param name  boşluk içerebilir; aynı dünyada ve boyutta tektir (büyük/küçük harf ayırmadan)
 * @param death ölüm noktası mı; her ölümde yenisi öncekinin yerini alır
 * @param alert yaklaşınca bildirim gelsin mi (bkz. ProximityAlerts); koordinatla girilen noktalarda açık başlar
 */
public record Waypoint(String name, int x, int y, int z, boolean death, boolean alert) {
	/** Bloğun ortası: çizimler ve mesafe buna göre hesaplanır. */
	public Vec3 center() {
		return new Vec3(x + 0.5, y + 0.5, z + 0.5);
	}

	public Waypoint withAlert(boolean value) {
		return new Waypoint(name, x, y, z, death, value);
	}
}
