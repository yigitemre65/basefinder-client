package com.emre.basefinder.util;

import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Savaş modüllerinin ortak hedef seçimi: hangi varlık türlerine vurulacağı modülün ayarlarında açılıp kapanır.
 * Kendine, ölülere, gözlemcilere ve yaratıcı moddaki oyunculara hiçbir ayarla vurulmaz.
 */
public final class TargetFilter {
	public final BooleanSetting players;
	public final BooleanSetting hostile;
	public final BooleanSetting passive;
	public final BooleanSetting villagers;
	public final BooleanSetting golems;
	public final BooleanSetting pets;
	public final BooleanSetting invisible;
	public final BooleanSetting armorStands;

	/** @param hostileOnlyDefault true ise varsayılan hedef yalnızca düşman moblardır (oyunculara kapalı) */
	public TargetFilter(Consumer<Setting<?>> register, boolean hostileOnlyDefault) {
		players = add(register, new BooleanSetting("t_players", "Hedef: oyuncular", !hostileOnlyDefault));
		hostile = add(register, new BooleanSetting("t_hostile", "Hedef: düşman moblar", true));
		passive = add(register, new BooleanSetting("t_passive", "Hedef: hayvanlar", false));
		villagers = add(register, new BooleanSetting("t_villagers", "Hedef: köylüler", false));
		golems = add(register, new BooleanSetting("t_golems", "Hedef: golemler", false));
		pets = add(register, new BooleanSetting("t_pets", "Hedef: evcil hayvanlar", false));
		invisible = add(register, new BooleanSetting("t_invisible", "Hedef: görünmezler", true));
		armorStands = add(register, new BooleanSetting("t_armorstands", "Hedef: zırh askıları", false));
	}

	private static BooleanSetting add(Consumer<Setting<?>> register, BooleanSetting setting) {
		register.accept(setting);
		return setting;
	}

	public boolean test(Entity entity) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer self = mc.player;
		if (entity == self || entity == mc.getCameraEntity() || !entity.isAlive() || entity.isRemoved()) {
			return false;
		}
		if (entity instanceof ArmorStand) {
			return armorStands.get();
		}
		if (!(entity instanceof LivingEntity living) || living.getHealth() <= 0) {
			return false;
		}
		if (entity.isInvisible() && !invisible.get()) {
			return false;
		}
		if (entity instanceof Player player) {
			return players.get() && !player.isSpectator() && !player.isCreative() && !Friends.protects(player);
		}
		if (entity instanceof TamableAnimal pet && pet.isTame()) {
			return pets.get();
		}
		if (entity instanceof Enemy) {
			return hostile.get();
		}
		if (entity instanceof AbstractVillager) {
			return villagers.get();
		}
		if (entity instanceof IronGolem) {
			return golems.get();
		}
		return passive.get();
	}

	/** Gözden range blok içindeki hedefler (kutunun en yakın noktasına göre), yakından uzağa. */
	public List<Entity> inRange(double range) {
		double rangeSq = range * range;
		return stream()
				.filter(e -> distanceSq(e) <= rangeSq)
				.sorted(Comparator.comparingDouble(TargetFilter::distanceSq))
				.toList();
	}

	public Stream<Entity> stream() {
		Minecraft mc = Minecraft.getInstance();
		return StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false).filter(this::test);
	}

	/** Gözden varlığın kutusundaki en yakın noktaya uzaklığın karesi (oyunun vuruş menzili de böyle ölçer). */
	public static double distanceSq(Entity entity) {
		return entity.getBoundingBox().distanceToSqr(Rotations.eyes());
	}
}
