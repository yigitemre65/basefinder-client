package com.emre.basefinder.modules.combat;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.DecimalSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.TargetFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import com.emre.basefinder.util.Swing;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Nişangahın üstündeki hedefe kendiliğinden vurur; nereye bakacağın sende kalır. */
public class TriggerBotModule extends Module implements CombatModules.Aura {
	/**
	 * Eski "range" ayarı nişangah oyunun 3 blokluk kendi hedeflemesinden geldiği için hiçbir şeyi uzatmıyordu. Anahtar
	 * bilerek değişti: artık gerçekten etkili ve kayıtlı 6 blok değeri bu ayara geçmemeli.
	 */
	private final DecimalSetting range = addSetting(new DecimalSetting("reach", "Vuruş menzili (blok)", 3.4, 1.0, 6.0, 0.05, 2));
	private final AttackTimer timer = new AttackTimer(this::addSetting);
	private final BooleanSetting whileBlocking = addSetting(new BooleanSetting("blocking", "Kalkan tutarken / eşya kullanırken de vur", false));
	private final TargetFilter targets = new TargetFilter(this::addSetting, false);
	private final BooleanSetting crits = addSetting(new BooleanSetting("crits", "Zıplarken kritik vuruş için düşüşü bekle", true));
	/**
	 * Düşüş bundan uzaktaysa beklemeden vurulur. Jump Reset her darbede zıplattığı için eski sınırsız bekleme yakın dövüşte
	 * 8 olası vuruşun yaklaşık 2'sini kaçırıyordu (2026-11-01: 5 saniyede 19-29 tick hazır, 6 vuruş).
	 */
	private final IntSetting critWait = addSetting(new IntSetting("critwait", "Kritik için en fazla kaç tick bekle", 3, 0, 8, 1));
	private final BooleanSetting critSprint =addSetting(new BooleanSetting("critsprint", "Kritik için koşmayı bırak", true));
	private final BooleanSetting weaponOnly = addSetting(new BooleanSetting("weapon", "Yalnızca elde silah varken", false));
	private final BooleanSetting skipShield = addSetting(new BooleanSetting("shield", "Kalkanını sana tutana vurma (balta hariç)", true));

	/** Kritik vuruş için en çok bu kadar tick beklenir (yükselme ~6 tick sürer); sonra yine de vurulur. */
	private static final int MAX_CRIT_WAIT = 8;
	private int critWaited;
	/** Koşma bu tick'in hareket paketinde bırakıldı; paket gidince bu hedefe kritik vurulacak. */
	private Entity sprintResetTarget;
	private static final long HIT_WATCH_MS = 500;
	private LivingEntity lastTarget;
	private double lastDistance;
	private long lastAttackAt;
	private int lastHurtTime;
	private boolean lastHit;
	private static final double SAMPLE_RANGE = 8.0;
	private static final long SAMPLE_LOG_MS = 5000;
	private final Queue<Integer> incoming = new ConcurrentLinkedQueue<>();
	private long lastSampleLog;
	private int sampled;
	private double sampleSum;
	private double sampleMin = Double.MAX_VALUE;
	private int outOfReach;
	private int offTarget;
	private int charging;
	private int ready;
	private int attacks;

