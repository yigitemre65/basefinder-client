package com.emre.basefinder.signal;

import com.emre.basefinder.i18n.Lang;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * Varlık sinyali: anti-xray blokları gizlese de sunucu yakındaki varlıkları (köylü, eşya çerçevesi, zırh askılığı,
 * hayvan, vagon...) istemciye göndermek zorunda. Y sınırının altında bunların hiçbiri kendiliğinden oluşmaz; orada
 * görülen her biri oyuncu yapımı bir yerin işaretidir. Bu sınıf varlıkları türlerine ayırır, yakın olanları kümeler
 * ve kümeyi türlerin ağırlığıyla puanlar.
 *
 * Doğal olarak yer altında bulunanlar sayılmaz: madenlerdeki sandıklı vagonlar, yemyeşil mağaralardaki aksolotlar,
 * End şehirlerindeki shulker'lar.
 */
public final class EntitySignals {
	/** Kümeleme: aralarında bu kadar (blok) mesafe olan varlıklar aynı yerin parçası sayılır. */
	public static final double LINK_DISTANCE = 12.0;

	public enum Kind {
		NAMED("isimli canlı", 4),
		ARMOR_STAND("zırh askılığı", 3),
		VILLAGER("köylü", 2),
		DECORATION("çerçeve / tablo", 2),
		GOLEM("golem", 2),
		MINECART("vagon", 2),
		ANIMAL("hayvan", 1);

		private final String label;
		private final int weight;

		Kind(String label, int weight) {
			this.label = label;
			this.weight = weight;
		}

		public String label() {
			return Lang.t(label);
		}

		String count(int count) {
			return count + " " + Lang.form(count, label);
		}

		public int weight() {
			return weight;
		}
	}

	/** Görülen tek bir varlık. */
	public record Found(Kind kind, AABB box) {
	}

	/**
	 * Yakın varlıklardan oluşan bir küme.
	 *
	 * @param counts türe göre sayılar ({@link Kind#ordinal()} sırasıyla)
	 * @param score  türlerin ağırlıklarının toplamı
	 */
	public record Signal(AABB bounds, int[] counts, int score) {
		public int count(Kind kind) {
			return counts[kind.ordinal()];
		}

		/** "2 köylü, 1 zırh askılığı": ağırlığı yüksek türler önce. */
		public String summary() {
			StringJoiner joiner = new StringJoiner(", ");
			for (Kind kind : Kind.values()) {
				if (counts[kind.ordinal()] > 0) {
					joiner.add(kind.count(counts[kind.ordinal()]));
				}
			}
			return joiner.toString();
		}
	}

	private EntitySignals() {
	}

	/** Varlığın türü; base işareti sayılmıyorsa null. Alt sınıflar üst sınıflardan önce denenir. */
	public static @Nullable Kind classify(Entity entity) {
		if (entity instanceof Player) {
			return null;
		}
		if (entity instanceof ArmorStand) {
			return Kind.ARMOR_STAND;
		}
		if (entity instanceof ItemFrame || entity instanceof Painting || entity instanceof LeashFenceKnotEntity) {
			return Kind.DECORATION;
		}
		if (entity instanceof MinecartChest) {
			// Madenlerde kendiliğinden oluşur
			return null;
		}
		if (entity instanceof AbstractMinecart) {
			return Kind.MINECART;
		}
		if (!(entity instanceof Mob)) {
			return null;
		}
		// İsim etiketi yalnızca oyuncudan gelir; türü ne olursa olsun en güçlü işaret
		if (entity.hasCustomName()) {
			return Kind.NAMED;
		}
		if (entity instanceof AbstractVillager) {
			return Kind.VILLAGER;
		}
		if (entity instanceof Shulker) {
			return null;
		}
		if (entity instanceof AbstractGolem) {
			return Kind.GOLEM;
		}
		if (entity instanceof Axolotl) {
			return null;
		}
		if (entity instanceof Animal) {
			return Kind.ANIMAL;
		}
		return null;
	}

	/** Varlıkları kümeler; puanı {@code minScore} altında kalan kümeler atılır. */
	public static List<Signal> cluster(List<Found> found, int minScore) {
		List<Vec3> centers = new ArrayList<>(found.size());
		for (Found entry : found) {
			centers.add(entry.box().getCenter());
		}
		int[] ids = PointClusters.group(centers, LINK_DISTANCE);
		int groups = PointClusters.groupCount(ids);
		AABB[] bounds = new AABB[groups];
		int[][] counts = new int[groups][Kind.values().length];
		int[] scores = new int[groups];
		for (int i = 0; i < found.size(); i++) {
			Found entry = found.get(i);
			int id = ids[i];
			bounds[id] = bounds[id] == null ? entry.box() : bounds[id].minmax(entry.box());
			counts[id][entry.kind().ordinal()]++;
			scores[id] += entry.kind().weight();
		}
		List<Signal> signals = new ArrayList<>();
		for (int id = 0; id < groups; id++) {
			if (scores[id] >= minScore) {
				signals.add(new Signal(bounds[id], counts[id], scores[id]));
			}
		}
		return signals;
	}
}
