package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.pvp.SmallCombatModules.HitboxesModule;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bütün varlıkların ortak davranışına yapılan değişiklikler. */
@Mixin(Entity.class)
public abstract class EntityHooksMixin {
	/** Hitboxes: diğer varlıkların vuruş kutusu nişan alırken biraz daha büyük sayılır. */
	@Inject(method = "getPickRadius()F", at = @At("RETURN"), cancellable = true)
	private void basefinder$hitboxes(CallbackInfoReturnable<Float> cir) {
		float extra = HitboxesModule.extra((Entity) (Object) this);
		if (extra > 0.0F) {
			cir.setReturnValue(cir.getReturnValueF() + extra);
		}
	}
}
