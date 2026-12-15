package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Iterator;

/** Savaşta ne olduğunu gösteren hafif, zamanla sönen 3B efektler. Hepsi yalnızca senin ekranında çizilir. */
public final class CombatVisuals {
	private static final int COLOR_ACCENT = 0xFF8B5CF6;

	private CombatVisuals() {
	}

	/** Rengin saydamlığını verilen oranla çarpar (0 görünmez, 1 olduğu gibi). */
	private static int fade(int color, float amount) {
		return color & 0x00FFFFFF | Math.round((color >>> 24) * Mth.clamp(amount, 0.0F, 1.0F)) << 24;
	}

	/** Yavaşlayarak oturan geçiş (ease-out cubic). */
	private static float easeOut(float t) {
		float remaining = 1.0F - t;
		return 1.0F - remaining * remaining * remaining;
	}

	/**
	 * Son vurduğun canlının çevresinde, gövdesi boyunca aşağı yukarı süzülen bir halka ve onu izleyen soluk bir ikinci
	 * halka: kime kilitlendiğin kalabalıkta bile belli olur. Hedef ölünce, uzaklaşınca ya da süre dolunca söner.
	 */
	static class TargetRendererModule extends Module {
		private final ColorSetting color = addSetting(new ColorSetting("color", "Renk", COLOR_ACCENT));
		private final IntSetting keepSeconds = addSetting(new IntSetting("keep", "Vurmazsan kaybolma süresi (sn)", 4, 1, 15, 1));
		private final IntSetting speed = addSetting(new IntSetting("speed", "Süzülme hızı", 5, 1, 10, 1));

		private @Nullable Entity target;
		private long lastHit;

		TargetRendererModule() {
			super("targetrender", "Target Renderer", "Vurduğun hedefin çevresinde süzülen bir halka çizer", Category.RENDER, NO_KEY);
		}

		@Override
		public void onAttackEntity(Minecraft mc, Entity entity) {
			if (entity instanceof LivingEntity) {
				target = entity;
				lastHit = System.currentTimeMillis();
			}
		}

		@Override
		public void onWorldRender(LevelExtractionContext context) {
			Entity entity = target;
			LocalPlayer player = Minecraft.getInstance().player;
			if (entity == null || player == null) {
				return;
			}
			long age = System.currentTimeMillis() - lastHit;
			long keep = keepSeconds.get() * 1000L;
			if (!entity.isAlive() || entity.isRemoved() || age > keep || entity.distanceToSqr(player) > 32 * 32) {
				target = null;
				return;
			}
			// Son yarım saniyede söner
			float alpha = Mth.clamp((keep - age) / 500.0F, 0.0F, 1.0F);
			AABB box = EspDraw.interpolatedBox(entity, context.deltaTracker().getGameTimeDeltaPartialTick(false));
			Vec3 cameraPos = context.camera().position();
			double seconds = System.nanoTime() / 1.0E9 * speed.get() / 5.0;
			float radius = (float) (box.getXsize() * 0.75 + 0.15);
			double height = box.getYsize();
			// Halka sinüsle gövde boyunca gidip gelir; ikinci halka biraz geriden izler
			for (int i = 0; i < 2; i++) {
				double wave = 0.5 + 0.5 * Math.sin(seconds * Math.PI - i * 0.35);
				Vec3 center = new Vec3((box.minX + box.maxX) / 2.0, box.minY + wave * height, (box.minZ + box.maxZ) / 2.0);
				float strength = alpha * (i == 0 ? 1.0F : 0.4F);
				EspDraw.highlightCircle(center, radius, fade(color.get(), strength), 2.0F, fade(color.get(), strength * 0.12F), cameraPos);
			}
		}
	}

	/** Zıpladığın yerden genişleyerek sönen halkalar. */
	static class JumpCirclesModule extends Module {
		private record Circle(Vec3 pos, long at) {
		}

		private final ColorSetting color = addSetting(new ColorSetting("color", "Renk", COLOR_ACCENT));
		private final IntSetting duration = addSetting(new IntSetting("duration", "Süre (ms)", 700, 200, 2000, 50));
		private final IntSetting size = addSetting(new IntSetting("size", "En büyük yarıçap (blok x10)", 12, 4, 30, 1));

		private final ArrayDeque<Circle> circles = new ArrayDeque<>();
		private boolean wasOnGround = true;

		JumpCirclesModule() {
			super("jumpcircles", "Jump Circles", "Zıpladığın yerde genişleyip sönen halkalar çıkar", Category.RENDER, NO_KEY);
		}

		@Override
		protected void onDisable() {
			circles.clear();
		}

		@Override
		public void onTick(Minecraft mc) {
			LocalPlayer player = mc.player;
			if (player == null) {
				circles.clear();
				return;
			}
			// Zıplama anı: yerden kalkış ve yukarı doğru hız (düşerek ayrılmak sayılmaz)
			if (wasOnGround && !player.onGround() && player.getDeltaMovement().y > 0.0) {
				circles.add(new Circle(player.position().add(0.0, 0.02, 0.0), System.currentTimeMillis()));
			}
			wasOnGround = player.onGround();
		}

