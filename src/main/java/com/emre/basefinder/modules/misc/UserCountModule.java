package com.emre.basefinder.modules.misc;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.util.UserCount;
import net.minecraft.client.Minecraft;

/** Anonim kullanıcı sayımının açma/kapama düğmesi (bkz. UserCount). Varsayılan olarak açıktır; kapalıyken hiçbir şey gönderilmez. */
public class UserCountModule extends Module {
	public UserCountModule() {
		super("usercount", "Kullanıcı Sayımı", "Kaç kişinin kullandığını saymak için anonim sinyal gönderir; kapatınca hiçbir şey gönderilmez", Category.MISC, NO_KEY);
	}

	@Override
	public boolean enabledByDefault() {
		return true;
	}

	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	public void onTick(Minecraft mc) {
		UserCount.tick(mc);
	}

	@Override
	protected void onDisable() {
		UserCount.leave();
	}
}
