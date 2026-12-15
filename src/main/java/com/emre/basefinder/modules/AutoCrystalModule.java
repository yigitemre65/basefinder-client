package com.emre.basefinder.modules;

import com.emre.basefinder.crystal.CrystalDamage;
import com.emre.basefinder.crystal.CrystalInventory;
import com.emre.basefinder.crystal.CrystalPlanner;
import com.emre.basefinder.crystal.CrystalTargets;
import com.emre.basefinder.modules.pvp.PredictDoubleHandModule;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.BlockActions;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.Swing;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Crystal PvP için otomatik end crystal: menzildeki obsidyen / bedrock üstüne hedefe en çok hasar verecek kristali
 * koyar ve hedefe yeterince hasar verecek kristalleri kırar.
 *
 * Karar {@link CrystalPlanner}'da, hasar tahmini {@link com.emre.basefinder.crystal.CrystalDamage}'da; bu sınıf
 * yalnızca zamanlamayı, eli ve oyunla etkileşimi yönetir. Etkileşim, oyuncunun kendisi sağ / sol tıklasa gidecek
 * paketlerin aynısıdır (MultiPlayerGameMode.useItemOn ve attack); menzil oyuncunun gerçek etkileşim menzilini aşmaz.
 *
 * Yalnızca kristal PvP'ye izin veren sunucularda (anarşi, kendi sunucun, tek oyunculu) kullan: çoğu sunucuda
 * otomatik savaş modu yasaktır.
 */
public class AutoCrystalModule extends Module {
	private static final String TITLE = "Oto Kristal";
	private static final int COLOR_TOAST = 0xFFF0ABFC;
	private static final int COLOR_PLACE = 0xFFE879F9;
	private static final int COLOR_TARGET = 0xFFF87171;
	private static final int COLOR_TEXT = 0xFFF1F2FA;
	private static final int COLOR_DIM = 0xFF9EA2C2;
	private static final int COLOR_WARN = 0xFFFCA5A5;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP_OFFSET = -40;
	/** Kırılmayı denenen kristal sunucudan silinene kadar aynı kristale tekrar vurulmaz. */
	private static final int REHIT_TICKS = 4;
	/** "En çok hasar" önceliğinde aynı anda değerlendirilen en fazla oyuncu. */
	private static final int MAX_TARGETS = 3;
	/** Konulan kristalin görünmesi beklenirken aynı bloğa yeniden kristal konmaz. */
	private static final int REPLACE_TICKS = 6;

	private final BooleanSetting place = addSetting(new BooleanSetting("place", "Kristal koy", true));
	private final BooleanSetting breakCrystals = addSetting(new BooleanSetting("break", "Kristal kır", true));
	private final IntSetting targetRange = addSetting(new IntSetting("targetrange", "Hedef menzili (blok)", 10, 4, 16, 1));
	private final IntSetting placeRange = addSetting(new IntSetting("placerange", "Koyma menzili (blok)", 5, 1, 6, 1));
	private final IntSetting breakRange = addSetting(new IntSetting("breakrange", "Kırma menzili (blok)", 5, 1, 6, 1));
	private final ChoiceSetting priority = addSetting(new ChoiceSetting("priority", "Hedef önceliği", CrystalTargets.PRIORITY_CLOSEST,
			CrystalTargets.PRIORITY_NAMES));
	private final IntSetting minDamage = addSetting(new IntSetting("mindamage", "En az hedef hasarı", 6, 0, 36, 1));
	private final IntSetting maxSelfDamage = addSetting(new IntSetting("maxself", "En fazla kendi hasarın", 8, 0, 36, 1));
	private final BooleanSetting antiSuicide = addSetting(new BooleanSetting("antisuicide", "Kendini öldürecekse yapma", true));
	private final BooleanSetting lethal = addSetting(new BooleanSetting("lethal", "Öldürecekse en az hasarı yok say", true));
	private final IntSetting placeDelay = addSetting(new IntSetting("placedelay", "Koyma aralığı (tick)", 1, 0, 20, 1));
	private final IntSetting breakDelay = addSetting(new IntSetting("breakdelay", "Kırma aralığı (tick)", 1, 0, 20, 1));
	private final BooleanSetting autoSwitch = addSetting(new BooleanSetting("autoswitch", "Hotbar'dan kristale geç", true));
	private final BooleanSetting fromInventory = addSetting(new BooleanSetting("frominventory", "Envanterden hotbar'a kristal getir", false));
	private final IntSetting refillSlot = addSetting(new IntSetting("refillslot", "Boş yuva yoksa getirilecek yuva", 9, 1, 9, 1));
	private final BooleanSetting offhand = addSetting(new BooleanSetting("offhand", "Sol el boşsa kristali sol ele koy", false));
	private final BooleanSetting switchBack = addSetting(new BooleanSetting("switchback", "Hedef kalmayınca eski yuvaya dön", true));
	private final BooleanSetting rotate = addSetting(new BooleanSetting("serverlook", "Sunucuya bakış gönder (hile koruması için açık kalsın)", true));
	private final BooleanSetting pauseOnUse = addSetting(new BooleanSetting("pauseonuse", "Yerken / eşya kullanırken bekle", true));
	private final BooleanSetting disableWhenEmpty = addSetting(new BooleanSetting("disableempty", "Kristal bitince kapan", false));
	private final BooleanSetting render = addSetting(new BooleanSetting("render", "Hedefi ve yeri çiz", true));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD bilgisi", true));

