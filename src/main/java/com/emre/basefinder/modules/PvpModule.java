package com.emre.basefinder.modules;

import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.crystal.CrystalDamage;
import com.emre.basefinder.crystal.CrystalInventory;
import com.emre.basefinder.crystal.CrystalPlanner;
import com.emre.basefinder.crystal.CrystalTargets;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.pvp.PvpTiming;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Crystal PvP + totem + kılıç: üçü aynı modülde, tick başına tek vanilla etkileşim.
 *
 * Totem, envanterde F'ye basılmış gibi SWAP paketidir. Kristal koyma / kırma ve kılıç vuruşu
 * {@code MultiPlayerGameMode} üzerinden gider; menzil {@code isWithinEntityInteractionRange} /
 * blok etkileşim menzilini aşmaz. Vuruş, saldırı dolumu yüzde ayarına gelmeden yapılmaz.
 */
public class PvpModule extends Module {
	private static final String TITLE = "PvP";
	private static final int COLOR_TOAST = 0xFFF87171;
	private static final int COLOR_PLACE = 0xFFE879F9;
	private static final int COLOR_TARGET = 0xFFF87171;
	private static final int COLOR_TEXT = 0xFFF1F2FA;
	private static final int COLOR_DIM = 0xFF9EA2C2;
	private static final int COLOR_WARN = 0xFFFCA5A5;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP_OFFSET = 8;
	private static final int OFFHAND_BUTTON = 40;
	private static final int BREAK_WAIT_TICKS = 20;
	private static final int REHIT_TICKS = 4;
	private static final int REPLACE_TICKS = 6;
	private static final int MAX_TARGETS = 3;
	private static final float SUICIDE_MARGIN = 1.0F;
	private static final float PERCENT = 100.0F;
	private static final float MELEE_BLOCKS = 3.0F;

	private static @Nullable PvpModule instance;

	private final BooleanSetting totem = addSetting(new BooleanSetting("totem", "Otomatik totem", true));
	private final BooleanSetting replaceOffhand = addSetting(new BooleanSetting("replace", "Sol eldeki eşyanın yerine totem koy", true));
	private final BooleanSetting totemHotbar = addSetting(new BooleanSetting("totemhotbar", "Hotbar'daki totemleri de kullan", true));
	private final IntSetting totemDelay = addSetting(new IntSetting("totemdelay", "Totem gecikmesi (tick)", 1, 0, 10, 1));

	private final BooleanSetting autoCrystal = addSetting(new BooleanSetting("crystal", "Otomatik kristal", true));
	private final BooleanSetting crystalMacro = addSetting(new BooleanSetting("macro", "Sağ tık kristal makrosu", true));
	private final BooleanSetting placeObsidian = addSetting(new BooleanSetting("obsidian", "Makroda gerekirse obsidyen koy", true));
	private final IntSetting minDamage = addSetting(new IntSetting("mindamage", "En az hedef hasarı", 6, 0, 36, 1));
	private final IntSetting maxSelfDamage = addSetting(new IntSetting("maxself", "En fazla kendi hasarın", 8, 0, 36, 1));
	private final BooleanSetting antiSuicide = addSetting(new BooleanSetting("antisuicide", "Kendini öldürecekse yapma", true));
	private final BooleanSetting lethal = addSetting(new BooleanSetting("lethal", "Öldürecekse en az hasarı yok say", true));
	private final IntSetting targetRange = addSetting(new IntSetting("targetrange", "Hedef menzili (blok)", 8, 4, 12, 1));
	private final IntSetting placeRange = addSetting(new IntSetting("placerange", "Koyma menzili (blok)", 5, 1, 6, 1));
	private final IntSetting breakRange = addSetting(new IntSetting("breakrange", "Kırma menzili (blok)", 5, 1, 6, 1));
	private final BooleanSetting autoSwitch = addSetting(new BooleanSetting("autoswitch", "Hotbar'dan kristale geç", true));

