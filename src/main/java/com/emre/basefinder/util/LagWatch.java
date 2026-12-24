package com.emre.basefinder.util;

import com.emre.basefinder.BaseFinderClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * "Ping yükseldi" hissinin kaynağını log'a yazar ([Gecikme] satırları). Üç ayrı şey aynı hissi verir:
 * - oyunun kendisi takılır (iki client tick arası uzar: işlemci / FPS),
 * - bir modül tek başına uzun sürer (hangi modül olduğu yazılır),
 * - sunucudan saniyede bir gelen zaman paketi gecikir (sunucu ya da internet).
 * Her tür en çok birkaç saniyede bir yazılır ki log dolmasın.
 */
public final class LagWatch {
	private static final long CLIENT_STALL_MS = 250;
	private static final long MODULE_SLOW_NANOS = 25_000_000L;
	/** Zaman paketi normalde 1000 ms'de bir gelir. */
	private static final long SERVER_GAP_MS = 1500;
	private static final long REPEAT_MS = 3000;

	private static final long THROW_STALL_MS = 100;
	private static final long THROW_WATCH_MS = 5000;
	private static long lastThrowAt;
	private static final double ARRIVAL_MIN_BLOCKS = 5.0;
	private static final long ARRIVAL_WAIT_MS = 8000;
	private static Vec3 expectedLanding;
	private static long lastTickAt;
	private static final Map<String, Long> lastLogged = new HashMap<>();

	private LagWatch() {
	}

	/** Her client tick'inin başında. */
	public static void onClientTick() {
		long now = System.currentTimeMillis();
		// Dünya yüklenirken (oyuncu yokken) uzun aralar olağan, sayılmaz
		if (Minecraft.getInstance().player == null) {
			lastTickAt = 0;
			return;
		}
		long gap = lastTickAt == 0 ? 0 : now - lastTickAt;
		lastTickAt = now;
		if (expectedLanding != null && now - lastThrowAt > ARRIVAL_WAIT_MS) {
			BaseFinderClient.LOGGER.info("[Konum] pearl varmadı: {} ms içinde ışınlanma olmadı", now - lastThrowAt);
			expectedLanding = null;
		}
		if (gap >= THROW_STALL_MS && now - lastThrowAt <= THROW_WATCH_MS) {
			BaseFinderClient.LOGGER.info("[Konum] pearl atışından {} ms sonra oyun {} ms takıldı", now - lastThrowAt, gap);
		}
		if (gap >= CLIENT_STALL_MS && allowed("client", now)) {
			BaseFinderClient.LOGGER.info("[Gecikme] oyun takıldı: iki tick arası {} ms (normali 50)", gap);
		}
	}

	/** Pearl atıldı: ardından gelen takılma ve konum düzeltmeleri atışla ilişkilendirilir. */
	public static void onPearlThrown(Vec3 landing) {
		lastThrowAt = System.currentTimeMillis();
		expectedLanding = landing;
	}

	/**
	 * Sunucu oyuncunun konumunu belirledi. Çok uzaksa pearl varışı ya da ışınlanmadır; bir iki blok ise sunucu hareketi
	 * kabul etmemiş demektir (titreme / yerinde kalma hissi budur).
	 */
	public static void onServerPosition(ClientboundPlayerPositionPacket packet) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		Vec3 change = packet.change().position();
		double dx = packet.relatives().contains(Relative.X) ? change.x : change.x - player.getX();
		double dy = packet.relatives().contains(Relative.Y) ? change.y : change.y - player.getY();
		double dz = packet.relatives().contains(Relative.Z) ? change.z : change.z - player.getZ();
		long sinceThrow = System.currentTimeMillis() - lastThrowAt;
		if (expectedLanding != null && Math.sqrt(dx * dx + dy * dy + dz * dz) >= ARRIVAL_MIN_BLOCKS) {
			Vec3 arrived = new Vec3(player.getX() + dx, player.getY() + dy, player.getZ() + dz);
			BaseFinderClient.LOGGER.info("[Konum] pearl vardı: {} ms, tahminden {} blok sapma", sinceThrow, String.format("%.1f", arrived.distanceTo(expectedLanding)));
			expectedLanding = null;
		}
		BaseFinderClient.LOGGER.info("[Konum] sunucu konum gönderdi: {} blok fark{}", String.format("%.2f", Math.sqrt(dx * dx + dy * dy + dz * dz)),
				sinceThrow <= THROW_WATCH_MS ? ", pearl atışından " + sinceThrow + " ms sonra" : "");
		com.emre.basefinder.modules.pvp.ProPvpModule.onSetback(Math.sqrt(dx * dx + dy * dy + dz * dz));
	}

	/** Bir modülün tek bir tick / kare işi. */
	public static void moduleTime(String moduleId, String where, long nanos) {
		if (nanos < MODULE_SLOW_NANOS) {
			return;
		}
		long now = System.currentTimeMillis();
		if (allowed(moduleId + where, now)) {
			BaseFinderClient.LOGGER.info("[Gecikme] {} modülü {} {} ms sürdü", moduleId, where, nanos / 1_000_000);
		}
	}

	/** Sunucunun zaman paketi geldi; bir öncekinden bu yana geçen süre. */
	public static void onServerTime(long gapMs) {
		long now = System.currentTimeMillis();
		if (gapMs >= SERVER_GAP_MS && allowed("server", now)) {
			BaseFinderClient.LOGGER.info("[Gecikme] sunucudan {} ms paket gelmedi (sunucu ya da internet; normali 1000)", gapMs);
		}
	}

	private static boolean allowed(String key, long now) {
		Long last = lastLogged.get(key);
		if (last != null && now - last < REPEAT_MS) {
			return false;
		}
		lastLogged.put(key, now);
		return true;
	}
}
