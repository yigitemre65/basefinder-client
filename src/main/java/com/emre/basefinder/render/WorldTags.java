package com.emre.basefinder.render;

import com.emre.basefinder.gui.GlassHud;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Dünyadaki kutuların adını taşıyan cam etiketler. Dünya çizilirken toplanır, HUD'da o karenin matrisiyle (bkz.
 * {@link Projector}) ekrana çizilir: yazı her mesafede aynı boyda ve keskin kalır.
 */
public final class WorldTags {
	/** Bir karede en fazla bu kadar etiket; en yakındakiler kalır. */
	private static final int MAX_TAGS = 60;
	/** Üst üste gelen etiket en fazla bu kadar kez yukarı kaydırılır; hâlâ sığmıyorsa uzaktaki çizilmez. */
	private static final int MAX_LIFTS = 5;
	private static final int COLOR_HEALTH_FULL = 0xFF7CE38B;
	private static final int COLOR_HEALTH_HALF = 0xFFFFDB87;
	private static final int COLOR_HEALTH_LOW = 0xFFFF6B7D;

	private record Tag(String title, String info, Vec3 pos, double distance, int color, boolean strong, float health, float alpha) {
	}

	/** Ekrandaki yeri belli etiket; ölçüler GUI biriminde. */
	private record Placed(Tag tag, float left, float top, float width, float height) {
		boolean overlaps(float l, float t, float w, float h) {
			return l < left + width && left < l + w && t < top + height && top < t + h;
		}
	}

	private static final List<Tag> TAGS = new ArrayList<>();
	private static final float[] SCREEN = new float[2];

	private WorldTags() {
	}

	/** Yeni kare: önceki karenin etiketleri atılır. */
	static void clear() {
		TAGS.clear();
	}

	static void add(String title, String info, Vec3 pos, double distance, int color, boolean strong, float health, float alpha) {
		TAGS.add(new Tag(title, info, pos, distance, color, strong, health, alpha));
	}

	public static void draw(GuiGraphicsExtractor graphics) {
		if (TAGS.isEmpty()) {
			return;
		}
		// Base ve waypoint adları önce yer seçer, sonra yakından uzağa diğerleri
		TAGS.sort(Comparator.comparing((Tag tag) -> !tag.strong()).thenComparingDouble(Tag::distance));
		float ratio = GlassHud.ratio();
		List<Placed> placed = new ArrayList<>();
		GlassHud.begin(graphics, 0, 0);
		try {
			for (Tag tag : TAGS) {
				if (placed.size() >= MAX_TAGS) {
					break;
				}
				if (Projector.toScreen(tag.pos(), graphics.guiWidth(), graphics.guiHeight(), SCREEN)) {
					place(tag, ratio, graphics.guiWidth(), graphics.guiHeight(), placed);
				}
			}
		} finally {
			GlassHud.end(graphics);
		}
		for (int i = placed.size() - 1; i >= 0; i--) {
			Placed item = placed.get(i);
			Tag tag = item.tag();
			GlassHud.begin(graphics, item.left(), item.top());
			try {
				GlassHud.fade(tag.alpha());
				float health = tag.health();
				GlassHud.tag(graphics, tag.title(), tag.info(), tag.color(), tag.strong(), health,
						health > 0.66F ? COLOR_HEALTH_FULL : health > 0.33F ? COLOR_HEALTH_HALF : COLOR_HEALTH_LOW);
			} finally {
				GlassHud.end(graphics);
			}
		}
	}

	private static void place(Tag tag, float ratio, int guiWidth, int guiHeight, List<Placed> placed) {
		float width = GlassHud.tagWidth(tag.title(), tag.info(), tag.strong()) * ratio;
		float height = GlassHud.tagHeight(tag.health() >= 0) * ratio;
		float left = SCREEN[0] - width / 2;
		float top = SCREEN[1] - height;
		if (left > guiWidth || left + width < 0 || top > guiHeight || top + height < 0) {
			return;
		}
		// Yarısı ekrandan taşan etiket okunmaz: kenara yaslanır
		left = Mth.clamp(left, 2, Math.max(2, guiWidth - width - 2));
		top = Math.max(2, top);
		for (int lift = 0; lift <= MAX_LIFTS; lift++) {
			Placed blocking = null;
			for (Placed other : placed) {
				if (other.overlaps(left, top, width, height)) {
					blocking = other;
					break;
				}
			}
			if (blocking == null) {
				if (HudLayout.covers(left, top, left + width, top + height)) {
					return;
				}
				placed.add(new Placed(tag, left, top, width, height));
				return;
			}
			top = blocking.top() - height - ratio;
			if (top < 0) {
				return;
			}
		}
	}
}