	private final BooleanSetting sword = addSetting(new BooleanSetting("sword", "Kılıçla otomatik vuruş", true));
	private final BooleanSetting swordPlayers = addSetting(new BooleanSetting("players", "Oyunculara vur", true));
	private final BooleanSetting swordMobs = addSetting(new BooleanSetting("mobs", "Düşman moblara vur", false));
	private final BooleanSetting switchWeapon = addSetting(new BooleanSetting("switchweapon", "Hotbar'dan kılıca geç", true));
	private final BooleanSetting meleeFirst = addSetting(new BooleanSetting("meleefirst", "Yakınsa kristal yerine kılıç", true));
	private final BooleanSetting lineOfSight = addSetting(new BooleanSetting("los", "Görüş hattı şart", true));
	private final IntSetting cooldown = addSetting(new IntSetting("cooldown", "Saldırı dolumu (%)", 100, 80, 100, 5));

	private final ChoiceSetting tempo = addSetting(new ChoiceSetting("tempo", "Sunucu temposu", PvpTiming.VANILLA, PvpTiming.NAMES));
	private final BooleanSetting rotate = addSetting(new BooleanSetting("rotate", "Vuruştan önce bakış paketi gönder", false));
	private final BooleanSetting pauseOnUse = addSetting(new BooleanSetting("pauseonuse", "Yerken / eşya kullanırken bekle", true));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD bilgisi", true));
	private final BooleanSetting render = addSetting(new BooleanSetting("render", "Hedefi ve yeri çiz", true));

	private final PvpTiming timing = new PvpTiming();
	private final CrystalInventory crystalInventory = new CrystalInventory();
	private final List<HudList.Line> hudLines = new ArrayList<>();
	private int totemWaited;
	private int ticks;
	private int lastHitId = -1;
	private int lastHitTick;
	private @Nullable BlockPos lastPlaced;
	private int lastPlacedTick;
	private @Nullable BlockPos pendingBase;
	private int pendingTicks;
	private int macroCooldown;
	private @Nullable BlockPos shownPlacement;
	private @Nullable LivingEntity shownTarget;
	private String lastAction = "";

