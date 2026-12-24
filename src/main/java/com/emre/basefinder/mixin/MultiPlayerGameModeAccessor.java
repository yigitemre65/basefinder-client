package com.emre.basefinder.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Seçili hotbar slotunun sunucuya bildirilmesi (Auto Totem'in tek tick'te slot değiştirip geri dönmesi için). */
@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
	/** Seçili hotbar slotu sunucuya bildirilmediyse hemen bildirir (oyun bunu normalde tick'te yapar). */
	@Invoker("ensureHasSentCarriedItem")
	void basefinder$syncSelectedSlot();
}
