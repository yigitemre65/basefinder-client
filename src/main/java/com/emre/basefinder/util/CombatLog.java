package com.emre.basefinder.util;

import com.emre.basefinder.BaseFinderClient;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.slf4j.helpers.MessageFormatter;

/**
 * Dövüş kaydı (her zaman açık, ayarı yok; yalnızca log yazar, oyunu etkilemez). 2026-11-15: totemi olan rakiplere hep
 * kaybediliyordu ama log'da neyin ne kadar vurduğu ve rakibin kaç totem harcadığı yoktu. Yazılanlar:
 * <ul>
 * <li>{@code [Hasar]}: bana gelen her hasar: miktar (can + emilim farkı; totem patladıysa "en az"), türü, vuranın adı,
 * elindeki eşya ve büyüleri, araya giren varlık (kristal, ok...).</li>
 * <li>{@code [Rakip totem]}: başka bir oyuncunun totemi patladı, bu dövüşteki kaçıncısı.</li>
 * <li>{@code [Rakip]}: rakip bir şey yemeye / içmeye başladı (altın elma, iksir).</li>
 * <li>{@code [Zırh]}: dövüşün ilk hasarında benim ve rakibin zırhı (dayanıklılık yüzdesi, büyüler).</li>
 * <li>{@code [Dövüş]}: öldüğümde özet: kimin kaç totemi patladı, kaç hasar aldım.</li>
 * </ul>
 * Paket işleyicileri ana iş parçacığında (TAIL) çağırır, tick de ana iş parçacığında: kilit gerekmez.
 */
public final class CombatLog {
	/** Hasardan sonra can paketinin gelmesi için beklenen tick (sunucu canı tick sonunda gönderir). */
	private static final int SETTLE_TICKS = 3;
	/** Bu kadar süre hasar / patlama olmazsa dövüş bitmiş sayılır, sayaçlar sıfırlanır. */
	private static final long FIGHT_GAP_MS = 30_000;

	private static final class Pending {
		final String text;
		final float totalBefore;
		final long at;
		int ticksLeft = SETTLE_TICKS;
		boolean popped;

		Pending(String text, float totalBefore, long at) {
			this.text = text;
			this.totalBefore = totalBefore;
			this.at = at;
		}
	}

	private static final ArrayDeque<String> RECENT = new ArrayDeque<>();
	private static final List<Pending> pending = new ArrayList<>();
	/** Son tick'teki can + emilim: hasar paketi geldiğinde "önceki can" budur (can paketi hasardan sonra gelir). */
	private static float lastTotal = -1;
	/** Kendi totemim patladı ama henüz hasar paketi gelmedi (sıra ters gelirse sonraki hasara bağlanır). */
	private static long ownPopAt;

	private static long lastEventAt;
	private static int ownPops;
	private static float damageTaken;
	private static final Map<String, Integer> enemyPops = new HashMap<>();
	private static final Map<String, Integer> hitsBy = new HashMap<>();
	private static final Set<String> armorLogged = new HashSet<>();
	private static final Set<Integer> eating = new HashSet<>();
	private static boolean wasDead;

	private CombatLog() {
	}

	/** handleDamageEvent TAIL: hasar varlığa uygulandı (can paketi henüz gelmemiş olabilir). */
	public static void onDamageEvent(ClientboundDamageEventPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || packet.entityId() != player.getId()) {
			return;
		}
		long now = System.currentTimeMillis();
		startFightIfQuiet(now);
		Entity cause = packet.sourceCauseId() >= 0 ? mc.level.getEntity(packet.sourceCauseId()) : null;
		Entity direct = packet.sourceDirectId() >= 0 ? mc.level.getEntity(packet.sourceDirectId()) : null;

