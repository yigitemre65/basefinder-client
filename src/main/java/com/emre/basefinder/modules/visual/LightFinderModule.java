package com.emre.basefinder.modules.visual;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.BlockSearch;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Yer altındaki yapay ışık kaynakları: meşale, fener, ışık taşı, kızıltaşı lambası, mum gibi oyuncunun koyduğu ışıklar.
 * Lav, parlayan liken, mağara sarmaşığı, cevher gibi doğal ışıklar sayılmaz. Yüzeyde köyler ve yapılar zaten meşaleli
 * olduğundan yalnızca ayarlanan Y'nin altı aranır.
 */
public class LightFinderModule extends Module {
	private static final int COLOR = 0xFFFFE060;
	/** Doğada kendiliğinden oluşan ya da oyuncu izi sayılmayacak ışık kaynakları. */
	private static final Set<Block> NATURAL = Set.of(Blocks.LAVA, Blocks.MAGMA_BLOCK, Blocks.GLOW_LICHEN, Blocks.CAVE_VINES,
			Blocks.CAVE_VINES_PLANT, Blocks.SHROOMLIGHT, Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.SMALL_AMETHYST_BUD,
			Blocks.MEDIUM_AMETHYST_BUD, Blocks.LARGE_AMETHYST_BUD, Blocks.AMETHYST_CLUSTER, Blocks.SCULK_SENSOR,
			Blocks.CALIBRATED_SCULK_SENSOR, Blocks.SCULK_CATALYST, Blocks.BROWN_MUSHROOM, Blocks.SEA_PICKLE,
			Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.CRYING_OBSIDIAN, Blocks.NETHER_PORTAL,
			Blocks.END_PORTAL, Blocks.END_GATEWAY, Blocks.END_PORTAL_FRAME, Blocks.DRAGON_EGG, Blocks.LIGHT,
			Blocks.SPAWNER, Blocks.TRIAL_SPAWNER, Blocks.VAULT);

	private final IntSetting maxY = addSetting(new IntSetting("maxy", "Yalnızca bu Y'nin altı", 40, -64, 320, 8));
	private final IntSetting minLight = addSetting(new IntSetting("minlight", "En az ışık seviyesi", 5, 1, 15, 1));
	private final BooleanSetting tracers = addSetting(new BooleanSetting("tracers", "Yön çizgileri", false));
	private final IntSetting area = addSetting(new IntSetting("area", "Arama alanı (chunk yarıçapı)", 8, 1, 32, 1));

	private final BlockSearch search;
	private int cachedVersion = -1;
	private List<AABB> boxes = List.of();

	public LightFinderModule(ChunkTracker tracker) {
		super("lightfinder", "Light Finder", "Yer altındaki meşale, fener gibi yapay ışıkları gösterir", Category.FINDER, NO_KEY);
		search = new BlockSearch(tracker, 100, LightFinderModule::artificialLight);
	}

	private static boolean artificialLight(BlockState state) {
		// Sönük mum ve kapalı lamba ışık vermez (emisyon 0), yakılınca blok değişimiyle aramaya girer
		return state.getLightEmission() > 0 && !NATURAL.contains(state.getBlock());
	}

	/** Testler için: bu blok işaretlendi mi? */
	public boolean marks(BlockPos pos) {
		Vec3 center = Vec3.atCenterOf(pos);
		return boxes.stream().anyMatch(box -> box.contains(center));
	}

	@Override
	protected void onEnable() {
		search.start();
		cachedVersion = -1;
	}

	@Override
	protected void onDisable() {
		search.stop();
		boxes = List.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		search.tick();
		if (mc.level == null || (search.version() == cachedVersion && mc.player.tickCount % 20 != 0)) {
			return;
		}
		cachedVersion = search.version();
		List<AABB> list = new ArrayList<>();
		for (BlockPos pos : search.within(area.get())) {
			BlockState state = mc.level.getBlockState(pos);
			if (pos.getY() < maxY.get() && state.getLightEmission() >= minLight.get() && artificialLight(state)) {
				list.add(new AABB(pos));
			}
		}
		boxes = list;
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		Vec3 tracerStart = EspDraw.tracerStart(context.camera());
		for (AABB box : boxes) {
			EspDraw.box(box, COLOR, 1.5F, 0x40, cameraPos);
			if (tracers.get()) {
				EspDraw.tracer(tracerStart, box.getCenter(), COLOR, 1.0F, cameraPos);
			}
		}
	}
}