		@Override
		public void onWorldRender(LevelExtractionContext context) {
			long now = System.currentTimeMillis();
			Vec3 cameraPos = context.camera().position();
			for (Iterator<Circle> it = circles.iterator(); it.hasNext(); ) {
				Circle circle = it.next();
				float t = (now - circle.at) / (float) duration.get();
				if (t >= 1.0F) {
					it.remove();
					continue;
				}
				float radius = 0.1F + easeOut(t) * size.get() / 10.0F;
				float alpha = 1.0F - t;
				EspDraw.highlightCircle(circle.pos, radius, fade(color.get(), alpha), 2.0F, fade(color.get(), alpha * 0.15F), cameraPos);
			}
		}
	}

	/** Vurduğun yerde kısa bir patlama: genişleyen halka ve dışa saçılan kıvılcım çizgileri. */
	static class HitEffectModule extends Module {
		private record Hit(Vec3 pos, float width, long at, float spin) {
		}

		private static final int SPARKS = 8;

		private final ColorSetting color = addSetting(new ColorSetting("color", "Renk", 0xFFFF5E5E));
		private final IntSetting duration = addSetting(new IntSetting("duration", "Süre (ms)", 400, 100, 1500, 50));
		private final BooleanSetting sparks = addSetting(new BooleanSetting("sparks", "Kıvılcımlar", true));

		private final ArrayDeque<Hit> hits = new ArrayDeque<>();

		HitEffectModule() {
			super("hiteffect", "Hit Effect", "Vurduğun yerde kısa bir halka ve kıvılcım efekti çıkar", Category.RENDER, NO_KEY);
		}

		@Override
		protected void onDisable() {
			hits.clear();
		}

		@Override
		public void onAttackEntity(Minecraft mc, Entity entity) {
			AABB box = entity.getBoundingBox();
			// Göğüs hizası; çok küçük varlıkta ortası
			Vec3 pos = new Vec3((box.minX + box.maxX) / 2.0, box.minY + box.getYsize() * 0.6, (box.minZ + box.maxZ) / 2.0);
			hits.add(new Hit(pos, (float) box.getXsize(), System.currentTimeMillis(), (float) (Math.random() * Math.PI)));
			while (hits.size() > 16) {
				hits.poll();
			}
		}

		@Override
		public void onWorldRender(LevelExtractionContext context) {
			long now = System.currentTimeMillis();
			Vec3 cameraPos = context.camera().position();
			for (Iterator<Hit> it = hits.iterator(); it.hasNext(); ) {
				Hit hit = it.next();
				float t = (now - hit.at) / (float) duration.get();
				if (t >= 1.0F) {
					it.remove();
					continue;
				}
				float grow = easeOut(t);
				float alpha = 1.0F - t;
				int stroke = fade(color.get(), alpha);
				EspDraw.highlightCircle(hit.pos, hit.width * 0.5F + grow * 0.6F, stroke, 2.0F, 0, cameraPos);
				if (!sparks.get()) {
					continue;
				}
				// Kıvılcımlar çevreye eşit aralıkla saçılır; iç uç da dışarı kaçtığı için çizgi uzayıp kısalır
				for (int i = 0; i < SPARKS; i++) {
					double angle = hit.spin + i * Math.PI * 2.0 / SPARKS;
					double rise = (i % 2 == 0 ? 0.25 : -0.15) * grow;
					Vec3 dir = new Vec3(Math.cos(angle), rise, Math.sin(angle));
					Vec3 start = hit.pos.add(dir.scale(0.2 + grow * 0.5));
					Vec3 end = hit.pos.add(dir.scale(0.35 + grow * 0.9));
					EspDraw.highlightLine(start, end, stroke, 1.5F, cameraPos);
				}
			}
		}
	}

	/** Arkanda, giderek solan bir iz bırakır. */
	static class TrailsModule extends Module {
		private record Point(Vec3 pos, long at) {
		}

		private final ColorSetting color = addSetting(new ColorSetting("color", "Renk", COLOR_ACCENT));
		private final IntSetting length = addSetting(new IntSetting("length", "İz süresi (ms)", 1000, 200, 5000, 100));
		private final BooleanSetting thirdPersonOnly = addSetting(new BooleanSetting("thirdperson", "Yalnızca üçüncü şahıs kamerada", true));

		private final ArrayDeque<Point> points = new ArrayDeque<>();

		TrailsModule() {
			super("trails", "Trails", "Arkanda giderek solan bir iz bırakırsın", Category.RENDER, NO_KEY);
		}

		@Override
		protected void onDisable() {
			points.clear();
		}

		@Override
		public void onTick(Minecraft mc) {
			LocalPlayer player = mc.player;
			if (player == null) {
				points.clear();
				return;
			}
			Vec3 pos = player.position().add(0.0, 0.1, 0.0);
			// Dururken aynı noktayı tekrar tekrar eklemeye gerek yok
			if (points.isEmpty() || points.peekLast().pos.distanceToSqr(pos) > 0.0025) {
				points.add(new Point(pos, System.currentTimeMillis()));
			}
		}

		@Override
		public void onWorldRender(LevelExtractionContext context) {
			long now = System.currentTimeMillis();
			while (!points.isEmpty() && now - points.peekFirst().at > length.get()) {
				points.poll();
			}
			if (thirdPersonOnly.get() && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
				return;
			}
			Vec3 cameraPos = context.camera().position();
			Point previous = null;
			for (Point point : points) {
				if (previous != null && previous.pos.distanceToSqr(point.pos) < 16.0) {
					// Yeni kısım parlak, eski kısım soluk
					float alpha = 1.0F - (now - point.at) / (float) length.get();
					EspDraw.highlightLine(previous.pos, point.pos, fade(color.get(), alpha), 2.5F, cameraPos);
				}
				previous = point;
			}
		}
	}
}
