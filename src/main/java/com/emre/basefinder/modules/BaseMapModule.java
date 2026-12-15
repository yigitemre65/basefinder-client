package com.emre.basefinder.modules;

import com.emre.basefinder.gui.SiteMapScreen;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/**
 * Base Haritası'nı açan tuş: modül açılınca haritayı açar ve hemen kapanır (açık kalan bir durumu yoktur).
 * Harita, Base Finder'ın kalıcı hafızasını gösterir.
 */
public class BaseMapModule extends Module {
	private final BaseFinderModule baseFinder;

	public BaseMapModule(BaseFinderModule baseFinder) {
		super("basemap", "Base Haritası", "Base Finder'ın bulup hatırladığı bütün yerleri kuşbakışı haritada gösterir",
				Category.FINDER, InputConstants.KEY_COMMA);
		this.baseFinder = baseFinder;
	}

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	protected void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null && mc.player != null) {
			// Base Finder kapalıyken de hafıza okunabilsin: bu dünyanın kaydı açılır
			baseFinder.memory().open(mc, mc.level);
			mc.gui.setScreen(new SiteMapScreen(mc.gui.screen(), baseFinder.memory()));
		}
		setEnabled(false);
	}
}
