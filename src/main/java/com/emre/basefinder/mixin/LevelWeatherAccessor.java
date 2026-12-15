package com.emre.basefinder.mixin;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sunucunun bildirdiği ham yağmur / fırtına şiddeti; NoWeather'ın değiştirdiği getRainLevel'den geçmez. */
@Mixin(Level.class)
public interface LevelWeatherAccessor {
	@Accessor("rainLevel")
	float basefinder$getRainLevel();

	@Accessor("thunderLevel")
	float basefinder$getThunderLevel();
}
