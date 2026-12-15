package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.setting.BooleanSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Elde tutulan atılabilir eşyanın (yay, arbalet, mızrak, inci, kartopu, yumurta, iksir, tecrübe şişesi) izleyeceği
 * yolu ve düşeceği noktayı çizer.
 *
 * Yol tahmin edilmez, hesaplanır: oyunun mermiye uyguladığı fizik (fırlatma hızı, yer çekimi, hava direnci) burada
 * tick tick tekrarlanır. Sayılar eşyadan eşyaya değişir ve hepsi oyunun kendi sınıflarından alınmıştır
 * (bkz. Launch). Hesaba girmeyenler: fırlatmadaki küçük rastgele sapma (önceden bilinemez) ve su içindeki yavaşlama.
 */
public class TrajectoriesModule extends Module {
	/**
	 * Bir eşyanın fırlatma özellikleri.
	 *
	 * @param power       çıkış hızı (blok/tick)
	 * @param pitchOffset bakış açısına eklenen dikey açı; iksir ve tecrübe şişesi 20 derece yukarı atılır
	 * @param gravity     her tick dikey hızdan düşülen miktar
	 * @param arrowOrder  ok tipi mermiler önce hareket eder, sonra yavaşlar ve düşer; atılanlar tersini yapar
	 */
	private record Launch(float power, float pitchOffset, double gravity, boolean arrowOrder) {
	}

	private static final double ARROW_GRAVITY = 0.05;
	private static final double THROWN_GRAVITY = 0.03;
	private static final double POTION_GRAVITY = 0.05;
	private static final double BOTTLE_GRAVITY = 0.07;
	private static final float BOW_MAX_POWER = 3.0F;
	private static final float CROSSBOW_POWER = 3.15F;
	private static final float BOTTLE_POWER = 0.7F;
	private static final float THROW_UP_ANGLE = -20.0F;
	/** Yay bu gücün altında ok atmaz; gerilmeye yeni başlanmışken de anlamlı bir yol çizilsin diye alt sınır. */
	private static final float BOW_MIN_POWER = 0.1F;
	/** Hava direnci: her tick hızın bu kadarı kalır. */
	private static final double AIR_DRAG = 0.99;
	/** Mermi gözün biraz altından çıkar. */
	private static final double EYE_OFFSET = 0.1;
	/** Oyunun mermi-canlı çarpışmasında canlının kutusuna eklediği pay. */
	private static final double ENTITY_MARGIN = 0.3;
	/** Bundan uzun uçuşlar hesaplanmaz (15 sn): boşluğa atılan mermi sonsuza kadar düşmesin. */
	private static final int MAX_TICKS = 300;
	/** İlk adımlar çizilmez: yol gözün dibinden başlar ve çizilirse görüşü kapatır. */
	private static final int HIDDEN_TICKS = 2;
	private static final double LANDING_SIZE = 0.25;
	private static final int COLOR_PATH = 0xFF7DD3FC;
	private static final int COLOR_BLOCK_HIT = 0xFFFDE047;
	private static final int COLOR_ENTITY_HIT = 0xFFFF5C5C;

	private final BooleanSetting landing = addSetting(new BooleanSetting("landing", "Düşüş noktası", true));
	private final BooleanSetting entities = addSetting(new BooleanSetting("entities", "Vurulacak canlıyı işaretle", true));
	private final BooleanSetting whenIdle = addSetting(new BooleanSetting("idle", "Yay gerilmeden de göster", true));
	private final ColorSetting pathColor = addSetting(new ColorSetting("color", "Yol rengi", COLOR_PATH));
	private final IntSetting width = addSetting(new IntSetting("width", "Çizgi kalınlığı", 2, 1, 4, 1));

	public TrajectoriesModule() {
		super("trajectories", "Atış Yolu", "Ok, inci, iksir gibi atılanların yolunu ve düşeceği yeri çizer",
				Category.RENDER, InputConstants.KEY_Z);
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null) {
			return;
		}
		Launch launch = launchOf(player);
		if (launch == null) {
			return;
		}

		float partialTick = context.deltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 cameraPos = context.camera().position();
		Vec3 position = player.getEyePosition(partialTick).subtract(0.0, EYE_OFFSET, 0.0);
		Vec3 velocity = launchVelocity(player, launch, partialTick);

