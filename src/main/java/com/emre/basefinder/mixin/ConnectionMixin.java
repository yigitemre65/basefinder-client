package com.emre.basefinder.mixin;

import com.emre.basefinder.module.ModuleManager;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bütün ağ trafiği buradan geçer: giden paketler modüllere sorulur (değiştirilebilir ya da hiç gönderilmeyebilir),
 * gelen paketler işlenmeden önce modüllere gösterilir (bkz. Module.onSendPacket / onReceivePacket).
 */
@Mixin(Connection.class)
public class ConnectionMixin {
	@Unique
	private boolean basefinder$sentPositionThisTick;

	@Shadow
	private void sendPacket(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush) {
	}

	/**
	 * Sunucu bir tick'te yalnızca bir konum paketi kabul eder, ikincisinde bağlantıyı keser. Bazı modüller (Blink,
	 * Step, Criticals, MaceDMG, ArrowDMG, AntiCactus) aynı tick'te birden çok konum gönderir: ikinciden önce araya
	 * "tick bitti" paketi konur, sunucu her birini ayrı tick sayar.
	 */
	@Inject(method = "doSendPacket(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"))
	private void basefinder$splitPositionPackets(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
		if (packet instanceof ServerboundClientTickEndPacket) {
			basefinder$sentPositionThisTick = false;
		} else if (packet instanceof ServerboundMovePlayerPacket move && move.hasPosition()) {
			if (basefinder$sentPositionThisTick) {
				sendPacket(ServerboundClientTickEndPacket.INSTANCE, null, false);
			}
			basefinder$sentPositionThisTick = true;
		}
	}

	@WrapMethod(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V")
	private void basefinder$filterOutgoing(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush, Operation<Void> original) {
		ModuleManager modules = ModuleManager.instance();
		Packet<?> filtered = modules == null ? packet : modules.filterOutgoing(packet);
		if (filtered != null) {
			original.call(filtered, listener, flush);
		}
	}

	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/network/Connection;genericsFtw(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;)V",
					ordinal = 0),
			cancellable = true)
	private void basefinder$filterIncoming(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
		ModuleManager modules = ModuleManager.instance();
		if (modules != null && modules.blocksIncoming(packet)) {
			ci.cancel();
		}
	}
}
