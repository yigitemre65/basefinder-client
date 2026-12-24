package com.emre.basefinder.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sağ tık bekleme süresi: oyun her yerleştirmeden sonra 4 tick bekler (FastPlace). */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Accessor("rightClickDelay")
	void basefinder$setRightClickDelay(int delay);
}
