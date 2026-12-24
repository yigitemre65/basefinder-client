package com.emre.basefinder.render;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

/**
 * Dünyadaki bir noktanın HUD'daki (ekran) konumu. HUD çizimi dünya çiziminden sonra gelir; dünya çizilirken kameranın
 * görüş + izdüşüm matrisi burada saklanır ve HUD bu kareye ait matrisle dünyaya "asılı" kartlar çizer.
 * Hepsi ana thread'de çalışır.
 */
public final class Projector {
	/** Kameranın hemen önündeki ya da arkasındaki noktalar çizilmez (w çok küçükken konum anlamsızlaşır). */
	private static final float MIN_W = 0.05F;

	private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
	private static final Vector4f SCRATCH = new Vector4f();
	private static Vec3 cameraPos = Vec3.ZERO;
	private static boolean ready;

	private Projector() {
	}

	/** Her karede dünya çizilirken çağrılır (bkz. EspDraw.beginFrame). */
	public static void capture(Camera camera) {
		camera.getViewRotationProjectionMatrix(VIEW_PROJECTION);
		cameraPos = camera.position();
		ready = true;
	}

	/**
	 * @param out ekran koordinatlarının yazılacağı iki elemanlı dizi (x, y); her çağrıda yeni dizi üretmemek için
	 * @return nokta kameranın önündeyse true; arkasındaysa false (out değişmez)
	 */
	public static boolean toScreen(Vec3 world, int guiWidth, int guiHeight, float[] out) {
		if (!ready) {
			return false;
		}
		SCRATCH.set((float) (world.x - cameraPos.x), (float) (world.y - cameraPos.y), (float) (world.z - cameraPos.z), 1.0F);
		VIEW_PROJECTION.transform(SCRATCH);
		if (SCRATCH.w < MIN_W) {
			return false;
		}
		out[0] = (SCRATCH.x / SCRATCH.w + 1.0F) * 0.5F * guiWidth;
		out[1] = (1.0F - SCRATCH.y / SCRATCH.w) * 0.5F * guiHeight;
		return true;
	}

	/** Bu karenin görüş + izdüşüm matrisi (kamera merkezli koordinatlar için); EspDraw görüş konisini bundan kurar. */
	public static Matrix4fc viewProjection() {
		return VIEW_PROJECTION;
	}

	public static Vec3 cameraPos() {
		return cameraPos;
	}
}
