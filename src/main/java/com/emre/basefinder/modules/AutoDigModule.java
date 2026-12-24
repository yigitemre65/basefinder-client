package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Durduğun yerden hedef Y seviyesine kadar dümdüz aşağı kazar. Her bloktan önce etrafına bakar ve tehlike görürse
 * kazmayı bırakıp nedenini yazar: bloğun yanında ya da altında sıvı (lav, su), altında derin boşluk (mağara)
 * ya da kırılmaz blok (bedrock). Hasar alınca da durur.
 *
 * Kazma, oyuncunun sol tuşa basılı tutmasıyla aynı yoldan yapılır (blok kırma süresi ve alet hızı aynen geçerlidir).
 */
public class AutoDigModule extends Module {
	private static final String TITLE = "Oto Kazı";
	private static final int COLOR_TOAST = 0xFF5EEAD4;
	/** Kırılan bloğun altında en fazla bu kadar blokluk boşluğa razı olunur; daha derini düşme hasarı demektir. */
	private static final int MAX_SAFE_DROP = 2;
	/** Ayak tabanının bu kadar altındaki blok katmanı kazılır. */
	private static final double FLOOR_PROBE = 0.5;
	/** Oyuncunun kutusunun kenarına değen komşu bloklar "üstünde durulan" sayılmasın. */
	private static final double FOOTPRINT_INSET = 0.05;
	private static final float LOOK_DOWN = 90.0F;

	private final IntSetting targetY = addSetting(new IntSetting("targety", "Hedef Y", -40, -60, 300, 1));
	private final BooleanSetting pickTool = addSetting(new BooleanSetting("picktool", "Hotbar'dan en hızlı aleti seç", true));
	private final BooleanSetting lookDown = addSetting(new BooleanSetting("lookdown", "Kazarken aşağı bak", true));
	private final BooleanSetting stopOnDamage = addSetting(new BooleanSetting("stopondamage", "Hasar alınca dur", true));

	/** Bu tick blok kırılıyor mu? Oyun, sol tuş basılı değilken kırmayı her tick iptal eder; kazarken o iptal atlanır (bkz. MinecraftMixin). */
	private static boolean digging;

	private float lastHealth;

	public AutoDigModule() {
		super("autodig", "Oto Kazı", "Hedef Y'ye kadar aşağı kazar; lav, su, mağara ya da bedrock görünce durur",
				Category.MISC, InputConstants.UNKNOWN.getValue());
	}

	public static boolean isDigging() {
		return digging;
	}

	/** Oyuna girer girmez kendi kendine kazmasın: her seferinde elle açılır. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		LocalPlayer player = Minecraft.getInstance().player;
		lastHealth = player == null ? 0.0F : player.getHealth();
	}

	@Override
	protected void onDisable() {
		digging = false;
		Minecraft mc = Minecraft.getInstance();
		if (mc.gameMode != null) {
			mc.gameMode.stopDestroyBlock();
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		digging = false;
		if (player == null || level == null || mc.gameMode == null) {
			return;
		}
		boolean damaged = player.getHealth() < lastHealth;
		lastHealth = player.getHealth();
		if (damaged && stopOnDamage.get()) {
			finish(player, Lang.t("hasar aldın"));
			return;
		}
		if (player.getBlockY() <= targetY.get()) {
			finish(player, Lang.t("hedef Y'ye ulaşıldı (") + player.getBlockY() + ")");
			return;
		}
		// Bir ekran açıkken ya da düşerken kazılmaz; yere basınca devam edilir
		if (mc.gui.screen() != null || !player.onGround()) {
			mc.gameMode.stopDestroyBlock();
			return;
		}

		BlockPos target = blockUnderFeet(level, player);
		if (target == null) {
			return;
		}
		String danger = danger(level, target);
		if (danger != null) {
			finish(player, danger);
			return;
		}

		BlockState state = level.getBlockState(target);
		if (pickTool.get()) {
			selectFastestTool(player.getInventory(), state);
		}
		if (lookDown.get()) {
			player.setXRot(LOOK_DOWN);
		}
		digging = true;
		// Sol tuşa basılı tutmanın yaptığıyla aynı: kırmayı sürdür, kolu salla, sunucuya vuruşu bildir
		if (mc.gameMode.continueDestroyBlock(target, Direction.UP)) {
			player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
			player.connection.send(ServerboundPunchPacket.INSTANCE);
		}
	}

	/** Oyuncunun üstünde durduğu bloklardan biri (kutusu birden fazla bloğa taşıyorsa sırayla hepsi kazılır); yoksa null. */
	private static @Nullable BlockPos blockUnderFeet(ClientLevel level, LocalPlayer player) {
		AABB box = player.getBoundingBox();
		int y = Mth.floor(box.minY - FLOOR_PROBE);
		for (int x = Mth.floor(box.minX + FOOTPRINT_INSET); x <= Mth.floor(box.maxX - FOOTPRINT_INSET); x++) {
			for (int z = Mth.floor(box.minZ + FOOTPRINT_INSET); z <= Mth.floor(box.maxZ - FOOTPRINT_INSET); z++) {
				BlockPos pos = new BlockPos(x, y, z);
				if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
					return pos;
				}
			}
		}
		return null;
	}

	/** Bu bloğu kırmak neden tehlikeli? Güvenliyse null. */
	private static @Nullable String danger(ClientLevel level, BlockPos pos) {
		if (level.getBlockState(pos).getDestroySpeed(level, pos) < 0.0F) {
			return Lang.t("kırılmaz blok (bedrock)");
		}
		// Yandaki sıvı, blok kırılınca açılan boşluğa akar
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (!level.getFluidState(pos.relative(side)).isEmpty()) {
				return Lang.t("bloğun yanında sıvı var");
			}
		}
		BlockPos cursor = pos.below();
		for (int drop = 0; drop <= MAX_SAFE_DROP; drop++) {
			if (!level.getFluidState(cursor).isEmpty()) {
				return Lang.t("altında sıvı var");
			}
			if (!level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) {
				return null;
			}
			cursor = cursor.below();
		}
		return Lang.t("altında boşluk var (mağara)");
	}

	/** Hotbar'da bu bloğu elindekinden daha hızlı kıran bir eşya varsa ona geçer. */
	public static void selectFastestTool(Inventory inventory, BlockState state) {
		int best = inventory.getSelectedSlot();
		float bestSpeed = inventory.getItem(best).getDestroySpeed(state);
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			float speed = inventory.getItem(slot).getDestroySpeed(state);
			if (speed > bestSpeed) {
				best = slot;
				bestSpeed = speed;
			}
		}
		if (best != inventory.getSelectedSlot()) {
			inventory.setSelectedSlot(best);
		}
	}

	private void finish(LocalPlayer player, String reason) {
		Toasts.show(TITLE, Lang.t("Durdu: ") + reason, COLOR_TOAST);
		setEnabled(false);
	}
}
