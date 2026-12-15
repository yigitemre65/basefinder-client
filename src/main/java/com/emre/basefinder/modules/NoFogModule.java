package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.level.material.FogType;

/**
 * Ortam sisini kaldırır: Nether'da görüş birkaç chunk yerine çizim mesafesine kadar açılır, lavın ve suyun içinde
 * etraf görünür. Çizim mesafesinin ucundaki sis (chunk'ların bittiği yeri gizleyen) yerinde kalır.
 * Körlük ve karanlık etkilerinin sisi kaldırılmaz (bkz. FogRendererMixin).
 */
public class NoFogModule extends Module {
	private static NoFogModule instance;

	private final BooleanSetting air = addSetting(new BooleanSetting("air", "Hava / Nether sisi", true));
	private final BooleanSetting lava = addSetting(new BooleanSetting("lava", "Lav içinde", true));
	private final BooleanSetting water = addSetting(new BooleanSetting("water", "Su içinde", false));

	public NoFogModule() {
		super("nofog", "Sis Yok", "Nether sisini ve lav/su içindeki bulanıklığı kaldırır",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
		instance = this;
	}

	/** Kameranın içinde bulunduğu ortamın sisi kaldırılsın mı? */
	public static boolean removes(FogType type) {
		NoFogModule module = instance;
		if (module == null || !module.isEnabled()) {
			return false;
		}
		return switch (type) {
			case LAVA -> module.lava.get();
			case WATER -> module.water.get();
			case POWDER_SNOW -> false;
			default -> module.air.get();
		};
	}
}
