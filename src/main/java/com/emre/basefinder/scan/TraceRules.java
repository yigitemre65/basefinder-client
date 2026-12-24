package com.emre.basefinder.scan;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * Oyuncu izi kuralları: bir ışık kaynağının ya da spawner'ın doğada mı oluştuğu, yoksa bir oyuncunun mu koyduğu.
 * Kurallar bilinçli olarak temkinlidir: emin olunamayan durum "doğal" sayılır ki yanlış alarm az olsun.
 */
public final class TraceRules {
	/** Bu kadar (ve üstü) ışık veren kaynaklar sayılır: meşale 14, fener 15, ruh meşalesi 10. Kızıltaş meşalesi (7) sayılmaz. */
	public static final int MIN_LIGHT = 10;
	/** Overworld'de ışık yalnızca bu Y'nin altında aranır: yüzeydeki meşaleler (köyler, yollar) base izi değildir. */
	public static final int OVERWORLD_LIGHT_MAX_Y = 40;
	/** Spawner'ın çevresinde doğal yapı izi bu kadar blok içinde aranır (zindan 7x7'ye kadar, merkezde spawner). */
	private static final int CONTEXT_RADIUS = 4;
	private static final int CONTEXT_HEIGHT = 2;
	/** Bu kadar yakın iki spawner doğada neredeyse hiç çıkmaz; oyuncu spawner'ları ise genelde yan yanadır. */
	public static final int SPAWNER_CLUSTER_DISTANCE = 4;

	/** Boyutuna göre doğada spawner'ı çıkan moblar. Başka her mob (ya da başka boyuttaki bu moblar) oyuncu işidir. */
	private static final Set<String> NATURAL_OVERWORLD_MOBS = Set.of("minecraft:zombie", "minecraft:skeleton", "minecraft:spider",
			"minecraft:cave_spider", "minecraft:silverfish");
	private static final Set<String> NATURAL_NETHER_MOBS = Set.of("minecraft:blaze", "minecraft:magma_cube");

	private TraceRules() {
	}

	/** Işık verisi okunacak en yüksek Y: Overworld'de yalnızca yer altı, diğer boyutlarda her yer. */
	public static int lightMaxY(ClientLevel level) {
		return level.dimension() == Level.OVERWORLD ? OVERWORLD_LIGHT_MAX_Y : level.getMaxY();
	}

	/**
	 * Bu ışık kaynağı doğada oluşabilir mi? Lav, ateş, parlayan liken, mağara meyvesi her yerde; ışık taşı ve
	 * mantar ışığı Nether'da, end çubuğu End'de doğaldır. Antik şehirdeki ruh fenerleri ve mumlar, okyanus
	 * anıtındaki deniz fenerleri de bölümde o yapının bloğu varsa doğal sayılır.
	 *
	 * @param section kaynağın bulunduğu bölüm (yapı izi paletine bakılarak aranır, bloklar gezilmez)
	 */
	public static boolean isNaturalLight(BlockState state, ResourceKey<Level> dimension, LevelChunkSection section) {
		if (state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.GLOW_LICHEN)
				|| state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT) || state.is(Blocks.CRYING_OBSIDIAN)
				|| state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY)
				// Aktif portal zaten PORTAL olarak sayılıyor; ikinci kez ışık olarak sayılmasın
				|| state.is(Blocks.NETHER_PORTAL)) {
			return true;
		}
		if (dimension == Level.NETHER && (state.is(Blocks.GLOWSTONE) || state.is(Blocks.SHROOMLIGHT))) {
			return true;
		}
		if (dimension == Level.END && state.is(Blocks.END_ROD)) {
			return true;
		}
		if (state.is(Blocks.SOUL_LANTERN) || state.is(Blocks.SOUL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH)
				|| state.is(BlockTags.CANDLES)) {
			return section.maybeHas(TraceRules::isAncientCityBlock);
		}
		if (state.is(Blocks.SEA_LANTERN)) {
			return section.maybeHas(TraceRules::isMonumentBlock);
		}
		// Kalelerdeki meşaleler: kale tuğlası (içinde gümüşçün olan) yalnızca kalede çıkar
		if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)) {
			return section.maybeHas(TraceRules::isStrongholdBlock);
		}
		return false;
	}

	private static boolean isAncientCityBlock(BlockState state) {
		return state.is(Blocks.REINFORCED_DEEPSLATE) || state.is(Blocks.SCULK_SHRIEKER) || state.is(Blocks.SCULK_CATALYST);
	}

	private static boolean isMonumentBlock(BlockState state) {
		return state.is(Blocks.PRISMARINE_BRICKS) || state.is(Blocks.DARK_PRISMARINE);
	}

	private static boolean isStrongholdBlock(BlockState state) {
		return state.is(Blocks.INFESTED_STONE_BRICKS) || state.is(Blocks.INFESTED_MOSSY_STONE_BRICKS)
				|| state.is(Blocks.INFESTED_CRACKED_STONE_BRICKS) || state.is(Blocks.END_PORTAL_FRAME);
	}

	/**
	 * Spawner oyuncu işi mi?
	 *
	 * @param mob       spawner'ın mobu; bilinmiyorsa null (o zaman yalnızca çevreye ve kümeye bakılır)
	 * @param hidden    spawner yerinde görünmüyor (sunucu gizlemiş): çevresi de gizlenmiş olabileceği için çevreye
	 *                  bakılmaz, doğal bir mobsa doğal sayılır
	 * @param clustered yakınında başka bir spawner var
	 */
	public static boolean isPlayerSpawner(ClientLevel level, BlockPos pos, @Nullable String mob, boolean hidden, boolean clustered) {
		if (clustered) {
			return true;
		}
		if (mob != null && !naturalMobs(level.dimension()).contains(mob)) {
			return true;
		}
		if (hidden) {
			return false;
		}
		return !hasNaturalContext(level, pos);
	}

	private static Set<String> naturalMobs(ResourceKey<Level> dimension) {
		if (dimension == Level.OVERWORLD) {
			return NATURAL_OVERWORLD_MOBS;
		}
		return dimension == Level.NETHER ? NATURAL_NETHER_MOBS : Set.of();
	}

	/**
	 * Çevrede doğal spawner yapısının izi var mı: zindan (yosunlu kırık taş), maden tüneli (örümcek ağı), kale (taş
	 * tuğla, son portal çerçevesi), Nether kalesi (Nether tuğlası), bastion (kara taş tuğla).
	 */
	private static boolean hasNaturalContext(ClientLevel level, BlockPos pos) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int dy = -CONTEXT_HEIGHT; dy <= CONTEXT_HEIGHT; dy++) {
			for (int dx = -CONTEXT_RADIUS; dx <= CONTEXT_RADIUS; dx++) {
				for (int dz = -CONTEXT_RADIUS; dz <= CONTEXT_RADIUS; dz++) {
					BlockState state = level.getBlockState(cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz));
					if (state.is(Blocks.MOSSY_COBBLESTONE) || state.is(Blocks.COBWEB) || state.is(Blocks.STONE_BRICKS)
							|| state.is(Blocks.MOSSY_STONE_BRICKS) || state.is(Blocks.CRACKED_STONE_BRICKS)
							|| state.is(Blocks.END_PORTAL_FRAME) || state.is(Blocks.NETHER_BRICKS) || state.is(Blocks.NETHER_BRICK_FENCE)
							|| state.is(Blocks.POLISHED_BLACKSTONE_BRICKS) || state.is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)) {
						return true;
					}
				}
			}
		}
		return false;
	}
}