		StringBuilder text = new StringBuilder(typeName(packet.sourceType()));
		if (cause != null) {
			text.append(", ").append(cause.getName().getString());
			text.append(String.format(", %.2f blok", Math.sqrt(player.getBoundingBox().distanceToSqr(cause.getEyePosition()))));
			if (cause instanceof LivingEntity living) {
				text.append(", elinde ").append(describe(living.getMainHandItem()));
			}
			if (cause instanceof Player enemy) {
				hitsBy.merge(enemy.getName().getString(), 1, Integer::sum);
				logArmorOnce(player, enemy);
			}
		}
		if (direct != null && direct != cause) {
			text.append(", aracı ").append(BuiltInRegistries.ENTITY_TYPE.getKey(direct.getType()).getPath());
		}
		if (cause == null && direct == null && packet.sourceCauseId() >= 0) {
			text.append(", vuran görünmüyor (id ").append(packet.sourceCauseId()).append(')');
		}
		float before = lastTotal >= 0 ? lastTotal : total(player);
		Pending hit = new Pending(text.toString(), before, now);
		if (now - ownPopAt < 150) {
			hit.popped = true;
			ownPopAt = 0;
		}
		pending.add(hit);
	}

	/** handleEntityEvent TAIL: totem patlaması (35), benim ya da başkasının. */
	public static void onEntityEvent(ClientboundEntityEventPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || packet.getEventId() != EntityEvent.PROTECTED_FROM_DEATH) {
			return;
		}
		Entity entity = packet.getEntity(mc.level);
		long now = System.currentTimeMillis();
		if (entity == mc.player) {
			startFightIfQuiet(now);
			ownPops++;
			Pending last = pending.isEmpty() ? null : pending.get(pending.size() - 1);
			if (last != null && now - last.at < 150) {
				last.popped = true;
			} else {
				ownPopAt = now;
				// Hasar paketi hiç gelmezse de görünsün (tick'te bekletilir, sonra "kaynak paketi yok" diye yazılır)
				Pending unknown = new Pending("kaynak paketi gelmedi", lastTotal >= 0 ? lastTotal : total(mc.player), now);
				unknown.popped = true;
				pending.add(unknown);
			}
		} else if (entity instanceof Player other) {
			startFightIfQuiet(now);
			String name = other.getName().getString();
			int count = enemyPops.merge(name, 1, Integer::sum);
			log("[Rakip totem] {}: {}. patlama ({} blok, elinde {})", name, count,
					String.format("%.1f", other.distanceTo(mc.player)), describe(other.getMainHandItem()));
		}
	}

	/** Her istemci tick'i (ana iş parçacığı). */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			pending.clear();
			lastTotal = -1;
			return;
		}
		boolean dead = player.isDeadOrDying();
		if (dead && !wasDead) {
			flushPending(player, true);
			logSummary("öldün");
		}
		wasDead = dead;

		for (int i = 0; i < pending.size(); i++) {
			Pending hit = pending.get(i);
			// Sonradan gelen hasar paketi bu "kaynaksız" patlamayı sahiplendiyse yazma
			if (hit.text.equals("kaynak paketi gelmedi") && i + 1 < pending.size() && pending.get(i + 1).popped
					&& pending.get(i + 1).at - hit.at < 150) {
				pending.remove(i--);
				continue;
			}
			if (--hit.ticksLeft <= 0) {
				write(hit, player);
				pending.remove(i--);
			}
		}
		if (pending.isEmpty()) {
			lastTotal = total(player);
		}
		watchEating(mc, player);
	}

	private static void flushPending(LocalPlayer player, boolean died) {
		for (Pending hit : pending) {
			if (died && !hit.popped) {
				log("[Hasar] öldürücü: {} ({}, önceki can+emilim {})", "en az " + fmt(hit.totalBefore),
						hit.text, fmt(hit.totalBefore));
				damageTaken += hit.totalBefore;
			} else {
				write(hit, player);
			}
		}
		pending.clear();
	}

	private static void write(Pending hit, LocalPlayer player) {
		float now = total(player);
		String amount;
		if (hit.popped) {
			// Totem canı 1'e çeker, emilim verir: gerçek hasar ölçülemez, en az önceki can+emilim kadardır
			amount = "en az " + fmt(hit.totalBefore) + " (totem patladı)";
			damageTaken += hit.totalBefore;
		} else {
			float lost = Math.max(0, hit.totalBefore - now);
			amount = fmt(lost);
			damageTaken += lost;
		}
		log("[Hasar] {} ({}; şimdi can {} + emilim {})", amount, hit.text,
				fmt(player.getHealth()), fmt(player.getAbsorptionAmount()));
		lastEventAt = System.currentTimeMillis();
	}

	private static void startFightIfQuiet(long now) {
		if (lastEventAt != 0 && now - lastEventAt > FIGHT_GAP_MS) {
			if (ownPops > 0 || !enemyPops.isEmpty()) {
				logSummary("dövüş bitti");
			}
			resetFight();
		}
		lastEventAt = now;
	}

	private static void resetFight() {
		ownPops = 0;
		damageTaken = 0;
		enemyPops.clear();
		hitsBy.clear();
		armorLogged.clear();
	}

	private static void logSummary(String reason) {
		StringBuilder enemies = new StringBuilder();
		Set<String> names = new HashSet<>(enemyPops.keySet());
		names.addAll(hitsBy.keySet());
		for (String name : names) {
			if (!enemies.isEmpty()) {
				enemies.append("; ");
			}
			enemies.append(name).append(": ").append(hitsBy.getOrDefault(name, 0)).append(" vuruş, ")
					.append(enemyPops.getOrDefault(name, 0)).append(" totemi patladı");
		}
		log("[Dövüş] {}: benim {} totemim patladı, en az {} hasar aldım; {}", reason, ownPops,
				fmt(damageTaken), enemies.isEmpty() ? "rakip görülmedi" : enemies);
		resetFight();
		lastEventAt = 0;
	}

	/** Dövüşte bir rakibin ilk vuruşunda iki tarafın zırhı bir kez yazılır. */
	private static void logArmorOnce(LocalPlayer player, Player enemy) {
		String name = enemy.getName().getString();
		if (!armorLogged.add(name)) {
			return;
		}
		if (armorLogged.size() == 1) {
			log("[Zırh] ben: zırh {}, sertlik {}; {}", player.getArmorValue(),
					fmt((float) player.getAttributeValue(Attributes.ARMOR_TOUGHNESS)), armorPieces(player));
		}
		log("[Zırh] {}: zırh {}, sertlik {}; {}; sol el {}", name, enemy.getArmorValue(),
				fmt((float) enemy.getAttributeValue(Attributes.ARMOR_TOUGHNESS)), armorPieces(enemy), describe(enemy.getOffhandItem()));
	}

	private static String armorPieces(LivingEntity entity) {
		StringBuilder out = new StringBuilder();
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			if (!out.isEmpty()) {
				out.append(" | ");
			}
			out.append(describe(entity.getItemBySlot(slot)));
		}
		return out.toString();
	}

	/** Rakiplerin yemeye / içmeye başlaması (altın elma, iksir): bir kez, kullanım başladığında. */
	private static void watchEating(Minecraft mc, LocalPlayer player) {
		for (Player other : mc.level.players()) {
			if (other == player) {
				continue;
			}
			ItemStack using = other.isUsingItem() ? other.getUseItem() : ItemStack.EMPTY;
			boolean consuming = !using.isEmpty() && (using.has(DataComponents.FOOD) || using.has(DataComponents.POTION_CONTENTS));
			if (consuming && eating.add(other.getId())) {
				if (lastEventAt != 0 && System.currentTimeMillis() - lastEventAt < FIGHT_GAP_MS) {
					log("[Rakip] {} yiyor/içiyor: {} ({} blok)", other.getName().getString(),
							describe(using), String.format("%.1f", other.distanceTo(player)));
				}
			} else if (!consuming) {
				eating.remove(other.getId());
			}
		}
	}

	/** "netherite_sword (Keskinlik V, %87)" gibi: eşya, büyüler, dayanıklılık. */
	static String describe(ItemStack stack) {
		if (stack.isEmpty()) {
			return "boş";
		}
		StringBuilder out = new StringBuilder(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
		List<String> parts = new ArrayList<>();
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : stack.getEnchantments().entrySet()) {
			parts.add(Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString());
		}
		if (stack.isDamageableItem() && stack.getMaxDamage() > 0) {
			parts.add("%" + Math.round(100f * (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage()));
		}
		if (stack.getCount() > 1) {
			parts.add(stack.getCount() + " adet");
		}
		if (!parts.isEmpty()) {
			out.append(" (").append(String.join(", ", parts)).append(')');
		}
		return out.toString();
	}

	private static String typeName(Holder<?> type) {
		String id = type.unwrapKey().map(key -> key.identifier().getPath()).orElse("?");
		String turkish = switch (id) {
			case "player_attack" -> "yakın dövüş";
			case "mob_attack", "mob_attack_no_aggro" -> "yaratık vuruşu";
			case "mace_smash" -> "topuz";
			case "spear" -> "mızrak";
			case "player_explosion", "explosion" -> "patlama";
			case "bad_respawn_point" -> "yatak/çapa patlaması";
			case "arrow" -> "ok";
			case "trident" -> "trident";
			case "fireworks" -> "havai fişek";
			case "magic", "indirect_magic" -> "iksir";
			case "wither" -> "wither etkisi";
			case "fall" -> "düşme";
			case "ender_pearl" -> "pearl";
			case "in_wall" -> "duvar içinde boğulma";
			case "cramming" -> "sıkışma";
			case "lava" -> "lav";
			case "in_fire", "on_fire", "campfire" -> "ateş";
			case "hot_floor" -> "magma";
			case "drown" -> "boğulma";
			case "thorns" -> "dikenler";
			case "out_of_world" -> "dünya dışı";
			case "starve" -> "açlık";
			case "sweet_berry_bush", "cactus" -> "bitki";
			default -> id;
		};
		return turkish.equals(id) ? id : turkish + " [" + id + "]";
	}

	private static void log(String format, Object... args) {
		String line = MessageFormatter.arrayFormat(format, args).getMessage();
		BaseFinderClient.LOGGER.info(line);
		synchronized (RECENT) {
			RECENT.addLast(line);
			while (RECENT.size() > 100) {
				RECENT.removeFirst();
			}
		}
	}

	/** Son yazılan satırlar (test için). */
	public static List<String> recentLines() {
		synchronized (RECENT) {
			return new ArrayList<>(RECENT);
		}
	}

	private static float total(LivingEntity entity) {
		return entity.getHealth() + entity.getAbsorptionAmount();
	}

	private static String fmt(float value) {
		return String.format("%.1f", value);
	}
}
