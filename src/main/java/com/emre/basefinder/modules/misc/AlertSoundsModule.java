package com.emre.basefinder.modules.misc;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.AlertSounds;
import com.emre.basefinder.util.AlertSounds.Alert;
import com.emre.basefinder.util.AlertSounds.Mode;
import net.minecraft.client.Minecraft;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Uyarı seslerinin ayarları (bkz. AlertSounds): her uyarı yeni ezgisini ya da varsayılan sesini çalar ya da susar. */
public class AlertSoundsModule extends Module implements AlertSounds.Config {
	private static final float PERCENT = 100F;
	private static final String[] MODES = Arrays.stream(Mode.values()).map(Mode::label).toArray(String[]::new);

	private final IntSetting volume = addSetting(new IntSetting("volume", "Uyarı ses seviyesi (%)", 80, 0, 100, 5));
	private final Map<Alert, ModeSetting> modes = new EnumMap<>(Alert.class);

	public AlertSoundsModule() {
		super("alertsounds", "Uyarı Sesleri", "Her uyarı için yeni ezgi, varsayılan ses ya da kapalı seçilir; base, bastion, totem, yetkili ve diğerleri kulaktan ayırt edilir",
				Category.MISC, NO_KEY);
		// Tıkladıkça sıradaki uyarıya geçer ve onu seçili sesiyle çalar
		addSetting(new ChoiceSetting("listen", "Dinle (tıkla)", 0, Arrays.stream(Alert.values()).map(Alert::label).toArray(String[]::new)) {
			@Override
			public void cycle(boolean forward) {
				super.cycle(forward);
				AlertSounds.preview(Alert.values()[get()]);
			}
		});
		addSetting(new AllSetting());
		for (Alert alert : Alert.values()) {
			modes.put(alert, addSetting(new ModeSetting(alert)));
		}
	}

	/** Tek uyarının sesi; değişince yeni seçim duyulur. */
	private static final class ModeSetting extends ChoiceSetting {
		private final Alert alert;

		private ModeSetting(Alert alert) {
			super(alert.name().toLowerCase(Locale.ROOT), alert.label(), 0, MODES);
			this.alert = alert;
		}

		private void choose(int mode) {
			value = mode;
		}

		@Override
		public void cycle(boolean forward) {
			super.cycle(forward);
			AlertSounds.preview(alert);
		}
	}

	/** Bütün uyarıları birden değiştirir; uyarılar farklı ayarlıysa "Karışık" yazar. */
	private final class AllSetting extends ChoiceSetting {
		private static final int MIXED = -1;

		private AllSetting() {
			super("all", "Tüm uyarılar", 0, MODES);
		}

		private int common() {
			int first = modes.get(Alert.values()[0]).get();
			return modes.values().stream().allMatch(mode -> mode.get() == first) ? first : MIXED;
		}

		@Override
		public void cycle(boolean forward) {
			int current = common();
			value = current == MIXED ? 0 : Math.floorMod(current + (forward ? 1 : -1), MODES.length);
			modes.values().forEach(mode -> mode.choose(value));
		}

		@Override
		public void reset() {
			super.reset();
			modes.values().forEach(ModeSetting::reset);
		}

		@Override
		public boolean isDefault() {
			return common() == defaultValue();
		}

		@Override
		public String display() {
			int current = common();
			return Lang.t(current == MIXED ? "Karışık" : MODES[current]);
		}
	}

	@Override
	public float volume() {
		return volume.get() / PERCENT;
	}

	@Override
	public Mode mode(Alert alert) {
		return Mode.values()[modes.get(alert).get()];
	}

	@Override
	public boolean enabledByDefault() {
		return true;
	}

	/** Hep açık duran bir ayar: Modül Listesi'nde kalıcı gürültü olmasın. */
	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	protected void onEnable() {
		AlertSounds.configure(this);
	}

	@Override
	protected void onDisable() {
		AlertSounds.configure(null);
	}

	@Override
	public void onTick(Minecraft mc) {
		AlertSounds.tick(mc);
	}
}
