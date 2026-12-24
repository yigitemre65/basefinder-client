package com.emre.basefinder.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Pürüzsüz köşeler, ikonlar ve başlıktaki eş yükselti eğrileri. Oyunun dikdörtgen çizimi köşelerde basamak bırakır; burada
 * her şekil ekranın gerçek pikseline göre bir kez hesaplanıp dokuya yazılır ve birebir çizilir, böylece GUI ölçeği ne
 * olursa olsun bulanıklaşmaz. Yalnızca render thread'inde kullanılır.
 */
public final class Smooth {
	private static final float ICON_BOX = 24;
	private static final float ICON_STROKE = 1.7f;
	/** Ölçek değiştikçe eski dokular birikmesin: sınır aşılınca hepsi bırakılır. */
	private static final int MAX_TEXTURES = 420;

	private record Texture(Identifier id, int width, int height, DynamicTexture gpu) {
		TextureSetup setup() {
			return TextureSetup.singleTexture(gpu.getTextureView(), gpu.getSampler());
		}
	}

	private static final Map<String, Texture> TEXTURES = new HashMap<>();
	private static Map<String, float[][]> icons;
	private static int created;

	private Smooth() {
	}

	/** Cam menü kendi ölçeğinde çizilir: GUI ölçeğinden bağımsız olarak bir birimin kaç piksel olduğu (0: oyunun ölçeği). */
	static int override;

	/** Çizilen her şeyin saydamlık çarpanı: paneller ve kartlar belirirken 0'dan 1'e çıkar. */
	static float fade = 1;

	public static int tint(int color) {
		return fade >= 1 ? color : Ui.fade(color, Math.max(0, fade));
	}

	/** Cam menü ve HUD kutularının ölçeği: taslaktaki iki panelin sığdığı en büyük tam piksel sayısı. */
	public static int glassScale() {
		var window = Minecraft.getInstance().getWindow();
		return Math.max(2, Math.min(window.getWidth() / 620, window.getHeight() / 350));
	}

	static int scale() {
		return override > 0 ? override : Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
	}

	// ---- Yuvarlak dikdörtgen ----

	public static void round(GuiGraphicsExtractor g, int left, int top, int right, int bottom, float radius, int color) {
		round(g, left, top, right, bottom, radius, color, color);
	}

	/** Yukarıdan aşağı renk geçişli yuvarlak dikdörtgen. Parçalar üst üste binmez: saydam renklerde iz kalmaz. */
	public static void round(GuiGraphicsExtractor g, int left, int top, int right, int bottom, float radius, int upper, int lower) {
		int s = scale();
		begin(g, s);
		roundPixels(g, left * s, top * s, right * s, bottom * s, Math.round(radius * s), upper, lower);
		g.pose().popMatrix();
	}

	private static void begin(GuiGraphicsExtractor g, int s) {
		g.pose().pushMatrix();
		g.pose().scale(1f / s, 1f / s);
	}

	private static void roundPixels(GuiGraphicsExtractor g, int l, int t, int r, int b, int radius, int upper, int lower) {
		if (r <= l || b <= t) {
			return;
		}
		int q = Math.min(radius, Math.min(r - l, b - t) / 2);
		int top = tint(upper), low = tint(lower);
		if (q == 0) {
			g.fillGradient(l, t, r, b, top, low);
			return;
		}
		Texture tex = disc(q);
		Quads quads = corners(tex, q, l, t, r, b, top, low);
		if (r - l > 2 * q) {
			solid(quads, tex, l + q, t, r - q, t + q, top, top);
			solid(quads, tex, l + q, b - q, r - q, b, low, low);
		}
		if (b - t > 2 * q) {
			solid(quads, tex, l, t + q, r, b - q, top, low);
		}
		quads.draw(g, tex.setup(), l, t, r, b);
	}

	/** Yuvarlak çerçeve; kalınlığı büyük ölçekte bile ince kalır. */
	public static void ring(GuiGraphicsExtractor g, int left, int top, int right, int bottom, float radius, int color) {
		ring(g, left, top, right, bottom, radius, .5f, color);
	}

