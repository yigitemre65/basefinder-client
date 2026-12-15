package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import net.minecraft.world.item.Items;

import java.util.List;

/** İnci ve rüzgâr topu makroları; hepsi modülün tuşuna basınca bir kez çalışır. */
final class ThrowMacros {
	private ThrowMacros() {
	}

	/** Elindekini bırakmadan, baktığın yöne ender incisi atar. */
	static class KeyPearlModule extends ItemMacroModule {
		KeyPearlModule() {
			super("keypearl", "Key Pearl", "Tuşa basınca incisine geçip baktığın yöne atar ve geri döner");
		}

		@Override
		protected List<Step> steps() {
			return List.of(new Step(Items.ENDER_PEARL, null, false, 0));
		}
	}

	/** İnciyi ayağının dibine atar: kısa mesafeli kaçış / sıkışmadan kurtulma. */
	static class ShortPearlModule extends ItemMacroModule {
		private final IntSetting pitch = addSetting(new IntSetting("pitch", "Atış eğimi (derece, 90 = dik aşağı)", 90, 30, 90, 1));

		ShortPearlModule() {
			super("shortpearl", "Short Pearl", "Ender incisini ayağının dibine atar");
		}

		@Override
		protected List<Step> steps() {
			return List.of(new Step(Items.ENDER_PEARL, (float) pitch.get(), false, 0));
		}
	}

	/** Baktığın yöne rüzgâr topu atar. */
	static class KeyWindChargeModule extends ItemMacroModule {
		KeyWindChargeModule() {
			super("keywindcharge", "Key Wind Charge", "Tuşa basınca rüzgâr topuna geçip baktığın yöne atar ve geri döner");
		}

		@Override
		protected List<Step> steps() {
			return List.of(new Step(Items.WIND_CHARGE, null, false, 0));
		}
	}

	/** Rüzgâr topunu ayağının dibine atar (istenirse zıplayarak): topuz dalışı için yükselme. */
	static class ShortWindChargeModule extends ItemMacroModule {
		private final IntSetting pitch = addSetting(new IntSetting("pitch", "Atış eğimi (derece, 90 = dik aşağı)", 90, 30, 90, 1));
		private final BooleanSetting jump = addSetting(new BooleanSetting("jump", "Atarken zıpla", true));

		ShortWindChargeModule() {
			super("shortwindcharge", "Short Wind Charge", "Rüzgâr topunu ayağının dibine atarak seni havaya fırlatır");
		}

		@Override
		protected List<Step> steps() {
			return List.of(new Step(Items.WIND_CHARGE, (float) pitch.get(), jump.get(), 0));
		}
	}

	/**
	 * İnciyi yukarı atar, ardından rüzgâr topunu da yukarı atar: rüzgâr topu inciye çarpınca inci daha yükseğe çıkar ve
	 * düştüğü yere ışınlanırsın (topuz PvP'de yüksekten dalış için).
	 */
	static class PearlCatchModule extends ItemMacroModule {
		private final IntSetting pearlPitch = addSetting(new IntSetting("pearlpitch", "İnci eğimi (derece, -90 = dik yukarı)", -90, -90, 0, 1));
		private final IntSetting chargePitch = addSetting(new IntSetting("chargepitch", "Rüzgâr topu eğimi (derece)", -90, -90, 0, 1));
		private final IntSetting gap = addSetting(new IntSetting("gap", "İnci ile rüzgâr topu arası (ms)", 100, 0, 500, 10));

		PearlCatchModule() {
			super("pearlcatch", "Pearl Catch", "İnciyi ve ardından rüzgâr topunu yukarı atarak yüksekten ışınlanırsın");
		}

		@Override
		protected List<Step> steps() {
			return List.of(new Step(Items.ENDER_PEARL, (float) pearlPitch.get(), false, gap.get()),
					new Step(Items.WIND_CHARGE, (float) chargePitch.get(), false, 0));
		}
	}
}
