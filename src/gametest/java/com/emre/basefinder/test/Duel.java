package com.emre.basefinder.test;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.modules.pvp.ProPvpModule;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * Gerçekçi düello: istemcideki oyuncu (Pro PvP açık) sunucudaki gerçek bir rakip oyuncuya (FakePlayer) karşı. İkisinde de
 * Patlama Koruması IV elmas set, Keskinlik V elmas kılıç, 7 totem, altın elma; oyuncuda obsidyen, kristal, pearl.
 *
 * Rakip bir insan gibi oynar: yaklaşır, dolum dolunca vurur (bazen zıplayıp kritik), 12-18 tick'te bir oyuncunun yanına
 * obsidyen + kristal koyup 2 tick sonra patlatır, totem patlayınca 5 tick sonra yenisini takar, canı azalınca elma yer
 * (32 tick saldırmaz). Rakibin hareketi sunucuda simüle edilir (geri tepme, düşme gerçek).
 *
 * Her hasar sunucuda kaydedilir (kim, kime, kılıç / patlama, ne kadar); raunt sonunda rapor log'a yazılır. Test raunt
 * kazanmayı şart koşmaz; yalnızca sistemin gerçekten savaştığını (kombo, hasar) doğrular.
 */
final class Duel {
	private static final int ROUND_TICKS = 1200;
	private static final int TOTEMS = 7;
	private static volatile Duel active;
	private static boolean hooked;

	/** Sunucuda simüle edilen rakip: hasar alır (FakePlayer varsayılanı ölümsüz), hareketini sunucu hesaplar. */
	private static final class Rival extends FakePlayer {
		Rival(ServerLevel level, GameProfile profile) {
			super(level, profile);
		}

		@Override
		public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
			return false;
		}

