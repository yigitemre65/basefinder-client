package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.scan.BlockEntityLedger;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.scan.StorageMemory;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Storage ESP: menzildeki bütün depolama bloklarını (sandık, tuzaklı sandık, fıçı, shulker, ender sandığı, huni,
 * fırın, dağıtıcı/bırakıcı) türüne özgü renkte, duvar arkasından görünen kutularla işaretler. Base Finder ve Base ESP
 * gibi puanlamaz ya da kümelemez; sadece "burada ne var" sorusuna doğrudan cevap verir.
 * Görülmüş depolar sunucu onları yaklaşan oyuncudan gizlese de gösterilmeye devam eder (bkz. StorageMemory).
 *
 * Hız: depolama blokları blok varlığıdır; chunk zaten onları ayrı bir listede tutar, blok gezilmez. Liste yarım
 * saniyede bir yalnızca menzildeki chunk'lardan toplanır ve kutular o zaman üretilir; her karede sadece çizilir.
 */
public class StorageEspModule extends Module {
	private static final int REFRESH_INTERVAL_TICKS = 10;
	private static final int MAX_BOXES = 600;
	private static final int COLOR_CHEST = 0xFFFFAA00;
	private static final int COLOR_TRAPPED = 0xFFFF6FB5;
	private static final int COLOR_BARREL = 0xFFB9783A;
	private static final int COLOR_SHULKER = 0xFFD35BFF;
	private static final int COLOR_ENDER = 0xFF2DD4BF;
	private static final int COLOR_HOPPER = 0xFF9AA4B1;
	private static final int COLOR_FURNACE = 0xFFF87171;
	private static final int COLOR_DISPENSER = 0xFF818CF8;

