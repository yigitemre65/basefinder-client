package com.emre.basefinder.modules.misc;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.util.UpdateCheck;
import net.minecraft.client.Minecraft;

/** Yeni sürüm haberi (bkz. UpdateCheck). Varsayılan olarak açıktır, kapatılabilir. */
public class UpdateNotifierModule extends Module {
	public UpdateNotifierModule() {
		super("updatenotifier", "Güncelleme Bildirimi", "Yeni BaseFinder sürümü çıkınca sohbetinde haber verir", Category.MISC, NO_KEY);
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
		UpdateCheck.tick(mc);
	}
}