		@Override
		public boolean isClientAuthoritative() {
			return false;
		}
	}

	private record Hit(int tick, String who, String whom, String kind, float amount) {
	}

	private final String name;
	private final boolean rivalCrystals;
	private final ServerLevel level;
	private final ServerPlayer me;
	private final Rival bot;
	private final Random random = new Random(42);
	private int tick;
	private int botTotems = TOTEMS - 1;
	private int botGapples = 8;
	private int refillAt = -1;
	private int nextCrystalAt = 40;
	private EndCrystal botCrystal;
	private int explodeAt;
	private int eatUntil = -1;
	private int lastGappleTick = -1000;
	private boolean critJump;
	private int meTotemsLast = -1;
	private int botTotemsLast = -1;
	private volatile boolean done;
	private String result = "süre doldu";
	private final List<Hit> hits = new ArrayList<>();
	private int mePops;
	private int botPops;
	private int botSwordSwings;
	private int botCrystalsUsed;
	private int botGapplesEaten;
	private int serverSwordAttacks;
	private int allowSword;
	private int serverCrystalAttacks;
	private final List<String> events = new ArrayList<>();
	private final java.util.Map<Integer, Float> before = new java.util.HashMap<>();
	/** İstemci: oyuncuyu insan gibi oynat (rakibe dön, yürü); iz satırı sayacı. */
	private static volatile boolean human;
	private static volatile boolean trace;
	private static int humanTicks;

	private Duel(String name, boolean rivalCrystals, ServerLevel level, ServerPlayer me, Rival bot) {
		this.name = name;
		this.rivalCrystals = rivalCrystals;
		this.level = level;
		this.me = me;
		this.bot = bot;
	}

	static void testDuels(ClientGameTestContext context, TestServerContext server) {
		hook();
		Module module = ModuleManager.instance().all().stream().filter(m -> m.id().equals("propvp")).findFirst().orElseThrow();
		context.runOnClient(mc -> {
			for (String id : List.of("autototem", "pvp", "predictdoublehand", "autocrystal", "crystalmacro")) {
				ModuleManager.instance().all().stream().filter(m -> m.id().equals(id)).forEach(m -> m.setEnabled(false));
			}
		});
		server.runCommand("difficulty normal");
		server.runCommand("gamerule keepInventory false");
		List<String> reports = new ArrayList<>();
		int[] firstRound = runRound(context, server, module, "1) Kombo açık, rakip kılıç + kristal", 0, true, true, reports);
		runRound(context, server, module, "2) Kombo kapalı, rakip kılıç + kristal", 60, false, true, reports);
		runRound(context, server, module, "3) Kombo açık, rakip yalnız kılıç", 120, true, false, reports);
		setSetting(module, "combo", "true");
		BaseFinderClient.LOGGER.info("[Düello] ===== ÖZET =====");
		for (String line : reports) {
			BaseFinderClient.LOGGER.info("[Düello] {}", line);
		}
		if (firstRound[0] < 1 || firstRound[1] < 1) {
			throw new AssertionError("Düello: 1. rauntta kombo ve hasar olmalıydı (kombo " + firstRound[0] + ", verilen hasar " + firstRound[1] + ")");
		}
	}

	/** @return {kombo sayısı, oyuncunun verdiği toplam hasar (yuvarlanmış)} */
	private static int[] runRound(ClientGameTestContext context, TestServerContext server, Module module, String name, int offsetX,
			boolean combo, boolean rivalCrystals, List<String> reports) {
		setSetting(module, "combo", Boolean.toString(combo));
		double x = offsetX + 0.5;
		// Oyuncuyu hazırla: ölüyse yeniden doğ, arenaya ışınla, set ve eşyalar
		context.runOnClient(mc -> {
			if (mc.player != null && !mc.player.isAlive()) {
				mc.player.respawn();
			}
		});
		context.waitTicks(20);
		context.runOnClient(mc -> mc.gui.setScreen(null));
		server.runCommand("gamemode survival @a");
		server.runCommand("effect clear @a");
		server.runCommand("clear @a");
		// Arena: patlamaya dayanıklı obsidyen zemin (toprak zeminde kristaller krater açıp iki oyuncuyu çukurlara hapsediyordu)
		int bx = (int) Math.floor(x);
		server.runCommand(String.format(Locale.ROOT, "fill %d -62 -10 %d -61 15 obsidian", bx - 10, bx + 10));
		server.runCommand(String.format(Locale.ROOT, "fill %d -60 -10 %d -55 15 air", bx - 10, bx + 10));
		server.runCommand(String.format(Locale.ROOT, "tp @a %.1f -60 0.5 0 0", x));
		equip(server, "@a");
		server.runCommand("item replace entity @a hotbar.0 with diamond_sword[enchantments={sharpness:5}]");
		server.runCommand("item replace entity @a hotbar.1 with obsidian 64");
		server.runCommand("item replace entity @a hotbar.2 with end_crystal 64");
		server.runCommand("item replace entity @a hotbar.3 with golden_apple 16");
		server.runCommand("item replace entity @a hotbar.4 with ender_pearl 16");
		server.runCommand("item replace entity @a hotbar.8 with totem_of_undying");
		for (int i = 0; i < TOTEMS - 2; i++) {
			server.runCommand("item replace entity @a inventory." + i + " with totem_of_undying");
		}
		server.runCommand("item replace entity @a weapon.offhand with totem_of_undying");
		server.runCommand("effect give @a instant_health 1 5 true");
		server.runCommand("effect give @a saturation 3 5 true");
		context.waitTicks(20);

		// Rakibi doğur
		Duel duel = server.computeOnServer(s -> spawn(s, name, rivalCrystals, x));
		equip(server, duel.bot.getStringUUID());
		server.runCommand("item replace entity " + duel.bot.getStringUUID() + " weapon.mainhand with diamond_sword[enchantments={sharpness:5}]");
		server.runCommand("item replace entity " + duel.bot.getStringUUID() + " weapon.offhand with totem_of_undying");
		context.waitTicks(20);
		context.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(0);
			module.setEnabled(true);
			humanTicks = 0;
			trace = true;
			human = true;
		});
		server.runOnServer(s -> active = duel);

		int waited = 0;
		while (!duel.done && waited < ROUND_TICKS + 20) {
			context.waitTicks(20);
			waited += 20;
		}
		context.runOnClient(mc -> {
			human = false;
			trace = false;
			mc.options.keyJump.setDown(false);
			mc.options.keyUp.setDown(false);
			mc.options.keyDown.setDown(false);
		});
		int[] client = context.computeOnClient(mc -> ProPvpModule.stats());
		context.takeScreenshot("duello_" + offsetX);
		context.runOnClient(mc -> module.setEnabled(false));
		server.runOnServer(s -> {
			active = null;
			duel.finish(s);
		});
		server.runCommand("kill @e[type=end_crystal]");
		server.runCommand("kill @e[type=item]");
		context.waitTicks(10);
		String report = duel.report(client);
		reports.add(report);
		float dealt = duel.total("ben", "rakip");
		return new int[] {client[6], Math.round(dealt)};
	}

	private static void equip(TestServerContext server, String target) {
		String ench = "[enchantments={blast_protection:4,unbreaking:3}]";
		server.runCommand("item replace entity " + target + " armor.head with diamond_helmet" + ench);
		server.runCommand("item replace entity " + target + " armor.chest with diamond_chestplate" + ench);
		server.runCommand("item replace entity " + target + " armor.legs with diamond_leggings" + ench);
		server.runCommand("item replace entity " + target + " armor.feet with diamond_boots" + ench);
	}

	private static Duel spawn(MinecraftServer server, String name, boolean rivalCrystals, double x) {
		ServerLevel level = server.overworld();
		ServerPlayer me = server.getPlayerList().getPlayers().getFirst();
		Rival bot = new Rival(level, new GameProfile(UUID.randomUUID(), "Rakip"));
		bot.setGameMode(GameType.SURVIVAL);
		bot.snapTo(x, -60.0, 5.5, 180.0F, 0.0F);
		bot.setHealth(bot.getMaxHealth());
		server.getPlayerList().broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(bot)));
		level.addNewPlayer(bot);
		return new Duel(name, rivalCrystals, level, me, bot);
	}

	private static void hook() {
		if (hooked) {
			return;
		}
		hooked = true;
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Duel duel = active;
			if (duel != null && !duel.done) {
				duel.tick();
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			Duel duel = active;
			if (duel != null && !duel.done && (entity == duel.me || entity == duel.bot)) {
				if (entity == duel.bot && source.getEntity() == duel.me && source.getDirectEntity() == duel.me) {
					duel.allowSword++;
					duel.events.add(String.format(Locale.ROOT, "%d kılıç hasar denemesi %.2f (hasarsız %d)", duel.tick, amount, duel.bot.getInvulnerableTime()));
				}
				duel.before.put(entity.getId(), entity.getHealth() + entity.getAbsorptionAmount());
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			Duel duel = active;
			if (duel != null && !duel.done) {
				// Gerçek hasar = can + emicilik farkı (parametredeki hasar zırh / hasarsızlık öncesi, şişik çıkıyordu)
				Float pre = duel.before.remove(entity.getId());
				if (pre != null) {
					float post = entity.getHealth() + entity.getAbsorptionAmount();
					// Totem patladıysa can 1'e çekilip emicilik eklenir: hasar en az önceki can kadardır
					boolean popped = entity.getHealth() == 1.0F && pre > 1.0F;
					duel.onDamage(entity, source, popped ? pre : Math.max(0.0F, pre - post));
				}
			}
		});
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			Duel duel = active;
			if (duel != null && !world.isClientSide() && player == duel.me) {
				if (entity == duel.bot) {
					duel.serverSwordAttacks++;
					duel.events.add(String.format(Locale.ROOT, "%d saldırı ulaştı (hurtTime %d, hasarsız %d, botTick %d, can %.1f, dolum %.2f)", duel.tick, duel.bot.hurtTime, duel.bot.getInvulnerableTime(), duel.bot.tickCount, duel.bot.getHealth(),
							duel.me.getAttackStrengthScale(0.5F)));
				} else if (entity instanceof EndCrystal) {
					duel.serverCrystalAttacks++;
				}
			}
			return net.minecraft.world.InteractionResult.PASS;
		});
		ClientTickEvents.END_CLIENT_TICK.register(Duel::humanTick);
	}

	/**
	 * Oyuncunun eli: gerçek bir oyuncu gibi rakibe döner (tick başına en çok 25 derece) ve kılıç menzilinde kalmak için
	 * yürür. Patlamalar oyuncuyu ittiğinde geri gelir; yoksa rakip hep menzil dışında kalıyordu.
	 */
	private static void humanTick(net.minecraft.client.Minecraft mc) {
		if (!human || mc.player == null || mc.level == null) {
			return;
		}
		Player rival = null;
		for (Player other : mc.level.players()) {
			if (other != mc.player && other.isAlive()) {
				rival = other;
			}
		}
		if (rival == null || !mc.player.isAlive()) {
			mc.options.keyUp.setDown(false);
			mc.options.keyJump.setDown(false);
			mc.options.keyDown.setDown(false);
			return;
		}
		double dist = mc.player.distanceTo(rival);
		mc.options.keyUp.setDown(dist > 2.6);
		mc.options.keyDown.setDown(dist < 1.5);
		mc.options.keyJump.setDown(mc.player.horizontalCollision && mc.player.onGround());
		Vec3 eyes = mc.player.getEyePosition();
		Vec3 aim = rival.position().add(0.0, 1.1, 0.0);
		double dx = aim.x - eyes.x;
		double dz = aim.z - eyes.z;
		float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
		float pitch = (float) -Math.toDegrees(Math.atan2(aim.y - eyes.y, Math.sqrt(dx * dx + dz * dz)));
		float dyaw = net.minecraft.util.Mth.wrapDegrees(yaw - mc.player.getYRot());
		mc.player.setYRot(mc.player.getYRot() + net.minecraft.util.Mth.clamp(dyaw, -25.0F, 25.0F));
		mc.player.setXRot(mc.player.getXRot() + net.minecraft.util.Mth.clamp(pitch - mc.player.getXRot(), -25.0F, 25.0F));
		if (trace && humanTicks++ % 10 == 0) {
			Duel duel = active;
			String server = duel == null ? "?" : String.format(Locale.ROOT, "sunucu mesafe %.1f, rakip istemci-sunucu farkı %.2f", duel.me.distanceTo(duel.bot),
					rival.position().distanceTo(duel.bot.position()));
			BaseFinderClient.LOGGER.info("[Düello iz] {} | t={} can {} rakip {} mesafe {} {}", server, humanTicks,
					String.format(Locale.ROOT, "%.1f", mc.player.getHealth() + mc.player.getAbsorptionAmount()),
					String.format(Locale.ROOT, "%.1f", rival.getHealth() + rival.getAbsorptionAmount()), String.format(Locale.ROOT, "%.1f", dist),
					ProPvpModule.describeState());
		}
	}

	private String nameOf(Entity entity) {
		if (entity == me) {
			return "ben";
		}
		if (entity == bot) {
			return "rakip";
		}
		return entity == null ? "?" : entity.getType().toShortString();
	}

	private void onDamage(LivingEntity victim, DamageSource source, float amount) {
		if (victim != me && victim != bot) {
			return;
		}
		String kind = source.is(DamageTypeTags.IS_EXPLOSION) ? "patlama" : source.getDirectEntity() instanceof Player ? "kılıç" : source.getMsgId();
		hits.add(new Hit(tick, nameOf(source.getEntity()), nameOf(victim), kind, amount));
	}

	private void tick() {
		tick++;
		if (!me.isAlive()) {
			result = "rakip kazandı (" + tick / 20.0 + " s)";
			done = true;
			return;
		}
		if (!bot.isAlive() || bot.isRemoved()) {
			result = "ben kazandım (" + tick / 20.0 + " s)";
			done = true;
			return;
		}
		if (tick >= ROUND_TICKS) {
			done = true;
			return;
		}
		countPops();
		bot.doTick();
		double dist = bot.distanceTo(me);
		bot.lookAt(EntityAnchorArgument.Anchor.EYES, me.getEyePosition());
		// Totem: patlayınca 5 tick tepki süresiyle yenisi
		if (!bot.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && botTotems > 0) {
			if (refillAt < 0) {
				refillAt = tick + 5;
			} else if (tick >= refillAt) {
				bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
				botTotems--;
				refillAt = -1;
			}
		}
		// Yemek: 32 tick, bu arada saldırmaz, geri çekilir
		if (eatUntil >= 0) {
			bot.zza = -0.6F;
			if (tick >= eatUntil) {
				new ItemStack(Items.GOLDEN_APPLE).finishUsingItem(level, bot);
				botGapples--;
				botGapplesEaten++;
				eatUntil = -1;
				events.add(tick + " rakip elma yedi");
			}
			return;
		}
		if (bot.getHealth() + bot.getAbsorptionAmount() < 9.0F && botGapples > 0 && tick - lastGappleTick > 60) {
			eatUntil = tick + 32;
			lastGappleTick = tick;
			return;
		}
		// Hareket: kılıç menziline gir, çok yaklaşınca dur
		bot.zza = dist > 2.8 ? 1.0F : dist < 1.8 ? -0.4F : 0.0F;
		bot.xxa = 0.0F;
		if (bot.horizontalCollision && bot.onGround()) {
			bot.jumpFromGround();
		}
		// Kılıç: dolum dolunca; ara sıra zıplayıp düşerken (kritik)
		if (dist <= 3.0 && bot.getAttackStrengthScale(0.5F) >= 0.95F) {
			if (!critJump && bot.onGround() && random.nextInt(3) == 0) {
				bot.jumpFromGround();
				critJump = true;
			} else if (!critJump || (!bot.onGround() && bot.getDeltaMovement().y < 0.0)) {
				bot.attack(me);
				bot.swing(InteractionHand.MAIN_HAND, bot.getMainHandItem().getAttackAnimation(), true);
				botSwordSwings++;
				critJump = false;
			} else if (critJump && bot.onGround() && bot.getDeltaMovement().y <= 0.0 && tick % 20 == 0) {
				critJump = false;
			}
		}
		// Kristal: oyuncunun yanına obsidyen + kristal, 2 tick sonra patlat
		if (!rivalCrystals) {
			return;
		}
		if (botCrystal != null) {
			if (tick >= explodeAt) {
				if (botCrystal.isAlive()) {
					botCrystal.hurtServer(level, bot.damageSources().playerAttack(bot), 1.0F);
					botCrystalsUsed++;
				}
				botCrystal = null;
				nextCrystalAt = tick + 12 + random.nextInt(7);
			}
			return;
		}
		if (tick >= nextCrystalAt && dist < 6.0) {
			BlockPos base = crystalSpot();
			if (base != null) {
				if (!level.getBlockState(base).is(Blocks.OBSIDIAN) && !level.getBlockState(base).is(Blocks.BEDROCK)) {
					level.setBlockAndUpdate(base, Blocks.OBSIDIAN.defaultBlockState());
				}
				EndCrystal crystal = new EndCrystal(level, base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
				crystal.setShowBottom(false);
				level.addFreshEntity(crystal);
				botCrystal = crystal;
				explodeAt = tick + 2;
			} else {
				nextCrystalAt = tick + 5;
			}
		}
	}

	/** Oyuncunun 1-2 blok yanında, rakibin 4.5 blok içinde, kristal sığan bir taban (önce hazır obsidyen). */
	private BlockPos crystalSpot() {
		BlockPos feet = me.blockPosition();
		BlockPos best = null;
		double bestScore = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 0, 2))) {
			boolean ready = level.getBlockState(pos).is(Blocks.OBSIDIAN) || level.getBlockState(pos).is(Blocks.BEDROCK);
			boolean placeable = level.getBlockState(pos).canBeReplaced() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(),
					net.minecraft.core.Direction.UP);
			if (!ready && !placeable) {
				continue;
			}
			if (!level.isEmptyBlock(pos.above()) || !level.isEmptyBlock(pos.above(2))) {
				continue;
			}
			AABB space = new AABB(pos.above()).expandTowards(0.0, 1.0, 0.0);
			if (!level.getEntities((Entity) null, space, Entity::isAlive).isEmpty()) {
				continue;
			}
			if (!ready && !level.getEntities((Entity) null, new AABB(pos), Entity::isAlive).isEmpty()) {
				continue;
			}
			Vec3 center = Vec3.atBottomCenterOf(pos.above());
			if (bot.getEyePosition().distanceTo(center) > 4.5) {
				continue;
			}
			double score = center.distanceTo(me.position()) + (ready ? 0.0 : 0.3);
			if (score < bestScore) {
				bestScore = score;
				best = pos.immutable();
			}
		}
		return best;
	}

	private void countPops() {
		int meTotems = 0;
		for (int i = 0; i < me.getInventory().getContainerSize(); i++) {
			if (me.getInventory().getItem(i).is(Items.TOTEM_OF_UNDYING)) {
				meTotems += me.getInventory().getItem(i).getCount();
			}
		}
		int botNow = botTotems + (bot.getOffhandItem().is(Items.TOTEM_OF_UNDYING) ? 1 : 0);
		if (meTotemsLast >= 0 && meTotems < meTotemsLast) {
			mePops += meTotemsLast - meTotems;
			events.add(tick + " benim totemim patladı (kalan " + meTotems + ")");
		}
		if (botTotemsLast >= 0 && botNow < botTotemsLast) {
			botPops += botTotemsLast - botNow;
			events.add(tick + " rakibin totemi patladı (kalan " + botNow + ")");
		}
		meTotemsLast = meTotems;
		botTotemsLast = botNow;
	}

	private void finish(MinecraftServer server) {
		done = true;
		if (!bot.isRemoved()) {
			bot.discard();
		}
		server.getPlayerList().broadcastAll(new ClientboundPlayerInfoRemovePacket(List.of(bot.getUUID())));
	}

	private float total(String who, String whom) {
		float sum = 0.0F;
		for (Hit hit : hits) {
			if (hit.who.equals(who) && hit.whom.equals(whom)) {
				sum += hit.amount;
			}
		}
		return sum;
	}

	private String sum(String who, String whom, String kind) {
		float total = 0.0F;
		int count = 0;
		float max = 0.0F;
		for (Hit hit : hits) {
			if (hit.who.equals(who) && hit.whom.equals(whom) && hit.kind.equals(kind)) {
				total += hit.amount;
				count++;
				max = Math.max(max, hit.amount);
			}
		}
		return String.format(Locale.ROOT, "%s %d isabet %.1f hasar (en çok %.1f)", kind, count, total, max);
	}

	private String report(int[] client) {
		StringBuilder out = new StringBuilder();
		out.append(name).append(": ").append(result).append('\n');
		out.append(String.format(Locale.ROOT, "  Ben -> rakip: %s; %s%n", sum("ben", "rakip", "kılıç"), sum("ben", "rakip", "patlama")));
		out.append(String.format(Locale.ROOT, "  Rakip -> ben: %s; %s%n", sum("rakip", "ben", "kılıç"), sum("rakip", "ben", "patlama")));
		out.append(String.format(Locale.ROOT, "  Kendi kristalinden: ben %.1f, rakip %.1f%n", total("ben", "ben"), total("rakip", "rakip")));
		out.append(String.format(Locale.ROOT, "  Totem patlayan: ben %d, rakip %d | rakip elma %d, kılıç %d, kristal %d%n", mePops, botPops,
				botGapplesEaten, botSwordSwings, botCrystalsUsed));
		out.append(String.format(Locale.ROOT, "  Sunucuya ulaşan saldırı: rakibe %d (hasar denemesi %d), kristale %d%n", serverSwordAttacks, allowSword, serverCrystalAttacks));
		out.append(String.format(Locale.ROOT, "  Pro PvP: kombo %d, kristal koyma %d, obsidyen %d, kristal kırma %d, kılıç %d, elma %d, pearl %d%n",
				client[6], client[0], client[1], client[5], client[2], client[3], client[4]));
		out.append("  Olaylar: ").append(String.join("; ", events.subList(0, Math.min(events.size(), 30))));
		return out.toString();
	}

	private static void setSetting(Module module, String id, String value) {
		module.settings().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow().deserialize(value);
	}
}
