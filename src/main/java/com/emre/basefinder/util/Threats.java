package com.emre.basefinder.util;

import com.emre.basefinder.crystal.CrystalDamage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Oyuncuyu bir sonraki anda öldürebilecek tehditlerin tahmini (AutoTotem'in "tehlike" hızlanması ve Predict Double
 * Hand için). Kristal ve dolu doğma çapası için gerçek patlama hasarı hesaplanır (bkz. CrystalDamage; çapa patlaması
 * kristalden biraz zayıftır, hesap güvenli tarafta kalır). Topuzla dalış: yakında, üstünde, düşen ve elinde topuz
 * olan bir oyuncu.
 */
public final class Threats {
	private Threats() {
	}

	/** Etraftaki tek bir tehdidin vereceği en yüksek tahmini hasar (can + emicilik ile karşılaştırılır). */
	public static float worstExplosion(double range, boolean crystals, boolean anchors) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		float worst = 0.0F;
		if (crystals) {
			for (Entity entity : mc.level.entitiesForRendering()) {
				if (entity instanceof EndCrystal crystal && crystal.distanceToSqr(player) <= range * range) {
					worst = Math.max(worst, CrystalDamage.damage(mc.level, player, crystal.position()));
				}
			}
		}
		// Çapa yalnızca doğma noktası olarak çalışmadığı boyutlarda (Nether dışında) patlar
		if (anchors && !mc.level.environmentAttributes().getDimensionValue(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS)) {
			int r = (int) Math.ceil(range);
			for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-r, -r, -r), player.blockPosition().offset(r, r, r))) {
				BlockState state = mc.level.getBlockState(pos);
				if (state.is(Blocks.RESPAWN_ANCHOR) && state.getValue(RespawnAnchorBlock.CHARGE) > 0) {
					worst = Math.max(worst, CrystalDamage.damage(mc.level, player, Vec3.atCenterOf(pos)));
				}
			}
		}
		return worst;
	}

	/**
	 * Yakındaki bir oyuncu topuzla üstüne dalıyor mu? Topuzcular çoğu zaman vurmadan hemen önce topuza geçer (düşerken
	 * elde kılıç ya da başka bir şey görünür); bu yüzden üstünden hızla düşen oyuncu, elinde ne olursa olsun tehdit
	 * sayılır. Hız istemcide konumdan ölçülür: başka oyuncuların hareket ve düşme mesafesi istemcide güvenilir değil.
	 */
	public static boolean maceDive(double range) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer self = mc.player;
		for (Player other : mc.level.players()) {
			if (other == self || !other.isAlive() || other.distanceToSqr(self) > range * range) {
				continue;
			}
			double drop = other.getY() - other.yo;
			boolean above = other.getY() > self.getY() + 1.5;
			boolean falling = drop < -0.3 || other.getDeltaMovement().y < -0.3 || other.fallDistance > 1.5;
			// Tick'te 0,6 bloktan hızlı düşüş: aşağı yukarı 4 blok yüksekten düşmüş, topuz vuruşu artık öldürücü
			boolean fastFall = drop < -0.6;
			if (above && falling && (other.getMainHandItem().is(Items.MACE) || fastFall)) {
				return true;
			}
		}
		return false;
	}

	/** Bu hasar oyuncuyu öldürür mü (emicilik dahil)? */
	public static boolean lethal(float damage) {
		LocalPlayer player = Minecraft.getInstance().player;
		return damage >= player.getHealth() + player.getAbsorptionAmount();
	}
}
