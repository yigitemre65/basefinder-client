package com.emre.basefinder.scan;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BeaconBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ConduitBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * Blok -> kategori ve ESP rengi eşlemesi.
 * Kategori "ne sayılır" sorusunu (base tespiti, özet), renk ise "nasıl görünür" sorusunu cevaplar:
 * aynı kategorideki bloklar da (sandık / fıçı, gözlemci / piston) kendi rengiyle çizilir ki uzaktan ayırt edilsin.
 *
 * Tarama sırasında milyonlarca blok sorgulandığı için instanceof zinciri her seferinde çalıştırılmaz;
 * tüm bloklar açılışta bir kez sınıflandırılıp kimlik (==) tabanlı bir map'e konur.
 * Sınıf bazlı kontrol sayesinde renkli shulker'lar, bakır sandıklar gibi tüm varyantlar otomatik yakalanır.
 */
public final class BlockClassifier {
	/**
	 * @param color ARGB kutu çizgisi rengi
	 */
	public record Classification(BlockCategory category, int color) {
	}

	private static final int COLOR_CHEST = 0xFFFFAA00;
	private static final int COLOR_TRAPPED_CHEST = 0xFFFF6FB5;
	private static final int COLOR_BARREL = 0xFFB9783A;
	private static final int COLOR_ENDER_CHEST = 0xFF2DD4BF;
	private static final int COLOR_SHULKER = 0xFFD35BFF;
	private static final int COLOR_SPAWNER = 0xFFFF3B3B;
	private static final int COLOR_HOPPER = 0xFF9AA4B1;
	private static final int COLOR_OBSERVER = 0xFF60A5FA;
	private static final int COLOR_PISTON = 0xFFA3E635;
	private static final int COLOR_DISPENSER = 0xFF818CF8;
	private static final int COLOR_DROPPER = 0xFFFACC15;
	private static final int COLOR_CROP = 0xFF4CD964;
	private static final int COLOR_VALUABLE = 0xFFFFFFFF;
	private static final int COLOR_PORTAL = 0xFF9333EA;
	private static final int COLOR_CRAFTING_TABLE = 0xFFE8C9A0;
	private static final int COLOR_UNMARKED = 0xFFFFFFFF;

	private static final Map<Block, Classification> CLASSIFICATIONS = build();
	private static final Map<BlockEntityType<?>, Classification> BY_BLOCK_ENTITY = buildByBlockEntity();

	private BlockClassifier() {
	}

	public static @Nullable Classification classify(BlockState state) {
		return CLASSIFICATIONS.get(state.getBlock());
	}

	/**
	 * Blok varlığı tipinden sınıflandırma: tipin ait olabileceği bloklardan sınıflandırılmış olanınki kullanılır
	 * (ör. CHEST tipi -> sandık). Bloğun kendisi görünmediğinde (sunucu gizlediğinde) tek ipucu budur.
	 */
	public static @Nullable Classification classify(BlockEntityType<?> type) {
		return BY_BLOCK_ENTITY.get(type);
	}

	public static boolean isInteresting(BlockState state) {
		return CLASSIFICATIONS.containsKey(state.getBlock());
	}


