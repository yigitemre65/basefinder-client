package com.emre.basefinder.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Blok kırmanın iç durumu (FastBreak, Overlay, Nuker'ların kırmayı yarıda bırakması). */
@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
	@Accessor("destroyDelay")
	void basefinder$setDestroyDelay(int delay);

	@Accessor("destroyProgress")
	float basefinder$getDestroyProgress();

	@Accessor("isDestroying")
	void basefinder$setDestroying(boolean destroying);

	/** Sıra numaralı (sunucunun tahmin düzeltmesiyle uyumlu) blok paketi gönderir. */
	@Invoker("startPrediction")
	void basefinder$startPrediction(ClientLevel level, PredictiveAction action);

	/** Seçili hotbar slotu sunucuya bildirilmediyse hemen bildirir (oyun bunu normalde tick'te yapar). */
	@Invoker("ensureHasSentCarriedItem")
	void basefinder$syncSelectedSlot();
}
