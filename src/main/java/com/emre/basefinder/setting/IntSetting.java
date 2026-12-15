package com.emre.basefinder.setting;

/** [min, max] aralığında, step'in katlarına yuvarlanan tam sayı ayarı. ClickGUI'de kaydırıcı olarak çizilir. */
public class IntSetting extends Setting<Integer> {
	private final int min;
	private final int max;
	private final int step;

	public IntSetting(String id, String name, int defaultValue, int min, int max, int step) {
		super(id, name, defaultValue);
		this.min = min;
		this.max = max;
		this.step = step;
	}

	public int min() {
		return min;
	}

	public int max() {
		return max;
	}

	/** Değerin aralık içindeki konumu: 0 = min, 1 = max. */
	public double fraction() {
		return (double) (value - min) / (max - min);
	}

	/** Kaydırıcıdan gelen 0..1 konumunu en yakın geçerli adıma çevirir. */
	public void setFraction(double fraction) {
		double raw = min + Math.max(0.0, Math.min(1.0, fraction)) * (max - min);
		value = clamp(min + (int) Math.round((raw - min) / step) * step);
	}

	/** Değeri bir adım artırır ya da azaltır (fare tekerleğiyle ince ayar için); aralığın dışına çıkmaz. */
	public void nudge(int direction) {
		value = clamp(value + Integer.signum(direction) * step);
	}

	@Override
	public String display() {
		return String.valueOf(value);
	}

	@Override
	public void deserialize(String raw) {
		try {
			value = clamp(Integer.parseInt(raw.trim()));
		} catch (NumberFormatException ignored) {
			// Bozuk değer: varsayılan kalsın
		}
	}

	private int clamp(int candidate) {
		return Math.max(min, Math.min(max, candidate));
	}
}
