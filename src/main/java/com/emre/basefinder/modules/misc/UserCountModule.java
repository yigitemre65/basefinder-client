package com.emre.basefinder.modules.misc;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.util.UserCount;
import net.minecraft.client.Minecraft;

/** Anonim kullanıcı sayımı (bkz. UserCount). Her zaman açıktır; menüde ne gönderildiği okunabilsin diye görünür. */
public class UserCountModule extends Module {
	public UserCountModule() {
		super("usercount", "Kullanıcı Sayımı", "Kaç kişinin kullandığını saymak için anonim sinyal gönderir; her zaman açıktır", Category.MISC, NO_KEY);
	}

	@Override
	public boolean enabledByDefault() {
		return true;
	}

	@Override
	public boolean alwaysOn() {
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
}
