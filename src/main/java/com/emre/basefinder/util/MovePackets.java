package com.emre.basefinder.util;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

/** Hareket paketlerinin bir alanı değiştirilmiş kopyaları (paketler değiştirilemez). */
public final class MovePackets {
	private MovePackets() {
	}

	public static ServerboundMovePlayerPacket withOnGround(ServerboundMovePlayerPacket packet, boolean onGround) {
		boolean hc = packet.horizontalCollision();
		if (packet instanceof ServerboundMovePlayerPacket.PosRot) {
			return new ServerboundMovePlayerPacket.PosRot(packet.getX(0.0), packet.getY(0.0), packet.getZ(0.0), packet.getYRot(0.0F), packet.getXRot(0.0F), onGround, hc);
		}
		if (packet instanceof ServerboundMovePlayerPacket.Pos) {
			return new ServerboundMovePlayerPacket.Pos(packet.getX(0.0), packet.getY(0.0), packet.getZ(0.0), onGround, hc);
		}
		if (packet instanceof ServerboundMovePlayerPacket.Rot) {
			return new ServerboundMovePlayerPacket.Rot(packet.getYRot(0.0F), packet.getXRot(0.0F), onGround, hc);
		}
		return new ServerboundMovePlayerPacket.StatusOnly(onGround, hc);
	}

	public static ServerboundMovePlayerPacket withRotation(ServerboundMovePlayerPacket packet, float yaw, float pitch) {
		boolean ground = packet.isOnGround();
		boolean hc = packet.horizontalCollision();
		if (packet.hasPosition()) {
			return new ServerboundMovePlayerPacket.PosRot(packet.getX(0.0), packet.getY(0.0), packet.getZ(0.0), yaw, pitch, ground, hc);
		}
		return new ServerboundMovePlayerPacket.Rot(yaw, pitch, ground, hc);
	}
}
