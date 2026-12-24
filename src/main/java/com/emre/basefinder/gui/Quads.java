package com.emre.basefinder.gui;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

import java.util.Arrays;

/**
 * Birçok dörtgeni tek arayüz parçası olarak çizer. Oyun her yeni parçayı o karedeki bütün parçalarla karşılaştırıp
 * hangisinin üste geleceğini arar; yuvarlak bir kutu yedi, harita yüzlerce ayrı parça olunca bu arama her karede
 * milisaniyeler tutuyordu. Bir gruptaki dörtgenler verildikleri sırayla çizilir.
 */
public final class Quads {
	private static final float[] NO_UV = new float[0];

	private float[] at = new float[56];
	private float[] uv = NO_UV;
	private int[] colors = new int[28];
	private int count;

	/** Kırpma alanı ve dönüşüm yalnızca oyunun kendi parçalarında okunabiliyor: gruptan önce bir örnek parça yakalanır. */
	private static boolean probing;
	private static GuiElementRenderState probe;

	/** GuiRenderStateMixin çağırır. @return parça yakalandı, çizim listesine eklenmesin */
	public static boolean capture(GuiElementRenderState state) {
		if (!probing) {
			return false;
		}
		probe = state;
		return true;
	}

	private static GuiElementRenderState probe(GuiGraphicsExtractor g, int left, int top, int right, int bottom) {
		probing = true;
		probe = null;
		try {
			g.fill(left, top, right, bottom, 0xFFFFFFFF);
			return probe;
		} finally {
			probing = false;
			probe = null;
		}
	}

	private int next() {
		int index = count++;
		if (count * 8 > at.length) {
			at = Arrays.copyOf(at, at.length * 2);
			colors = Arrays.copyOf(colors, colors.length * 2);
			if (uv.length > 0) {
				uv = Arrays.copyOf(uv, at.length);
			}
		}
		return index;
	}

	/** Yukarıdan aşağı renk geçişli dikdörtgen. */
	public Quads rect(float left, float top, float right, float bottom, int upper, int lower) {
		return corners(left, top, left, bottom, right, bottom, right, top, upper, lower);
	}

	/** Köşeleri sırayla sol üst, sol alt, sağ alt, sağ üst olan dörtgen. */
	Quads corners(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, int upper, int lower) {
		int index = next(), i = index * 8, c = index * 4;
		at[i] = ax;
		at[i + 1] = ay;
		at[i + 2] = bx;
		at[i + 3] = by;
		at[i + 4] = cx;
		at[i + 5] = cy;
		at[i + 6] = dx;
		at[i + 7] = dy;
		colors[c] = colors[c + 3] = upper;
		colors[c + 1] = colors[c + 2] = lower;
		return this;
	}

	Quads textured(float left, float top, float right, float bottom, float u0, float v0, float u1, float v1, int upper, int lower) {
		if (uv.length == 0) {
			uv = new float[at.length];
		}
		rect(left, top, right, bottom, upper, lower);
		int i = (count - 1) * 8;
		uv[i] = uv[i + 2] = u0;
		uv[i + 4] = uv[i + 6] = u1;
		uv[i + 1] = uv[i + 7] = v0;
		uv[i + 3] = uv[i + 5] = v1;
		return this;
	}

	/** Düz renkli grubu çizer; dörtgenlerin hepsi verilen alanın içinde kalmalıdır. */
	public void draw(GuiGraphicsExtractor g, int left, int top, int right, int bottom) {
		draw(g, null, left, top, right, bottom);
	}

	void draw(GuiGraphicsExtractor g, TextureSetup texture, int left, int top, int right, int bottom) {
		if (count == 0) {
			return;
		}
		GuiElementRenderState sample = probe(g, left, top, right, bottom);
		if (sample == null || !(sample instanceof net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState filled)) {
			return;
		}
		((GuiState) g).basefinder$addElement(new Element(texture == null ? filled.pipeline() : RenderPipelines.GUI_TEXTURED,
				texture == null ? filled.textureSetup() : texture, filled.pose(), filled.scissorArea(), filled.bounds(),
				at, texture == null ? NO_UV : uv, colors, count));
	}

	/** GuiGraphicsTextMixin ile GuiGraphicsExtractor'a eklenir. */
	public interface GuiState {
		void basefinder$addElement(GuiElementRenderState element);
	}

	private record Element(RenderPipeline pipeline, TextureSetup textureSetup, Matrix3x2fc pose, ScreenRectangle scissorArea,
			ScreenRectangle bounds, float[] at, float[] uv, int[] colors, int count) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer consumer) {
			for (int i = 0; i < count * 4; i++) {
				VertexConsumer vertex = consumer.addVertexWith2DPose(pose, at[i * 2], at[i * 2 + 1]);
				if (uv.length > 0) {
					vertex.setUv(uv[i * 2], uv[i * 2 + 1]);
				}
				vertex.setColor(colors[i]);
			}
		}
	}
}
