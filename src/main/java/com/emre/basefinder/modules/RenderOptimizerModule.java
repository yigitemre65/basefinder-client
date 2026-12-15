package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Genel FPS iyileştirmesi (Farm Optimizer farma özgü şeyleri keser; bu her yerde işe yarar): uzaktaki varlıklar ve
 * blok varlıkları (sandık, tabela, sancak, kafa...) çizilmez, istenirse zırh askısı, eşya çerçevesi ve bütün
 * parçacıklar kapatılır. Oyuncular mesafe sınırından muaftır: yaklaşan biri hep görünür.
 *
 * Asıl iş mixin'lerde yapılır (EntityRenderDispatcherMixin, BlockEntityRenderDispatcherMixin, ParticleEngineMixin);
 * onlar buradaki statik metotlara sorar. Mesafe karşılaştırmaları kareyle (karekök almadan) yapılır.
 */
public class RenderOptimizerModule extends Module {
	private static RenderOptimizerModule instance;

	private final IntSetting entityDistance = addSetting(new IntSetting("entitydistance", "Varlık çizim mesafesi (0 = sınırsız)", 64, 0, 256, 8));
	private final IntSetting blockEntityDistance = addSetting(new IntSetting("blockentitydistance", "Sandık/tabela çizim mesafesi (0 = sınırsız)", 48, 0, 256, 8));
	private final BooleanSetting armorStands = addSetting(new BooleanSetting("armorstands", "Zırh askılarını gizle", false));
	private final BooleanSetting itemFrames = addSetting(new BooleanSetting("itemframes", "Eşya çerçevelerini gizle", false));
	private final BooleanSetting particles = addSetting(new BooleanSetting("particles", "Bütün parçacıkları gizle", false));

	public RenderOptimizerModule() {
		super("renderoptimizer", "Render Optimizer", "Uzaktaki varlıkları ve blok varlıklarını çizmez; istenirse parçacıkları kapatır",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
		instance = this;
	}

	private static RenderOptimizerModule active() {
		RenderOptimizerModule module = instance;
		return module != null && module.isEnabled() ? module : null;
	}

	/** Bu varlık bu karede çizilmesin mi? */
	public static boolean hidesEntity(Entity entity, double cameraX, double cameraY, double cameraZ) {
		RenderOptimizerModule module = active();
		if (module == null || entity instanceof Player) {
			return false;
		}
		if (entity instanceof ArmorStand && module.armorStands.get() || entity instanceof ItemFrame && module.itemFrames.get()) {
			return true;
		}
		int limit = module.entityDistance.get();
		return limit > 0 && entity.distanceToSqr(cameraX, cameraY, cameraZ) > (double) limit * limit;
	}

	/** Bu blok varlığı (sandık, tabela, sancak...) bu karede çizilmesin mi? */
	public static boolean hidesBlockEntity(BlockEntity blockEntity) {
		RenderOptimizerModule module = active();
		if (module == null || module.blockEntityDistance.get() <= 0) {
			return false;
		}
		int limit = module.blockEntityDistance.get();
		Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
		return blockEntity.getBlockPos().distToCenterSqr(camera) > (double) limit * limit;
	}

	public static boolean hidesParticles() {
		RenderOptimizerModule module = active();
		return module != null && module.particles.get();
	}
}
