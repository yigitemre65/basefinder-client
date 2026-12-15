package com.emre.basefinder.mixin;

import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.modules.AutoTotemModule;
import com.emre.basefinder.modules.NotificationsModule;
import com.emre.basefinder.printer.ForcedSneak;
import com.emre.basefinder.printer.ServerLook;
import com.emre.basefinder.util.Rotations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
	/** Yeme neden kesildi: çağıran yer Pro PvP loguna yazılır (sunucu bayrağı mı, slot değişimi mi, başka modül mü). */
	@Inject(method = "stopUsingItem", at = @At("HEAD"))
	private void basefinder$stopUsingItem(CallbackInfo ci) {
		com.emre.basefinder.modules.pvp.ProPvpModule.onStopUsingItem();
	}

	@Shadow
	private float yRotLast;
	@Unique
	private float basefinder$realYaw;
	@Unique
	private float basefinder$realPitch;
	@Unique
	private boolean basefinder$swapped;

	/**
	 * Ekranın ortasında büyüyen totem animasyonu. Oyun bunu yalnızca sunucu "bu oyuncunun totemi kullanıldı" dediğinde
	 * başlatır; patlamayı efektlere bakıp tahmin etmekten güvenilirdir (sunucu efektleri değiştirse de çalışır).
	 */
	@Inject(method = "displayItemActivation", at = @At("HEAD"))
	private void basefinder$onTotemUsed(ItemStack itemStack, CallbackInfo ci) {
		AutoTotemModule.onTotemPopped();
		NotificationsModule.onTotemUsed();
	}

	/**
	 * Hareket paketi hazırlanırken: önce modüller (onPreMotion) bu tick'in bakışını isteyebilir, sonra paket o bakışla
	 * gönderilir. Bakış iki kaynaktan gelir: yazıcının uzun süreli bakışı (bkz. ServerLook) ya da savaş / kazma
	 * modüllerinin bir tick'lik isteği (bkz. Rotations.faceServer). Paket gönderilir gönderilmez gerçek bakış geri konur.
	 */
	@Inject(method = "sendPosition", at = @At("HEAD"))
	private void basefinder$beforeMotion(CallbackInfo ci) {
		ModuleManager modules = ModuleManager.instance();
		if (modules != null) {
			modules.onPreMotion(Minecraft.getInstance());
		}
		LocalPlayer self = (LocalPlayer) (Object) this;
		basefinder$swapped = ServerLook.isActive() || Rotations.hasPending();
		if (!basefinder$swapped) {
			return;
		}
		basefinder$realYaw = self.getYRot();
		basefinder$realPitch = self.getXRot();
		if (ServerLook.isActive()) {
			self.setYRot(ServerLook.yaw());
			self.setXRot(ServerLook.pitch());
			if (ServerLook.consumeResend()) {
				// Son yollanan bakış sunucuda silinmiş olabilir: farklı görünsün ki bu pakette yeniden yollansın
				yRotLast = ServerLook.yaw() + 1.0F;
			}
		} else {
			// Yaw sarılmadan sürekli kalsın: gerçek yaw'a en yakın eşdeğer açı gönderilir
			self.setYRot(basefinder$realYaw + Mth.wrapDegrees(Rotations.pendingYaw() - basefinder$realYaw));
			self.setXRot(Rotations.pendingPitch());
		}
	}

	/** Yazıcı bir yerleştirmeyi eğilerek hesaplarken / tıklarken (bkz. ForcedSneak). */
	@Inject(method = "isShiftKeyDown", at = @At("HEAD"), cancellable = true)
	private void basefinder$forcedSneak(CallbackInfoReturnable<Boolean> cir) {
		if (ForcedSneak.isActive()) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "sendPosition", at = @At("TAIL"))
	private void basefinder$afterMotion(CallbackInfo ci) {
		LocalPlayer self = (LocalPlayer) (Object) this;
		Rotations.onSent(self.getYRot(), self.getXRot());
		if (basefinder$swapped) {
			self.setYRot(basefinder$realYaw);
			self.setXRot(basefinder$realPitch);
			basefinder$swapped = false;
		}
		Rotations.runQueued();
		ModuleManager modules = ModuleManager.instance();
		if (modules != null) {
			modules.onPostMotion(Minecraft.getInstance());
		}
	}
}
