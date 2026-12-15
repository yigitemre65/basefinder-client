package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.mixin.BossHealthOverlayAccessor;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/**
 * AFK raid (totem) farmı için: raid bitince bir sonrakini başlatmak üzere Kötü Kehanet Şişesi içer.
 *
 * İçme koşulu: oyuncuda Kötü Kehanet ya da Baskın Kehaneti etkisi yok ve ekranda süren bir raid çubuğu yok.
 * Şişe sol eldeyse oradan içilir (silah elde kalır); değilse hotbar'daki şişeye geçilir, içilince eski göze dönülür.
 * İçme, sağ tuşa basılı tutmakla aynı yoldan yapılır (süre aynen geçerlidir).
 */
public class AutoRaidModule extends Module {
	private static final String TITLE = "Oto Raid";
	private static final int COLOR_TOAST = 0xFFC4B5FD;
	private static final int TICKS_PER_SECOND = 20;
	/** Süren raid çubuğunun adı bu çeviri anahtarıyla başlar; zafer/yenilgi çubukları başka anahtar kullanır. */
	private static final String RAID_BAR_KEY = "event.minecraft.raid";
	/** İçtikten sonra etkinin sunucudan gelmesi bu kadar tick beklenir; yoksa aynı şişe ikinci kez içilir. */
	private static final int EFFECT_WAIT_TICKS = 40;
	/** İçme bu kadar tick'te bitmediyse (ör. sunucu geri aldı) bırakılır. */
	private static final int MAX_DRINK_TICKS = 100;
	private static final int NO_SLOT = -1;

	private final IntSetting delay = addSetting(new IntSetting("delay", "Raid bitince bekleme (sn)", 2, 0, 60, 1));
	private final BooleanSetting useHotbar = addSetting(new BooleanSetting("usehotbar", "Sol elde yoksa hotbar'daki şişeyi kullan", true));
	private final BooleanSetting notify = addSetting(new BooleanSetting("notify", "Her içişte haber ver", false));

	/** Şu an şişe içiliyor mu? Oyun, sağ tuş basılı değilken kullanımı her tick bırakır; içerken o adım atlanır (bkz. MinecraftMixin). */
	private static boolean drinking;

	private int drinkTicks;
	private int waitTicks;
	private int calmTicks;
	private int restoreSlot = NO_SLOT;
	private int drunk;

	public AutoRaidModule() {
		super("autoraid", TITLE, "Raid bitince yeni raid için Kötü Kehanet Şişesi içer (sol el ya da hotbar)",
				Category.MISC, InputConstants.UNKNOWN.getValue());
	}

	public static boolean isDrinking() {
		return drinking;
	}

	/** Oyuna girer girmez kendi kendine şişe içmesin: her oturumda elle açılır. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		waitTicks = 0;
		calmTicks = 0;
		drunk = 0;
	}

	@Override
	protected void onDisable() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			stopDrinking(player);
		}
		drinking = false;
		restoreSlot = NO_SLOT;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null) {
			drinking = false;
			return;
		}
		if (drinking) {
			if (!player.isUsingItem() || ++drinkTicks > MAX_DRINK_TICKS) {
				stopDrinking(player);
				waitTicks = EFFECT_WAIT_TICKS;
			}
			return;
		}
		if (waitTicks > 0) {
			waitTicks--;
			return;
		}
		if (player.hasEffect(MobEffects.BAD_OMEN) || player.hasEffect(MobEffects.RAID_OMEN) || isRaidRunning(mc)) {
			calmTicks = 0;
			return;
		}
		if (calmTicks++ < delay.get() * TICKS_PER_SECOND || player.isUsingItem() || mc.gameMode.isSpectator()) {
			return;
		}

		InteractionHand hand = InteractionHand.OFF_HAND;
		if (!player.getOffhandItem().is(Items.OMINOUS_BOTTLE)) {
			int slot = useHotbar.get() ? findInHotbar(player.getInventory()) : NO_SLOT;
			if (slot == NO_SLOT) {
				Toasts.show(TITLE, Lang.t("Durdu: Kötü Kehanet Şişesi kalmadı (") + drunk + Lang.t(" içildi)"), COLOR_TOAST);
				setEnabled(false);
				return;
			}
			hand = InteractionHand.MAIN_HAND;
			restoreSlot = player.getInventory().getSelectedSlot();
			player.getInventory().setSelectedSlot(slot);
		}
		mc.gameMode.useItem(player, hand);
		if (!player.isUsingItem()) {
			// İçme başlamadı (ör. eşya bekleme süresinde): eski göze dön, biraz sonra yeniden dene
			stopDrinking(player);
			waitTicks = EFFECT_WAIT_TICKS;
			return;
		}
		drinking = true;
		drinkTicks = 0;
		drunk++;
		if (notify.get()) {
			Toasts.show(TITLE, Lang.f("%d. şişe içiliyor", drunk), COLOR_TOAST);
		}
	}

	/** İçmeyi bitirir (yarıda kaldıysa bırakır) ve hotbar'da şişeye geçildiyse eski göze döner. */
	private void stopDrinking(LocalPlayer player) {
		Minecraft mc = Minecraft.getInstance();
		if (drinking && player.isUsingItem() && mc.gameMode != null) {
			mc.gameMode.releaseUsingItem(player);
		}
		drinking = false;
		if (restoreSlot != NO_SLOT) {
			player.getInventory().setSelectedSlot(restoreSlot);
			restoreSlot = NO_SLOT;
		}
	}

	private static int findInHotbar(Inventory inventory) {
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (inventory.getItem(slot).is(Items.OMINOUS_BOTTLE)) {
				return slot;
			}
		}
		return NO_SLOT;
	}

	/** Ekranda süren (bitmemiş) bir raid çubuğu var mı? */
	public static boolean isRaidRunning(Minecraft mc) {
		for (BossEvent event : ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).basefinder$events().values()) {
			if (event.getName().getContents() instanceof TranslatableContents name && name.getKey().equals(RAID_BAR_KEY)) {
				return true;
			}
		}
		return false;
	}
}
