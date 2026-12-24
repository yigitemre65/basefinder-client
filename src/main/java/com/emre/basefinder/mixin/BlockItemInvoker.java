package com.emre.basefinder.mixin;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Eşyanın bir tıkla hangi bloğu koyacağı. Yazıcı, tıklamadan önce olası her yön ve yüzü bununla dener: meşale gibi
 * eşyalar (duvar/yer sürümü) burada seçim yaptığı için bloğun kendi getStateForPlacement'ı yetmez.
 */
@Mixin(BlockItem.class)
public interface BlockItemInvoker {
	@Invoker("getPlacementState")
	@Nullable BlockState basefinder$getPlacementState(BlockPlaceContext context);
}
