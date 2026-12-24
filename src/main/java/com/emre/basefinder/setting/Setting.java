package com.emre.basefinder.setting;

import com.emre.basefinder.i18n.Lang;
/**
 * Bir modüle ait tek bir ayar. Config dosyası ayarın tipini bilmeden serialize/deserialize ile çalışır;
 * ClickGUI ise her tip için uygun kontrolü (anahtar, kaydırıcı, ...) çizer.
 */
public abstract class Setting<T> {
	private final String id;
	private final String name;
	protected T value;
	private final T defaultValue;

	protected Setting(String id, String name, T defaultValue) {
		this.id = id;
		this.name = name;
		this.value = defaultValue;
		this.defaultValue = defaultValue;
	}

	public String id() {
		return id;
	}

	public String name() {
		return Lang.t(name);
	}

	public T get() {
		return value;
	}

	/** Modülün yazıldığı değer; ClickGUI ayar satırının alt yazısında gösterilir. */
	public T defaultValue() {
		return defaultValue;
	}

	/** Ayarı modülün yazıldığı haline döndürür. */
	public void reset() {
		value = defaultValue;
	}

	/** Değer hâlâ varsayılan mı? ClickGUI, değiştirilmiş ayarları işaretler. */
	public boolean isDefault() {
		return java.util.Objects.equals(value, defaultValue);
	}

	/** ClickGUI'de gösterilecek değer metni. */
	public abstract String display();

	public String serialize() {
		return String.valueOf(value);
	}

	/** Config dosyasından okunan metni değere çevirir; geçersizse mevcut değer korunur. */
	public abstract void deserialize(String raw);
}
