package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.donut.DonutChat;
import com.emre.basefinder.donut.DonutWheel;
import com.emre.basefinder.gui.WheelScreen;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Keybinds;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * Tuşa (varsayılan Sol Alt) basılı tutunca açılan komut çarkı: fareyi bir dilime götürüp tuşu bırakınca o dilimin
 * eylemi çalışır. Sık kullanılan komutlar (/home, /rtp) ve modül açma/kapama tek tuşta toplanır.
 *
 * Modülün kendi tuşu özelliği açıp kapatır; çarkın ayrı bir "basılı tut" tuşu vardır. Dilimler /wheel komutuyla
 * ya da config/basefinder/wheel.txt dosyasından düzenlenir.
 */
public class DonutWheelModule extends Module {
	private final ModuleManager modules;
	private final DonutWheel wheel = new DonutWheel();
	private final KeyMapping holdKey = Keybinds.register("wheelhold", InputConstants.KEY_LALT);
	/**
	 * Çark, tuş bir kez bırakılmadan yeniden açılmaz: dilime tıklayarak seçince tuş hâlâ basılıdır ve çark kapanır
	 * kapanmaz yeniden açılırdı.
	 */
	private boolean armed = true;

	public DonutWheelModule(ModuleManager modules) {
		super("donutwheel", "Donut Çarkı", "Tuşa (varsayılan Sol Alt) basılı tutunca komut ve modül çarkını açar (/wheel ile düzenlenir)",
				Category.MISC, InputConstants.UNKNOWN.getValue());
		this.modules = modules;
	}

	public DonutWheel wheel() {
		return wheel;
	}

	@Override
	public void onTick(Minecraft mc) {
		// Bir ekran açıkken oyun bütün tuşları bırakılmış sayar; o sırada kilit açılırsa çark kapanır kapanmaz yeniden açılırdı
		if (mc.gui.screen() != null) {
			return;
		}
		if (!holdKey.isDown()) {
			armed = true;
		} else if (armed && mc.player != null) {
			armed = false;
			mc.gui.setScreen(new WheelScreen(this, holdKey));
		}
	}

	/** Dilimin eylemini çalıştırır: modülü açıp kapatır ya da komutu / mesajı gönderir. */
	public void run(DonutWheel.Entry entry) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		String moduleId = entry.moduleId();
		if (moduleId == null) {
			DonutChat.send(player, entry.action());
			return;
		}
		for (Module module : modules.all()) {
			if (module.id().equalsIgnoreCase(moduleId)) {
				modules.toggle(module);
				return;
			}
		}
		player.sendSystemMessage(Component.literal(Lang.t("§d[Donut Çarkı] §f\"") + moduleId + Lang.t("\" adında bir modül yok; liste için /bf")));
	}
}
