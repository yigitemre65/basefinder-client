package com.emre.basefinder.setting;

import com.emre.basefinder.i18n.Lang;
/** Serbest metin ayarı. ClickGUI'de satıra tıklanınca açılan metin kutusuyla (TextInputScreen) düzenlenir. */
public class StringSetting extends Setting<String> {
	private final int maxLength;

	public StringSetting(String id, String name, String defaultValue, int maxLength) {
		super(id, name, defaultValue);
		this.maxLength = maxLength;
	}

	public int maxLength() {
		return maxLength;
	}

	public void set(String text) {
		value = text.length() > maxLength ? text.substring(0, maxLength) : text;
	}

	@Override
	public String display() {
		return value.isBlank() ? Lang.t("(boş)") : value;
	}

	@Override
	public void deserialize(String raw) {
		set(raw);
	}
}