	public PvpModule() {
		super("pvp", TITLE, "Totem doldurur, kristal koyar/kırar ve kılıçla vurur; tick başına tek vanilla etkileşim",
				Category.COMBAT, InputConstants.UNKNOWN.getValue());
		instance = this;
	}

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		timing.reset();
		totemWaited = 0;
		lastHitId = -1;
		lastPlaced = null;
		pendingBase = null;
		macroCooldown = 0;
		crystalInventory.forget();
		lastAction = "";
	}

	@Override
	protected void onDisable() {
		crystalInventory.restore(Minecraft.getInstance().player);
		pendingBase = null;
		shownPlacement = null;
		shownTarget = null;
		hudLines.clear();
	}

	public static boolean onUseKey(Minecraft mc) {
		PvpModule module = instance;
		return module != null && module.isEnabled() && module.crystalMacro.get() && !com.emre.basefinder.modules.pvp.ProPvpModule.isActive()
				&& module.handleUse(mc);
	}

	@Override
	public void onTick(Minecraft mc) {
		ticks++;
		timing.beginTick();
		if (macroCooldown > 0) {
			macroCooldown--;
		}
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null || mc.gameMode == null) {
			shownPlacement = null;
			shownTarget = null;
			hudLines.clear();
			crystalInventory.forget();
			return;
		}
		shownPlacement = null;
		if (com.emre.basefinder.modules.pvp.ProPvpModule.isActive()) {
			// Pro PvP savaşırken PvP kendini susturur: iki modül aynı tick'te bakış ve yuva için yarışmasın
			hudLines.clear();
			return;
		}

		if (totem.get() && !siblingOn("autototem") && refillTotem(mc, player)) {
			lastAction = Lang.t("Totem");
			timing.mark(tempo.get(), player.getRandom());
			buildHud(player, List.of());
			return;
		}

		if (isPaused(mc, player) || timing.busy()) {
			tryBreakPending(mc, player);
			buildHud(player, List.of());
			return;
		}

		List<Player> players = CrystalTargets.find(level, player, targetRange.get(), CrystalTargets.PRIORITY_CLOSEST, MAX_TARGETS);
		LivingEntity melee = findMeleeTarget(level, player);
		shownTarget = melee != null ? melee : (players.isEmpty() ? null : players.getFirst());

		if (melee != null && sword.get() && meleeFirst.get() && canSwing(player) && trySword(mc, player, melee, true)) {
			buildHud(player, players);
			return;
		}

		if (autoCrystal.get() && !siblingOn("autocrystal") && !players.isEmpty()) {
			CrystalPlanner.Limits limits = new CrystalPlanner.Limits(minDamage.get(), maxSelfDamage.get(), antiSuicide.get(), lethal.get());
			if (tryBreakCrystal(mc, player, level, players, limits) || tryPlaceCrystal(mc, player, level, players, limits)) {
				buildHud(player, players);
				return;
			}
		}

		tryBreakPending(mc, player);

		if (melee != null && sword.get() && canSwing(player) && trySword(mc, player, melee, false)) {
			buildHud(player, players);
			return;
		}

		if (players.isEmpty()) {
			crystalInventory.restore(player);
		}
		buildHud(player, players);
	}

	private boolean refillTotem(Minecraft mc, LocalPlayer player) {
		if (player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
				|| (!player.getOffhandItem().isEmpty() && !replaceOffhand.get())) {
			totemWaited = 0;
			return false;
		}
		if (player.containerMenu != player.inventoryMenu || !player.containerMenu.getCarried().isEmpty()) {
			return false;
		}
		if (totemWaited++ < totemDelay.get()) {
			return false;
		}
		int slot = findTotem(player.inventoryMenu, totemHotbar.get());
		if (slot < 0) {
			return false;
		}
		Inventories.swapUnopenedUnpredicted(slot, OFFHAND_BUTTON);
		totemWaited = 0;
		return player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
	}

	private boolean tryBreakCrystal(Minecraft mc, LocalPlayer player, ClientLevel level, List<Player> targets, CrystalPlanner.Limits limits) {
		CrystalPlanner.Break chosen = CrystalPlanner.bestBreak(level, player, targets, breakRange.get(), limits);
		if (chosen == null || (chosen.crystal().getId() == lastHitId && ticks - lastHitTick < REHIT_TICKS)) {
			return false;
		}
		if (!act(chosen.crystal().getBoundingBox().getCenter(), () -> attack(mc, player, chosen.crystal()))) {
			return false;
		}
		lastHitId = chosen.crystal().getId();
		lastHitTick = ticks;
		shownTarget = chosen.outcome().target();
		lastAction = Lang.t("Kristal kır");
		timing.mark(tempo.get(), player.getRandom());
		return true;
	}

	private boolean tryPlaceCrystal(Minecraft mc, LocalPlayer player, ClientLevel level, List<Player> targets, CrystalPlanner.Limits limits) {
		CrystalPlanner.Placement chosen = CrystalPlanner.bestPlacement(level, player, targets, placeRange.get(), limits);
		if (chosen == null) {
			return false;
		}
		shownPlacement = chosen.base();
		shownTarget = chosen.outcome().target();
		if (chosen.base().equals(lastPlaced) && ticks - lastPlacedTick < REPLACE_TICKS) {
			return false;
		}
		InteractionHand hand = crystalInventory.prepare(mc, player, new CrystalInventory.Options(autoSwitch.get(), false, 8, false));
		if (hand == null) {
			return false;
		}
		Vec3 hit = new Vec3(chosen.base().getX() + 0.5, chosen.base().getY() + 1.0, chosen.base().getZ() + 0.5);
		BlockHitResult click = new BlockHitResult(hit, Direction.UP, chosen.base(), false);
		if (rotate.get()) {
			// Koyma bakışla birlikte, hareket paketinden hemen sonra gider; sonucu beklenmez
			if (!Rotations.faceThen(hit, () -> {
				ItemStack held = player.getItemInHand(hand);
				swingIfPredicted(player, hand, mc.gameMode.useItemOn(player, hand, click), held);
			})) {
				return false;
			}
		} else {
			ItemStack held = player.getItemInHand(hand);
			InteractionResult result = mc.gameMode.useItemOn(player, hand, click);
			swingIfPredicted(player, hand, result, held);
			if (!result.consumesAction()) {
				return false;
			}
		}
		lastPlaced = chosen.base();
		lastPlacedTick = ticks;
		lastAction = Lang.t("Kristal koy");
		timing.mark(tempo.get(), player.getRandom());
		return true;
	}

	private boolean trySword(Minecraft mc, LocalPlayer player, LivingEntity target, boolean switchedOk) {
		if (!player.isWithinEntityInteractionRange(target, 0.0)) {
			return false;
		}
		if (lineOfSight.get() && !player.hasLineOfSight(target)) {
			return false;
		}
		ItemStack held = player.getMainHandItem();
		if (!isWeapon(held)) {
			if (!switchWeapon.get() || !switchToWeapon(player)) {
				return false;
			}
			if (!switchedOk) {
				lastAction = Lang.t("Kılıç");
				timing.mark(tempo.get(), player.getRandom());
				return true;
			}
			held = player.getMainHandItem();
			if (!isWeapon(held) || player.cannotAttackWithItem(held, 0)) {
				return false;
			}
		} else if (player.cannotAttackWithItem(held, 0)) {
			return false;
		}
		if (!act(target.getBoundingBox().getCenter(), () -> attack(mc, player, target))) {
			return false;
		}
		shownTarget = target;
		lastAction = Lang.t("Kılıç");
		timing.mark(tempo.get(), player.getRandom());
		return true;
	}

	private @Nullable LivingEntity findMeleeTarget(ClientLevel level, LocalPlayer player) {
		LivingEntity best = null;
		double bestDist = Double.MAX_VALUE;
		AABB box = player.getBoundingBox().inflate(MELEE_BLOCKS + 1.0);
		for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box, candidate -> isSwordTarget(player, candidate))) {
			if (!player.isWithinEntityInteractionRange(entity, 0.0)) {
				continue;
			}
			double dist = player.distanceToSqr(entity);
			if (dist < bestDist) {
				best = entity;
				bestDist = dist;
			}
		}
		return best;
	}

	private boolean isSwordTarget(LocalPlayer self, LivingEntity entity) {
		if (!entity.isAlive() || entity == self) {
			return false;
		}
		if (entity instanceof Player other) {
			return swordPlayers.get() && !other.isSpectator() && !other.isCreative() && !other.isInvulnerable() && !self.isAlliedTo(other);
		}
		if (!swordMobs.get() || !(entity instanceof Mob mob) || mob instanceof TamableAnimal pet && pet.isTame()) {
			return false;
		}
		return mob instanceof Enemy;
	}

	private boolean canSwing(LocalPlayer player) {
		return player.getAttackStrengthScale(0.0F) * PERCENT >= cooldown.get();
	}

	private boolean isPaused(Minecraft mc, LocalPlayer player) {
		if (!player.isAlive() || player.isSpectator() || mc.gameMode.isSpectator()) {
			return true;
		}
		if (player.containerMenu != player.inventoryMenu || mc.gui.screen() != null) {
			return true;
		}
		return pauseOnUse.get() && player.isUsingItem();
	}

	private boolean handleUse(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null || mc.gameMode == null || mc.gameMode.isSpectator() || player.isHandsBusy()) {
			return false;
		}
		if (siblingOn("crystalmacro")) {
			return false;
		}
		InteractionHand crystalHand = player.getMainHandItem().is(Items.END_CRYSTAL) ? InteractionHand.MAIN_HAND
				: player.getOffhandItem().is(Items.END_CRYSTAL) ? InteractionHand.OFF_HAND : null;
		if (crystalHand == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return false;
		}
		if (macroCooldown > 0 || timing.busy()) {
			return true;
		}
		BlockPos base = chooseMacroBase(level, player, hit);
		if (base == null) {
			return false;
		}
		Inventory inventory = player.getInventory();
		int crystalSlot = inventory.getSelectedSlot();
		if (!CrystalPlanner.isCrystalBase(level.getBlockState(base))) {
			int obsidianSlot = findHotbarItem(inventory, Items.OBSIDIAN);
			if (obsidianSlot < 0) {
				Toasts.show(TITLE, Lang.t("Hotbar'da obsidyen yok"), COLOR_TOAST);
				macroCooldown = 4;
				return true;
			}
			inventory.setSelectedSlot(obsidianSlot);
			ItemStack obsidian = inventory.getSelectedItem();
			InteractionResult placed = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
			swingIfPredicted(player, InteractionHand.MAIN_HAND, placed, obsidian);
			inventory.setSelectedSlot(crystalSlot);
			if (!placed.consumesAction() || !CrystalPlanner.isCrystalBase(level.getBlockState(base))) {
				macroCooldown = 4;
				timing.mark(tempo.get(), player.getRandom());
				return true;
			}
		}
		ItemStack crystal = player.getItemInHand(crystalHand);
		BlockHitResult top = new BlockHitResult(CrystalPlanner.crystalCenter(base), Direction.UP, base, false);
		InteractionResult result = mc.gameMode.useItemOn(player, crystalHand, top);
		swingIfPredicted(player, crystalHand, result, crystal);
		if (result.consumesAction()) {
			pendingBase = base;
			pendingTicks = 0;
			lastAction = Lang.t("Kristal koy");
		}
		macroCooldown = 4;
		timing.mark(tempo.get(), player.getRandom());
		return true;
	}

	private @Nullable BlockPos chooseMacroBase(ClientLevel level, LocalPlayer player, BlockHitResult hit) {
		BlockPos base;
		if (CrystalPlanner.isCrystalBase(level.getBlockState(hit.getBlockPos()))) {
			base = hit.getBlockPos().immutable();
		} else {
			if (!placeObsidian.get()) {
				return null;
			}
			BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(Items.OBSIDIAN), hit);
			if (!context.canPlace()) {
				return null;
			}
			base = context.getClickedPos();
		}
		BlockPos above = base.above();
		if (!level.isEmptyBlock(above) || !level.getWorldBorder().isWithinBounds(above)) {
			return null;
		}
		AABB space = new AABB(above.getX(), above.getY(), above.getZ(), above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0);
		return level.getEntities((Entity) null, space, Entity::isAlive).isEmpty() ? base : null;
	}

	private void tryBreakPending(Minecraft mc, LocalPlayer player) {
		BlockPos base = pendingBase;
		if (base == null || mc.level == null || mc.gameMode == null || timing.busy()) {
			return;
		}
		if (++pendingTicks > BREAK_WAIT_TICKS) {
			pendingBase = null;
			return;
		}
		Vec3 center = CrystalPlanner.crystalCenter(base);
		for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(base.above()).inflate(0.25), Entity::isAlive)) {
			if (crystal.position().distanceToSqr(center) > 0.01 || !player.isWithinEntityInteractionRange(crystal, 0.0)) {
				continue;
			}
			pendingBase = null;
			float selfDamage = CrystalDamage.damage(mc.level, player, center);
			if (antiSuicide.get() && selfDamage >= player.getHealth() + player.getAbsorptionAmount() - SUICIDE_MARGIN) {
				Toasts.show(TITLE, String.format(Lang.t("Patlatılmadı: seni öldürürdü (%.1f hasar)"), selfDamage), COLOR_TOAST);
				return;
			}
			if (!act(crystal.getBoundingBox().getCenter(), () -> attack(mc, player, crystal))) {
				pendingBase = base;
				return;
			}
			lastAction = Lang.t("Kristal kır");
			timing.mark(tempo.get(), player.getRandom());
			return;
		}
	}

	/**
	 * "Bakış gönder" açıksa iş, bakışla birlikte bir sonraki hareket paketinden hemen sonra yapılır (ayrı bakış paketi
	 * hile korumalarında BadPackets / Timer sayılır); kapalıysa hemen.
	 *
	 * @return false: sırada başka modülün bakışı var, iş yapılmadı
	 */
	private boolean act(Vec3 point, Runnable action) {
		if (!rotate.get()) {
			action.run();
			return true;
		}
		return Rotations.faceThen(point, action);
	}

	private static void attack(Minecraft mc, LocalPlayer player, Entity target) {
		if (!target.isAlive()) {
			return;
		}
		mc.gameMode.attack(player, target);
		player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
		player.connection.send(ServerboundPunchPacket.INSTANCE);
	}

	private static void swingIfPredicted(LocalPlayer player, InteractionHand hand, InteractionResult result, ItemStack used) {
		if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
			player.swing(hand, used.getInteractAnimation(), false);
		}
	}

	private static boolean isWeapon(ItemStack stack) {
		return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES);
	}

	private static boolean switchToWeapon(LocalPlayer player) {
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (isWeapon(inventory.getItem(slot))) {
				inventory.setSelectedSlot(slot);
				return true;
			}
		}
		return false;
	}

	private static int findHotbarItem(Inventory inventory, net.minecraft.world.item.Item item) {
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (inventory.getItem(slot).is(item)) {
				return slot;
			}
		}
		return -1;
	}

	private static int findTotem(InventoryMenu menu, boolean includeHotbar) {
		int end = includeHotbar ? InventoryMenu.USE_ROW_SLOT_END : InventoryMenu.INV_SLOT_END;
		for (int i = InventoryMenu.INV_SLOT_START; i < end; i++) {
			if (menu.getSlot(i).getItem().is(Items.TOTEM_OF_UNDYING)) {
				return i;
			}
		}
		return -1;
	}

	private static boolean siblingOn(String id) {
		ModuleManager manager = ModuleManager.instance();
		if (manager == null) {
			return false;
		}
		for (Module module : manager.all()) {
			if (module.id().equals(id) && module.isEnabled()) {
				return true;
			}
		}
		return false;
	}

	private void buildHud(LocalPlayer player, List<Player> players) {
		hudLines.clear();
		if (!hud.get()) {
			return;
		}
		if (shownTarget == null) {
			hudLines.add(new HudList.Line(Lang.t("Hedef yok"), COLOR_DIM));
		} else {
			LivingEntity target = shownTarget;
			hudLines.add(new HudList.Line(String.format("%s: %s  %.1f ❤  %.1f m", Lang.t("Hedef"),
					target.getName().getString(), target.getHealth() + target.getAbsorptionAmount(),
					Math.sqrt(player.distanceToSqr(target))), COLOR_TEXT));
		}
		int crystals = 0;
		int totems = 0;
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(Items.END_CRYSTAL)) {
				crystals += stack.getCount();
			} else if (stack.is(Items.TOTEM_OF_UNDYING)) {
				totems += stack.getCount();
			}
		}
		hudLines.add(new HudList.Line(String.format("%s: %d   %s: %d", Lang.t("Kristal"), crystals, Lang.t("Totem"), totems),
				totems == 0 ? COLOR_WARN : COLOR_TEXT));
		if (!lastAction.isEmpty()) {
			hudLines.add(new HudList.Line(String.format("%s: %s   %s", Lang.t("Son"), lastAction, PvpTiming.NAMES[tempo.get()]), COLOR_DIM));
		}
		if (players.isEmpty() && shownTarget == null) {
			hudLines.add(new HudList.Line(Lang.t("Yakında hedef yok"), COLOR_DIM));
		}
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		if (!render.get()) {
			return;
		}
		Vec3 cameraPos = context.camera().position();
		BlockPos placement = shownPlacement;
		if (placement != null) {
			EspDraw.box(new AABB(placement), COLOR_PLACE, cameraPos);
		}
		LivingEntity target = shownTarget;
		if (target != null && target.isAlive()) {
			EspDraw.target(EspDraw.interpolatedBox(target, context.deltaTracker().getGameTimeDeltaPartialTick(false)), COLOR_TARGET, cameraPos);
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "pvp.list", Lang.t(TITLE),
					HUD_LEFT, graphics.guiHeight() / 2 + HUD_TOP_OFFSET, false);
		}
	}
}