	private final List<HudList.Line> hudLines = new ArrayList<>();
	private final CrystalInventory crystalInventory = new CrystalInventory();
	private int placeCooldown;
	private int breakCooldown;
	private int ticks;
	private int lastHitId = -1;
	private int lastHitTick;
	private @Nullable BlockPos lastPlaced;
	private int lastPlacedTick;
	private @Nullable BlockPos shownPlacement;
	private @Nullable Player shownTarget;
	private int crystalCount;
	private int obsidianCount;
	private int placedTotal;
	private int brokenTotal;

	public AutoCrystalModule() {
		super("autocrystal", TITLE, "Hedefe en çok hasar verecek yere end crystal koyar ve kırar; kendi hasarını sınırlar",
				Category.COMBAT, InputConstants.UNKNOWN.getValue());
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (isEnabled() && entity instanceof EndCrystal crystal && !com.emre.basefinder.modules.pvp.ProPvpModule.isActive()) {
				onCrystalSpawn(Minecraft.getInstance(), crystal);
			}
		});
	}

	/** Oyuna girer girmez kendi kendine saldırmasın: ayarlar kaydedilir, açık durumu her oturumda elle verilir. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		placeCooldown = 0;
		breakCooldown = 0;
		lastHitId = -1;
		lastPlaced = null;
		placedTotal = 0;
		brokenTotal = 0;
		crystalInventory.forget();
	}

	@Override
	protected void onDisable() {
		if (switchBack.get()) {
			crystalInventory.restore(Minecraft.getInstance().player);
		}
		crystalInventory.forget();
		shownPlacement = null;
		shownTarget = null;
		hudLines.clear();
	}

	@Override
	public void onTick(Minecraft mc) {
		ticks++;
		if (mc.player == null || mc.level == null || mc.gameMode == null) {
			// Dünyadan çıkıldı: eski hedef bir sonraki dünyaya taşınmasın
			shownPlacement = null;
			shownTarget = null;
			hudLines.clear();
			crystalInventory.forget();
		}
	}

	/**
	 * Karar hareket paketinden hemen önce verilir: bakış bu tick'in paketine girer, kırma ve koyma paket gider gitmez
	 * yapılır (bkz. Rotations.faceThen). Böylece sunucu her tıklamayı o tıklamaya bakan bir bakışla görür; ayrı bakış
	 * paketi ya da bir tick gecikme olmaz.
	 */
	@Override
	public void onPreMotion(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null || mc.gameMode == null || com.emre.basefinder.modules.pvp.ProPvpModule.isActive()) {
			return;
		}
		if (placeCooldown > 0) {
			placeCooldown--;
		}
		if (breakCooldown > 0) {
			breakCooldown--;
		}
		countMaterials(player.getInventory());
		shownPlacement = null;

		List<Player> targets = isPaused(mc, player)
				? List.of()
				: CrystalTargets.find(level, player, targetRange.get(), priority.get(), MAX_TARGETS);
		shownTarget = targets.isEmpty() ? null : targets.getFirst();
		if (targets.isEmpty() && switchBack.get()) {
			crystalInventory.restore(player);
		}
		CrystalPlanner.Limits limits = new CrystalPlanner.Limits(minDamage.get(), maxSelfDamage.get(), antiSuicide.get(), lethal.get());

		CrystalPlanner.Break toBreak = null;
		if (!targets.isEmpty() && breakCrystals.get() && breakCooldown == 0) {
			CrystalPlanner.Break chosen = CrystalPlanner.bestBreak(level, player, targets, breakRange.get(), limits);
			if (chosen != null && (chosen.crystal().getId() != lastHitId || ticks - lastHitTick >= REHIT_TICKS)) {
				toBreak = chosen;
				shownTarget = chosen.outcome().target();
			}
		}

		BlockPos toPlace = null;
		InteractionHand hand = null;
		if (!targets.isEmpty() && place.get() && placeCooldown == 0) {
			CrystalPlanner.Placement chosen = CrystalPlanner.bestPlacement(level, player, targets, placeRange.get(), limits);
			if (chosen != null) {
				shownPlacement = chosen.base();
				shownTarget = chosen.outcome().target();
				boolean justPlacedHere = chosen.base().equals(lastPlaced) && ticks - lastPlacedTick < REPLACE_TICKS;
				// Predict Double Hand ele totem aldıysa ana el kristale çevrilmez (yalnızca sol eldeki kristal kullanılır)
				boolean handLocked = PredictDoubleHandModule.isHolding() && !player.getOffhandItem().is(Items.END_CRYSTAL);
				hand = justPlacedHere || handLocked ? null : crystalInventory.prepare(mc, player, inventoryOptions());
				if (hand != null) {
					toPlace = chosen.base();
				}
			}
		}

		if (crystalCount == 0 && disableWhenEmpty.get()) {
			Toasts.show(TITLE, Lang.t("Kapandı: end crystal kalmadı"), COLOR_TOAST);
			setEnabled(false);
			return;
		}
		buildHud(mc, player, targets.isEmpty());
		if (toBreak == null && toPlace == null) {
			return;
		}

		CrystalPlanner.Break breakNow = toBreak;
		BlockPos placeNow = toPlace;
		InteractionHand placeHand = hand;
		if (!rotate.get()) {
			act(mc, player, breakNow, placeNow, placeHand);
			return;
		}
		// Kırılacak kristal koyulacak tabanın üstündeyse tabana bakmak ikisine birden yeter (ışın tabana inerken kristalin
		// kutusundan geçer); değilse önce kırma
		Vec3 aim;
		if (placeNow != null && (breakNow == null || breakNow.crystal().blockPosition().equals(placeNow.above()))) {
			BlockActions.Target face = BlockActions.breakTarget(placeNow);
			aim = face != null ? face.hitVec() : Vec3.atCenterOf(placeNow);
		} else {
			aim = breakNow.crystal().getBoundingBox().getCenter();
		}
		Rotations.faceThen(aim, () -> act(mc, player, breakNow, placeNow, placeHand));
	}

	/** Kırma ve koyma; bakış açıksa yalnızca sunucuya bildirilen bakışın gerçekten değdiği şey yapılır. */
	private void act(Minecraft mc, LocalPlayer player, CrystalPlanner.@Nullable Break toBreak, @Nullable BlockPos toPlace,
			@Nullable InteractionHand hand) {
		if (toBreak != null && toBreak.crystal().isAlive()
				&& (!rotate.get() || Rotations.serverFacing(toBreak.crystal().getBoundingBox(), player.entityInteractionRange()))) {
			breakCrystal(mc, player, toBreak.crystal());
		}
		if (toPlace != null && hand != null && player.getItemInHand(hand).is(Items.END_CRYSTAL)) {
			BlockHitResult hit;
			if (rotate.get()) {
				hit = Rotations.serverRay(toPlace, player.blockInteractionRange());
			} else {
				BlockActions.Target face = BlockActions.breakTarget(toPlace);
				hit = face != null ? face.hitResult() : null;
			}
			if (hit != null) {
				placeCrystal(mc, player, hand, hit);
			}
		}
	}

	/**
	 * Az önce koyduğumuz kristal dünyaya girdi (paket işlenirken): bir sonraki tick beklenmeden kırılır. Koyarken bakış
	 * tabanın üst yüzüne döndüğü için ışın kristalin kutusundan geçer; değmiyorsa normal sırada (onPreMotion) kırılır.
	 */
	private void onCrystalSpawn(Minecraft mc, EndCrystal crystal) {
		LocalPlayer player = mc.player;
		BlockPos base = lastPlaced;
		if (player == null || mc.level == null || mc.gameMode == null || base == null || !breakCrystals.get() || breakCooldown > 0
				|| ticks - lastPlacedTick >= REPLACE_TICKS || isPaused(mc, player)) {
			return;
		}
		if (crystal.position().distanceToSqr(CrystalPlanner.crystalCenter(base)) > 0.01 || !player.isWithinEntityInteractionRange(crystal, 0.0)) {
			return;
		}
		if (rotate.get() && !Rotations.serverFacing(crystal.getBoundingBox(), player.entityInteractionRange())) {
			return;
		}
		// Koyarken hedefe göre seçildi; kendi hasarı yine de bu anki canla denetlenir
		float self = CrystalDamage.damage(mc.level, player, crystal.position());
		if (self > maxSelfDamage.get() || (antiSuicide.get() && self >= player.getHealth() + player.getAbsorptionAmount())) {
			return;
		}
		breakCrystal(mc, player, crystal);
	}

	/** Ekran açıkken, ölüyken ya da eşya kullanılırken hiçbir şey yapılmaz. */
	private boolean isPaused(Minecraft mc, LocalPlayer player) {
		if (!player.isAlive() || player.isSpectator() || mc.gameMode.isSpectator()) {
			return true;
		}
		// Sandık vb. açıkken tıklama paketleri o menünün işini bozar
		if (player.containerMenu != player.inventoryMenu || mc.gui.screen() != null) {
			return true;
		}
		return pauseOnUse.get() && player.isUsingItem();
	}

	private void breakCrystal(Minecraft mc, LocalPlayer player, EndCrystal crystal) {
		mc.gameMode.attack(player, crystal);
		Swing.attack(player);
		lastHitId = crystal.getId();
		lastHitTick = ticks;
		brokenTotal++;
		breakCooldown = breakDelay.get();
	}

	/** Kristal tabanın herhangi bir yüzüne tıklanarak konur; tıklama bakışın değdiği gerçek yüz ve noktadır. */
	private void placeCrystal(Minecraft mc, LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
		ItemStack held = player.getItemInHand(hand);
		InteractionResult result = mc.gameMode.useItemOn(player, hand, hit);
		if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
			player.swing(hand, held.getInteractAnimation(), false);
		}
		if (result.consumesAction()) {
			lastPlaced = hit.getBlockPos();
			lastPlacedTick = ticks;
			placedTotal++;
		}
		placeCooldown = placeDelay.get();
	}

	private CrystalInventory.Options inventoryOptions() {
		return new CrystalInventory.Options(autoSwitch.get(), fromInventory.get(), refillSlot.get() - 1, offhand.get());
	}

	private void countMaterials(Inventory inventory) {
		crystalCount = count(inventory, Items.END_CRYSTAL);
		obsidianCount = count(inventory, Items.OBSIDIAN);
	}

	private static int count(Inventory inventory, Item item) {
		int total = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(item)) {
				total += stack.getCount();
			}
		}
		return total;
	}

	private void buildHud(Minecraft mc, LocalPlayer player, boolean noTarget) {
		hudLines.clear();
		if (!hud.get()) {
			return;
		}
		if (noTarget || shownTarget == null) {
			hudLines.add(new HudList.Line(Lang.t("Hedef yok"), COLOR_DIM));
		} else {
			Player target = shownTarget;
			hudLines.add(new HudList.Line(String.format("%s: %s  %.1f ❤  %.1f m", Lang.t("Hedef"), target.getName().getString(),
					target.getHealth() + target.getAbsorptionAmount(), Math.sqrt(player.distanceToSqr(target))), COLOR_TEXT));
		}
		hudLines.add(new HudList.Line(String.format("%s: %d   %s: %d", Lang.t("Kristal"), crystalCount, Lang.t("Obsidyen"), obsidianCount),
				crystalCount == 0 ? COLOR_WARN : COLOR_TEXT));
		if (crystalCount > 0 && !CrystalInventory.canReach(player, inventoryOptions())) {
			hudLines.add(new HudList.Line(Lang.t("Kristal hotbar'da ya da sol elde değil"), COLOR_WARN));
		}
		hudLines.add(new HudList.Line(String.format("%s: %d   %s: %d", Lang.t("Konan"), placedTotal, Lang.t("Kırılan"), brokenTotal), COLOR_DIM));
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
		Player target = shownTarget;
		if (target != null && target.isAlive()) {
			EspDraw.box(EspDraw.interpolatedBox(target, context.deltaTracker().getGameTimeDeltaPartialTick(false)), COLOR_TARGET, cameraPos);
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "autocrystal.list", Lang.t(TITLE),
					HUD_LEFT, graphics.guiHeight() / 2 + HUD_TOP_OFFSET, false);
		}
	}
}
