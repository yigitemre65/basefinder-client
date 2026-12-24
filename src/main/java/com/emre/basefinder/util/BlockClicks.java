package com.emre.basefinder.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Modüllerin bloklara sağ tıklaması: tıklanacak yüz ve nokta gözden atılan ışınla bulunur, yani sunucuya giden sonuç
 * oyuncunun o noktaya bakarken elde edeceği sonuçtur. Bakışı çevirmek çağırana kalır (bkz. {@link Rotations#faceThen}).
 */
public final class BlockClicks {
	/** Işın nişan noktasını bu kadar geçer: bloğun köşegeninden uzun, ortası boş şekillerin arka tarafına da değer. */
	private static final double OVERSHOOT = 2.0;
	/** Yüzün denenecek yerleri (kenardan kenara oran): önce ortası, orası kapalıysa kenarlara yakın yerler. */
	private static final double[] FACE_SPOTS = {0.5, 0.15, 0.85};

	/**
	 * Sağ tıklamaya kendi cevabı olan blok sınıfları (menü, kapı, şalter, çapa...). Liste tutmak yerine sınıfın oyunun
	 * tıklama metotlarını ezip ezmediğine bakılır; oyuna eklenen yeni bloklar ve başka modların blokları da yakalanır.
	 */
	private static final ClassValue<Boolean> HANDLES_CLICKS = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			try {
				for (Class<?> c = type; c != null && c != BlockBehaviour.class; c = c.getSuperclass()) {
					for (Method method : c.getDeclaredMethods()) {
						List<Class<?>> parameters = Arrays.asList(method.getParameterTypes());
						if (method.getReturnType() == InteractionResult.class && parameters.contains(Player.class)
								&& parameters.contains(BlockHitResult.class)) {
							return true;
						}
					}
				}
				return false;
			} catch (LinkageError e) {
				// Başka bir modun eksik bağımlılıklı bloğu: bilinmiyorsa tıklanmasın
				return true;
			}
		}
	};

	private BlockClicks() {
	}

	/**
	 * Var olan bloğa tıklama noktası: gözden bloğun ortasına giden ışının şekle değdiği yer. Orası başka bir bloğun
	 * arkasında kalıyorsa (ör. zemine gömülü bloğun yan yüzü) görünen bir yüz aranır; hiçbiri görünmüyorsa ilk sonuç kalır.
	 *
	 * @return bloğun şekli yoksa (hava, sıvı) null
	 */
	public static @Nullable BlockHitResult onBlock(BlockPos pos) {
		VoxelShape shape = shapeAt(pos);
		if (shape.isEmpty()) {
			return null;
		}
		Vec3 eye = Rotations.eyes();
		BlockHitResult hit = trace(shape, pos, eye, shape.bounds().getCenter().add(Vec3.atLowerCornerOf(pos)));
		if (hit != null && unobstructed(eye, hit)) {
			return hit;
		}
		for (Direction face : Direction.values()) {
			BlockHitResult visible = visibleFace(shape, pos, face, eye);
			if (visible != null) {
				return visible;
			}
		}
		return hit != null ? hit : trace(shape, pos, eye, nearestPartCenter(shape, pos, eye));
	}

	/**
	 * Boş konuma ana eldeki bloğu koymak için tıklama noktası. Konumda çimen, kar gibi üstüne konabilen bir blok varsa o,
	 * yoksa komşulardan birinin bu konuma bakan ve oyuncunun gördüğü yüzü (önce alttaki). Tıklanınca iş yapan bloklar
	 * atlanır: dolu çapanın yüzüne tıklamak onu patlatır. Eldeki eşya önceden seçilmiş olmalı, kural ona göre değişir.
	 *
	 * @return uygun yüz yoksa null
	 */
	public static @Nullable BlockHitResult intoSpace(BlockPos pos) {
		if (!handlesClicks(pos)) {
			BlockHitResult occupant = onBlock(pos);
			if (occupant != null && placesAt(occupant, pos)) {
				return occupant;
			}
		}
		Vec3 eye = Rotations.eyes();
		// Direction sırası aşağıyla başlar: önce zemine tıklanır
		for (Direction side : Direction.values()) {
			BlockPos neighbor = pos.relative(side);
			if (handlesClicks(neighbor)) {
				continue;
			}
			BlockHitResult hit = visibleFace(shapeAt(neighbor), neighbor, side.getOpposite(), eye);
			if (hit != null && placesAt(hit, pos)) {
				return hit;
			}
		}
		return null;
	}

	/** Ana eldeki eşyayla sağ tıklar; oyun işlemi kabul ettiyse el sallanır ve true döner. */
	public static boolean rightClick(BlockHitResult hit) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (!mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit).consumesAction()) {
			return false;
		}
		Swing.interact(player, InteractionHand.MAIN_HAND);
		return true;
	}

	/** İki nokta arasında çarpışması olan blok yok mu? */
	public static boolean clearBetween(Vec3 from, Vec3 to) {
		return firstBlock(from, to).getType() == HitResult.Type.MISS;
	}

	/** Gözden bloğun ortasına uzaklığın karesi. */
	public static double eyeDistanceSq(BlockPos pos) {
		return Rotations.eyes().distanceToSqr(Vec3.atCenterOf(pos));
	}

	private static VoxelShape shapeAt(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		return mc.level.getBlockState(pos).getShape(mc.level, pos, CollisionContext.of(mc.player));
	}

	private static boolean handlesClicks(BlockPos pos) {
		BlockState state = Minecraft.getInstance().level.getBlockState(pos);
		Block block = state.getBlock();
		return state.is(Blocks.RESPAWN_ANCHOR) || HANDLES_CLICKS.get(block.getClass());
	}

	/** Bu tıklama eldeki bloğu gerçekten bu konuma mı koyar? (Komşu çimense blok çimenin yerine giderdi.) */
	private static boolean placesAt(BlockHitResult hit, BlockPos pos) {
		LocalPlayer player = Minecraft.getInstance().player;
		BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, player.getMainHandItem(), hit);
		return context.canPlace() && context.getClickedPos().equals(pos);
	}

	/** Şeklin verilen yüzünde, gözden bakınca önünde blok olmayan bir nokta; yoksa null. */
	private static @Nullable BlockHitResult visibleFace(VoxelShape shape, BlockPos pos, Direction face, Vec3 eye) {
		if (shape.isEmpty()) {
			return null;
		}
		AABB box = shape.bounds().move(pos);
		for (double u : FACE_SPOTS) {
			for (double v : FACE_SPOTS) {
				BlockHitResult hit = trace(shape, pos, eye, facePoint(box, face, u, v));
				if (hit != null && !hit.isInside() && hit.getDirection() == face && unobstructed(eye, hit)) {
					return hit;
				}
			}
		}
		return null;
	}

	/** Kutunun bir yüzündeki nokta; u ve v yüzün öteki iki eksenindeki orandır. */
	private static Vec3 facePoint(AABB box, Direction face, double u, double v) {
		double end = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0 : 0.0;
		return switch (face.getAxis()) {
			case X -> pointIn(box, end, u, v);
			case Y -> pointIn(box, u, end, v);
			case Z -> pointIn(box, u, v, end);
		};
	}

	private static Vec3 pointIn(AABB box, double x, double y, double z) {
		return new Vec3(box.minX + box.getXsize() * x, box.minY + box.getYsize() * y, box.minZ + box.getZsize() * z);
	}

	/** Çok parçalı şeklin göze en yakın parçasının ortası: oraya giden ışın şekle kesin değer. */
	private static Vec3 nearestPartCenter(VoxelShape shape, BlockPos pos, Vec3 eye) {
		return shape.toAabbs().stream()
				.map(part -> part.move(pos).getCenter())
				.min(Comparator.comparingDouble(eye::distanceToSqr))
				.orElseThrow();
	}

	/** Gözden nişan noktasına (ve biraz ötesine) giden ışının şekle ilk değdiği yer. */
	private static @Nullable BlockHitResult trace(VoxelShape shape, BlockPos pos, Vec3 eye, Vec3 aim) {
		Vec3 way = aim.subtract(eye);
		double length = way.length();
		// Göz tam nişan noktasındaysa yön yoktur; şeklin içinde olduğu için herhangi bir yön olur
		Vec3 direction = length < 1.0E-3 ? new Vec3(0.0, -1.0, 0.0) : way.scale(1.0 / length);
		return shape.clip(eye, eye.add(direction.scale(length + OVERSHOOT)), pos);
	}

	/** Gözle tıklama noktası arasında başka blok yok mu? (Bloğun kendi çarpışması şeklinden taşabilir, o sayılmaz.) */
	private static boolean unobstructed(Vec3 eye, BlockHitResult hit) {
		BlockHitResult first = firstBlock(eye, hit.getLocation());
		return first.getType() == HitResult.Type.MISS || first.getBlockPos().equals(hit.getBlockPos());
	}

	private static BlockHitResult firstBlock(Vec3 from, Vec3 to) {
		Minecraft mc = Minecraft.getInstance();
		return mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
	}
}
