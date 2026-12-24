package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.gui.Theme;
import com.emre.basefinder.gui.ThemePresets;
import com.emre.basefinder.gui.UiFont;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/**
 * Arayüzün görünümü ve tercihleri: hazır tema ya da özel vurgu renkleri, arka plan karartması, animasyonlar, pencere
 * arkasındaki parçacıklar ve menü tuşunun hangi arayüzü (tek pencere ya da paneller) açacağı.
 * Varsayılan olarak açıktır; kapatılınca arayüz fabrika görünümüne döner (ayarlar saklanır).
 */
public class ThemeModule extends Module {
	private static ThemeModule instance;

	private final ColorSetting accent = addSetting(new ColorSetting("accent", "Vurgu rengi", Theme.DEFAULT_ACCENT));
	private final ColorSetting accent2 = addSetting(new ColorSetting("accent2", "Geçiş rengi", Theme.DEFAULT_ACCENT_2));
	private final IntSetting backdrop = addSetting(new IntSetting("backdrop", "Arka plan karartması (%)", Theme.DEFAULT_BACKDROP_PERCENT, 0, 90, 5));
	private final BooleanSetting animations = addSetting(new BooleanSetting("animations", "Animasyonlar", true));
	/** Varsayılan "Özel": önceki sürümde seçilmiş vurgu renkleri kaybolmasın. */
	private final ChoiceSetting preset = addSetting(new ChoiceSetting("preset", "Hazır tema", ThemePresets.CUSTOM, ThemePresets.optionNames()));
	private final BooleanSetting particles = addSetting(new BooleanSetting("particles", "Arka plan parçacıkları", false));
	private final BooleanSetting smoothFont = addSetting(new BooleanSetting("smoothfont", "Yumuşak yazı tipi", true));
	private final BooleanSetting preferPanels = addSetting(new BooleanSetting("preferpanels", "Menü tuşu panel arayüzünü açsın", false));
	/** Arayüz dili; Otomatik oyunun dilini izler (Türkçe değilse İngilizce). Modül kapalıyken de geçerlidir. */
	private final ChoiceSetting language = addSetting(new ChoiceSetting("language", "Dil", Lang.MODE_AUTO, Lang.MODE_NAMES));

	public ThemeModule() {
		super("theme", "Arayüz Teması", "Arayüzün temasını, renklerini, karartmasını, animasyonlarını ve görünüm biçimini ve dilini ayarlar",
				Category.MISC, InputConstants.UNKNOWN.getValue());
		instance = this;
		Lang.setModeSource(language::get);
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
	protected void onEnable() {
		push();
	}

	@Override
	protected void onDisable() {
		Theme.reset();
		UiFont.setEnabled(true);
	}

	@Override
	public void onTick(Minecraft mc) {
		// Ayarlar ClickGUI açıkken değişir; her tick yazmak seçilen rengi anında gösterir
		push();
	}

	/** Seçili hazır temanın sırası; özel renkler kullanılıyorsa ThemePresets.CUSTOM. */
	public int presetIndex() {
		return preset.get();
	}

	/** Temalar sayfasından: hazır temayı seçer (ya da CUSTOM ile özel renklere döner) ve hemen uygular. */
	public void selectPreset(int index) {
		preset.deserialize(Integer.toString(index));
		push();
	}

	/** Menü tuşu panel arayüzünü mü açsın? Modül yoksa ya da kapalıysa hayır. */
	public static boolean prefersPanels() {
		ThemeModule module = instance;
		return module != null && module.isEnabled() && module.preferPanels.get();
	}

	public static void setPrefersPanels(boolean value) {
		ThemeModule module = instance;
		if (module != null && module.preferPanels.get() != value) {
			module.preferPanels.toggle();
		}
	}

	private boolean legacyColors() {
		return accent.get() == Theme.OLD_DEFAULT_ACCENT && accent2.get() == Theme.OLD_DEFAULT_ACCENT_2;
	}

	/** Özel kartında, seçili hazır temadan bağımsız olarak kaydedilmiş renkleri göster. */
	public int customAccent() {
		return legacyColors() ? Theme.DEFAULT_ACCENT : accent.get();
	}

	public int customAccent2() {
		return legacyColors() ? Theme.DEFAULT_ACCENT_2 : accent2.get();
	}

	private void push() {
		int first = customAccent();
		int second = customAccent2();
		if (preset.get() != ThemePresets.CUSTOM) {
			ThemePresets.Preset chosen = ThemePresets.preset(preset.get());
			first = chosen.accent();
			second = chosen.accent2();
		}
		Theme.apply(first, second, backdrop.get(), animations.get(), particles.get());
		UiFont.setEnabled(smoothFont.get());
	}
}
