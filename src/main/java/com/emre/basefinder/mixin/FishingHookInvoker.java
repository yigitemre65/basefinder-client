package com.emre.basefinder.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Şamandıranın açık suda olup olmadığı (OpenWaterESP); oyun bunu hazine çıkıp çıkmayacağına karar vermek için sorar. */
@Mixin(FishingHook.class)
public interface FishingHookInvoker {
	@Invoker("calculateOpenWater")
	boolean basefinder$calculateOpenWater(BlockPos pos);
}
