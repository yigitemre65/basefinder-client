package com.emre.basefinder.setting;

import java.util.Locale;

/**
 * Ondalık ayar (hız, mesafe, yüzde gibi). ClickGUI ve config yalnızca tam sayı kaydırıcıyı tanıdığı için değer
 * {@code scale} katı bir tam sayı olarak tutulur: 1,25 değeri scale 100 ile 125 diye saklanır, kaydırıcıda "1.25" yazar.
 */
public class DecimalSetting extends IntSetting {
	private final double scale;
	private final int decimals;

	/**
	 * @param decimals virgülden sonraki basamak; değerler 10^decimals ile çarpılıp saklanır
	 */
	public DecimalSetting(String id, String name, double defaultValue, double min, double max, double step, int decimals) {
		super(id, name, scaled(defaultValue, decimals), scaled(min, decimals), scaled(max, decimals), Math.max(1, scaled(step, decimals)));
		this.scale = Math.pow(10, decimals);
		this.decimals = decimals;
	}

	private static int scaled(double value, int decimals) {
		return (int) Math.round(value * Math.pow(10, decimals));
	}

	public double getDouble() {
		return get() / scale;
	}

	public float getFloat() {
		return (float) getDouble();
	}

	/** Değeri ondalık olarak ayarlar (ör. komuttan 4.5); en yakın adıma yuvarlanır, aralık dışına çıkmaz. */
	public void setDouble(double newValue) {
		setFraction((newValue * scale - min()) / (max() - min()));
	}

	@Override
	public String display() {
		return String.format(Locale.ROOT, "%." + decimals + "f", getDouble());
	}
}