	private static Map<BlockEntityType<?>, Classification> buildByBlockEntity() {
		Map<BlockEntityType<?>, Classification> map = new Reference2ObjectOpenHashMap<>();
		for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
			// Kayıt sırasıyla gezilir ki aynı tipi paylaşan bloklarda (sandık / bakır sandıklar) sonuç her açılışta aynı olsun
			for (Block block : BuiltInRegistries.BLOCK) {
				Classification classification = CLASSIFICATIONS.get(block);
				if (classification != null && type.isValid(block.defaultBlockState())) {
					map.put(type, classification);
					break;
				}
			}
		}
		return map;
	}

	private static Map<Block, Classification> build() {
		Map<Block, Classification> map = new Reference2ObjectOpenHashMap<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			Classification classification = categorize(block);
			if (classification != null) {
				map.put(block, classification);
			}
		}
		return map;
	}

	/** Alt sınıflar üst sınıflarından önce kontrol edilir (tuzaklı sandık bir ChestBlock, dropper bir DispenserBlock'tur). */
	private static @Nullable Classification categorize(Block block) {
		if (block instanceof ShulkerBoxBlock) {
			return new Classification(BlockCategory.SHULKER, COLOR_SHULKER);
		}
		if (block instanceof EnderChestBlock) {
			return new Classification(BlockCategory.ENDER_CHEST, COLOR_ENDER_CHEST);
		}
		if (block instanceof TrappedChestBlock) {
			return new Classification(BlockCategory.STORAGE, COLOR_TRAPPED_CHEST);
		}
		if (block instanceof ChestBlock) {
			return new Classification(BlockCategory.STORAGE, COLOR_CHEST);
		}
		if (block instanceof BarrelBlock) {
			return new Classification(BlockCategory.STORAGE, COLOR_BARREL);
		}
		if (block instanceof SpawnerBlock) {
			return new Classification(BlockCategory.SPAWNER, COLOR_SPAWNER);
		}
		if (block instanceof HopperBlock) {
			return new Classification(BlockCategory.HOPPER, COLOR_HOPPER);
		}
		if (block instanceof ObserverBlock) {
			return new Classification(BlockCategory.REDSTONE, COLOR_OBSERVER);
		}
		if (block instanceof PistonBaseBlock) {
			return new Classification(BlockCategory.REDSTONE, COLOR_PISTON);
		}
		if (block instanceof DropperBlock) {
			return new Classification(BlockCategory.REDSTONE, COLOR_DROPPER);
		}
		if (block instanceof DispenserBlock) {
			return new Classification(BlockCategory.REDSTONE, COLOR_DISPENSER);
		}
		if (block instanceof BeaconBlock || block instanceof EnchantingTableBlock
				|| block instanceof ConduitBlock || block == Blocks.LODESTONE) {
			return new Classification(BlockCategory.VALUABLE, COLOR_VALUABLE);
		}
		if (block instanceof NetherPortalBlock) {
			return new Classification(BlockCategory.PORTAL, COLOR_PORTAL);
		}
		// Sınıfa değil bloğa bakılır: demirci masası da bir CraftingTableBlock'tur ama ayrı sayılır
		if (block == Blocks.CRAFTING_TABLE) {
			return new Classification(BlockCategory.CRAFTING_TABLE, COLOR_CRAFTING_TABLE);
		}
		// Aşağıdakiler kutuyla işaretlenmez (BlockCategory.marked = false), sadece base puanı için sayılır
		if (block instanceof BedBlock) {
			return new Classification(BlockCategory.BED, COLOR_UNMARKED);
		}
		if (block instanceof CraftingTableBlock || block instanceof AbstractFurnaceBlock || block instanceof AnvilBlock
				|| block instanceof BrewingStandBlock || block instanceof GrindstoneBlock || block instanceof StonecutterBlock
				|| block instanceof LoomBlock || block instanceof CartographyTableBlock) {
			return new Classification(BlockCategory.UTILITY, COLOR_UNMARKED);
		}
		// SignBlock: ayaklı, duvar ve asılı tabelaların ortak üst sınıfı
		if (block instanceof SignBlock || block instanceof AbstractBannerBlock) {
			return new Classification(BlockCategory.SIGN, COLOR_UNMARKED);
		}
		if (block instanceof BellBlock) {
			return new Classification(BlockCategory.BELL, COLOR_UNMARKED);
		}
		// CropBlock: buğday, havuç, patates, pancar; StemBlock: kavun/kabak sapı
		if (block instanceof CropBlock || block instanceof StemBlock || block instanceof NetherWartBlock) {
			return new Classification(BlockCategory.CROP, COLOR_CROP);
		}
		return null;
	}
}
