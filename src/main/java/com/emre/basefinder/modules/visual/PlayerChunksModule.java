package com.emre.basefinder.modules.visual;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Friends;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Diğer oyuncuların şu an bulunduğu chunk'lar (parlak) ve son dakikalarda geçtikleri chunk'lar (giderek solan)
 * oyuncunun bulunduğu yükseklikte çerçevelenir; chunk'ın üstünde oyuncunun adı yazar. Arkadaş listesindekiler
 * istenirse atlanır. Boyut değişince ya da sunucudan çıkınca kayıt silinir.
 */
public class PlayerChunksModule extends Module {
	private static final int COLOR = 0xFFFF5050;

	private final IntSetting memoryMinutes = addSetting(new IntSetting("memory", "Hatırlama süresi (dakika)", 5, 1, 30, 1));
	private final BooleanSetting names = addSetting(new BooleanSetting("names", "İsimleri yaz", true));
	private final BooleanSetting skipFriends = addSetting(new BooleanSetting("skipfriends", "Arkadaşları atla", true));

	private final Long2ObjectMap<Visit> visits = new Long2ObjectOpenHashMap<>();
	private @Nullable ClientLevel level;

	private record Visit(String name, double y, long seenAt) {
	}

	public PlayerChunksModule() {
		super("playerchunks", "Player Chunks", "Diğer oyuncuların bulunduğu ve son dakikalarda geçtiği chunk'ları gösterir", Category.FINDER, NO_KEY);
	}

	@Override
	protected void onDisable() {
		visits.clear();
		level = null;
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.level != level) {
			visits.clear();
			level = mc.level;
		}
		if (mc.level == null || mc.player == null) {
			return;
		}
		long now = System.currentTimeMillis();
		for (Player other : mc.level.players()) {
			if (other == mc.player || other.isSpectator() || (skipFriends.get() && Friends.isFriend(other.getName().getString()))) {
				continue;
			}
			visits.put(other.chunkPosition().pack(), new Visit(other.getName().getString(), other.getY(), now));
		}
		long limit = memoryMinutes.get() * 60_000L;
		visits.values().removeIf(visit -> now - visit.seenAt > limit);
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		long now = System.currentTimeMillis();
		long limit = memoryMinutes.get() * 60_000L;
		for (Long2ObjectMap.Entry<Visit> entry : visits.long2ObjectEntrySet()) {
			ChunkPos chunk = ChunkPos.unpack(entry.getLongKey());
			Visit visit = entry.getValue();
			// Şu an oradaysa tam renk, zaman geçtikçe saydamlaşır
			float age = Math.min(1.0F, (now - visit.seenAt) / (float) limit);
			int alpha = (int) (255 * (1.0F - 0.75F * age));
			int color = alpha << 24 | (COLOR & 0xFFFFFF);
			double x = chunk.getMinBlockX();
			double z = chunk.getMinBlockZ();
			AABB box = new AABB(x, visit.y, z, x + 16, visit.y + 0.1, z + 16);
			EspDraw.box(box, color, 1.5F, (int) (0x30 * (1.0F - age)), cameraPos);
			if (names.get()) {
				EspDraw.label(visit.name, "", box, cameraPos, color, -1.0F);
			}
		}
	}
}
