package com.emre.basefinder.enchant;

import com.emre.basefinder.config.WorldFiles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Oto Büyü'nün masa dışında kullandığı yerler: büyü masası, öğütme taşı ve XP farmının kesim noktası (oyuncunun
 * durduğu yer ve farmda vurmak için baktığı yön). Dünya ve boyut başına config/basefinder/enchant/ altında düz metin
 * olarak saklanır; masa, açıldığı her seferde kendiliğinden güncellenir.
 *
 * Satır biçimi: "table x y z", "grindstone x y z", "farm yaw pitch x y z".
 */
public final class EnchantStations {
	private static final String FOLDER = "enchant";
	private static final String TABLE = "table";
	private static final String GRINDSTONE = "grindstone";
	private static final String FARM = "farm";
	/** Oyuncunun blok erişim mesafesi (4.5) kadar: daha uzaktaki blok zaten açılamaz. */
	private static final int SEARCH_RADIUS = 5;

	/** Farmda durulan yer ve bakılan yön. */
	public record FarmSpot(float yaw, float pitch, Vec3 position) {
	}

	private @Nullable Path loadedFrom;
	private @Nullable BlockPos table;
	private @Nullable BlockPos grindstone;
	private @Nullable FarmSpot farm;

	public @Nullable BlockPos table(Minecraft mc) {
		ensureLoaded(mc);
		return table;
	}

	public @Nullable BlockPos grindstone(Minecraft mc) {
		ensureLoaded(mc);
		return grindstone;
	}

	public @Nullable FarmSpot farm(Minecraft mc) {
		ensureLoaded(mc);
		return farm;
	}

	public void setTable(Minecraft mc, BlockPos pos) {
		ensureLoaded(mc);
		if (!pos.equals(table)) {
			table = pos.immutable();
			save();
		}
	}

	public void setGrindstone(Minecraft mc, BlockPos pos) {
		ensureLoaded(mc);
		grindstone = pos.immutable();
		save();
	}

	public void setFarm(Minecraft mc, FarmSpot spot) {
		ensureLoaded(mc);
		farm = spot;
		save();
	}

	/**
	 * Oyuncunun erişebileceği yakınlıkta bu bloğun en yakın örneği; yoksa null. Oyuncu bloğa bakmıyorken (ör. masa
	 * başka bir yolla açıldıysa) yer bulmak için.
	 */
	public static @Nullable BlockPos findNearby(Minecraft mc, Block block) {
		if (mc.player == null || mc.level == null) {
			return null;
		}
		Vec3 eye = mc.player.getEyePosition();
		BlockPos origin = mc.player.blockPosition();
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-SEARCH_RADIUS, -SEARCH_RADIUS, -SEARCH_RADIUS),
				origin.offset(SEARCH_RADIUS, SEARCH_RADIUS, SEARCH_RADIUS))) {
			if (mc.level.getBlockState(pos).is(block)) {
				double distance = Vec3.atCenterOf(pos).distanceToSqr(eye);
				if (distance < bestDistance) {
					bestDistance = distance;
					best = pos.immutable();
				}
			}
		}
		return best;
	}

	/** Başka dünyaya ya da boyuta geçilince o yerin kaydı okunur. */
	private void ensureLoaded(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		Path file = WorldFiles.resolve(FOLDER, mc, level);
		if (file.equals(loadedFrom)) {
			return;
		}
		loadedFrom = file;
		table = null;
		grindstone = null;
		farm = null;
		for (String line : WorldFiles.readLines(file)) {
			String[] parts = line.trim().split("\\s+");
			try {
				switch (parts[0]) {
					case TABLE -> table = parsePos(parts);
					case GRINDSTONE -> grindstone = parsePos(parts);
					case FARM -> farm = new FarmSpot(Float.parseFloat(parts[1]), Float.parseFloat(parts[2]),
							new Vec3(Double.parseDouble(parts[3]), Double.parseDouble(parts[4]), Double.parseDouble(parts[5])));
					default -> {
						// Bilinmeyen satır: elle yazılmış not olabilir, yok sayılır
					}
				}
			} catch (RuntimeException ignored) {
				// Bozuk satır: o yer kayıtsız sayılır
			}
		}
	}

	private static BlockPos parsePos(String[] parts) {
		return new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
	}

	private void save() {
		if (loadedFrom == null) {
			return;
		}
		List<String> lines = new ArrayList<>();
		if (table != null) {
			lines.add(TABLE + " " + table.getX() + " " + table.getY() + " " + table.getZ());
		}
		if (grindstone != null) {
			lines.add(GRINDSTONE + " " + grindstone.getX() + " " + grindstone.getY() + " " + grindstone.getZ());
		}
		if (farm != null) {
			lines.add(String.format(Locale.ROOT, "%s %.2f %.2f %.3f %.3f %.3f", FARM, farm.yaw(), farm.pitch(),
					farm.position().x, farm.position().y, farm.position().z));
		}
		WorldFiles.writeLines(loadedFrom, lines);
	}
}
