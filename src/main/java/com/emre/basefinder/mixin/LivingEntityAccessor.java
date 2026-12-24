package com.emre.basefinder.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Zıplamalar arası bekleme sayacı (No Jump Delay). */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Accessor("noJumpDelay")
	void basefinder$setNoJumpDelay(int ticks);
}
