package com.emre.basefinder.render;

/**
 * Sunucunun saniyedeki tick sayısının (TPS) client'tan tahmini. Sunucu TPS'i doğrudan göndermez; ama her 20 tickte
 * bir dünyanın oyun zamanını (game time) yollar. İki paket arasında oyun zamanının kaç tick ilerlediği, aradan geçen
 * gerçek süreye bölünür: sunucu yavaşlarsa aynı sürede daha az tick ilerler. Ağdaki dalgalanma tek ölçümü bozabilir;
 * bu yüzden son ölçümlerin üstel ortalaması tutulur.
 */
public final class TpsTracker {
	private static final double MAX_TPS = 20.0;
	/** Yeni ölçümün ortalamaya ağırlığı: düşük = daha sakin, yüksek = daha hızlı tepki. */
	private static final double SMOOTHING = 0.3;
	/** Bu kadar süre paket gelmezse (sunucu donmuş ya da bağlantı kopmuş) TPS bilinmiyor sayılır. */
	private static final long STALE_NANOS = 5_000_000_000L;
	private static final double NANOS_PER_SECOND = 1.0E9;

	private static long lastGameTime = Long.MIN_VALUE;
	private static long lastNanos;
	private static double tps = MAX_TPS;

	private TpsTracker() {
	}

	/** ClientPacketListenerMixin'den, ana thread'de, her zaman paketi işlendikten sonra çağrılır. */
	public static void onServerTime(long gameTime) {
		long now = System.nanoTime();
		if (lastGameTime != Long.MIN_VALUE && gameTime > lastGameTime) {
			double seconds = (now - lastNanos) / NANOS_PER_SECOND;
			if (seconds > 0.0) {
				double measured = Math.min(MAX_TPS, (gameTime - lastGameTime) / seconds);
				tps = tps + (measured - tps) * SMOOTHING;
			}
		}
		lastGameTime = gameTime;
		lastNanos = now;
	}

	/** Dünyadan çıkınca eski sunucunun ölçümü bir sonrakine taşınmasın. */
	public static void reset() {
		lastGameTime = Long.MIN_VALUE;
		tps = MAX_TPS;
	}

	/** @return tahmini TPS; henüz ölçüm yoksa ya da paketler kesildiyse NaN */
	public static double tps() {
		if (lastGameTime == Long.MIN_VALUE || System.nanoTime() - lastNanos > STALE_NANOS) {
			return Double.NaN;
		}
		return tps;
	}
}
