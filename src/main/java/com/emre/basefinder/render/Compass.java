package com.emre.basefinder.render;

import com.emre.basefinder.i18n.Lang;
import net.minecraft.util.Mth;

/** HUD satırlarındaki yön gösterimi: oyuncunun bakışına göre ok ve pusula yönü. */
public final class Compass {
	private static final String[] RELATIVE_ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
	/** Minecraft yaw'ı: 0 = güney, 90 = batı, 180 = kuzey, 270 = doğu. */
	private static final String[] NAMES = {"G", "GB", "B", "KB", "K", "KD", "D", "GD"};

	private Compass() {
	}

	/** (fromX, fromZ)'den (toX, toZ)'ye bakmak için gereken yaw; Minecraft'ın tanımıyla (0 = güney, saat yönünde artar). */
	public static float yawTo(double fromX, double fromZ, double toX, double toZ) {
		return (float) Math.toDegrees(Math.atan2(fromX - toX, toZ - fromZ));
	}

	/** Hedef, oyuncunun baktığı yöne göre nerede: "↑" tam karşıda, "→" sağda. */
	public static String arrow(float yawToTarget, float playerYaw) {
		return RELATIVE_ARROWS[octant(yawToTarget - playerYaw)];
	}

	/** Hedefin pusula yönü: "K", "KD", ... */
	public static String name(float yawToTarget) {
		return Lang.t(NAMES[octant(yawToTarget)]);
	}

	/** Açıyı 45 derecelik 8 dilimden birine indirger (0 = tam karşı / güney). */
	private static int octant(float degrees) {
		return Mth.positiveModulo(Math.round(Mth.wrapDegrees(degrees) / 45.0F), 8);
	}
}
