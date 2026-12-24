package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.FarmOptimizerModule;
import com.emre.basefinder.modules.RenderOptimizerModule;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
	/**
	 * Oyun her varlık için "bu karede çizilsin mi" sorusunu burada sorar. Farm Optimizer'ın gizlediği varlıklar
	 * (yerdeki eşya, XP küresi, düşen blok, yanan TNT) ve Render Optimizer'ın uzak saydığı varlıklar görüş alanının
	 * dışındaymış gibi atlanır.
	 */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void basefinder$hideFarmEntities(Entity entity, Frustum culler, double camX, double camY, double camZ, float partialTicks,
			CallbackInfoReturnable<Boolean> cir) {
		if (FarmOptimizerModule.hidesEntity(entity) || RenderOptimizerModule.hidesEntity(entity, camX, camY, camZ)) {
			cir.setReturnValue(false);
		}
	}
}
