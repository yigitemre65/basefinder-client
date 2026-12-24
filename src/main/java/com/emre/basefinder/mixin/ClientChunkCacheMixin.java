package com.emre.basefinder.mixin;

import com.emre.basefinder.scan.BlockEntityLedger;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientChunkCache.class)
public class ClientChunkCacheMixin {
	@Shadow
	@Final
	private ClientLevel level;

	/**
	 * Chunk paketi dünyaya uygulanmadan önce içindeki blok varlığı listesini kaydeder.
	 * HEAD'de olması önemli: chunk yüklendi olayı bu metodun içinde tetiklenir ve o olayla başlayan tarama kaydı hazır bulmalıdır.
	 */
	@Inject(method = "replaceWithPacketData", at = @At("HEAD"))
	private void basefinder$recordBlockEntities(int chunkX, int chunkZ, ClientboundLevelChunkPacketData chunkData,
			CallbackInfoReturnable<LevelChunk> cir) {
		BlockEntityLedger.record(level, chunkX, chunkZ, chunkData);
	}
}
