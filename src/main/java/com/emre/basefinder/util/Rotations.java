package com.emre.basefinder.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Bakış hesapları ve sunucuya bildirilen bakışın bir tick'lik değiştirilmesi.
 *
 * {@link #faceServer} ekrandaki kamerayı döndürmeden yalnızca bu tick'in hareket paketindeki bakışı değiştirir
 * (bkz. LocalPlayerMixin): modül onPreMotion'da bakışı ister, paket o bakışla gider, onPostMotion'da vurur ya da tıklar.
 * İstek paket gönderilince silinir; her tick yeniden istenmelidir.
 */
public final class Rotations {
	private static boolean pending;
	private static float pendingYaw;
	private static float pendingPitch;
	/** Sunucuya en son bildirilen bakış: hareket paketi gönderilirken güncellenir. */
	private static float serverYaw;
	private static float serverPitch;
	/** Son hareket paketi gönderildiğinde oyuncunun göz konumu (sunucunun tıklamayı doğrulayacağı yer). */
	private static @Nullable Vec3 sentEyes;
	/** {@link #faceThen} ile bakıştan sonra yapılacak iş ve onu isteyen oyuncu. */
	private static @Nullable Runnable queued;
	private static @Nullable LocalPlayer queuedFor;

	private Rotations() {
	}

	public static Vec3 eyes() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player.getEyePosition();
	}

	/** {yaw, pitch}: gözden hedefe bakmak için gereken açılar. */
	public static float[] needed(Vec3 target) {
		Vec3 eyes = eyes();
		double dx = target.x - eyes.x;
		double dz = target.z - eyes.z;
		double dy = target.y - eyes.y;
		double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
		double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		return new float[] {Mth.wrapDegrees((float) yaw), Mth.wrapDegrees((float) pitch)};
	}

	/** İki bakış arasındaki açı farkı (derece). */
	public static double angle(float yaw1, float pitch1, float yaw2, float pitch2) {
		float dy = Mth.wrapDegrees(yaw1 - yaw2);
		float dp = Mth.wrapDegrees(pitch1 - pitch2);
		return Math.sqrt(dy * dy + dp * dp);
	}

	/** Oyuncunun ekrandaki bakışıyla hedef arasındaki açı. */
	public static double angleToClientLook(Vec3 target) {
		LocalPlayer player = Minecraft.getInstance().player;
		float[] rot = needed(target);
		return angle(player.getYRot(), player.getXRot(), rot[0], rot[1]);
	}

	public static Vec3 lookVec(float yaw, float pitch) {
		return Vec3.directionFromRotation(pitch, yaw);
	}

	/** Bu tick'in hareket paketi hedefe bakıyormuş gibi gitsin; kamera dönmez. */
	public static void faceServer(Vec3 target) {
		float[] rot = needed(target);
		faceServer(rot[0], rot[1]);
	}

	public static void faceServer(float yaw, float pitch) {
		pending = true;
		pendingYaw = yaw;
		pendingPitch = pitch;
	}

	/** Kamerayı (ve oyuncunun gerçek bakışını) hedefe çevirir. */
	public static void faceClient(Vec3 target) {
		float[] rot = needed(target);
		faceClient(rot[0], rot[1]);
	}

	public static void faceClient(float yaw, float pitch) {
		LocalPlayer player = Minecraft.getInstance().player;
		// Yaw sarılmadan sürekli kalsın: -180/180 sıçraması oyuncu modelini bir tur döndürür
		player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()));
		player.setXRot(Mth.clamp(pitch, -90.0F, 90.0F));
	}

	/**
	 * Önce bakış, sonra iş: bakış bu tick'in hareket paketine girer, iş (vuruş / tıklama) paket gönderilir gönderilmez
	 * çalışır. Sunucu tıklamayı o bakışla doğrular; ayrı bir bakış paketi gönderilmez (ek hareket paketi hile
	 * korumalarında Timer / BadPackets sayılır). onPreMotion'dan çağrılırsa iş aynı tick'te, onTick'ten çağrılırsa bir
	 * sonraki tick'te yapılır.
	 *
	 * @return sırada başka bir modülün işi varsa false (bu tick bakış onun); çağıran sonra yeniden dener
	 */
	public static boolean faceThen(Vec3 target, Runnable action) {
		float[] rot = needed(target);
		return faceThen(rot[0], rot[1], action);
	}

	public static boolean faceThen(float yaw, float pitch, Runnable action) {
		if (queued != null) {
			return false;
		}
		faceServer(yaw, pitch);
		queued = action;
		queuedFor = Minecraft.getInstance().player;
		return true;
	}

	public static boolean hasQueued() {
		return queued != null;
	}

	/** LocalPlayerMixin: hareket paketi gönderildi, sıradaki iş çalışsın (oyuncu değiştiyse, örn. ölüm, atılır). */
	public static void runQueued() {
		Runnable action = queued;
		LocalPlayer owner = queuedFor;
		queued = null;
		queuedFor = null;
		if (action != null && owner != null && owner == Minecraft.getInstance().player) {
			action.run();
		}
	}

	/**
	 * Sunucuya son bildirilen bakışla gözden çıkan ışının bloğa değdiği yer ve yüz (yerleştirmede uydurma yüz yerine
	 * gerçeği gönderilsin diye); değmiyorsa null.
	 */
	public static @Nullable BlockHitResult serverRay(BlockPos pos, double range) {
		Vec3 start = eyes();
		Vec3 end = start.add(lookVec(serverYaw, serverPitch).scale(range));
		return AABB.clip(List.of(new AABB(BlockPos.ZERO)), start, end, pos);
	}

	/** Oyuncunun ekrandaki bakışıyla aynı hesap (kendi bakışıyla tıklayan makrolar için). */
	public static @Nullable BlockHitResult clientRay(BlockPos pos, double range) {
		LocalPlayer player = Minecraft.getInstance().player;
		Vec3 start = eyes();
		Vec3 end = start.add(player.getViewVector(1.0F).scale(range));
		return AABB.clip(List.of(new AABB(BlockPos.ZERO)), start, end, pos);
	}

	/** Bakışı hemen ayrı bir paketle bildirir (hareket paketini beklemeden). */
	public static void sendLook(float yaw, float pitch) {
		LocalPlayer player = Minecraft.getInstance().player;
		player.connection.send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, player.onGround(), player.horizontalCollision));
	}

	/** Mevcut bakıştan hedefe, tick başına en çok maxChange derece dönerek ilerler: {yaw, pitch}. */
	public static float[] turnTowards(float fromYaw, float fromPitch, float toYaw, float toPitch, float maxChange) {
		float yawChange = Mth.wrapDegrees(toYaw - fromYaw);
		float pitchChange = toPitch - fromPitch;
		float yaw = fromYaw + Mth.clamp(yawChange, -maxChange, maxChange);
		float pitch = fromPitch + Mth.clamp(pitchChange, -maxChange, maxChange);
		return new float[] {yaw, pitch};
	}

	/** Sunucuya son bildirilen bakış oyuncunun gerçek bakışına yakın mı? (Sessiz bakıştan sonra gerçek bakışla tıklamadan önce.) */
	public static boolean serverLookNear(LocalPlayer player, double maxDegrees) {
		return angle(serverYaw, serverPitch, player.getYRot(), player.getXRot()) <= maxDegrees;
	}

	/** Sunucuya son bildirilen bakış bu açılara yakın mı? (Önceki tick'te faceServer ile istenen bakış gerçekten gitti mi.) */
	public static boolean serverLookNear(float yaw, float pitch, double maxDegrees) {
		return angle(serverYaw, serverPitch, yaw, pitch) <= maxDegrees;
	}

	/** Sunucuya son bildirilen bakış, hedef kutuya (range içinde) değiyor mu? */
	public static boolean serverFacing(AABB box, double range) {
		Vec3 start = eyes();
		Vec3 end = start.add(lookVec(serverYaw, serverPitch).scale(range));
		return box.contains(start) || box.clip(start, end).isPresent();
	}

	// --- LocalPlayerMixin için ---

	public static boolean hasPending() {
		return pending;
	}

	/** Tanı: sunucuya son bildirilen bakış. */
	public static String describeServerLook() {
		return String.format("%.1f/%.1f", serverYaw, serverPitch);
	}

	public static float pendingYaw() {
		return pendingYaw;
	}

	public static float pendingPitch() {
		return pendingPitch;
	}

	/** Paket gönderildi: istek tüketildi, bildirilen bakış kaydedildi. */
	public static void onSent(float yaw, float pitch) {
		pending = false;
		serverYaw = yaw;
		serverPitch = pitch;
		LocalPlayer player = Minecraft.getInstance().player;
		sentEyes = player == null ? null : player.getEyePosition();
	}

	/**
	 * Sunucunun bildiği bakış VE konumla ışın. onPreMotion'da oyuncu bu tick'in hareketini çoktan yapmıştır; o anda
	 * gönderilen tıklamayı sunucu ise bir önceki hareket paketinin konumuyla doğrular. Oyuncu hareket ederken (zıplarken)
	 * şimdiki gözle hesaplanan ışın sunucununkinden kayıyor, iş hiç yapılmıyordu.
	 */
	public static @Nullable BlockHitResult sentRay(BlockPos pos, double range) {
		Vec3 start = sentEyes != null ? sentEyes : eyes();
		Vec3 end = start.add(lookVec(serverYaw, serverPitch).scale(range));
		return AABB.clip(List.of(new AABB(BlockPos.ZERO)), start, end, pos);
	}

	/** {@link #serverFacing} gibi, ama son hareket paketinin göz konumuyla (bkz. {@link #sentRay}). */
	public static boolean sentFacing(AABB box, double range) {
		Vec3 start = sentEyes != null ? sentEyes : eyes();
		Vec3 end = start.add(lookVec(serverYaw, serverPitch).scale(range));
		return box.contains(start) || box.clip(start, end).isPresent();
	}

	/** Son hareket paketiyle gönderilen göz konumu; daha paket gitmediyse şimdiki göz. */
	public static Vec3 sentEyes() {
		return sentEyes != null ? sentEyes : eyes();
	}
}
