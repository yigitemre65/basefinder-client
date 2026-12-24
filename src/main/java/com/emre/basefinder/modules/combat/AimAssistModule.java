package com.emre.basefinder.modules.combat;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.DecimalSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.AimControl;
import com.emre.basefinder.util.BlockClicks;
import com.emre.basefinder.util.Keys;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.TargetFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Nişangahı görüş açındaki hedefe doğru yumuşakça kaydırır; vuruşu sen yaparsın.
 * - Nişangah hedefin seçili bölgesindeyse hiç dokunmaz; değilse o bölgenin nişangaha en yakın noktasına çeker (kutunun
 *   ortasına zorla kilitlenmez, farenle çekişmez).
 * - Hedefin son tick'teki hareketine göre birkaç tick sonraki yerine nişan alır (koşan hedefin gerisinde kalmaz).
 * - Seçilen hedefte kalır; menzilden, açıdan çıkana ya da ölene kadar başka hedefe atlamaz.
 * - İstenirse yalnızca elde silah varken ya da sol tıklarken çalışır (kristal / blok koyarken nişan çekilmez).
 */
public class AimAssistModule extends Module {
	// Ne zaman çalışır
	private final BooleanSetting weaponOnly = addSetting(new BooleanSetting("weapon", "Yalnızca elde silah varken", true));
	private final BooleanSetting clickOnly = addSetting(new BooleanSetting("onclick", "Yalnızca sol tıklarken", false));
	private final BooleanSetting whileBlocking = addSetting(new BooleanSetting("blocking", "Eşya kullanırken de çalış", false));

	// Kimi seçer
	private final DecimalSetting range = addSetting(new DecimalSetting("range", "Hedef menzili (blok)", 4.5, 1.0, 6.0, 0.05, 2));
	private final IntSetting fov = addSetting(new IntSetting("fov", "Hedef arama açısı (derece)", 120, 30, 360, 10));
	private final ChoiceSetting priority = addSetting(new ChoiceSetting("priority", "Hedef önceliği", 1, CombatModules.PRIORITIES));
	private final BooleanSetting checkLos = addSetting(new BooleanSetting("los", "Yalnızca görünen hedefe dön", true));
	private final TargetFilter targets = new TargetFilter(this::addSetting, false);

	// Nasıl döner
	private final ChoiceSetting aimAt = addSetting(new ChoiceSetting("aimat", "Nişan alınacak bölge", 1, "Ayak", "Gövde", "Kafa"));
	private final IntSetting predict = addSetting(new IntSetting("predict", "Hareket tahmini (tick)", 2, 0, 5, 1));
	private final IntSetting rotationSpeed = addSetting(new IntSetting("rotspeed", "En yüksek dönüş hızı (derece/sn)", 600, 10, 3600, 10));
	private final IntSetting verticalSpeed = addSetting(new IntSetting("vspeed", "Dikey dönüş hızı (yatayın yüzdesi)", 60, 0, 100, 5));
	private final IntSetting ignoreMouse = addSetting(new IntSetting("ignoremouse", "Dönerken fareni yavaşlat (%)", 0, 0, 100, 5));

	/** Sol tık bırakıldıktan sonra bu kadar süre daha nişan alınır (tıklamalar arası boşlukta durmasın). */
	private static final long CLICK_GRACE_MS = 400;

	/** Kilitlenilen hedef; geçersiz olunca yeniden seçilir. */
	private Entity current;
	private long lastClickAt;

	public AimAssistModule() {
		super("aimassist", "AimAssist", "Nişangahını yakındaki hedefe yumuşakça çevirir; vuruşu sen yaparsın", Category.COMBAT, NO_KEY);
	}