	public TriggerBotModule() {
		super("triggerbot", "TriggerBot", "Nişangahın üstündeki hedefe kendiliğinden vurur", Category.COMBAT, NO_KEY);
	}

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		CombatModules.disableOtherAuras(this);
		timer.reset();
		sprintResetTarget = null;
	}

	/**
	 * Oyun koşarken yapılan vuruşu kritik saymaz. Düşerken vuruş hazırsa koşma bu tick'in hareket paketinden önce
	 * bırakılır (sunucuya koşmayı bıraktı bilgisi gider), vuruş paketten hemen sonra yapılır (onPostMotion).
	 */
	@Override
	public void onPreMotion(Minecraft mc) {
		LocalPlayer player = mc.player;
		sprintResetTarget = null;
		if (player == null || !crits.get() || !critSprint.get() || !player.isSprinting() || !canCrit(player)
				|| player.fallDistance <= 0.0) {
			return;
		}
		Entity entity = attackable(mc, player);
		if (entity != null) {
			player.setSprinting(false);
			sprintResetTarget = entity;
		}
	}

	@Override
	public void onPostMotion(Minecraft mc) {
		Entity entity = sprintResetTarget;
		sprintResetTarget = null;
		LocalPlayer player = mc.player;
		if (entity != null && player != null && attackable(mc, player) == entity) {
			attack(mc, player, entity);
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		watchLastAttack();
		sample(mc, player);
		Entity entity = attackable(mc, player);
		if (entity == null) {
			critWaited = 0;
			return;
		}
		if (crits.get() && canCrit(player) && (!player.isSprinting() || critSprint.get())
				&& player.fallDistance <= 0.0 && ticksToFall(player) <= critWait.get() && critWaited++ < MAX_CRIT_WAIT
				&& !escapesBeforeFall(player, entity)) {
			// Zıpladı, henüz yükseliyor: düşmeye başlayınca vurulacak
			return;
		}
		if (crits.get() && critSprint.get() && player.isSprinting() && canCrit(player) && player.fallDistance > 0.0) {
			// Koşarken düşüyor: koşma sonraki tick'in paketinde bırakılıp kritik vurulacak (bkz. onPreMotion)
			return;
		}
		attack(mc, player, entity);
	}

	/** Şu an vurulabilecek, nişangahtaki hedef; yoksa null. */
	private Entity attackable(Minecraft mc, LocalPlayer player) {
		if (CombatModules.containerOpen() || !timer.ready(player) || (!whileBlocking.get() && player.isUsingItem())
				|| (weaponOnly.get() && !CombatModules.holdsWeapon(player))) {
			return null;
		}
		Entity entity = crosshairTarget(mc, player);
		if (entity == null || !targets.test(entity)
				|| entity.getBoundingBox().distanceToSqr(player.getEyePosition()) > range.getDouble() * range.getDouble()) {
			return null;
		}
		if (skipShield.get() && shieldFacing(player, entity) && !player.getMainHandItem().is(ItemTags.AXES)) {
			return null;
		}
		return entity;
	}

	/** Nişangahtaki varlık: oyunun hedefi yoksa bakış yönünde vuruş menziline kadar bakılır, blok engelliyorsa yok. */
	private Entity crosshairTarget(Minecraft mc, LocalPlayer player) {
		if (mc.hitResult instanceof EntityHitResult hit) {
			return hit.getEntity();
		}
		double reach = range.getDouble();
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1.0F);
		Vec3 end = eye.add(look.scale(reach));
		BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		if (block.getType() != HitResult.Type.MISS) {
			end = block.getLocation();
		}
		AABB area = player.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.0);
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, area,
				candidate -> !candidate.isSpectator() && candidate.isPickable(), eye.distanceToSqr(end));
		return hit == null ? null : hit.getEntity();
	}

	private void attack(Minecraft mc, LocalPlayer player, Entity entity) {
		critWaited = 0;
		attacks++;
		double distance = Math.sqrt(entity.getBoundingBox().distanceToSqr(player.getEyePosition()));
		mc.gameMode.attack(player, entity);
		Swing.attack(player);
		timer.reset();
		reportLastAttack();
		lastTarget = entity instanceof LivingEntity living ? living : null;
		lastDistance = distance;
		lastAttackAt = System.currentTimeMillis();
		lastHurtTime = lastTarget == null ? 0 : lastTarget.hurtTime;
	}

	@Override
	public boolean onReceivePacket(Packet<?> packet) {
		if (packet instanceof ClientboundDamageEventPacket damage) {
			noteIncoming(damage);
		} else if (packet instanceof ClientboundBundlePacket bundle) {
			for (Packet<?> inner : bundle.subPackets()) {
				if (inner instanceof ClientboundDamageEventPacket damage) {
					noteIncoming(damage);
				}
			}
		}
		return false;
	}

	/** Ağ iş parçacığı: yalnızca doğrudan vuruşlar (ok, patlama değil) sıraya alınır, mesafe tick'te ölçülür. */
	private void noteIncoming(ClientboundDamageEventPacket damage) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && damage.entityId() == player.getId() && damage.sourceCauseId() >= 0 && damage.sourceCauseId() == damage.sourceDirectId()) {
			incoming.add(damage.sourceCauseId());
		}
	}

	/**
	 * Dövüşün ölçümü. Rakibin vuruş mesafesi ve her tick neden vurulamadığı 5 saniyede bir yazılır: "menzil dışı" çoksa
	 * mesafe, "nişan dışı" çoksa nişan, "dolum" çoksa vuruş hızı sınırıdır. Rakibin konumu ağ gecikmesi kadar eskidir,
	 * yani rakip mesafesi yaklaşıktır.
	 */
	private void sample(Minecraft mc, LocalPlayer player) {
		Vec3 eye = player.getEyePosition();
		Integer attackerId;
		while ((attackerId = incoming.poll()) != null) {
			if (mc.level.getEntity(attackerId) instanceof Player attacker) {
				BaseFinderClient.LOGGER.info("[Rakip vuruşu] {}: {} blok", attacker.getName().getString(),
						String.format("%.2f", Math.sqrt(player.getBoundingBox().distanceToSqr(attacker.getEyePosition()))));
			}
		}
		Player enemy = null;
		double nearest = SAMPLE_RANGE * SAMPLE_RANGE;
		for (Player other : mc.level.players()) {
			double distance = other.getBoundingBox().distanceToSqr(eye);
			if (distance <= nearest && targets.test(other)) {
				nearest = distance;
				enemy = other;
			}
		}
		if (enemy != null) {
			double distance = Math.sqrt(nearest);
			sampled++;
			sampleSum += distance;
			sampleMin = Math.min(sampleMin, distance);
			if (distance > range.getDouble()) {
				outOfReach++;
			} else if (crosshairTarget(mc, player) != enemy) {
				offTarget++;
			} else if (player.getAttackStrengthScale(0.0F) < 1.0F) {
				charging++;
			} else {
				ready++;
			}
		}
		long now = System.currentTimeMillis();
		if (now - lastSampleLog >= SAMPLE_LOG_MS) {
			if (sampled > 0) {
				BaseFinderClient.LOGGER.info("[TriggerBot] son 5 sn: rakip ort {} blok, en yakın {}; menzil dışı {}, nişan dışı {}, dolum {}, hazır {} tick; {} vuruş",
						String.format("%.2f", sampleSum / sampled), String.format("%.2f", sampleMin), outOfReach, offTarget, charging, ready, attacks);
			}
			lastSampleLog = now;
			sampled = 0;
			sampleSum = 0.0;
			sampleMin = Double.MAX_VALUE;
			outOfReach = 0;
			offTarget = 0;
			charging = 0;
			ready = 0;
			attacks = 0;
		}
	}

	/** Vuruşun kaç bloktan yapıldığını ve hedefin hasar tepkisi verip vermediğini yazar: menzil ayarı bununla seçilir. */
	private void reportLastAttack() {
		if (lastTarget != null) {
			BaseFinderClient.LOGGER.info("[TriggerBot] {} blok: {}", String.format("%.2f", lastDistance), lastHit ? "isabet" : "tepki yok");
		}
		lastTarget = null;
		lastHit = false;
	}

	private void watchLastAttack() {
		if (lastTarget == null) {
			return;
		}
		if (lastTarget.hurtTime > lastHurtTime) {
			lastHit = true;
		}
		if (System.currentTimeMillis() - lastAttackAt > HIT_WATCH_MS) {
			reportLastAttack();
		}
	}

	/**
	 * Hedef kalkanını sana doğru tutuyor: vuruş hasar vermez, yalnızca saldırı dolumunu harcar. Oyun kalkanın baktığı
	 * yönden 90 dereceden dar açıyla gelen vuruşu engeller.
	 */
	private static boolean shieldFacing(LocalPlayer player, Entity entity) {
		if (!(entity instanceof Player other) || !other.isBlocking()) {
			return false;
		}
		Vec3 view = Vec3.directionFromRotation(0.0F, other.getYHeadRot());
		Vec3 toUs = player.position().subtract(other.position());
		toUs = new Vec3(toUs.x, 0.0, toUs.z);
		return toUs.lengthSqr() < 1.0E-6 || toUs.normalize().dot(view) > 0.0;
	}

	/**
	 * Düşüşü beklerken hedef vuruş menzilinden çıkacak mı: yükselmenin kalan tick'leri kadar ikimizin de şimdiki
	 * hızıyla gittiği varsayılır. Çıkacaksa kritikten vazgeçilip hemen vurulur.
	 */
	/** Yükselmenin bitmesine kalan yaklaşık tick (yerçekimi tick başına 0.08). */
	private static int ticksToFall(LocalPlayer player) {
		return (int) Math.ceil(Math.max(0.0, player.getDeltaMovement().y) / 0.08) + 1;
	}

	private boolean escapesBeforeFall(LocalPlayer player, Entity entity) {
		double rise = Math.max(0.0, player.getDeltaMovement().y);
		int ticks = (int) Math.ceil(rise / 0.08) + 1;
		Vec3 ours = player.getDeltaMovement().multiply(1.0, 0.0, 1.0).scale(ticks);
		Vec3 theirs = entity.position().subtract(entity.xo, entity.yo, entity.zo).scale(ticks);
		double reach = range.getDouble() - 0.1;
		return entity.getBoundingBox().move(theirs).distanceToSqr(player.getEyePosition().add(ours)) > reach * reach;
	}

	/** Oyunun kritik vuruş koşulları (koşma hariç): suda, merdivende, binekteyken, uçarken kritik olmaz. */
	private static boolean canCrit(LocalPlayer player) {
		return !player.onGround() && !player.isInWater() && !player.onClimbable() && !player.isPassenger()
				&& !player.getAbilities().flying;
	}
}
