package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.DecimalSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Friends;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Rotations;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Yakın zamanda dövüştüğün rakip pearl atarsa, pearl'ünün düşeceği yeri hesaplar ve kendi pearl'ünü oraya atar.
 * Rakibin pearl'ü havada görünür görünmez hesaplanır: iki pearl'ün de uçuşu aynı fizikle sürer, yani ona yakın bir anda
 * varırsın. Atış sırası için bkz. PearlThrows (bakış bu tick, atış bir sonraki tick).
 */
public class PearlChaseModule extends Module {
	/** Pearl göründükten sonra hızı bu kadar tick içinde gelmezse takip edilmez. */
	private static final int MAX_WAIT_TICKS = 3;
	/** Sunucu pearl'ün sahibini göndermezse, pearl'ün bu kadar yakınındaki oyuncu atan sayılır. */
	private static final double OWNER_GUESS_DISTANCE = 3.0;
	/** Derece başına blok: 60 derecelik atış, 1.8 blok daha yakına düşmüyorsa düz atıştan kötü sayılır. */
	private static final double STEEP_PENALTY = 0.03;

	private final IntSetting range = addSetting(new IntSetting("range", "Rakip menzili (blok)", 24, 4, 64, 1));
	private final IntSetting fightSeconds = addSetting(new IntSetting("fight", "Son kaç saniyede dövüştüğün rakip (0 = herkes)", 20, 0, 120, 5));
	private final DecimalSetting accuracy = addSetting(new DecimalSetting("accuracy", "Hedeften en fazla sapma (blok)", 4.0, 1.0, 12.0, 0.5, 1));
	private final IntSetting minDistance = addSetting(new IntSetting("mindist", "Düşeceği yer en az bu kadar uzaksa (blok)", 6, 2, 30, 1));
	private final DecimalSetting minHealth = addSetting(new DecimalSetting("minhealth", "Can bunun altındaysa takip etme (kalp)", 5.0, 3.0, 10.0, 0.5, 1));
	private final BooleanSetting swapBack = addSetting(new BooleanSetting("swapback", "Sonra eski slota dön", true));

	/** Dövüştüğün oyuncuların varlık kimliği ve son dövüş zamanı (hasar paketi ağ iş parçacığından gelir). */
	private final Map<Integer, Long> fought = new ConcurrentHashMap<>();
	private final List<ThrownEnderpearl> pending = new ArrayList<>();
	private PearlThrows.@Nullable Throw aim;
	private int restoreSlot = -1;
	private @Nullable Vec3 requested;