	static void ring(GuiGraphicsExtractor g, int left, int top, int right, int bottom, float radius, float thickness, int color) {
		int s = scale(), w = Math.max(1, (int) (s * thickness));
		int l = left * s, t = top * s, r = right * s, b = bottom * s;
		if (r - l < 2 * w || b - t < 2 * w) {
			return;
		}
		int q = Math.min(Math.round(radius * s), Math.min(r - l, b - t) / 2);
		int c = tint(color);
		begin(g, s);
		if (q > 0) {
			Texture tex = circle(q, w);
			Quads quads = corners(tex, q, l, t, r, b, c, c);
			if (r - l > 2 * q) {
				solid(quads, tex, l + q, t, r - q, t + w, c, c);
				solid(quads, tex, l + q, b - w, r - q, b, c, c);
			}
			if (b - t > 2 * q) {
				solid(quads, tex, l, t + q, l + w, b - q, c, c);
				solid(quads, tex, r - w, t + q, r, b - q, c, c);
			}
			quads.draw(g, tex.setup(), l, t, r, b);
		} else {
			new Quads().rect(l, t, r, t + w, c, c).rect(l, b - w, r, b, c, c).rect(l, t + w, l + w, b - w, c, c)
					.rect(r - w, t + w, r, b - w, c, c).draw(g, l, t, r, b);
		}
		g.pose().popMatrix();
	}

	/** Yatay ayraç: GUI pikselinden ince, büyük ölçekte de zarif kalır. */
	static void line(GuiGraphicsExtractor g, int left, int y, int right, int color) {
		int s = scale();
		begin(g, s);
		g.fill(left * s, y * s, right * s, y * s + Math.max(1, s / 2), tint(color));
		g.pose().popMatrix();
	}

	/** Hap biçimli anahtar. @param progress 0 kapalı, 1 açık (yaylanma için biraz taşabilir) */
	static void toggle(GuiGraphicsExtractor g, int left, int top, int width, int height, float progress, int track, int knob) {
		int s = scale(), w = width * s, h = height * s, pad = Math.max(1, Math.round(1.5f * s)), size = h - 2 * pad;
		int x = left * s, y = top * s;
		begin(g, s);
		roundPixels(g, x, y, x + w, y + h, 4 * s, track, track);
		int at = Math.clamp(Math.round(progress * (w - 2 * pad - size)), 0, w - 2 * pad - size);
		roundPixels(g, x + pad + at, y + pad, x + pad + at + size, y + pad + size, Math.round(2.5f * s), knob, knob);
		g.pose().popMatrix();
	}

	private static Quads corners(Texture tex, int q, int l, int t, int r, int b, int upper, int lower) {
		float u = (float) q / tex.width, v = .5f;
		return new Quads().textured(l, t, l + q, t + q, 0, 0, u, v, upper, upper)
				.textured(r - q, t, r, t + q, u, 0, 2 * u, v, upper, upper)
				.textured(l, b - q, l + q, b, 0, v, u, 1, lower, lower)
				.textured(r - q, b - q, r, b, u, v, 2 * u, 1, lower, lower);
	}

	/** Köşe dokusunun sağındaki dolu iki sütundan düz renk: bütün şekil tek dokuyla, tek parça çizilir. */
	private static void solid(Quads quads, Texture tex, int l, int t, int r, int b, int upper, int lower) {
		float u = 1 - 1f / tex.width;
		quads.textured(l, t, r, b, u, .5f, u, .5f, upper, lower);
	}

	private static Texture disc(int radius) {
		return texture("d" + radius, 2 * radius + 2, 2 * radius, (x, y) -> x >= 2 * radius ? 1 :
				radius + .5f - (float) Math.hypot(x + .5f - radius, y + .5f - radius));
	}

	private static Texture circle(int radius, int width) {
		return texture("c" + radius + "_" + width, 2 * radius + 2, 2 * radius, (x, y) -> {
			if (x >= 2 * radius) {
				return 1;
			}
			float d = (float) Math.hypot(x + .5f - radius, y + .5f - radius);
			return Math.min(radius + .5f - d, d - (radius - width) + .5f);
		});
	}

