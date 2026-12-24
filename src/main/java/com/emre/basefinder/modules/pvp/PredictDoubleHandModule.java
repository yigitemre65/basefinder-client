package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.DecimalSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Threats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Items;

/**
 * "Çift el" totemi: sol eldeki totem patlarsa bir sonraki darbeye karşı ana elde de totem olsun diye, ölümcül bir
 * tehdit görünce hotbar'daki totemi eline alır. Tehditler: yakındaki kristalin ya da dolu doğma çapasının tahmini
 * patlama hasarı canını aşıyor, topuzla dalan bir oyuncu var ya da canın çok düşük. Tehdit geçince (ve bekleme süresi
 * dolunca) eski slota döner.
 */
public class PredictDoubleHandModule extends Module {
	private final BooleanSetting crystals = addSetting(new BooleanSetting("crystals", "Kristaller", true));
	private final BooleanSetting anchors = addSetting(new BooleanSetting("anchors", "Doğma çapaları", true));
	private final BooleanSetting mace = addSetting(new BooleanSetting("mace", "Topuzla dalış", true));
	private final DecimalSetting lowHealth = addSetting(new DecimalSetting("health", "Bu canın altında hep (kalp, 0 = kapalı)", 2.0, 0.0, 10.0, 0.5, 1));
	private final DecimalSetting eagerness = addSetting(new DecimalSetting("eager", "Hassasiyet (hasar çarpanı)", 1.0, 0.5, 3.0, 0.1, 1));
	private final IntSetting holdMs = addSetting(new IntSetting("hold", "Tehdit geçince bekleme (ms)", 300, 0, 2000, 50));

	private static PredictDoubleHandModule instance;

	private int previousSlot = -1;
	private long releaseAt;

	public PredictDoubleHandModule() {
		super("predictdoublehand", "Predict Double Hand", "Ölümcül bir tehdit görünce ana eline de totem alır (çift el)",
				Category.COMBAT, NO_KEY);
		instance = this;
	}

	/** Tehdit yüzünden ele totem alınmış durumda mı? (Oto Kristal bu sırada ana eli kristale çevirmez.) */
	public static boolean isHolding() {
		return instance != null && instance.isEnabled() && instance.previousSlot != -1;
	}

	@Override
	protected void onDisable() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (previousSlot != -1 && player != null) {
			player.getInventory().setSelectedSlot(previousSlot);
		}
		previousSlot = -1;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || player.isSpectator() || player.getAbilities().instabuild) {
			return;
		}
		long now = System.currentTimeMillis();
		if (threatened(player)) {
			releaseAt = now + holdMs.get();
			if (player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)) {
				return;
			}
			int slot = Inventories.hotbarIndexOf(stack -> stack.is(Items.TOTEM_OF_UNDYING));
			if (slot >= 0) {
				if (previousSlot == -1) {
					previousSlot = player.getInventory().getSelectedSlot();
				}
				player.getInventory().setSelectedSlot(slot);
			}
		} else if (previousSlot != -1 && now >= releaseAt) {
			player.getInventory().setSelectedSlot(previousSlot);
			previousSlot = -1;
		}
	}

	private boolean threatened(LocalPlayer player) {
		if (lowHealth.getDouble() > 0 && player.getHealth() <= lowHealth.getFloat() * 2.0F) {
			return true;
		}
		if (mace.get() && Threats.maceDive(8.0)) {
			return true;
		}
		if (crystals.get() || anchors.get()) {
			float damage = Threats.worstExplosion(8.0, crystals.get(), anchors.get()) * eagerness.getFloat();
			return Threats.lethal(damage);
		}
		return false;
	}
}
