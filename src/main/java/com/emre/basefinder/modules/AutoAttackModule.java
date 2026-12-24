package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.phys.EntityHitResult;

/**
 * AFK mob farmı (ör. totem/raid farmı) için: nişangahın önüne gelen moba, saldırı bekleme süresi dolunca vurur.
 *
 * Bilerek dar tutuldu: bakış yönünü değiştirmez, hedef aramaz, menzili uzatmaz; yalnızca oyuncunun o an sol tıklasa
 * vuracağı canlıya vurur. Oyunculara hiçbir ayarla vurmaz (hedef {@link Mob} olmak zorunda), evcilleştirilmiş
 * hayvanlara da dokunmaz.
 */
public class AutoAttackModule extends Module {
	private static final String TITLE = "Oto Vuruş";
	private static final int COLOR_TOAST = 0xFFFCA5A5;
	private static final float PERCENT = 100.0F;

	private final BooleanSetting hostileOnly = addSetting(new BooleanSetting("hostileonly", "Sadece düşman moblar", true));
	private final IntSetting cooldown = addSetting(new IntSetting("cooldown", "Saldırı dolumu (%)", 100, 10, 100, 10));
	private final IntSetting extraDelay = addSetting(new IntSetting("extradelay", "Vuruşlar arası ek bekleme (tick)", 0, 0, 200, 5));
	private final IntSetting minDurability = addSetting(new IntSetting("mindurability", "Silahta kalan dayanıklılık sınırı (0 = kapalı)", 10, 0, 200, 5));

	private int waitTicks;

	public AutoAttackModule() {
		super("autoattack", TITLE, "AFK farmda nişangahın önündeki moba bekleme süresi dolunca vurur; oyunculara vurmaz",
				Category.MISC, InputConstants.UNKNOWN.getValue());
	}

	/** Oyuna girer girmez kendi kendine vurmasın: her oturumda elle açılır. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		waitTicks = 0;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null) {
			return;
		}
		if (waitTicks > 0) {
			waitTicks--;
			return;
		}
		// Oyunun sol tık için aradığı koşullar (bkz. Minecraft.startAttack)
		if (mc.gameMode.isSpectator() || player.isHandsBusy() || player.isUsingItem()) {
			return;
		}
		ItemStack held = player.getMainHandItem();
		if (!held.isItemEnabled(mc.level.enabledFeatures()) || player.cannotAttackWithItem(held, 0)) {
			return;
		}
		if (player.getAttackStrengthScale(0.0F) * PERCENT < cooldown.get()) {
			return;
		}
		// mc.hitResult yerine taze ışın: pencere simge durumundayken kare çizilmez ve o alan eski hedefte kalır;
		// Freecam açıkken de kameradan değil oyuncunun gözünden bakılmalı
		if (!(player.raycastHitResult(1.0F, player) instanceof EntityHitResult hit) || !isTarget(hit.getEntity())) {
			return;
		}
		AttackRange range = held.get(DataComponents.ATTACK_RANGE);
		if (range != null && !range.isInRange(player, hit.getLocation())) {
			return;
		}
		if (isWornOut(held)) {
			Toasts.show(TITLE, Lang.t("Durdu: silah kırılmak üzere"), COLOR_TOAST);
			setEnabled(false);
			return;
		}

		mc.gameMode.attack(player, hit.getEntity());
		player.swing(InteractionHand.MAIN_HAND, held.getAttackAnimation(), false);
		player.connection.send(ServerboundPunchPacket.INSTANCE);
		waitTicks = extraDelay.get();
	}

	private boolean isTarget(Entity entity) {
		if (!(entity instanceof Mob mob) || !mob.isAlive()) {
			return false;
		}
		if (mob instanceof TamableAnimal pet && pet.isTame()) {
			return false;
		}
		return !hostileOnly.get() || mob instanceof Enemy;
	}

	private boolean isWornOut(ItemStack held) {
		int limit = minDurability.get();
		return limit > 0 && held.isDamageableItem() && held.getMaxDamage() - held.getDamageValue() <= limit;
	}
}
