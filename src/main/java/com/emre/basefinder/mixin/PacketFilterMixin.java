package com.emre.basefinder.mixin;

import com.emre.basefinder.module.ModuleManager;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sunucuyla konuşulan paketleri modüllere sorar. Tek oyunculuda dahili sunucunun da aynı JVM'de kendi
 * {@link Connection}'ı var; yalnızca sunucudan paket alan (CLIENTBOUND) uç, yani oyuncunun tarafı süzülür.
 */
@Mixin(Connection.class)
public abstract class PacketFilterMixin {
	@Shadow
	public abstract PacketFlow getReceiving();

	/** Modüllere sorulacaksa yönetici; sunucu tarafında ya da oyun açılırken (yönetici henüz yokken) null. */
	@Unique
	private @Nullable ModuleManager basefinder$filter() {
		return getReceiving() == PacketFlow.CLIENTBOUND ? ModuleManager.instance() : null;
	}

	/**
	 * Giden her paketin geçtiği tek yer: bütün send() türleri, bağlantı kurulana kadar bekletilenler ve el sıkışma
	 * paketi buraya gelir. send() sarılsaydı el sıkışma kaçardı; doSendPacket ise ağ thread'inde çalışır. Dinleyici
	 * değişmeden aktarılır, yani modül paketi değiştirse de gönderim sonucunu alır.
	 */
	@WrapMethod(method = "sendPacket")
	private void basefinder$filterOutgoing(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush, Operation<Void> original) {
		ModuleManager modules = basefinder$filter();
		Packet<?> outgoing = modules == null ? packet : modules.filterOutgoing(packet);
		if (outgoing != null) {
			original.call(outgoing, listener, flush);
		}
	}

	/**
	 * Gelen paket dinleyicisine verilmeden hemen önce, ağ thread'inde. Ana thread'e aktarma dinleyicinin içinde olur,
	 * oradaki ikinci işleme buradan geçmez; demet (bundle) de henüz açılmadığından tek paket olarak görülür.
	 */
	@WrapWithCondition(
			method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;genericsFtw(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;)V"))
	private boolean basefinder$filterIncoming(Packet<?> packet, PacketListener listener) {
		ModuleManager modules = basefinder$filter();
		return modules == null || !modules.blocksIncoming(packet);
	}
}
