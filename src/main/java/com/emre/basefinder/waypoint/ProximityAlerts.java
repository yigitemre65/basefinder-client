package com.emre.basefinder.waypoint;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Alarmlı noktalara yaklaşmayı izler: oyuncu bir noktanın bildirim mesafesine girdiği anda o noktayı bir kez bildirir.
 *
 * Mesafe yataydır (X/Z): koordinatı elle girilen yerin yüksekliği çoğu zaman tahmindir ve Elytra ile üstünden
 * geçerken de haber gelmesi istenir. Sınırın hemen üstünde dolaşırken bildirim tekrar tekrar gelmesin diye nokta,
 * oyuncu mesafenin LEAVE_FACTOR katından uzaklaşana kadar "içeride" sayılır.
 * Dünyaya girildikten sonraki ilk güncelleme sessizdir: zaten yanında durulan nokta için bildirim gelmez.
 */
public final class ProximityAlerts {
	private static final double LEAVE_FACTOR = 1.25;

	/** İçinde bulunulan noktaların anahtarları; isim + koordinat, aynı isim başka yere taşınınca yeniden bildirilsin. */
	private final Set<String> inside = new HashSet<>();
	private boolean primed;

	/** Dünya ya da boyut değişti: içeride sayılanlar unutulur, bir sonraki güncelleme yine sessiz olur. */
	public void reset() {
		inside.clear();
		primed = false;
	}

	/**
	 * @param x     oyuncunun X'i
	 * @param z     oyuncunun Z'si
	 * @param range bildirim mesafesi (blok)
	 * @return bu güncellemede mesafeye yeni girilen alarmlı noktalar
	 */
	public List<Waypoint> update(List<Waypoint> waypoints, double x, double z, double range) {
		List<Waypoint> entered = new ArrayList<>();
		Set<String> alive = new HashSet<>();
		double leave = range * LEAVE_FACTOR;
		for (Waypoint waypoint : waypoints) {
			if (!waypoint.alert()) {
				continue;
			}
			String key = key(waypoint);
			alive.add(key);
			double distance = horizontalDistance(waypoint, x, z);
			if (distance <= range) {
				if (inside.add(key) && primed) {
					entered.add(waypoint);
				}
			} else if (distance > leave) {
				inside.remove(key);
			}
		}
		// Silinen ya da alarmı kapatılan noktalar unutulsun: geri eklenince yeniden bildirilir
		inside.retainAll(alive);
		primed = true;
		return entered;
	}

	public static double horizontalDistance(Waypoint waypoint, double x, double z) {
		double dx = waypoint.x() + 0.5 - x;
		double dz = waypoint.z() + 0.5 - z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	private static String key(Waypoint waypoint) {
		return waypoint.name().toLowerCase(Locale.ROOT) + "@" + waypoint.x() + "," + waypoint.z();
	}
}