	// ---- Cam paneller ----

	private static final Map<String, List<String>> PANELS = new HashMap<>();

	/** Renkleri taslaktan örneklenmiş yüzey: ızgaradaki renkler arasında yumuşak geçiş, ince açık kenar, üstte ışık çizgisi. */
	static void surface(GuiGraphicsExtractor g, String name, int[][] colors, int left, int top, int right, int bottom, float radius) {
		int s = scale(), w = (right - left) * s, h = (bottom - top) * s;
		if (w <= 0 || h <= 0) {
			return;
		}
		String key = "p" + name + w + "x" + h;
		Texture tex = TEXTURES.get(key);
		if (tex == null) {
			// Büyük dokular: panel başına yalnızca son iki boyut (dar ve genişletilmiş) saklanır
			List<String> sizes = PANELS.computeIfAbsent(name, n -> new ArrayList<>());
			sizes.remove(key);
			while (sizes.size() > 1) {
				release(sizes.removeFirst());
			}
			sizes.add(key);
			tex = register(key, ready(key, () -> surfaceImage(colors, w, h, radius * s, Math.max(1, s / 2))));
		}
		begin(g, s);
		g.blit(RenderPipelines.GUI_TEXTURED, tex.id, left * s, top * s, 0, 0, w, h, w, h, w, h, tint(0xFFFFFFFF));
		g.pose().popMatrix();
	}

	// ---- Arka planda hazırlık ----

