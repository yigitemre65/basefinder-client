package com.emre.basefinder.printer;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.litematica.world.WorldSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Litematica'nın şema dünyası: yerleştirilmiş ve görünür bütün şemaların blokları, oyuncunun dünyasıyla aynı
 * koordinatlarda. Litematica'nın katman ayarı ("Render layers") da uygulanır; kat kat basmak için oradan katman seçilir.
 *
 * Bu sınıf yalnızca Litematica yüklüyken oluşturulur (bkz. {@link SchematicSources}).
 */
final class LitematicaSource implements SchematicSource {
	@Override
	public @Nullable BlockState target(BlockPos pos) {
		WorldSchematic world = SchematicWorldHandler.getSchematicWorld();
		if (world == null || !DataManager.getRenderLayerRange().isPositionWithinRange(pos)) {
			return null;
		}
		return world.getBlockState(pos);
	}

	@Override
	public List<BoundingBox> boxes() {
		List<BoundingBox> boxes = new ArrayList<>();
		for (SchematicPlacement placement : DataManager.getSchematicPlacementManager().getAllSchematicsPlacements()) {
			if (!placement.isEnabled() || !placement.isRenderingEnabled()) {
				continue;
			}
			for (Box box : placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.RENDERING_ENABLED).values()) {
				if (box.getPos1() != null && box.getPos2() != null) {
					boxes.add(box.toVanilla());
				}
			}
		}
		return boxes;
	}
}
