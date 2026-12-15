package com.emre.basefinder.printer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Yazıcının "burada ne olmalı" sorusunu sorduğu kaynak. Asıl kaynak Litematica'nın şema dünyasıdır
 * ({@link LitematicaSource}); testler sahte bir kaynakla aynı yerleştirme kodunu dener.
 *
 * Yazıcı modülü Litematica sınıflarına bu arayüz üzerinden dokunur: Litematica yüklü değilken o sınıflar hiç
 * yüklenmez ve oyun çökmez.
 */
public interface SchematicSource {
	/** Bu konumda olması gereken blok; şema burayı kapsamıyorsa (ya da katman gizliyse) null. */
	@Nullable BlockState target(BlockPos pos);

	/** Ekrandaki şemaların (açık yerleşimlerin) kutuları; eksik malzeme sayımı yalnızca bunların içini tarar. */
	List<BoundingBox> boxes();
}
