package com.emre.basefinder.module;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Modüllerin ne kadar işlemci süresi harcadığını ölçer: tick başına ve kare başına ortalama.
 *
 * İkisi ayrı tutulur çünkü farklı şeyleri yavaşlatırlar: tick'te harcanan süre oyunun mantığını (saniyede 20 kez),
 * çizimde harcanan süre ise FPS'i etkiler. Ölçümler bir saniyelik pencerelerde toplanıp ortalaması alınır;
 * tek tek değerler kareden kareye çok oynar ve okunmaz.
 */
public final class ModuleTimings {
	/**
	 * @param tickMillis  tick başına ortalama süre
	 * @param frameMillis kare başına ortalama süre (dünya içi çizim + HUD)
	 */
	public record Entry(Module module, double tickMillis, double frameMillis) {
	}

	private static final int WINDOW_TICKS = 20;
	private static final double NANOS_PER_MILLI = 1_000_000.0;

	private static final class Sums {
		private long tickNanos;
		private long frameNanos;
	}

	private final Map<Module, Sums> sums = new IdentityHashMap<>();
	private int ticks;
	private int frames;
	private List<Entry> latest = List.of();
	/** Ölçüm sadece biri sonuçlara bakarken yapılır. */
	private boolean enabled;

	public boolean enabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
		if (!enabled) {
			sums.clear();
			ticks = 0;
			frames = 0;
			latest = List.of();
		}
	}

	void addTick(Module module, long nanos) {
		sums.computeIfAbsent(module, key -> new Sums()).tickNanos += nanos;
	}

	void addFrame(Module module, long nanos) {
		sums.computeIfAbsent(module, key -> new Sums()).frameNanos += nanos;
	}

	void endFrame() {
		frames++;
	}

	/** Pencere dolduysa ortalamaları hesaplar ve yeni pencereye başlar. */
	void endTick() {
		if (++ticks < WINDOW_TICKS) {
			return;
		}
		List<Entry> entries = new ArrayList<>(sums.size());
		for (Map.Entry<Module, Sums> entry : sums.entrySet()) {
			Sums total = entry.getValue();
			entries.add(new Entry(entry.getKey(), total.tickNanos / NANOS_PER_MILLI / ticks, total.frameNanos / NANOS_PER_MILLI / Math.max(frames, 1)));
		}
		entries.sort(Comparator.comparingDouble((Entry entry) -> entry.tickMillis() + entry.frameMillis()).reversed());
		latest = entries;
		sums.clear();
		ticks = 0;
		frames = 0;
	}

	/** Son bir saniyenin ortalamaları, en pahalı modül başta. */
	public List<Entry> latest() {
		return latest;
	}
}
