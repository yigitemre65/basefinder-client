package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.DecimalSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Friends;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.Swing;
import com.emre.basefinder.util.TargetFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.Comparator;

/**
 * Topuz dalışı: yeterince yüksekten düşerken altında bir oyuncu varsa hotbar'daki topuza geçer (kısa düşüşte Delme,
 * uzun düşüşte Yoğunluk büyülüsünü seçer) ve istenirse menzile girince vurur. Hedef kalkan tutuyorsa önce baltayla
 * vurup kalkanı devre dışı bırakır. Yere inince eski slota döner.
 */
public class AutoMaceModule extends Module {
	private final DecimalSetting minFall = addSetting(new DecimalSetting("minfall", "Topuza geçme düşüşü (blok)", 2.0, 1.5, 20.0, 0.5, 1));
	private final IntSetting range = addSetting(new IntSetting("range", "Hedef yatay uzaklığı (blok)", 4, 1, 8, 1));
	private final BooleanSetting autoHit = addSetting(new BooleanSetting("autohit", "Menzile girince vur", true));
	private final BooleanSetting axeStun = addSetting(new BooleanSetting("stun", "Kalkan tutana önce balta", true));
	private final DecimalSetting breachBelow = addSetting(new DecimalSetting("breach", "Bu düşüşün altında Delme topuzu (blok)", 5.0, 0.0, 20.0, 0.5, 1));
	private final BooleanSetting swapBack = addSetting(new BooleanSetting("swapback", "Yere inince eski slota dön", true));

	private int oldSlot = -1;

	public AutoMaceModule() {
		super("automace", "Auto Mace", "Yüksekten düşerken altındaki oyuncuya topuzla vurur", Category.COMBAT, NO_KEY);
	}

	/** Hareket paketinden hemen önce: vuruşun bakışı bu paketle gider, vuruş paketten hemen sonra (yere inmeden, aynı tick). */
	@Override
	public void onPreMotion(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		if (player.onGround() || player.isInWater()) {
			if (oldSlot != -1 && swapBack.get()) {
				player.getInventory().setSelectedSlot(oldSlot);
			}
			oldSlot = -1;
			return;
		}
		if (player.fallDistance < minFall.getDouble()) {
			return;
		}
		Player target = mc.level.players().stream()
				.filter(p -> p != player && p.isAlive() && !p.isSpectator() && !Friends.protects(p) && p.getY() < player.getY())
				.filter(p -> horizontalDistanceSq(player, p) <= range.get() * range.get())
				.min(Comparator.comparingDouble(TargetFilter::distanceSq))
				.orElse(null);
		if (target == null) {
			return;
		}
		if (oldSlot == -1) {
			oldSlot = player.getInventory().getSelectedSlot();
		}
		boolean inReach = TargetFilter.distanceSq(target) <= player.entityInteractionRange() * player.entityInteractionRange();
		if (axeStun.get() && target.isBlocking() && inReach) {
			int axe = Inventories.hotbarIndexOf(stack -> stack.is(ItemTags.AXES));
			if (axe >= 0) {
				player.getInventory().setSelectedSlot(axe);
				hit(mc, player, target);
				return;
			}
		}
		int mace = pickMace(player.fallDistance < breachBelow.getDouble());
		if (mace < 0) {
			return;
		}
		player.getInventory().setSelectedSlot(mace);
		if (autoHit.get() && inReach && player.getAttackStrengthScale(0.0F) >= 0.9F) {
			hit(mc, player, target);
		}
	}

	private static void hit(Minecraft mc, LocalPlayer player, Player target) {
		Rotations.faceThen(target.getBoundingBox().getCenter(), () -> {
			if (target.isAlive()) {
				mc.gameMode.attack(player, target);
				Swing.attack(player);
			}
		});
	}

	/** Hotbar'daki topuz: tercihe göre Delme ya da Yoğunluk büyülüsü, yoksa herhangi biri. */
	private static int pickMace(boolean preferBreach) {
		int fallback = -1;
		for (int i = 0; i < 9; i++) {
			ItemStack stack = Minecraft.getInstance().player.getInventory().getItem(i);
			if (!stack.is(Items.MACE)) {
				continue;
			}
			boolean breach = hasEnchantment(stack, Enchantments.BREACH);
			boolean density = hasEnchantment(stack, Enchantments.DENSITY);
			if ((preferBreach && breach) || (!preferBreach && density)) {
				return i;
			}
			if (fallback == -1) {
				fallback = i;
			}
		}
		return fallback;
	}

	/** Büyü eşyanın kendi bileşeninden okunur: kayıt defteri (yüklü dünya) gerekmez, boş yığında liste de boştur. */
	private static boolean hasEnchantment(ItemStack stack, ResourceKey<Enchantment> enchantment) {
		return stack.getEnchantments().entrySet().stream()
				.anyMatch(entry -> entry.getKey().is(enchantment) && entry.getIntValue() > 0);
	}

	private static double horizontalDistanceSq(Player a, Player b) {
		double dx = a.getX() - b.getX();
		double dz = a.getZ() - b.getZ();
		return dx * dx + dz * dz;
	}
}