	private record Target(AABB box, int color) {
	}

	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 64, 16, 192, 16));
	private final BooleanSetting chests = addSetting(new BooleanSetting("chests", "Sandıklar", true));
	private final BooleanSetting barrels = addSetting(new BooleanSetting("barrels", "Fıçılar", true));
	private final BooleanSetting shulkers = addSetting(new BooleanSetting("shulkers", "Shulker kutuları", true));
	private final BooleanSetting enderChests = addSetting(new BooleanSetting("enderchests", "Ender sandıkları", true));
	private final BooleanSetting hoppers = addSetting(new BooleanSetting("hoppers", "Huniler", false));
	private final BooleanSetting furnaces = addSetting(new BooleanSetting("furnaces", "Fırınlar", false));
	private final BooleanSetting dispensers = addSetting(new BooleanSetting("dispensers", "Dağıtıcı / bırakıcı", false));
	private final IntSetting fill = addSetting(new IntSetting("fill", "Dolgu saydamlığı", 60, 0, 160, 10));

	private final ChunkTracker tracker;
	private List<Target> targets = List.of();
	private int ticksSinceRefresh = REFRESH_INTERVAL_TICKS;

	public StorageEspModule(ChunkTracker tracker) {
		super("storageesp", "Storage ESP", "Menzildeki sandık, fıçı, shulker ve diğer depoları türüne göre renkli kutularla gösterir",
				Category.FINDER, InputConstants.UNKNOWN.getValue());
		this.tracker = tracker;
	}

	@Override
	protected void onDisable() {
		targets = List.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.player == null || ++ticksSinceRefresh < REFRESH_INTERVAL_TICKS) {
			return;
		}
		ticksSinceRefresh = 0;
		Vec3 origin = mc.player.position();
		int radius = range.get();
		double limit = (double) radius * radius;
		int centerX = SectionPos.blockToSectionCoord(origin.x);
		int centerZ = SectionPos.blockToSectionCoord(origin.z);
		int chunkRadius = SectionPos.blockToSectionCoord(radius) + 1;
		List<Target> found = new ArrayList<>();
		for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
			for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
				LevelChunk chunk = tracker.get(ChunkPos.pack(centerX + dx, centerZ + dz));
				if (chunk == null) {
					continue;
				}
				for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
					int color = colorOf(blockEntity.getBlockState());
					BlockPos pos = blockEntity.getBlockPos();
					if (color != 0 && pos.distToCenterSqr(origin) <= limit) {
						found.add(new Target(new AABB(pos), color));
						if (found.size() >= MAX_BOXES) {
							targets = found;
							return;
						}
					}
				}
				// Görülüp sonra sunucunun yaklaşan oyuncudan gizlediği depolar (bkz. StorageMemory)
				for (Long2ObjectMap.Entry<BlockState> remembered : StorageMemory.get(chunk.getPos().pack()).long2ObjectEntrySet()) {
					BlockPos pos = BlockPos.of(remembered.getLongKey());
					int color = colorOf(remembered.getValue());
					if (color != 0 && chunk.getBlockEntity(pos) == null && pos.distToCenterSqr(origin) <= limit) {
						found.add(new Target(new AABB(pos), color));
						if (found.size() >= MAX_BOXES) {
							targets = found;
							return;
						}
					}
				}
				// Chunk paketinin listesinde olup yerinde başka bir blok görünen depolar (bkz. BlockEntityLedger)
				for (BlockEntityLedger.Entry hidden : BlockEntityLedger.get(chunk.getPos().pack())) {
					BlockPos pos = hidden.pos();
					int color = colorOf(hidden.type());
					if (color != 0 && chunk.getBlockEntity(pos) == null && !StorageMemory.get(chunk.getPos().pack()).containsKey(pos.asLong())
							&& pos.distToCenterSqr(origin) <= limit) {
						found.add(new Target(new AABB(pos), color));
						if (found.size() >= MAX_BOXES) {
							targets = found;
							return;
						}
					}
				}
			}
		}
		targets = found;
	}

	/** Bloğu görünmeyen deponun rengi: elde sadece blok varlığı tipi vardır. Bakır sandıklar CHEST tipini paylaşır. */
	private int colorOf(BlockEntityType<?> type) {
		if (type == BlockEntityTypes.TRAPPED_CHEST) {
			return chests.get() ? COLOR_TRAPPED : 0;
		}
		if (type == BlockEntityTypes.CHEST) {
			return chests.get() ? COLOR_CHEST : 0;
		}
		if (type == BlockEntityTypes.BARREL) {
			return barrels.get() ? COLOR_BARREL : 0;
		}
		if (type == BlockEntityTypes.SHULKER_BOX) {
			return shulkers.get() ? COLOR_SHULKER : 0;
		}
		if (type == BlockEntityTypes.ENDER_CHEST) {
			return enderChests.get() ? COLOR_ENDER : 0;
		}
		if (type == BlockEntityTypes.HOPPER) {
			return hoppers.get() ? COLOR_HOPPER : 0;
		}
		if (type == BlockEntityTypes.FURNACE || type == BlockEntityTypes.BLAST_FURNACE || type == BlockEntityTypes.SMOKER) {
			return furnaces.get() ? COLOR_FURNACE : 0;
		}
		if (type == BlockEntityTypes.DISPENSER || type == BlockEntityTypes.DROPPER) {
			return dispensers.get() ? COLOR_DISPENSER : 0;
		}
		return 0;
	}

	/** Bloğun ESP rengi; işaretlenmeyecekse (türü kapalı ya da depo değil) 0. Alt sınıflar üst sınıflardan önce. */
	private int colorOf(BlockState state) {
		Block block = state.getBlock();
		if (block instanceof TrappedChestBlock) {
			return chests.get() ? COLOR_TRAPPED : 0;
		}
		if (block instanceof ChestBlock) {
			return chests.get() ? COLOR_CHEST : 0;
		}
		if (block instanceof BarrelBlock) {
			return barrels.get() ? COLOR_BARREL : 0;
		}
		if (block instanceof ShulkerBoxBlock) {
			return shulkers.get() ? COLOR_SHULKER : 0;
		}
		if (block instanceof EnderChestBlock) {
			return enderChests.get() ? COLOR_ENDER : 0;
		}
		if (block instanceof HopperBlock) {
			return hoppers.get() ? COLOR_HOPPER : 0;
		}
		if (block instanceof AbstractFurnaceBlock) {
			return furnaces.get() ? COLOR_FURNACE : 0;
		}
		if (block instanceof DispenserBlock) {
			return dispensers.get() ? COLOR_DISPENSER : 0;
		}
		return 0;
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		// Ekran dışındakiler (arkada ya da yanlarda) EspDraw içinde elenir
		for (Target target : targets) {
			EspDraw.box(target.box(), target.color(), 1.5F, fill.get(), cameraPos);
		}
	}
}
