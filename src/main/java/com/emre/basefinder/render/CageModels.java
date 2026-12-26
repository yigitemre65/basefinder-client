package com.emre.basefinder.render;

import com.emre.basefinder.modules.XRayModule;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * X-Ray'in "kafes" modelleri: dolu bir bloğun her yüzünden yalnızca kenar şeritleri kalır, ortası boşalır. Şeritler
 * orijinal yüzün yönünü taşır, bu yüzden komşusu dolu olan yüz yine elenir: geriye sadece havaya bakan yüzlerin
 * çerçevesi kalır ve mağara, tünel, oda duvarları tel kafes gibi görünür. Her şeridin ters yüzlü bir kopyası da vardır
 * ki kayanın içinden (duvarın arkasından) bakınca da görünsün. Işık 15: karanlık yer altında da seçilir.
 *
 * Modeller chunk derleme thread'lerinden istenir; önbellek eşzamanlı ve orijinal modelin kimliğine göre tutulur.
 */
public final class CageModels {
	/** Şerit kalınlığı, yüzün genişliğine oranla (1/16 = bir piksel). */
	private static final float EDGE = 1.0F / 16.0F;
	private static final int FULL_LIGHT = 15;

	private static final Map<BlockStateModel, BlockStateModel> CACHE = new ConcurrentHashMap<>();
	private static final Map<BlockStateModel, BlockStateModel> EMPTY = new ConcurrentHashMap<>();
	private static final Map<BlockStateModel, BlockStateModel> EXPOSED = new ConcurrentHashMap<>();

	private CageModels() {
	}

	/** Kaynak paketi yenilenince ya da X-Ray yeniden açılınca eski modeller atılır. */
	public static void clear() {
		CACHE.clear();
		EMPTY.clear();
		EXPOSED.clear();
	}

	public static BlockStateModel cage(BlockStateModel original) {
		return CACHE.computeIfAbsent(original, CageModels::build);
	}

	/** Normal görünen blok (cevher, değerli blok): kafes komşuya bakan yüzleri de çizilir. */
	public static BlockStateModel exposed(BlockStateModel original) {
		return EXPOSED.computeIfAbsent(original, ExposedModel::new);
	}

	/** Hiç çizilmeyen model (X-Ray açıkken katman kayası). */
	public static BlockStateModel empty(BlockStateModel original) {
		return EMPTY.computeIfAbsent(original, o -> {
			Map<Direction, List<BakedQuad>> quads = new EnumMap<>(Direction.class);
			for (Direction direction : Direction.values()) {
				quads.put(direction, List.of());
			}
			CagePart part = new CagePart(quads, false, o.particleMaterial(), o.materialFlags());
			return new CageModel(part, o.particleMaterial(), o.materialFlags(), false);
		});
	}

