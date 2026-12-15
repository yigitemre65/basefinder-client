package com.emre.basefinder.setting;

import com.emre.basefinder.i18n.Lang;
public class BooleanSetting extends Setting<Boolean> {
	public BooleanSetting(String id, String name, boolean defaultValue) {
		super(id, name, defaultValue);
	}

	public void toggle() {
		value = !value;
	}

	@Override
	public String display() {
		return value ? Lang.t("Açık") : Lang.t("Kapalı");
	}

	@Override
	public void deserialize(String raw) {
		value = Boolean.parseBoolean(raw);
	}
}
