package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Friends;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.Swing;
import com.emre.basefinder.util.TargetFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Comparator;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Kalkanla savunan oyuncunun kalkanını kırar: hotbar'daki baltaya geçip vurur (balta kalkanı 5 saniye devre dışı
 * bırakır), sonra eski slota döner. İstenirse ardından aynı hedefe hemen bir vuruş daha yapar.
 */
public class AutoShieldBreakerModule extends Module {
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil (blok)", 3, 1, 6, 1));
	private final IntSetting chance = addSetting(new IntSetting("chance", "Deneme şansı (%)", 100, 1, 100, 1));
	private final BooleanSetting crosshairOnly = addSetting(new BooleanSetting("crosshair", "Yalnızca nişangahtaki oyuncu", false));
	private final BooleanSetting doubleHit = addSetting(new BooleanSetting("double", "Kırınca bir kez daha vur", true));
	private final IntSetting cooldownMs = addSetting(new IntSetting("cooldown", "Kırmalar arası en az (ms)", 400, 0, 2000, 50));

	private long nextAt;
	private int swapBackSlot = -1;
	private Player pending;

	public AutoShieldBreakerModule() {
		super("autoshieldbreaker", "Auto Shield Breaker", "Kalkan tutan oyuncunun kalkanını baltaya geçerek kırar", Category.COMBAT, NO_KEY);
	}

	/** Hareket paketinden hemen önce: vuruşun bakışı bu paketle gider, vuruş paketten hemen sonra. */
	@Override
	public void onPreMotion(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		if (swapBackSlot != -1) {
			// Bir önceki tick'te kırıldı: istenirse silahla bir kez daha vur, sonra eski slota dön
			player.getInventory().setSelectedSlot(swapBackSlot);
			if (doubleHit.get() && pending != null && pending.isAlive() && TargetFilter.distanceSq(pending) <= range.get() * range.get()) {
				mc.gameMode.attack(player, pending);
				Swing.attack(player);
			}
			swapBackSlot = -1;
			pending = null;
			return;
		}
		if (System.currentTimeMillis() < nextAt) {
			return;
		}
		Player target = mc.level.players().stream()
				.filter(p -> p != player && p.isAlive() && p.isBlocking() && TargetFilter.distanceSq(p) <= range.get() * range.get())
				.filter(p -> !crosshairOnly.get() || (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == p))
				.filter(p -> !Friends.protects(p))
				.min(Comparator.comparingDouble(TargetFilter::distanceSq))
				.orElse(null);
		if (target == null || ThreadLocalRandom.current().nextInt(100) >= chance.get()) {
			return;
		}
		int axe = Inventories.hotbarIndexOf(stack -> stack.is(ItemTags.AXES));
		if (axe < 0) {
			return;
		}
		int previous = player.getInventory().getSelectedSlot();
		boolean queued = Rotations.faceThen(target.getBoundingBox().getCenter(), () -> {
			player.getInventory().setSelectedSlot(axe);
			mc.gameMode.attack(player, target);
			Swing.attack(player);
		});
		if (!queued) {
			return;
		}
		swapBackSlot = previous;
		pending = target;
		nextAt = System.currentTimeMillis() + cooldownMs.get();
	}
}
