package com.emre.basefinder.modules.combat;

import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.TargetFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/** Savaş modüllerinin ortak parçaları. */
final class CombatModules {
	/** Hedef önceliği seçenekleri; sırası {@link #priority} ile aynı. */
	static final String[] PRIORITIES = {"Mesafe", "Açı", "Can"};

	private CombatModules() {
	}

	/** Aynı anda yalnızca bir "aura" çalışsın: biri açılınca diğerleri kapanır. */
	static void disableOtherAuras(Module self) {
		for (Module module : ModuleManager.instance().all()) {
			if (module != self && module instanceof Aura) {
				module.setEnabled(false);
			}
		}
	}

	/** Hedef seçip vuran modüllerin işareti. */
	interface Aura {
	}

	static Comparator<Entity> priority(int index) {
		return switch (index) {
			case 0 -> Comparator.comparingDouble(TargetFilter::distanceSq);
			case 1 -> Comparator.comparingDouble(e -> Rotations.angleToClientLook(e.getBoundingBox().getCenter()));
			default -> Comparator.comparingDouble(e -> e instanceof LivingEntity living ? living.getHealth() : Float.MAX_VALUE);
		};
	}

	/** Sandık / envanter gibi bir menü açıkken vurmak menü işini bozar. */
	static boolean containerOpen() {
		return Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen;
	}

	/** Elde savaş silahı var mı (kılıç, balta, mace, mızrak, trident)? Blok / kristal koyarken nişan çekilmesin diye. */
	static boolean holdsWeapon(LocalPlayer player) {
		ItemStack held = player.getMainHandItem();
		return held.is(ItemTags.SWORDS) || held.is(ItemTags.AXES) || held.is(ItemTags.SPEARS) || held.is(Items.MACE) || held.is(Items.TRIDENT);
	}

	static boolean inFov(Entity entity, int fov) {
		return fov >= 360 || Rotations.angleToClientLook(entity.getBoundingBox().getCenter()) <= fov / 2.0;
	}

	/**
	 * Hedefin içinde, kalan canıyla küçülen renkli kutu: tam canlıyken görünmez, öldükçe büyür ve yeşilden kırmızıya
	 * döner.
	 */
	static void drawDamageIndicator(Entity target, float partialTick, Vec3 cameraPos) {
		float lost = 1.0F;
		if (target instanceof LivingEntity living && living.getMaxHealth() > 1.0E-5F) {
			lost = 1.0F - living.getHealth() / living.getMaxHealth();
		}
		int red = (int) (Math.min(1.0F, lost * 2.0F) * 255);
		int green = (int) (Math.min(1.0F, 2.0F - lost * 2.0F) * 255);
		int color = 0xFF000000 | red << 16 | green << 8;
		AABB box = EspDraw.interpolatedBox(target, partialTick);
		if (lost < 1.0F) {
			double shrink = (1.0F - lost) * 0.5;
			box = box.deflate(shrink * box.getXsize(), shrink * box.getYsize(), shrink * box.getZsize());
		}
		EspDraw.box(box, color, 1.5F, 0x40, cameraPos);
	}
}
