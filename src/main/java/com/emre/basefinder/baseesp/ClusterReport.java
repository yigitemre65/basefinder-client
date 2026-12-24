package com.emre.basefinder.baseesp;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.scan.Site;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * Bir depolama kümesinin bilgi kartı için içeriği: puanın dökümü, kısa özet ve kümenin durumu.
 *
 * Durum yalnızca client'ın görebildiği kanıta dayanır. Sandıkların içi istemciye gelmez (açılmadıkça); bu yüzden
 * "dolu / yağmalanmış" denemez. Görülebilen canlılık izleri: yanan fırın (birisi az önce yakıt koydu) ve kümenin
 * yakınında duran bir oyuncu. Bunlardan biri varsa küme "Aktif", hiçbiri yoksa "Belirsiz" sayılır: iz olmaması
 * terk edildiğini kanıtlamaz.
 */
public final class ClusterReport {
	/** Kümenin bu kadar yakınındaki (blok) bir oyuncu, kümeyi kullanan kişi sayılır. */
	private static final double NEARBY_PLAYER_DISTANCE = 24.0;
	/** Redstone parçaları kümenin kutusunun bu kadar dışına kadar sayılır (makine sandıkların yanında durur). */
	private static final int REDSTONE_MARGIN = 3;
	/** Bundan büyük hacimli kümelerde redstone sayılmaz: tarama pahalılaşır, dev depoda bilgi değeri de düşüktür. */
	private static final long MAX_REDSTONE_VOLUME = 96L * 96L * 32L;

	public enum Condition {
		ACTIVE("Aktif", 0xFF4ADE80),
		UNCLEAR("Belirsiz", 0xFFB8B8C8);

		private final String label;
		private final int color;

		Condition(String label, int color) {
			this.label = label;
			this.color = color;
		}

		public String label() {
			return Lang.t(label);
		}

		public int color() {
			return color;
		}
	}

	/** @param evidence durumun gerekçesi; kartın alt satırında yazar */
	public record Assessment(Condition condition, String evidence) {
	}

	private ClusterReport() {
	}

	/**
	 * Kümenin çevresindeki redstone parçaları (toz, tekrarlayıcı, karşılaştırıcı, meşale, şalter, düğme, gözlemci,
	 * piston). Bunlar blok varlığı olmadığı için listeden okunamaz; kümenin kutusu blok blok gezilir. Küme
	 * değişmedikçe tekrar sayılmaz.
	 *
	 * @return parça sayısı; küme çok büyükse -1 (sayılmadı)
	 */
	public static int countRedstoneParts(Level level, AABB bounds) {
		int minX = Mth.floor(bounds.minX) - REDSTONE_MARGIN;
		int minY = Mth.floor(bounds.minY) - REDSTONE_MARGIN;
		int minZ = Mth.floor(bounds.minZ) - REDSTONE_MARGIN;
		int maxX = Mth.floor(bounds.maxX) + REDSTONE_MARGIN;
		int maxY = Mth.floor(bounds.maxY) + REDSTONE_MARGIN;
		int maxZ = Mth.floor(bounds.maxZ) + REDSTONE_MARGIN;
		if ((long) (maxX - minX) * (maxY - minY) * (maxZ - minZ) > MAX_REDSTONE_VOLUME) {
			return -1;
		}
		int count = 0;
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int y = minY; y < maxY; y++) {
			for (int z = minZ; z < maxZ; z++) {
				for (int x = minX; x < maxX; x++) {
					if (isRedstonePart(level.getBlockState(cursor.set(x, y, z)).getBlock())) {
						count++;
					}
				}
			}
		}
		return count;
	}

	private static boolean isRedstonePart(Block block) {
		return block instanceof RedstoneWireBlock || block instanceof DiodeBlock || block instanceof RedstoneTorchBlock
				|| block instanceof LeverBlock || block instanceof ButtonBlock || block instanceof ObserverBlock
				|| block instanceof PistonBaseBlock;
	}

	/** "22 redstone, 21 sandık, 6 huni, 1 makine": kartın kısa özeti (sıfırlar yazılmaz). */
	public static String summary(StorageClusters.Cluster cluster, int redstoneParts) {
		StringJoiner joiner = new StringJoiner(", ");
		if (redstoneParts > 0) {
			joiner.add(redstoneParts + " redstone");
		}
		joiner.add(Lang.count(cluster.containerCount(), " sandık"));
		if (cluster.hoppers() > 0) {
			joiner.add(Lang.count(cluster.hoppers(), " huni"));
		}
		if (cluster.machines() > 0) {
			joiner.add(Lang.count(cluster.machines(), " makine"));
		}
		return joiner.toString();
	}

	/** Kümenin toplam puanı: depolama puanı + redstone parçaları. */
	public static int score(StorageClusters.Cluster cluster, int redstoneParts) {
		return cluster.score() + StorageClusters.redstonePartPoints(Math.max(0, redstoneParts));
	}

	public static List<Site.Reason> reasons(StorageClusters.Cluster cluster, int redstoneParts) {
		List<Site.Reason> reasons = new ArrayList<>();
		reasons.add(new Site.Reason(Lang.count(cluster.containerCount(), " sandık / fıçı / shulker"), StorageClusters.containerPoints(cluster.containerCount())));
		if (redstoneParts > 0) {
			reasons.add(new Site.Reason(Lang.count(redstoneParts, " redstone parçası"), StorageClusters.redstonePartPoints(redstoneParts)));
		}
		if (cluster.hoppers() > 0) {
			reasons.add(new Site.Reason(Lang.count(cluster.hoppers(), " huni"), StorageClusters.hopperPoints(cluster.hoppers())));
		}
		if (cluster.machines() > 0) {
			reasons.add(new Site.Reason(Lang.count(cluster.machines(), " dağıtıcı / bırakıcı"), StorageClusters.machinePoints(cluster.machines())));
		}
		if (cluster.litFurnaces() > 0) {
			reasons.add(new Site.Reason(Lang.count(cluster.litFurnaces(), " yanan fırın"), StorageClusters.litFurnacePoints(cluster.litFurnaces())));
		}
		return reasons;
	}

	public static Assessment assess(StorageClusters.Cluster cluster, ClientLevel level, LocalPlayer self) {
		List<String> evidence = new ArrayList<>();
		if (cluster.litFurnaces() > 0) {
			evidence.add(Lang.count(cluster.litFurnaces(), " yanan fırın"));
		}
		double limit = NEARBY_PLAYER_DISTANCE * NEARBY_PLAYER_DISTANCE;
		for (AbstractClientPlayer other : level.players()) {
			if (other != self && !other.isSpectator() && cluster.bounds().distanceToSqr(other.position()) <= limit) {
				evidence.add(Lang.t("yakında ") + other.getGameProfile().name());
				break;
			}
		}
		if (evidence.isEmpty()) {
			return new Assessment(Condition.UNCLEAR, Lang.t("Durum için yeterli kanıt yok"));
		}
		return new Assessment(Condition.ACTIVE, String.join(", ", evidence));
	}
}
