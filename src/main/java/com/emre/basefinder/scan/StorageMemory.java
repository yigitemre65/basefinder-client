package com.emre.basefinder.scan;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.function.IntSupplier;
import java.util.function.LongConsumer;

/**
 * Görülmüş depoların (sandık, fıçı, shulker, ender sandığı, huni, fırın, dağıtıcı) geçici hafızası.
 *
 * Neden gerekli: bazı sunucular (anti-ESP eklentileri) yaklaşan oyuncuya yakındaki depoları blok güncellemesiyle
 * taş ya da hava olarak yeniden gönderir; oyuncu uzaklaşınca gerçek halleri geri gelir. Uzaktan görülen sandık
 * böylece tam yanına gelince kaybolurdu. Burada bir kez görülen her depo hatırlanır ve yerinde artık görünmese de
 * ESP'lerde gösterilmeye devam eder.
 *
 * Hafıza geçicidir: oyuncu bir depodan yatayda silme mesafesinden fazla uzaklaşınca o depo unutulur (o
 * mesafede sunucu gerçek halini zaten gösterir), dünya ya da boyut değişince hepsi silinir. Gerçekten kırılan depo
 * (oyuncunun kendisi kırınca ya da sunucu kırılma efektini gönderince) hemen unutulur ki hayalet kutu kalmasın.
 */
public final class StorageMemory {
	/** Oyuncu bir depodan yatayda bundan fazla uzaklaşınca depo unutulur (ayarı yoksa). */
	public static final int DEFAULT_FORGET_DISTANCE = 160;

	private static IntSupplier forgetDistance = () -> DEFAULT_FORGET_DISTANCE;

	/** chunk anahtarı -> (BlockPos.asLong -> son görülen blok durumu) */
	private static final Long2ObjectMap<Long2ObjectMap<BlockState>> BY_CHUNK = new Long2ObjectOpenHashMap<>();

	private StorageMemory() {
	}

	/** Hafızaya alınan blok türleri: blok varlığı olan depolar ve depo makineleri. Alt sınıflar (tuzaklı/bakır sandık, bırakıcı) dahildir. */
	public static boolean isStorage(BlockState state) {
		Block block = state.getBlock();
		return block instanceof ChestBlock || block instanceof BarrelBlock || block instanceof ShulkerBoxBlock
				|| block instanceof EnderChestBlock || block instanceof HopperBlock || block instanceof AbstractFurnaceBlock
				|| block instanceof DispenserBlock;
	}

	/** Chunk yüklendi (ya da sunucu onu yeniden gönderdi): içindeki görünen depolar hatırlanır. */
	public static void seeChunk(LevelChunk chunk) {
		for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
			see(blockEntity.getBlockPos(), blockEntity.getBlockState());
		}
	}

	/** Bu konumda bir depo görüldü; depo değilse bir şey yapılmaz (depoyu gizleyen güncelleme hafızayı silmez). */
	public static void see(BlockPos pos, BlockState state) {
		if (isStorage(state)) {
			BY_CHUNK.computeIfAbsent(chunkKey(pos), key -> new Long2ObjectOpenHashMap<>()).put(pos.asLong(), state);
		}
	}

	/** Depo gerçekten kırıldı. */
	public static void forget(BlockPos pos) {
		long key = chunkKey(pos);
		Long2ObjectMap<BlockState> chunk = BY_CHUNK.get(key);
		if (chunk != null && chunk.remove(pos.asLong()) != null && chunk.isEmpty()) {
			BY_CHUNK.remove(key);
		}
	}

	/** Chunk'taki hatırlanan depolar (yerinde hâlâ görünenler de dahil); hiç yoksa boş. */
	public static Long2ObjectMap<BlockState> get(long chunkKey) {
		Long2ObjectMap<BlockState> chunk = BY_CHUNK.get(chunkKey);
		return chunk == null ? Long2ObjectMaps.emptyMap() : Long2ObjectMaps.unmodifiable(chunk);
	}

	/**
	 * Oyuncudan yatayda silme mesafesinden uzak depoları unutur.
	 *
	 * @param changed unutulan bir depo içeren her chunk için bir kez çağrılır
	 */
	public static void prune(Vec3 origin, LongConsumer changed) {
		double distance = forgetDistance.getAsInt();
		double limit = distance * distance;
		ObjectIterator<Long2ObjectMap.Entry<Long2ObjectMap<BlockState>>> chunks = BY_CHUNK.long2ObjectEntrySet().iterator();
		while (chunks.hasNext()) {
			Long2ObjectMap.Entry<Long2ObjectMap<BlockState>> chunk = chunks.next();
			long key = chunk.getLongKey();
			boolean removed = false;
			LongIterator positions = chunk.getValue().keySet().iterator();
			while (positions.hasNext()) {
				long pos = positions.nextLong();
				double dx = BlockPos.getX(pos) + 0.5 - origin.x;
				double dz = BlockPos.getZ(pos) + 0.5 - origin.z;
				if (dx * dx + dz * dz > limit) {
					positions.remove();
					removed = true;
				}
			}
			if (chunk.getValue().isEmpty()) {
				chunks.remove();
			}
			if (removed) {
				changed.accept(key);
			}
		}
	}

	/** Silme mesafesinin kaynağı (Base ESP ayarı); her budamada yeniden okunur. */
	public static void forgetDistance(IntSupplier source) {
		forgetDistance = source;
	}

	public static void clear() {
		BY_CHUNK.clear();
	}

	private static long chunkKey(BlockPos pos) {
		return ChunkPos.pack(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
	}
}
