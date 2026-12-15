package com.emre.basefinder.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Yalnızca senin ekranında görünen, oyuncunun bir kopyası (Blink ve Freecam benzeri modüllerde "sunucunun seni
 * gördüğü yer"). Sunucuda yoktur; negatif kimlik numarası sunucudan gelen varlıklarla çakışmaz.
 */
public class FakePlayer extends RemotePlayer {
	private final LocalPlayer source;
	private @Nullable PlayerInfo info;

	public FakePlayer() {
		super(Minecraft.getInstance().level, Minecraft.getInstance().player.getGameProfile());
		source = Minecraft.getInstance().player;
		setId(ThreadLocalRandom.current().nextInt(Integer.MIN_VALUE, 0));
		setUUID(UUID.randomUUID());
		copyPosition(source);
		getInventory().replaceWith(source.getInventory());
		getAttributes().assignAllValues(source.getAttributes());
		yHeadRot = source.yHeadRot;
		yBodyRot = source.yBodyRot;
		Minecraft.getInstance().level.addEntity(this);
	}

	@Override
	protected @Nullable PlayerInfo getPlayerInfo() {
		if (info == null) {
			info = Minecraft.getInstance().getConnection().getPlayerInfo(getGameProfile().id());
		}
		return info;
	}

	@Override
	protected void doPush(Entity entity) {
	}

	public void despawn() {
		discard();
	}

	/** Gerçek oyuncuyu kopyanın durduğu yere geri koyar. */
	public void resetPlayerPosition() {
		source.snapTo(getX(), getY(), getZ(), getYRot(), getXRot());
	}
}
