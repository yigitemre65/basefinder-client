package com.emre.basefinder.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** İstemcinin tahminle koyduğu, sunucunun henüz onaylamadığı bloklar: Yazıcı bunlara tıklamaz (bkz. printer/Predictions). */
@Mixin(ClientLevel.class)
public interface ClientLevelPredictionAccessor {
	@Accessor("blockStatePredictionHandler")
	BlockStatePredictionHandler basefinder$predictions();
}