	public PearlChaseModule() {
		super("pearlchase", "Pearl Takip", "Dövüştüğün rakip pearl atarsa senin pearl'ünü de düşeceği yere atar", Category.COMBAT, NO_KEY);
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (isEnabled() && entity instanceof ThrownEnderpearl pearl) {
				pending.add(pearl);
			}
		});
	}

	@Override
	protected void onEnable() {
		fought.clear();
		pending.clear();
		aim = null;
		restoreSlot = -1;
	}

	@Override
	public void onAttackEntity(Minecraft mc, Entity target) {
		if (target instanceof Player) {
			fought.put(target.getId(), System.currentTimeMillis());
		}
	}

	@Override
	public boolean onReceivePacket(Packet<?> packet) {
		if (packet instanceof ClientboundDamageEventPacket damage) {
			noteDamage(damage);
		} else if (packet instanceof ClientboundBundlePacket bundle) {
			for (Packet<?> inner : bundle.subPackets()) {
				if (inner instanceof ClientboundDamageEventPacket damage) {
					noteDamage(damage);
				}
			}
		}
		return false;
	}

	private void noteDamage(ClientboundDamageEventPacket damage) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && damage.entityId() == player.getId() && damage.sourceCauseId() >= 0) {
			fought.put(damage.sourceCauseId(), System.currentTimeMillis());
		}
	}

	@Override
	public void onPreMotion(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null || mc.gameMode == null) {
			return;
		}
		if (restoreSlot >= 0) {
			if (swapBack.get()) {
				player.getInventory().setSelectedSlot(restoreSlot);
			}
			restoreSlot = -1;
		}
		if (aim != null) {
			PearlThrows.Throw chosen = aim;
			aim = null;
			int slot = pearlSlot(player);
			if (slot >= 0 && mc.gui.screen() == null && Rotations.serverLookNear(chosen.yaw(), chosen.pitch(), 1.0)) {
				restoreSlot = PearlThrows.useAimed(mc, player, slot, chosen);
			} else {
				BaseFinderClient.LOGGER.info("[Pearl Takip] atılmadı: bakış gitmedi ya da pearl hazır değil");
			}
			return;
		}
		if (requested != null) {
			Vec3 target = requested;
			requested = null;
			aimAt(target);
			return;
		}
		for (int i = pending.size() - 1; i >= 0; i--) {
			ThrownEnderpearl pearl = pending.get(i);
			if (pearl.isRemoved() || pearl.tickCount > MAX_WAIT_TICKS || pearl.level() != level) {
				pending.remove(i);
				continue;
			}
			// Hız, varlık paketinden sonra ayrı paketle de gelebilir
			if (pearl.getDeltaMovement().lengthSqr() < 0.01) {
				continue;
			}
			pending.remove(i);
			Player owner = owner(level, player, pearl);
			if (owner != null && isOpponent(player, owner)) {
				Vec3 landing = PearlThrows.flight(level, pearl.position(), pearl.getDeltaMovement(), owner);
				if (landing == null) {
					BaseFinderClient.LOGGER.info("[Pearl Takip] atılmadı: {} adlı rakibin pearl'ü dünyanın dışına düşüyor", owner.getName().getString());
				} else {
					BaseFinderClient.LOGGER.info("[Pearl Takip] {} pearl attı, düşeceği yer {}", owner.getName().getString(), landing);
					aimAt(landing);
				}
				return;
			}
		}
	}

	/** Bir sonraki tick bu noktaya atış planlar (rakip şartlarına bakılmaz; test için). */
	public void chaseTo(Vec3 target) {
		requested = target;
	}

	/** Uçan pearl'ün düşeceği yer; bilinmiyorsa null. */
	public static @Nullable Vec3 predictLanding(ThrownEnderpearl pearl) {
		return pearl.level() instanceof ClientLevel level ? PearlThrows.flight(level, pearl.position(), pearl.getDeltaMovement(), pearl.getOwner()) : null;
	}

	/**
	 * Düşeceği yere en yakın atışı seçip bakışı gönderir; atış bir sonraki tick'te yapılır.
	 *
	 * @return atış planlandıysa true (neden planlanmadığı log'a yazılır)
	 */
	private boolean aimAt(Vec3 target) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null) {
			return false;
		}
		String refused = refusal(mc, player, target);
		if (refused != null) {
			BaseFinderClient.LOGGER.info("[Pearl Takip] atılmadı: {}", refused);
			return false;
		}
		PearlThrows.Throw best = bestThrow(level, player, target);
		if (best == null || best.landing().distanceTo(target) > accuracy.getDouble()) {
			BaseFinderClient.LOGGER.info("[Pearl Takip] atılmadı: hedefe yakın düşen atış yok (en iyi sapma {} blok)",
					best == null ? "?" : String.format("%.1f", best.landing().distanceTo(target)));
			return false;
		}
		BaseFinderClient.LOGGER.info("[Pearl Takip] atış: yaw {}, pitch {}, düşeceği yer {} ({} blok sapma)", best.yaw(), best.pitch(), best.landing(),
				String.format("%.1f", best.landing().distanceTo(target)));
		Rotations.faceServer(best.yaw(), best.pitch());
		aim = best;
		return true;
	}

	private @Nullable String refusal(Minecraft mc, LocalPlayer player, Vec3 target) {
		if (mc.gui.screen() != null || Rotations.hasQueued()) {
			return "ekran açık ya da başka bir modül dönüyor";
		}
		if (player.getHealth() + player.getAbsorptionAmount() < minHealth.getFloat() * 2.0F) {
			return "can düşük";
		}
		if (PearlThrows.horizontalDistance(player.position(), target) < minDistance.get()) {
			return "düşeceği yer çok yakın";
		}
		if (PearlThrows.unsafe(mc.level, target)) {
			return "düşeceği yer lav";
		}
		if (PearlThrows.ownPearlInFlight(mc.level, player)) {
			return "önceki pearl hâlâ havada";
		}
		if (pearlSlot(player) < 0) {
			return "hotbar'da hazır pearl yok";
		}
		return null;
	}

	/** Önce kaba tarama, sonra en iyi açının çevresinde ince tarama. */
	private static PearlThrows.@Nullable Throw bestThrow(ClientLevel level, LocalPlayer player, Vec3 target) {
		float center = PearlThrows.yawTowards(player.position(), target);
		PearlThrows.Throw best = scan(level, player, target, center, 0.0F, 0.0F, -70.0F, 40.0F, 3.0F, null);
		if (best == null) {
			return null;
		}
		return scan(level, player, target, center, -6.0F, 6.0F, best.pitch() - 3.0F, best.pitch() + 3.0F, 1.0F, best);
	}

	private static PearlThrows.@Nullable Throw scan(ClientLevel level, LocalPlayer player, Vec3 target, float center, float yawFrom, float yawTo,
			float pitchFrom, float pitchTo, float step, PearlThrows.@Nullable Throw start) {
		PearlThrows.Throw best = start;
		for (float offset = yawFrom; offset <= yawTo; offset += step) {
			for (float pitch = pitchFrom; pitch <= pitchTo; pitch += step) {
				float yaw = center + offset;
				Vec3 landing = PearlThrows.simulate(level, player, yaw, pitch);
				if (landing != null && !PearlThrows.unsafe(level, landing)
						&& (best == null || cost(landing, pitch, target) < cost(best.landing(), best.pitch(), target))) {
					best = new PearlThrows.Throw(yaw, pitch, landing);
				}
			}
		}
		return best;
	}

	/**
	 * Küçük olan iyi: hedefe uzaklık, üstüne dik atış cezası. Aynı yere dik yay da düz atış da düşer ama dik yayda pearl
	 * saniyelerce havada kalır, rakip o sırada gider (2026-11-01: 10 blokluk hedefe -60 derece seçilmişti).
	 */
	private static double cost(Vec3 landing, float pitch, Vec3 target) {
		return landing.distanceTo(target) + Math.abs(pitch) * STEEP_PENALTY;
	}

	private static int pearlSlot(LocalPlayer player) {
		int slot = Inventories.hotbarIndexOf(stack -> stack.is(Items.ENDER_PEARL));
		return slot >= 0 && !player.getCooldowns().isOnCooldown(player.getInventory().getItem(slot)) ? slot : -1;
	}

	private static @Nullable Player owner(ClientLevel level, LocalPlayer self, ThrownEnderpearl pearl) {
		if (pearl.getOwner() instanceof Player owner) {
			return owner == self ? null : owner;
		}
		Player nearest = null;
		double best = OWNER_GUESS_DISTANCE * OWNER_GUESS_DISTANCE;
		for (Player other : level.players()) {
			if (other != self && other.distanceToSqr(pearl) <= best) {
				best = other.distanceToSqr(pearl);
				nearest = other;
			}
		}
		return nearest;
	}

	private boolean isOpponent(LocalPlayer self, Player owner) {
		if (!owner.isAlive() || owner.isSpectator() || Friends.protects(owner) || owner.distanceToSqr(self) > (double) range.get() * range.get()) {
			return false;
		}
		if (fightSeconds.get() == 0) {
			return true;
		}
		Long last = fought.get(owner.getId());
		return last != null && System.currentTimeMillis() - last <= fightSeconds.get() * 1000L;
	}
}