	@Override
	protected void onEnable() {
		current = null;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || CombatModules.containerOpen() || mc.gui.screen() != null
				|| (!whileBlocking.get() && player.isUsingItem()) || (weaponOnly.get() && !CombatModules.holdsWeapon(player))) {
			current = null;
			return;
		}
		long now = System.currentTimeMillis();
		if (Keys.isPhysicallyDown(mc.options.keyAttack)) {
			lastClickAt = now;
		}
		if (clickOnly.get() && now - lastClickAt > CLICK_GRACE_MS) {
			return;
		}
		double max = range.getDouble() * range.getDouble();
		if (current == null || !valid(current, max)) {
			current = targets.stream()
					.filter(e -> valid(e, max))
					.min(CombatModules.priority(priority.get()))
					.orElse(null);
		}
		if (current == null) {
			return;
		}
		AABB region = region(current);
		Vec3 eyes = Rotations.eyes();
		Vec3 look = eyes.add(player.getViewVector(1.0F).scale(range.getDouble() + 1.0));
		if (region.contains(eyes) || region.clip(eyes, look).isPresent()) {
			// Nişangah zaten hedefte: fareyi oyuncuya bırak
			return;
		}
		Vec3 point = nearestPoint(player, region);
		if (checkLos.get() && !visible(eyes, point, region)) {
			return;
		}
		float[] rot = Rotations.needed(point);
		AimControl.aim(rot[0], rot[1], rotationSpeed.get(), 1.0F - ignoreMouse.get() / 100.0F, verticalSpeed.get() / 100.0F);
	}

	private boolean valid(Entity entity, double maxSq) {
		return targets.test(entity) && TargetFilter.distanceSq(entity) <= maxSq
				&& (fov.get() >= 360 || Rotations.angleToClientLook(region(entity).getCenter()) <= fov.get() / 2.0);
	}

	/**
	 * Hedefin görünen bir yeri var mı: nişan noktası, bölgenin ortası, üstü ya da altı. Yalnızca ortaya bakılınca blok
	 * arkasından kafası görünen hedef "duvar arkasında" sayılıyordu.
	 */
	private static boolean visible(Vec3 eyes, Vec3 point, AABB region) {
		Vec3 center = region.getCenter();
		return BlockClicks.clearBetween(eyes, point) || BlockClicks.clearBetween(eyes, center)
				|| BlockClicks.clearBetween(eyes, new Vec3(center.x, region.maxY, center.z))
				|| BlockClicks.clearBetween(eyes, new Vec3(center.x, region.minY, center.z));
	}

	/**
	 * Hedefin nişan alınacak bölgesi: seçili yükseklik bandı, kenarlardan biraz içeride (kenar sıyırınca ıskalanmasın),
	 * son tick'teki hareketine göre "predict" tick ileri kaydırılmış.
	 */
	private AABB region(Entity entity) {
		AABB box = entity.getBoundingBox();
		double height = box.getYsize();
		double from;
		double to;
		switch (aimAt.get()) {
			case 0 -> {
				from = 0.05;
				to = 0.35;
			}
			case 2 -> {
				from = 0.75;
				to = 0.95;
			}
			default -> {
				from = 0.3;
				to = 0.8;
			}
		}
		double inset = Math.min(0.1, box.getXsize() * 0.2);
		AABB band = new AABB(box.minX + inset, box.minY + height * from, box.minZ + inset,
				box.maxX - inset, box.minY + height * to, box.maxZ - inset);
		Vec3 motion = entity.position().subtract(entity.xo, entity.yo, entity.zo);
		return band.move(motion.scale(predict.get()));
	}

	/** Bölgenin, oyuncunun şu anki bakışına açıca en yakın noktası. */
	private static Vec3 nearestPoint(LocalPlayer player, AABB region) {
		Vec3 best = region.getCenter();
		double bestAngle = Double.MAX_VALUE;
		for (int i = 0; i <= 4; i++) {
			for (int j = 0; j <= 4; j++) {
				for (int k = 0; k <= 4; k++) {
					Vec3 point = new Vec3(Mth.lerp(i / 4.0, region.minX, region.maxX), Mth.lerp(j / 4.0, region.minY, region.maxY),
							Mth.lerp(k / 4.0, region.minZ, region.maxZ));
					float[] rot = Rotations.needed(point);
					double angle = Rotations.angle(rot[0], rot[1], player.getYRot(), player.getXRot());
					if (angle < bestAngle) {
						bestAngle = angle;
						best = point;
					}
				}
			}
		}
		return best;
	}
}
