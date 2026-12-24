package com.emre.basefinder.printer;

import com.emre.basefinder.mixin.BlockStatePredictionHandlerAccessor;
import com.emre.basefinder.mixin.ClientLevelPredictionAccessor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * İstemci bir bloğu koyunca onu hemen dünyada gösterir (tahmin), sunucu onaylayana kadar da bir listede tutar.
 *
 * Yazıcı onaylanmamış bir bloğun yüzüne tıklamamalı: sunucuda o blok henüz yoksa (ya da reddedildiyse) sunucu
 * tıklamayı boşluğa yapılmış sayar ve yeni bloğu tıklanan bloğun yerine koyar. Gerçek şemayla yapılan testte huninin
 * yerine sandık, crafter'ın yerine cam böyle kondu; gecikmeli sunucuda bu çok daha sık olur.
 */
public final class Predictions {
	private Predictions() {
	}

	/** Bu konumdaki blok yalnızca istemcinin tahmini mi (sunucu henüz onaylamadı)? */
	public static boolean isUnconfirmed(Level level, BlockPos pos) {
		if (!(level instanceof ClientLevel clientLevel)) {
			return false;
		}
		Object handler = ((ClientLevelPredictionAccessor) clientLevel).basefinder$predictions();
		return ((BlockStatePredictionHandlerAccessor) handler).basefinder$unconfirmed().containsKey(pos.asLong());
	}
}
