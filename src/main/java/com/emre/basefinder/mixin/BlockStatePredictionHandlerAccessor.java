package com.emre.basefinder.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Tahmini henüz onaylanmamış konumlar (anahtar: BlockPos.asLong). */
@Mixin(BlockStatePredictionHandler.class)
public interface BlockStatePredictionHandlerAccessor {
	@Accessor("serverVerifiedStates")
	Long2ObjectOpenHashMap<?> basefinder$unconfirmed();
}