		for (int tick = 0; tick < MAX_TICKS; tick++) {
			if (!launch.arrowOrder()) {
				velocity = new Vec3(velocity.x, velocity.y - launch.gravity(), velocity.z).scale(AIR_DRAG);
			}
			Vec3 next = position.add(velocity);

			BlockHitResult blockHit = level.clip(new ClipContext(position, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			Vec3 end = blockHit.getType() == HitResult.Type.MISS ? next : blockHit.getLocation();
			Entity struck = entities.get() ? firstEntityOnPath(level, player, position, end) : null;
			if (struck != null) {
				end = struck.getBoundingBox().inflate(ENTITY_MARGIN).clip(position, end).orElse(end);
			}

			if (tick >= HIDDEN_TICKS) {
				EspDraw.line(position, end, pathColor.get(), width.get(), cameraPos);
			}
			if (struck != null) {
				EspDraw.box(struck.getBoundingBox(), COLOR_ENTITY_HIT, cameraPos);
				return;
			}
			if (blockHit.getType() != HitResult.Type.MISS) {
				if (landing.get()) {
					EspDraw.box(AABB.ofSize(end, LANDING_SIZE, LANDING_SIZE, LANDING_SIZE), COLOR_BLOCK_HIT, cameraPos);
				}
				return;
			}

			position = next;
			if (launch.arrowOrder()) {
				velocity = velocity.scale(AIR_DRAG);
				velocity = new Vec3(velocity.x, velocity.y - launch.gravity(), velocity.z);
			}
			if (position.y < level.getMinY()) {
				return;
			}
		}
	}

	/** Oyuncunun elindeki (önce ana el, sonra diğer el) atılabilir eşyanın fırlatma özellikleri; yoksa null. */
	private @Nullable Launch launchOf(LocalPlayer player) {
		Launch main = launchOf(player, player.getMainHandItem());
		return main != null ? main : launchOf(player, player.getOffhandItem());
	}

	private @Nullable Launch launchOf(LocalPlayer player, ItemStack stack) {
		Item item = stack.getItem();
		boolean using = player.isUsingItem() && player.getUseItem() == stack;
		if (item instanceof BowItem) {
			if (using) {
				// Yay gerildikçe güç artar; çizilen yol o an bırakılsa okun izleyeceği yoldur
				float power = Math.max(BowItem.getPowerForTime(player.getTicksUsingItem()), BOW_MIN_POWER);
				return new Launch(power * BOW_MAX_POWER, 0.0F, ARROW_GRAVITY, true);
			}
			return whenIdle.get() ? new Launch(BOW_MAX_POWER, 0.0F, ARROW_GRAVITY, true) : null;
		}
		if (item instanceof CrossbowItem) {
			ChargedProjectiles charged = stack.get(DataComponents.CHARGED_PROJECTILES);
			// Havai fişek düşmez ve kendi kendine hızlanır: bu fizikle hesaplanmaz
			boolean arrowLoaded = CrossbowItem.isCharged(stack) && charged != null && !charged.contains(Items.FIREWORK_ROCKET);
			return arrowLoaded ? new Launch(CROSSBOW_POWER, 0.0F, ARROW_GRAVITY, true) : null;
		}
		if (item instanceof TridentItem) {
			return using || whenIdle.get() ? new Launch(TridentItem.PROJECTILE_SHOOT_POWER, 0.0F, ARROW_GRAVITY, true) : null;
		}
		if (item instanceof SnowballItem || item instanceof EggItem || item instanceof EnderpearlItem) {
			return new Launch(SnowballItem.PROJECTILE_SHOOT_POWER, 0.0F, THROWN_GRAVITY, false);
		}
		if (item instanceof ThrowablePotionItem) {
			return new Launch(ThrowablePotionItem.PROJECTILE_SHOOT_POWER, THROW_UP_ANGLE, POTION_GRAVITY, false);
		}
		if (item instanceof ExperienceBottleItem) {
			return new Launch(BOTTLE_POWER, THROW_UP_ANGLE, BOTTLE_GRAVITY, false);
		}
		return null;
	}

	/** Projectile.shootFromRotation: bakış yönünde çıkış hızı, üstüne oyuncunun kendi hızı. */
	private static Vec3 launchVelocity(LocalPlayer player, Launch launch, float partialTick) {
		float pitch = player.getXRot(partialTick) * Mth.DEG_TO_RAD;
		float yaw = player.getYRot(partialTick) * Mth.DEG_TO_RAD;
		float pitchWithOffset = (player.getXRot(partialTick) + launch.pitchOffset()) * Mth.DEG_TO_RAD;
		Vec3 direction = new Vec3(-Mth.sin(yaw) * Mth.cos(pitch), -Mth.sin(pitchWithOffset), Mth.cos(yaw) * Mth.cos(pitch)).normalize();
		Vec3 movement = player.getKnownMovement();
		// Yerdeyken oyuncunun dikey hızı mermiye geçmez (yoksa yer çekiminin sabit aşağı hızı her atışı kısaltırdı)
		return direction.scale(launch.power()).add(movement.x, player.onGround() ? 0.0 : movement.y, movement.z);
	}

	/** Yolun bu parçasının çarptığı, oyuncuya en yakın canlı; yoksa null. */
	private static @Nullable Entity firstEntityOnPath(ClientLevel level, LocalPlayer player, Vec3 from, Vec3 to) {
		Entity nearest = null;
		double nearestDistance = Double.MAX_VALUE;
		AABB reach = new AABB(from, to).inflate(1.0);
		for (Entity entity : level.getEntities(player, reach, candidate -> candidate instanceof LivingEntity && candidate.isAlive() && !candidate.isSpectator())) {
			Optional<Vec3> hit = entity.getBoundingBox().inflate(ENTITY_MARGIN).clip(from, to);
			if (hit.isPresent()) {
				double distance = hit.get().distanceToSqr(from);
				if (distance < nearestDistance) {
					nearestDistance = distance;
					nearest = entity;
				}
			}
		}
		return nearest;
	}
}
