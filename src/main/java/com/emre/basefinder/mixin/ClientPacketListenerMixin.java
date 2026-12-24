package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.AutoTotemModule;
import com.emre.basefinder.printer.ServerLook;
import com.emre.basefinder.render.TpsTracker;
import com.emre.basefinder.scan.StorageMemory;
import com.emre.basefinder.signal.SoundTrail;
import com.emre.basefinder.util.CombatLog;
import com.emre.basefinder.util.LagWatch;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerLookAtPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.level.block.LevelEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
	/**
	 * Sunucunun oyun zamanı paketi: TPS tahmini için (bkz. TpsTracker). TAIL kullanılır: paket önce ağ thread'inde
	 * gelir ve ana thread'e aktarılırken metot istisnayla erken çıkar; sona yalnızca ana thread'deki asıl işleme ulaşır.
	 */
	@Inject(method = "handleSetTime", at = @At("TAIL"))
	private void basefinder$trackTps(ClientboundSetTimePacket packet, CallbackInfo ci) {
		TpsTracker.onServerTime(packet.gameTime());
	}

	@Unique
	private static long basefinder$lastTimeArrival;

	/**
	 * Zaman paketi ağdan geldiği an (HEAD, ağ thread'i; ana thread'deki ikinci çağrı sayılmaz): oyunun kendi takılması
	 * bu ölçümü bozmasın, aradaki boşluk yalnızca sunucu / internet gecikmesini göstersin (bkz. LagWatch).
	 */
	@Inject(method = "handleSetTime", at = @At("HEAD"))
	private void basefinder$timeArrived(ClientboundSetTimePacket packet, CallbackInfo ci) {
		if (Minecraft.getInstance().isSameThread()) {
			return;
		}
		long now = System.currentTimeMillis();
		if (basefinder$lastTimeArrival != 0) {
			LagWatch.onServerTime(now - basefinder$lastTimeArrival);
		}
		basefinder$lastTimeArrival = now;
	}

	/** Yer Altı İzleri'nin ses izi: konumlu ses, blok olayı ve dünya olayı paketleri (bkz. SoundTrail). TAIL: yukarıdaki gibi. */
	@Inject(method = "handleSoundEvent", at = @At("TAIL"))
	private void basefinder$hearSound(ClientboundSoundPacket packet, CallbackInfo ci) {
		SoundTrail.onSound(packet.getSound(), packet.getSource(), packet.getX(), packet.getY(), packet.getZ());
	}

	/** Ana iş parçacığında, konum uygulanmadan önce: fark bu anda ölçülebilir (paket önce ağ iş parçacığından da geçer). */
	@Inject(method = "handleMovePlayer", at = @At("HEAD"))
	private void basefinder$serverPositionArrived(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		if (Minecraft.getInstance().isSameThread()) {
			LagWatch.onServerPosition(packet);
		}
	}

	/** Sunucu oyuncuyu ışınladı / döndürdü: yazıcının sunucuya bildirdiği bakış silindi (bkz. ServerLook). TAIL: yukarıdaki gibi. */
	@Inject(method = "handleMovePlayer", at = @At("TAIL"))
	private void basefinder$serverMovedPlayer(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		ServerLook.onServerMovedPlayer();
	}

	@Inject(method = "handleRotatePlayer", at = @At("TAIL"))
	private void basefinder$serverRotatedPlayer(ClientboundPlayerRotationPacket packet, CallbackInfo ci) {
		ServerLook.onServerMovedPlayer();
	}

	@Inject(method = "handleLookAt", at = @At("TAIL"))
	private void basefinder$serverTurnedPlayer(ClientboundPlayerLookAtPacket packet, CallbackInfo ci) {
		ServerLook.onServerMovedPlayer();
	}

	/** Envanter slotu bildirimleri: totem patlayınca sol el boşalır boşalmaz yenisi alınsın (bkz. AutoTotemModule). TAIL: yukarıdaki gibi. */
	@Inject(method = "handleContainerSetSlot", at = @At("TAIL"))
	private void basefinder$slotSet(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
		AutoTotemModule.onInventoryPacket();
	}

	@Inject(method = "handleSetPlayerInventory", at = @At("TAIL"))
	private void basefinder$inventorySet(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
		AutoTotemModule.onInventoryPacket();
	}

	@Inject(method = "handleContainerContent", at = @At("TAIL"))
	private void basefinder$contentSet(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
		AutoTotemModule.onInventoryPacket();
	}

	/** Dövüş kaydı: bana gelen hasar ve totem patlamaları (bkz. CombatLog). TAIL: yukarıdaki gibi. */
	@Inject(method = "handleDamageEvent", at = @At("TAIL"))
	private void basefinder$damageEvent(ClientboundDamageEventPacket packet, CallbackInfo ci) {
		CombatLog.onDamageEvent(packet);
	}

	@Inject(method = "handleEntityEvent", at = @At("TAIL"))
	private void basefinder$entityEvent(ClientboundEntityEventPacket packet, CallbackInfo ci) {
		CombatLog.onEntityEvent(packet);
		com.emre.basefinder.modules.pvp.ProPvpModule.onEntityEvent(packet);
	}

	@Inject(method = "handleBlockEvent", at = @At("TAIL"))
	private void basefinder$hearBlockEvent(ClientboundBlockEventPacket packet, CallbackInfo ci) {
		SoundTrail.onBlockEvent(packet.getPos(), packet.getBlock());
	}

	@Inject(method = "handleLevelEvent", at = @At("TAIL"))
	private void basefinder$hearLevelEvent(ClientboundLevelEventPacket packet, CallbackInfo ci) {
		if (!packet.isGlobalEvent()) {
			SoundTrail.onLevelEvent(packet.getType(), packet.getPos(), packet.getData());
			// Başkası bir bloğu kırdı: depoysa gerçekten gitti (gizleyen eklentiler kırılma efekti göndermez)
			if (packet.getType() == LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK) {
				StorageMemory.forget(packet.getPos());
			}
		}
	}
}
