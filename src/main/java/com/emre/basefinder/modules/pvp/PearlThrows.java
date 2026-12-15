package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.util.LagWatch;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.Swing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * Pearl fiziği (her tick yerçekimi 0.03, sürtünme 0.99, hız 1.5 + oyuncunun hızı) ve atışın kendisi.
 * DonutSMP'de sıra önemli: bakış önce bir hareket paketiyle gider, atış bir sonraki tick o tick'in hareket paketinden önce
 * yapılır. Hareket paketinden sonra atılan ya da bakışı yalnızca eşya kullanma paketinde giden pearl varmıyor.
 */
final class PearlThrows {
	private static final double SPEED = 1.5;
	private static final double GRAVITY = 0.03;
	private static final double DRAG = 0.99;
	private static final int MAX_FLIGHT_TICKS = 200;

	record Throw(float yaw, float pitch, Vec3 landing) {
	}

	private PearlThrows() {
	}

	/** Oyuncunun attığı bir pearl hâlâ uçuyor: ikincisi atılırsa iki kez ışınlanır, biri boşa gider. */
	static boolean ownPearlInFlight(ClientLevel level, LocalPlayer player) {
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof ThrownEnderpearl pearl && pearl.getOwner() == player) {
				return true;
			}
		}
		return false;
	}

	/** Hotbar'daki pearl'ü verilen açıyla kullanır; kamera yerinde kalır. Dönüş: atıştan önce seçili olan slot. */
	static int useAimed(Minecraft mc, LocalPlayer player, int slot, Throw chosen) {
		LagWatch.onPearlThrown(chosen.landing());
		Rotations.faceServer(chosen.yaw(), chosen.pitch());
		int previous = player.getInventory().getSelectedSlot();
		player.getInventory().setSelectedSlot(slot);
		// Eşya kullanma paketi bakışı kendi içinde taşır; paket hazırlanırken bakış atış açısına alınır, kamera yerinde kalır
		float realYaw = player.getYRot();
		float realPitch = player.getXRot();
		player.setYRot(realYaw + Mth.wrapDegrees(chosen.yaw() - realYaw));
		player.setXRot(chosen.pitch());
		boolean used = mc.gameMode.useItem(player, InteractionHand.MAIN_HAND).consumesAction();
		player.setYRot(realYaw);
		player.setXRot(realPitch);
		if (used) {
			Swing.interact(player, InteractionHand.MAIN_HAND);
		}
		return previous;
	}

	/** Pearl'ün düşeceği yer (blok ya da başka oyuncu); dünyanın dışına düşüyorsa null. */
	static @Nullable Vec3 simulate(ClientLevel level, LocalPlayer player, float yaw, float pitch) {
		float yawRad = yaw * Mth.DEG_TO_RAD;
		float pitchRad = pitch * Mth.DEG_TO_RAD;
		Vec3 velocity = new Vec3(-Mth.sin(yawRad) * Mth.cos(pitchRad), -Mth.sin(pitchRad), Mth.cos(yawRad) * Mth.cos(pitchRad))
				.normalize().scale(SPEED);
		Vec3 motion = player.getDeltaMovement();
		velocity = velocity.add(motion.x, player.onGround() ? 0.0 : motion.y, motion.z);
		return flight(level, new Vec3(player.getX(), player.getEyeY() - 0.1, player.getZ()), velocity, player);
	}

	/** Verilen konum ve hızdaki pearl'ün düşeceği yer; ignore (atan oyuncu) çarpışmaya katılmaz. */
	static @Nullable Vec3 flight(ClientLevel level, Vec3 start, Vec3 startVelocity, @Nullable Entity ignore) {
		Vec3 velocity = startVelocity;
		Vec3 position = start;
		for (int tick = 0; tick < MAX_FLIGHT_TICKS; tick++) {
			velocity = velocity.add(0.0, -GRAVITY, 0.0).scale(DRAG);
			Vec3 next = position.add(velocity);
			BlockHitResult block = level.clip(new ClipContext(position, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
			Vec3 end = block.getType() == HitResult.Type.MISS ? next : block.getLocation();
			for (Player other : level.players()) {
				if (other == ignore || !other.isAlive() || other.isSpectator()) {
					continue;
				}
				AABB box = other.getBoundingBox().inflate(0.3);
				var entityHit = box.clip(position, end);
				if (entityHit.isPresent()) {
					return entityHit.get();
				}
			}
			if (block.getType() != HitResult.Type.MISS) {
				return block.getLocation();
			}
			position = next;
			if (position.y < level.getMinY()) {
				return null;
			}
		}
		return null;
	}

	static boolean unsafe(ClientLevel level, Vec3 landing) {
		BlockPos pos = BlockPos.containing(landing);
		return level.getFluidState(pos).is(FluidTags.LAVA) || level.getFluidState(pos.below()).is(FluidTags.LAVA)
				|| level.getFluidState(pos.above()).is(FluidTags.LAVA);
	}

	/** from noktasından to noktasına bakan yaw. */
	static float yawTowards(Vec3 from, Vec3 to) {
		return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90.0F;
	}

	static double horizontalDistance(Vec3 a, Vec3 b) {
		double dx = a.x - b.x;
		double dz = a.z - b.z;
		return Math.sqrt(dx * dx + dz * dz);
	}
}