	/** Büyük görüntüler (panel arka planları, eğriler) burada hesaplanır; menü açılırken oyun beklemez. */
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "BaseFinder arayüz");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static final Map<String, CompletableFuture<NativeImage>> PENDING = new HashMap<>();

	private static void prepare(String key, Supplier<NativeImage> image) {
		if (!TEXTURES.containsKey(key) && !PENDING.containsKey(key)) {
			PENDING.put(key, CompletableFuture.supplyAsync(image, WORKER));
		}
	}

	/** Hazırlanmışsa onu, değilse hemen hesaplananı verir. */
	private static NativeImage ready(String key, Supplier<NativeImage> image) {
		CompletableFuture<NativeImage> pending = PENDING.remove(key);
		return pending == null ? image.get() : pending.join();
	}

	/** Süs görüntüleri: hazır değilse null döner, çizim o kareyi atlar; oyun hiç beklemez. */
	private static Texture later(String key, Supplier<NativeImage> image) {
		Texture known = TEXTURES.get(key);
		if (known != null) {
			return known;
		}
		prepare(key, image);
		CompletableFuture<NativeImage> pending = PENDING.get(key);
		if (!pending.isDone()) {
			return null;
		}
		PENDING.remove(key);
		return register(key, pending.join());
	}

	static void prepareSurface(String name, int[][] colors, int width, int height, float radius) {
		int s = scale(), w = width * s, h = height * s;
		if (w > 0 && h > 0) {
			prepare("p" + name + w + "x" + h, () -> surfaceImage(colors, w, h, radius * s, Math.max(1, s / 2)));
		}
	}

	/** Pencere boyutu değişince kullanılmadan kalan görüntüler bırakılır. */
	static void dropPrepared() {
		for (CompletableFuture<NativeImage> pending : PENDING.values()) {
			pending.thenAccept(NativeImage::close);
		}
		PENDING.clear();
	}

	private static NativeImage surfaceImage(int[][] colors, int w, int h, float radius, int border) {
		NativeImage image = new NativeImage(w, h, false);
		int rows = colors.length - 1, columns = colors[0].length - 1;
		for (int y = 0; y < h; y++) {
			float v = (float) y / h * rows;
			int row = Math.min(rows - 1, (int) v);
			float fy = v - row, edgeY = Math.min(y + .5f, h - y - .5f);
			for (int x = 0; x < w; x++) {
				float t = (float) x / w * columns;
				int column = Math.min(columns - 1, (int) t);
				float fx = t - column, edgeX = Math.min(x + .5f, w - x - .5f), edge = Math.min(edgeX, edgeY);
				if (edgeX < radius && edgeY < radius) {
					edge = radius - (float) Math.hypot(radius - edgeX, radius - edgeY);
				}
				float cover = Math.clamp(edge + .5f, 0f, 1f);
				float light = .2f * Math.clamp(border + .5f - edge, 0f, 1f) + (y >= border && y < 2 * border && edgeX > radius ? .05f : 0);
				int argb = 0;
				for (int shift = 0; shift <= 16; shift += 8) {
					float upper = channel(colors[row][column], shift) * (1 - fx) + channel(colors[row][column + 1], shift) * fx;
					float lower = channel(colors[row + 1][column], shift) * (1 - fx) + channel(colors[row + 1][column + 1], shift) * fx;
					float value = upper * (1 - fy) + lower * fy;
					argb |= Math.round(value + (245 - value) * light) << shift;
				}
				image.setPixel(x, y, Math.round(PANEL_ALPHA * cover) << 24 | argb);
			}
		}
		return image;
	}

	private static final int PANEL_ALPHA = 0xEE;

	private static int channel(int color, int shift) {
		return color >> shift & 0xFF;
	}

	// ---- İkonlar ----

	/** İkonu verilen karenin içine çizer; adı bilinmiyorsa hiçbir şey çizmez. */
	public static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int color) {
		icon(g, name, x, y, size, color, false);
	}

	public static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int color, boolean filled) {
		float[][] lines = icons().get(name);
		if (lines == null) {
			return;
		}
		int s = scale(), px = size * s;
		Texture tex = texture("i" + name + px + filled, px, px, () -> {
			float[] cover = new float[px * px];
			float k = px / ICON_BOX;
			strokes(cover, px, px, lines, k, 0, 0, Math.max(ICON_STROKE * k, 1f));
			if (filled) {
				inside(cover, px, lines[0], k);
			}
			return cover;
		});
		begin(g, s);
		g.blit(RenderPipelines.GUI_TEXTURED, tex.id, x * s, y * s, 0, 0, px, px, px, px, px, px, tint(color));
		g.pose().popMatrix();
	}

	public static boolean hasIcon(String name) {
		return icons().containsKey(name);
	}

	private static Map<String, float[][]> icons() {
		if (icons != null) {
			return icons;
		}
		Map<String, float[][]> loaded = new HashMap<>();
		try (InputStream in = Smooth.class.getResourceAsStream("/assets/basefinder/icons.txt")) {
			if (in == null) {
				throw new IOException("icons.txt yok");
			}
			BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			for (String line; (line = reader.readLine()) != null; ) {
				int space = line.indexOf(' ');
				if (space < 0) {
					continue;
				}
				String[] paths = line.substring(space + 1).split(";");
				float[][] shape = new float[paths.length][];
				for (int i = 0; i < paths.length; i++) {
					String[] numbers = paths[i].split("[ ,]");
					shape[i] = new float[numbers.length];
					for (int j = 0; j < numbers.length; j++) {
						shape[i][j] = Float.parseFloat(numbers[j]);
					}
				}
				loaded.put(line.substring(0, space), shape);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		icons = loaded;
		return loaded;
	}

	/** Kırık çizgileri yumuşak kenarlı kalemle işler; her parça yalnızca çevresindeki pikselleri dolaşır. */
	private static void strokes(float[] cover, int width, int height, float[][] lines, float k, float dx, float dy, float pen) {
		float half = pen / 2, reach = half + 1;
		for (float[] p : lines) {
			for (int i = 0; i + 3 < p.length; i += 2) {
				float ax = p[i] * k + dx, ay = p[i + 1] * k + dy, bx = p[i + 2] * k + dx, by = p[i + 3] * k + dy;
				int x0 = Math.max(0, (int) (Math.min(ax, bx) - reach)), x1 = Math.min(width - 1, (int) (Math.max(ax, bx) + reach));
				int y0 = Math.max(0, (int) (Math.min(ay, by) - reach)), y1 = Math.min(height - 1, (int) (Math.max(ay, by) + reach));
				float vx = bx - ax, vy = by - ay, length = vx * vx + vy * vy;
				for (int y = y0; y <= y1; y++) {
					for (int x = x0; x <= x1; x++) {
						float px = x + .5f - ax, py = y + .5f - ay;
						float t = length == 0 ? 0 : Math.clamp((px * vx + py * vy) / length, 0f, 1f);
						float c = half + .5f - (float) Math.hypot(px - t * vx, py - t * vy);
						int at = y * width + x;
						if (c > cover[at]) {
							cover[at] = c;
						}
					}
				}
			}
		}
	}

	private static void inside(float[] cover, int size, float[] p, float k) {
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float px = (x + .5f) / k, py = (y + .5f) / k;
				boolean in = false;
				for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
					if (p[i + 1] > py != p[j + 1] > py && px < (p[j] - p[i]) * (py - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) {
						in = !in;
					}
				}
				if (in) {
					cover[y * size + x] = 1;
				}
			}
		}
	}

	// ---- Modül başlığının arkasındaki arazi eğrileri ----

	private static final List<String> TERRAINS = new ArrayList<>();
	/** Başlık yüksekliği modülün açıklamasına göre değişir; son birkaç yükseklik saklanır. */
	private static final int MAX_TERRAINS = 3;

	private static String terrainKey(int w, int h) {
		String size = w + "x" + h;
		if (TERRAINS.isEmpty() || !TERRAINS.getLast().equals(size)) {
			TERRAINS.remove(size);
			TERRAINS.add(size);
			if (TERRAINS.size() > MAX_TERRAINS) {
				String old = TERRAINS.removeFirst();
				forget("t" + old);
				for (int i = 0; i < SCAN_GROUPS; i++) {
					forget("w" + old + "_" + i);
				}
			}
		}
		return "t" + size;
	}

	private static void forget(String key) {
		CompletableFuture<NativeImage> pending = PENDING.remove(key);
		if (pending != null) {
			pending.thenAccept(NativeImage::close);
		}
		release(key);
	}

	static void prepareTerrain(int width, int height, float radius) {
		int s = scale(), w = width * s, h = height * s;
		if (w <= 0 || h <= 0) {
			return;
		}
		prepare(terrainKey(w, h), () -> terrainImage(w, h, s, radius));
		for (int i = 0; i < SCAN_GROUPS; i++) {
			int group = i;
			prepare("w" + w + "x" + h + "_" + i, () -> scanImage(w, h, s, radius, group));
		}
	}

	private static NativeImage terrainImage(int w, int h, int s, float radius) {
		return contourImage(w, h, 0, 27, Math.max(.9f, .5f * s), radius * s);
	}

	private static NativeImage scanImage(int w, int h, int s, float radius, int group) {
		return contourImage(w, h, group * SCAN_LINES, (group + 1) * SCAN_LINES, 1.1f * s, radius * s);
	}

	private static NativeImage contourImage(int w, int h, int from, int to, float pen, float corner) {
		float k = Math.max(w / 460f, h / 170f);
		float[] cover = new float[w * h];
		strokes(cover, w, h, contours(from, to), k, (w - 460 * k) / 2, (h - 170 * k) / 2, pen);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				float along = ((x - w / 2f) * .927f + (y - h / 2f) * .375f) / (w * .927f + h * .375f) + .5f;
				float mask = Math.clamp((along - .1f) / .86f, 0f, 1f);
				float ex = Math.max(corner - x - .5f, x + .5f - (w - corner)), ey = corner - y - .5f;
				if (ex > 0 && ey > 0) {
					mask *= Math.clamp(corner - 1 - (float) Math.hypot(ex, ey), 0f, 1f);
				}
				cover[y * w + x] = Math.min(1, cover[y * w + x]) * mask;
			}
		}
		return image(cover, w, h);
	}

	/** Sağa doğru belirginleşen eş yükselti eğrileri; üst köşeleri panelle aynı yuvarlaklıkta kesilir. */
	static void terrain(GuiGraphicsExtractor g, int left, int top, int right, int bottom, float radius, int color) {
		int s = scale(), w = (right - left) * s, h = (bottom - top) * s;
		if (w <= 0 || h <= 0) {
			return;
		}
		Texture tex = later(terrainKey(w, h), () -> terrainImage(w, h, s, radius));
		if (tex == null) {
			return;
		}
		begin(g, s);
		g.blit(RenderPipelines.GUI_TEXTURED, tex.id, left * s, top * s, 0, 0, w, h, w, h, w, h, tint(color));
		g.pose().popMatrix();
	}

	private static float[][] contours(int from, int to) {
		List<float[]> lines = new ArrayList<>();
		for (int i = from; i < to; i++) {
			float[] line = new float[93 * 2];
			for (int j = 0; j <= 92; j++) {
				double a = Math.PI * j / 46;
				double r = (9 + i * 6.7) * (1 + .1 * Math.sin(3 * a + i * .04) + .08 * Math.cos(5 * a));
				line[j * 2] = (float) (332 + 1.42 * r * Math.cos(a));
				line[j * 2 + 1] = (float) (83 + r * Math.sin(a));
			}
			lines.add(line);
		}
		return lines.toArray(float[][]::new);
	}

	/** Bir sonraki altın halkanın gecikmesi (ms) ve bir halkanın yanıp sönmesi. */
	private static final int SCAN_GROUPS = 6, SCAN_LINES = 4, SCAN_STEP = 14, SCAN_TIME = 255;

	/** Eğrilerin üstünden merkezden dışarı geçen altın dalga. @param age dalganın başından beri geçen süre */
	static void scan(GuiGraphicsExtractor g, int left, int top, int right, int bottom, float radius, long age, int color) {
		int s = scale(), w = (right - left) * s, h = (bottom - top) * s;
		if (age < 0 || age > SCAN_STEP * SCAN_GROUPS * SCAN_LINES + SCAN_TIME || w <= 0 || h <= 0) {
			return;
		}
		terrainKey(w, h);
		String size = "w" + w + "x" + h;
		for (int i = 0; i < SCAN_GROUPS; i++) {
			int group = i;
			float t = (age - (long) SCAN_STEP * SCAN_LINES * i) / (float) SCAN_TIME;
			float light = t <= 0 || t >= 1 ? 0 : t < .38f ? t / .38f : (1 - t) / .62f;
			if (light <= 0) {
				continue;
			}
			Texture tex = later(size + "_" + i, () -> scanImage(w, h, s, radius, group));
			if (tex == null) {
				continue;
			}
			begin(g, s);
			g.blit(RenderPipelines.GUI_TEXTURED, tex.id, left * s, top * s, 0, 0, w, h, w, h, w, h, tint(Ui.fade(color, light * .55f)));
			g.pose().popMatrix();
		}
	}

	/** Ortası parlak yumuşak ışık lekesi. */
	static void glow(GuiGraphicsExtractor g, float x, float y, int radius, int color) {
		int size = 64;
		Texture tex = texture("glow", size, size, (px, py) -> {
			float d = 1 - (float) Math.hypot(px + .5f - 32, py + .5f - 32) / 32;
			return d <= 0 ? 0 : d * d * (3 - 2 * d);
		});
		g.pose().pushMatrix();
		g.pose().translate(x - radius, y - radius);
		g.pose().scale(radius * 2f / size, radius * 2f / size);
		g.blit(RenderPipelines.GUI_TEXTURED, tex.id, 0, 0, 0, 0, size, size, size, size, size, size, tint(color));
		g.pose().popMatrix();
	}

	/** Açılışın perdesi: ortada mor, kenarlara doğru koyulaşan geçiş. Yumuşak olduğu için dörtte bir çözünürlük yeter. */
	static void veil(GuiGraphicsExtractor g, int width, int height, float strength) {
		int s = scale(), w = Math.max(1, width * s / 4 + 1), h = Math.max(1, height * s / 4 + 1);
		String key = "v" + w + "x" + h;
		Texture tex = TEXTURES.get(key);
		if (tex == null) {
			tex = register(key, ready(key, () -> veilImage(w, h)));
		}
		g.pose().pushMatrix();
		g.pose().scale(4f / s, 4f / s);
		g.blit(RenderPipelines.GUI_TEXTURED, tex.id, 0, 0, 0, 0, w, h, w, h, w, h, Ui.fade(0xFFFFFFFF, strength));
		g.pose().popMatrix();
	}

	static void prepareVeil(int width, int height) {
		int s = scale(), w = Math.max(1, width * s / 4 + 1), h = Math.max(1, height * s / 4 + 1);
		prepare("v" + w + "x" + h, () -> veilImage(w, h));
	}

	private static NativeImage veilImage(int w, int h) {
		NativeImage image = new NativeImage(w, h, false);
		float cx = w * .5f, cy = h * .48f, rx = cx * 1.4142f, ry = h * .52f * 1.4142f;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				float t = Math.clamp((float) Math.hypot((x - cx) / rx, (y - cy) / ry), 0f, 1f);
				image.setPixel(x, y, Ui.blend(0xDC312444, 0xED100F21, t));
			}
		}
		return image;
	}

	static void dropVeil() {
		for (String key : List.copyOf(TEXTURES.keySet())) {
			if (key.startsWith("v")) {
				release(key);
			}
		}
	}

	/** Açılıştaki halka: her karede büyüdüğü için dokusuz, kısa çizgilerle. */
	static void wave(GuiGraphicsExtractor g, float cx, float cy, float radius, int color) {
		int parts = Math.max(48, Math.round(radius * 1.5f));
		float thin = .5f / scale();
		float length = (float) (Math.PI * radius / parts);
		int shade = tint(color), reach = (int) Math.ceil(radius + length + 1);
		Quads quads = new Quads();
		for (int i = 0; i < parts; i++) {
			double a = 2 * Math.PI * i / parts;
			float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
			float x = radius * cos, y = radius * sin, nx = thin * cos, ny = thin * sin, tx = -length * sin, ty = length * cos;
			quads.corners(x - nx - tx, y - ny - ty, x - nx + tx, y - ny + ty, x + nx + tx, y + ny + ty, x + nx - tx, y + ny - ty, shade, shade);
		}
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		quads.draw(g, -reach, -reach, reach, reach);
		g.pose().popMatrix();
	}

	// ---- Doku deposu ----

	private interface Coverage {
		float at(int x, int y);
	}

	private static Texture texture(String key, int width, int height, Coverage coverage) {
		return texture(key, width, height, () -> {
			float[] cover = new float[width * height];
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					cover[y * width + x] = coverage.at(x, y);
				}
			}
			return cover;
		});
	}

	private static Texture texture(String key, int width, int height, Supplier<float[]> pixels) {
		Texture known = TEXTURES.get(key);
		if (known != null) {
			return known;
		}
		if (TEXTURES.size() >= MAX_TEXTURES) {
			// Bu karede çizilmiş dokular silinemez; sayaçlı adlar sayesinde yenileri eskilerle çakışmaz
			List<Texture> old = new ArrayList<>(TEXTURES.values());
			TEXTURES.clear();
			Minecraft.getInstance().schedule(() -> old.forEach(t -> Minecraft.getInstance().getTextureManager().release(t.id)));
		}
		return register(key, image(pixels.get(), width, height));
	}

	private static NativeImage image(float[] cover, int width, int height) {
		NativeImage image= new NativeImage(width, height, false);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				image.setPixel(x, y, Math.round(Math.clamp(cover[y * width + x], 0f, 1f) * 255) << 24 | 0xFFFFFF);
			}
		}
		return image;
	}

	private static Texture register(String key, NativeImage image) {
		Identifier id = Identifier.fromNamespaceAndPath("basefinder", "smooth/" + created++);
		Texture made = new Texture(id, image.getWidth(), image.getHeight(), new DynamicTexture(() -> "BaseFinder " + key, image));
		Minecraft.getInstance().getTextureManager().register(id, made.gpu);
		TEXTURES.put(key, made);
		return made;
	}

	private static void release(String key) {
		Texture old = TEXTURES.remove(key);
		if (old != null) {
			Minecraft.getInstance().schedule(() -> Minecraft.getInstance().getTextureManager().release(old.id));
		}
	}
}