	/**
	 * Bu kafes bloğu sütunundaki en üst kafes bloğu mu (yeryüzünün üst katmanı). Üstü kafesse hemen hayır; değilse
	 * istemci dünyasında yüzey yüksekliğine kadar yukarı bakılır. Mağara tabanında tavan, açık havada su, bitki, yaprak
	 * gibi kafes olmayan bloklar geçilir.
	 */
	static boolean isTopmost(BlockAndTintGetter region, BlockPos pos) {
		if (XRayModule.isCage(region.getBlockState(pos.above()))) {
			return false;
		}
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return false;
		}
		int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(pos.getX(), pos.getY() + 2, pos.getZ());
		for (; cursor.getY() < top; cursor.move(Direction.UP)) {
			if (XRayModule.isCage(level.getBlockState(cursor))) {
				return false;
			}
		}
		return true;
	}

	private static BlockStateModel build(BlockStateModel original) {
		List<BlockStateModelPart> parts = new ArrayList<>();
		original.collectParts(RandomSource.create(42L), parts);
		Map<Direction, List<BakedQuad>> quads = new EnumMap<>(Direction.class);
		boolean ambientOcclusion = false;
		for (Direction direction : Direction.values()) {
			List<BakedQuad> out = new ArrayList<>();
			for (BlockStateModelPart part : parts) {
				for (BakedQuad quad : part.getQuads(direction)) {
					frame(quad, out);
				}
			}
			quads.put(direction, List.copyOf(out));
		}
		CagePart part = new CagePart(quads, ambientOcclusion, original.particleMaterial(), original.materialFlags());
		return new CageModel(part, original.particleMaterial(), original.materialFlags(), true);
	}

	/** Bir yüzün dört kenar şeridini (önlü ve arkalı) ekler. */
	private static void frame(BakedQuad quad, List<BakedQuad> out) {
		BakedQuad.MaterialInfo info = quad.materialInfo();
		BakedQuad.MaterialInfo lit = new BakedQuad.MaterialInfo(info.sprite(), info.layer(), info.itemRenderType(),
				info.itemGlintRenderType(), info.itemGlintSpecialRenderType(), info.tintIndex(), info.shadeDirectionOverride(), FULL_LIGHT);
		float[][] strips = {
				{0, 0, 1, EDGE},
				{0, 1 - EDGE, 1, 1},
				{0, EDGE, EDGE, 1 - EDGE},
				{1 - EDGE, EDGE, 1, 1 - EDGE},
		};
		for (float[] s : strips) {
			out.add(strip(quad, lit, s[0], s[1], s[2], s[3], false));
			out.add(strip(quad, lit, s[0], s[1], s[2], s[3], true));
		}
	}

	private static BakedQuad strip(BakedQuad quad, BakedQuad.MaterialInfo info, float s0, float t0, float s1, float t1, boolean back) {
		float[][] corners = {{s0, t0}, {s1, t0}, {s1, t1}, {s0, t1}};
		Vector3fc[] positions = new Vector3fc[4];
		long[] uvs = new long[4];
		for (int i = 0; i < 4; i++) {
			// Ters yüz: köşe sırası tersine döner, böylece arka taraftan bakınca görünür
			float[] c = corners[back ? 3 - i : i];
			positions[i] = position(quad, c[0], c[1]);
			uvs[i] = uv(quad, c[0], c[1]);
		}
		return new BakedQuad(positions[0], positions[1], positions[2], positions[3], uvs[0], uvs[1], uvs[2], uvs[3],
				quad.direction(), info);
	}

	/** Yüzün içindeki (s, t) noktası: köşeler p0 (0,0), p1 (1,0), p2 (1,1), p3 (0,1) sırasıyla. */
	private static Vector3fc position(BakedQuad quad, float s, float t) {
		Vector3f result = new Vector3f();
		add(result, quad.position0(), (1 - s) * (1 - t));
		add(result, quad.position1(), s * (1 - t));
		add(result, quad.position2(), s * t);
		add(result, quad.position3(), (1 - s) * t);
		return result;
	}

	private static void add(Vector3f result, Vector3fc point, float weight) {
		result.add(point.x() * weight, point.y() * weight, point.z() * weight);
	}

	private static long uv(BakedQuad quad, float s, float t) {
		float w0 = (1 - s) * (1 - t);
		float w1 = s * (1 - t);
		float w2 = s * t;
		float w3 = (1 - s) * t;
		float u = UVPair.unpackU(quad.packedUV0()) * w0 + UVPair.unpackU(quad.packedUV1()) * w1
				+ UVPair.unpackU(quad.packedUV2()) * w2 + UVPair.unpackU(quad.packedUV3()) * w3;
		float v = UVPair.unpackV(quad.packedUV0()) * w0 + UVPair.unpackV(quad.packedUV1()) * w1
				+ UVPair.unpackV(quad.packedUV2()) * w2 + UVPair.unpackV(quad.packedUV3()) * w3;
		return UVPair.pack(u, v);
	}

	private record CagePart(Map<Direction, List<BakedQuad>> quads, boolean ambientOcclusion, Material.Baked particle, int flags)
			implements BlockStateModelPart {
		@Override
		public List<BakedQuad> getQuads(Direction direction) {
			// Yönsüz (elenmeyen) dörtgen yok: kafesin her parçası bir yüze aittir
			return direction == null ? List.of() : quads.get(direction);
		}

		@Override
		public boolean useAmbientOcclusion() {
			return ambientOcclusion;
		}

		@Override
		public Material.Baked particleMaterial() {
			return particle;
		}

		@Override
		public int materialFlags() {
			return flags;
		}
	}

	private record CageModel(CagePart part, Material.Baked particle, int flags, boolean cage) implements BlockStateModel {
		/** Konumlu yol (vanilla ve Sodium): yüzeyin en üst katmanı istenirse hiç çizilmez. */
		@Override
		public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
				Predicate<Direction> cullTest) {
			if (cage && XRayModule.hideSurface() && isTopmost(level, pos)) {
				return;
			}
			BlockStateModel.super.emitQuads(emitter, level, pos, state, random, cullTest);
		}

		@Override
		public void collectParts(RandomSource random, List<BlockStateModelPart> out) {
			out.add(part);
		}

		@Override
		public Material.Baked particleMaterial() {
			return particle;
		}

		@Override
		public int materialFlags() {
			return flags;
		}
	}

	/**
	 * Oyun, dolu bir komşuya yaslanan yüzü çizmez; taşın içindeki cevher bu yüzden kafeslerin arasından görünmezdi. Kafes
	 * komşuya bakan yüzlerin elenmesi kaldırılır. Işık komşudan alınır ve taşın içi karanlıktır, bu yüzden o yüzler tam
	 * aydınlık ve gölgesiz çizilir. Aynı cevherlerin birbirine bakan yüzleri elenmeye devam eder.
	 */
	private record ExposedModel(BlockStateModel original) implements BlockStateModel {
		@Override
		public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
				Predicate<Direction> cullTest) {
			emitter.pushTransform(quad -> {
				if (facesCage(level, pos, quad.cullFace())) {
					quad.cullFace(null);
					quad.emissive(true);
					quad.ambientOcclusion(TriState.FALSE);
				}
				return true;
			});
			try {
				original.emitQuads(emitter, level, pos, state, random,
						direction -> !facesCage(level, pos, direction) && cullTest.test(direction));
			} finally {
				emitter.popTransform();
			}
		}

		private static boolean facesCage(BlockAndTintGetter level, BlockPos pos, @Nullable Direction direction) {
			return direction != null && XRayModule.isCage(level.getBlockState(pos.relative(direction)));
		}

		@Override
		public void collectParts(RandomSource random, List<BlockStateModelPart> out) {
			original.collectParts(random, out);
		}

		@Override
		public Material.Baked particleMaterial() {
			return original.particleMaterial();
		}

		@Override
		public int materialFlags() {
			return original.materialFlags();
		}
	}
}
