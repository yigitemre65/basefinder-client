package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Swing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tuşa basınca bir kez çalışan eşya makrosu: sırayla her adımın eşyasına geçer, gerekirse belli bir açıya bakarak
 * (sunucuya bildirilen bakış; kamera dönmez) kullanır, aralarda bekler, sonunda eski slota döner ve kapanır.
 * Eşya hotbar'da yoksa haber verip durur.
 */
abstract class ItemMacroModule extends Module {
	/** Bir adım: hangi eşya, hangi eğimle (null = baktığın yön) atılır, zıplanır mı, sonra ne kadar beklenir. */
	protected record Step(Item item, @Nullable Float pitch, boolean jump, int waitMs) {
	}

	private final IntSetting randomMin = addSetting(new IntSetting("randmin", "Rastgele bekleme en az (ms)", 0, 0, 300, 10));
	private final IntSetting randomMax = addSetting(new IntSetting("randmax", "Rastgele bekleme en çok (ms)", 50, 0, 300, 10));
	private final BooleanSetting swapBack = addSetting(new BooleanSetting("swapback", "Sonra eski slota dön", true));

	private int index;
	private long nextAt;
	private int oldSlot;

	protected ItemMacroModule(String id, String name, String description) {
		super(id, name, description, Category.COMBAT, NO_KEY);
	}

	/** Bu tetiklemede çalışacak adımlar (ayarlara göre her açılışta yeniden kurulur). */
	protected abstract List<Step> steps();

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	protected void onEnable() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			setEnabled(false);
			return;
		}
		index = 0;
		nextAt = 0;
		oldSlot = player.getInventory().getSelectedSlot();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || System.currentTimeMillis() < nextAt) {
			return;
		}
		List<Step> steps = steps();
		if (index >= steps.size()) {
			if (swapBack.get()) {
				player.getInventory().setSelectedSlot(oldSlot);
			}
			setEnabled(false);
			return;
		}
		Step step = steps.get(index++);
		int slot = Inventories.hotbarIndexOf(stack -> stack.is(step.item));
		if (slot < 0) {
			player.sendOverlayMessage(Component.literal(Lang.t("§cHotbar'da gerekli eşya yok: ") + step.item.getDefaultInstance().getHoverName().getString()));
			index = steps.size();
			return;
		}
		player.getInventory().setSelectedSlot(slot);
		if (step.jump && player.onGround()) {
			player.jumpFromGround();
		}
		// Eşya kullanma paketi bakışı kendi içinde taşır (sunucu kullanmadan önce oyuncuyu o bakışa çevirir): ayrı bakış
		// paketi gerekmez. Bakış yalnızca paket hazırlanırken değiştirilir, kamera yerinde kalır.
		float realPitch = player.getXRot();
		if (step.pitch != null) {
			player.setXRot(step.pitch);
		}
		boolean used = mc.gameMode.useItem(player, InteractionHand.MAIN_HAND).consumesAction();
		player.setXRot(realPitch);
		if (used) {
			Swing.interact(player, InteractionHand.MAIN_HAND);
		}
		int min = Math.min(randomMin.get(), randomMax.get());
		int max = Math.max(randomMin.get(), randomMax.get());
		nextAt = System.currentTimeMillis() + step.waitMs + (max > 0 ? ThreadLocalRandom.current().nextInt(min, max + 1) : 0);
	}
}
