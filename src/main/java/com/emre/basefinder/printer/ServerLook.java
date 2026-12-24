package com.emre.basefinder.printer;

/**
 * Sunucuya bildirilen bakışı ekrandaki bakıştan ayırır. Açıkken oyunun her tick gönderdiği hareket paketi
 * (LocalPlayer.sendPosition) bu bakışı taşır; paket gönderilir gönderilmez gerçek bakış geri konur, yani kamera
 * hiç dönmez. Kapatılınca bir sonraki paket gerçek bakışı kendiliğinden bildirir.
 *
 * Neden ayrı paket değil de bu yol: sunucu gözlemci, piston, dağıtıcı gibi blokların yönünü oyuncunun kafa yönünden
 * okur ve kafa yönü sunucunun oyuncu tick'inde gövde yönüne çekilir. Bakış paketiyle tıklama aynı anda giderse kafa
 * henüz eski yöndedir (testte gözlemci böyle yanlış döndü). Bakış birkaç tick tutulunca kafa da döner.
 *
 * Sunucu oyuncuyu ışınlarsa ya da döndürürse (geri çekme, /tp) oyun cevabında gerçek bakışı yollar ve tutulan bakış
 * sunucuda silinir. O zaman {@link #onServerMovedPlayer} çağrılır: bakış bir sonraki pakette yeniden yollanır ve
 * bekleyen tıklama süreyi baştan sayar ({@link #epoch}).
 */
public final class ServerLook {
	private static boolean active;
	private static float yaw;
	private static float pitch;
	private static boolean resend;
	private static int epoch;

	private ServerLook() {
	}

	public static void set(float newYaw, float newPitch) {
		yaw = newYaw;
		pitch = newPitch;
		active = true;
		resend = true;
	}

	public static void clear() {
		active = false;
	}

	public static boolean isActive() {
		return active;
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}

	/** Bakış bu pakette, değişmemiş görünse de, yeniden yollanmalı mı? Okununca sıfırlanır. */
	public static boolean consumeResend() {
		boolean value = resend;
		resend = false;
		return value;
	}

	/** Sunucu oyuncuyu ışınladı ya da döndürdü: tutulan bakış sunucuda geçersiz. */
	public static void onServerMovedPlayer() {
		resend = true;
		epoch++;
	}

	/** Sunucunun bakışı sildiği her seferde artar; bekleyen tıklama bununla süreyi baştan sayar. */
	public static int epoch() {
		return epoch;
	}
}
