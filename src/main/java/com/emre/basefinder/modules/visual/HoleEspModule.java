package com.emre.basefinder.modules.visual;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.setting.IntSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Kristal ve çapa patlamalarına dayanıklı 1x1 delikler: altı ve dört yanı patlamaya dayanıklı bloklarla çevrili, içi
 * iki blok boş. Yalnızca bedrock'la çevriliyse yeşil (kırılamaz), obsidyen gibi kırılabilir blok varsa kırmızı. Çevre
 * yarım saniyede bir taranır.
 */
public class HoleEspModule extends Module {
	/** Obsidyen 1200, ender sandığı 600; bunun altındaki bloklar patlamayla kırılır. */
	private static final float BLAST_PROOF = 600.0F;
	private static final int COLOR_SAFE = 0xFF30E060;
	private static final int COLOR_BREAKABLE = 0xFFFF4040;
	private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN};

	private final IntSetting range = addSetting(new IntSetting("range", "Yatay menzil (blok)", 10, 3, 24, 1));
	private final IntSetting height = addSetting(new IntSetting("height", "Dikey menzil (blok)", 5, 2, 16, 1));

	private List<Hole> holes = List.of();

	private record Hole(AABB box, boolean safe) {
	}

	/** Testler için: bulunan deliklerin içindeki (boş) ilk blok. */
	public List<BlockPos> holePositions() {
		return holes.stream().map(hole -> BlockPos.containing(hole.box.minX, hole.box.minY, hole.box.minZ)).toList();
	}

	public HoleEspModule() {
		super("holeesp", "Hole ESP", "Patlamaya dayanıklı 1x1 delikleri gösterir: bedrock yeşil, obsidyen kırmızı", Category.COMBAT, NO_KEY);
	}

	@Override
	protected void onDisable() {
		holes = List.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.player.tickCount % 10 != 0) {
			return;
		}
		ClientLevel level = mc.level;
		BlockPos center = mc.player.blockPosition();
		int r = range.get();
		int h = height.get();
		List<Hole> found = new ArrayList<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				for (int dy = -h; dy <= h; dy++) {
					pos.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
					int kind = holeKind(level, pos);
					if (kind != 0) {
						found.add(new Hole(new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 0.1, pos.getZ() + 1), kind == 1));
					}
				}
			}
		}
		holes = found;
	}

	/** 0 = delik değil, 1 = hepsi bedrock, 2 = kırılabilir dayanıklı blok da var. */
	private static int holeKind(ClientLevel level, BlockPos pos) {
		if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
			return 0;
		}
		boolean allBedrock = true;
		for (Direction side : SIDES) {
			BlockState wall = level.getBlockState(pos.relative(side));
			if (wall.getBlock().getExplosionResistance() < BLAST_PROOF) {
				return 0;
			}
			allBedrock &= wall.is(Blocks.BEDROCK);
		}
		return allBedrock ? 1 : 2;
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		for (Hole hole : holes) {
			EspDraw.box(hole.box, hole.safe ? COLOR_SAFE : COLOR_BREAKABLE, 1.5F, 0x50, cameraPos);
		}
	}
}
