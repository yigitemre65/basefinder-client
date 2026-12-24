package com.emre.basefinder.mixin;

import com.emre.basefinder.modules.AutoDigModule;
import com.emre.basefinder.modules.AutoRaidModule;
import com.emre.basefinder.modules.CrystalMacroModule;
import com.emre.basefinder.modules.FreecamModule;
import com.emre.basefinder.modules.PvpModule;
import com.emre.basefinder.modules.pvp.FriendsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Freecam'de tıklamalar hâlâ oyuncunun (görmediğin) bakış yönüne gider.
 * Yanlışlıkla bir şeye vurmamak için oyuncu etkileşimleri kapatılır; Freecam'in "Sol tıkla kazmaya devam et" ayarı açıksa
 * basılı sol tuş yalnızca blok kazmayı sürdürür (continueAttack), vuruş/eşya kullanımı yine kapalıdır.
 */
@Mixin(Minecraft.class)
public class MinecraftMixin {
	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void basefinder$blockAttack(CallbackInfoReturnable<Boolean> cir) {
		if (FreecamModule.isActive()) {
			FreecamModule.onAttackClick();
			cir.setReturnValue(false);
		}
	}

	// Kristal Makrosu sağ tıkı üstlendiyse (obsidyen + kristal + patlatma) oyunun kendi sağ tıkı çalışmaz.
	// Throw ise oyunun tıklamasına ek kullanımlar yapar.
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void basefinder$blockUse(CallbackInfo ci) {
		Minecraft self = (Minecraft) (Object) this;
		if (FreecamModule.isActive()
				|| CrystalMacroModule.onUseKey(self)
				|| PvpModule.onUseKey(self)) {
			ci.cancel();
		}
	}

	@Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
	private void basefinder$blockPick(CallbackInfo ci) {
		if (FreecamModule.isActive() || FriendsModule.onMiddleClick((Minecraft) (Object) this)) {
			ci.cancel();
		}
	}

	/**
	 * Oyun her tick, sol tuş basılı değilse süren blok kırmayı iptal eder. Oto Kazı kırmayı tuşsuz sürdürdüğü için
	 * o kazarken bu adım atlanır; yoksa kırma her tick sıfırdan başlar ve blok hiç kırılmaz.
	 */
	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void basefinder$keepAutoDigBreaking(boolean down, CallbackInfo ci) {
		if (AutoDigModule.isDigging()) {
			ci.cancel();
		}
	}

	/**
	 * Oyun her tick, sağ tuş basılı değilse süren eşya kullanımını bırakır. Oto Raid şişeyi tuşsuz içtiği için
	 * o içerken bu adım atlanır; yoksa içme ilk tick'te kesilir.
	 */
	@Redirect(method = "handleKeybinds", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;releaseUsingItem(Lnet/minecraft/world/entity/player/Player;)V"))
	private void basefinder$keepAutoRaidDrinking(MultiPlayerGameMode gameMode, Player player) {
		if (!AutoRaidModule.isDrinking()) {
			gameMode.releaseUsingItem(player);
		}
	}

	/**
	 * Metodu iptal etmek yerine "tuş bırakıldı" gibi davran: devam eden blok kırma düzgünce durur. Kazma izinliyse
	 * tuş durumu olduğu gibi geçer; oyun oyuncunun gözünden (kameradan değil) seçilen bloğu kazar.
	 */
	@ModifyVariable(method = "continueAttack", at = @At("HEAD"), argsOnly = true)
	private boolean basefinder$stopBreaking(boolean down) {
		if (FreecamModule.miningPaused()) {
			// Kırma arası bekleme ya da sunucunun son kırmayı onaylaması bekleniyor
			return false;
		}
		if (FreecamModule.holdsAttack()) {
			// Freecam açılırken sol tık basılıydı: tuş bırakılsa da kazma sürer (ekran açıkken durur)
			return ((Minecraft) (Object) this).gui.screen() == null;
		}
		return down && (!FreecamModule.isActive() || FreecamModule.allowsMining());
	}
}
