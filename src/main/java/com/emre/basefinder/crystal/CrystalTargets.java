package com.emre.basefinder.crystal;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Auto Crystal'ın hedef olarak düşünebileceği oyuncular, seçilen önceliğe göre sıralı. */
public final class CrystalTargets {
	/** ChoiceSetting sırasıyla aynı. */
	public static final int PRIORITY_CLOSEST = 0;
	public static final int PRIORITY_LOWEST_HEALTH = 1;
	public static final int PRIORITY_MOST_DAMAGE = 2;
	public static final String[] PRIORITY_NAMES = {"En yakın", "En düşük can", "En çok hasar"};

	private CrystalTargets() {
	}

	/**
	 * Menzildeki, hayatta, hasar alabilen ve takım arkadaşı olmayan oyuncular.
	 * "En çok hasar" önceliğinde yakınlığa göre sıralanır; asıl seçim yerleşim hesabında yapılır.
	 */
	public static List<Player> find(ClientLevel level, LocalPlayer self, double range, int priority, int limit) {
		double rangeSq = range * range;
		List<Player> found = new ArrayList<>();
		for (Player other : level.players()) {
			if (other == self || !other.isAlive() || other.isSpectator() || other.isCreative() || other.isInvulnerable()) {
				continue;
			}
			if (self.isAlliedTo(other) || self.distanceToSqr(other) > rangeSq) {
				continue;
			}
			found.add(other);
		}
		Comparator<Player> order = priority == PRIORITY_LOWEST_HEALTH
				? Comparator.comparingDouble((Player p) -> p.getHealth() + p.getAbsorptionAmount()).thenComparingDouble(self::distanceToSqr)
				: Comparator.comparingDouble(self::distanceToSqr);
		found.sort(order);
		// "En çok hasar" birkaç adayı birlikte değerlendirir; diğerlerinde ilk sıradaki tek hedeftir
		int keep = priority == PRIORITY_MOST_DAMAGE ? limit : 1;
		return found.size() > keep ? new ArrayList<>(found.subList(0, keep)) : found;
	}
}
