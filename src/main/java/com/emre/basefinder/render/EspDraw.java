package com.emre.basefinder.render;

import com.emre.basefinder.gui.GlassHud;
import net.minecraft.client.Camera;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Vector3fc;

/**
 * ESP modüllerinin ortak çizim yardımcıları.
 * Her şey setAlwaysOnTop ile çizilir: derinlik testi kapalıdır, yani duvar arkasından görünür.
 *
 * Modüller sadece "şurada şu renkte bir kutu var" der; nasıl görüneceğine burası karar verir, böylece bütün
 * özellikler aynı kurallarla çizilir:
 * - Ekranın dışında kalanlar (arkada ya da yanlarda) hiç üretilmez (bkz. beginFrame, isVisible).
 * - Ekranda küçük görünen kutular sadeleşir: dolgusu solar, çizgisi incelir (bkz. detail).
 * - Koyu renkler okunur seviyeye açılır (bkz. legible).
 *
 * Sis sorunu: oyunun çizgi shader'ı her çizgiye mesafesine göre sis uygular; uzaktaki kutular kendi rengini
 * kaybedip sis rengine (gündüz beyazımsı) döner. Shader'a dokunmadan çözmek için uzaktaki her şey kameraya doğru
 * "çekilerek" çizilir: nokta, kameradan geçen aynı ışın üzerinde NEAR_SHELL mesafesine taşınır ve boyutu aynı oranda
 * küçültülür. Kamera merkezli ölçekleme perspektifi değiştirmez, yani ekrandaki görüntü piksel piksel aynıdır;
 * tek fark shader'ın gördüğü mesafedir. Derinlik testi kapalı olduğu için öne çekmenin başka bir etkisi olmaz.
 */
public final class EspDraw {
	private static final int FILL_ALPHA = 0x28;
	private static final float BOX_LINE_WIDTH = 1.5F;
	/** Bundan uzaktaki çizimler bu mesafeye çekilir. Normal sis bu kadar yakında başlamaz. */
	private static final double NEAR_SHELL = 6.0;
	/** Kamera kutunun içinde ya da dibindeyse çekme yapılmaz: yakın yüzler near plane'in arkasına düşerdi. */
	private static final double INSIDE_MARGIN = 1.0;
	/** Etiketin kutunun üstünden yüksekliği (blok). */
	private static final double LABEL_GAP = 0.2;
	/** Köşeli kutunun ince kenarlarının ve dolgusunun köşelere göre gücü. */
	private static final float EDGE_STRENGTH = 0.38F;
	private static final int TARGET_FILL_ALPHA = 0x1C;
	/** Köşe çizgisi kenarın bu kadarını, büyük base'lerde en fazla bu kadar bloğu kaplar. */
	private static final double CORNER_FRACTION = 0.24;
	private static final double CORNER_MAX = 2.5;
	/** Bir karede en fazla bu kadar köşeli kutu ve geçişli yön çizgisi; fazlası sade çizilir. */
	private static final int MAX_CORNERED = 120;
	private static final int MAX_GRADIENT_TRACERS = 60;
	private static final int TRACER_PARTS = 6;
	private static final int TRACER_START_ALPHA = 0x10;
	private static final double BEHIND_MARGIN = 2.0;
	/** Vurgulu çizgiler kameranın bu kadar önünde kırpılır (near plane'in biraz ötesi). */
	private static final double LINE_NEAR_CLIP = 0.5;
	/** Görüş konisi testinde kutulara bırakılan pay: kalın çizgiler ve yuvarlama hatası kenarda kırpılmasın. */
	private static final float VIEW_MARGIN = 0.5F;
	/**
	 * Uzak düzlem test edilmez: uzaktaki çizimler kameraya çekilerek (bkz. pull) çizildiği için oyunun görüş
	 * mesafesinin ötesindeki bir kutu da ekranda görünür.
	 */
	private static final int VIEW_PLANES = FrustumIntersection.PLANE_MASK_NX | FrustumIntersection.PLANE_MASK_PX
			| FrustumIntersection.PLANE_MASK_NY | FrustumIntersection.PLANE_MASK_PY | FrustumIntersection.PLANE_MASK_NZ;

	/**
	 * Görünür boyut = kutunun köşegeni / kameraya uzaklığı (kabaca ekranda kapladığı açı).
	 * Bu değerin üstündeki kutular tam ayrıntıyla çizilir: 1 blokluk kutu için ~29 blok, bir oyuncu için ~33 blok.
	 */
	private static final double FULL_DETAIL_SIZE = 0.06;
	/**
	 * Bu değerin altında dolgu hiç çizilmez (1 blokluk kutu için ~87 blok). Uzaktaki kutu ekranda birkaç pikseldir;
	 * dolgusu ayırt edilmez, üst üste binen onlarcası ise tek bir leke olur. Dolgusuz kutu yarı yarıya az geometri üretir.
	 */
	private static final double OUTLINE_ONLY_SIZE = 0.02;
	/** En küçük görünen kutuda çizgi kalınlığının düşeceği oran. */
	private static final float MIN_WIDTH_FACTOR = 0.5F;
	/** Çizgi bundan inceltilmez; daha incesi yüksek çözünürlükte kaybolur. */
	private static final float MIN_LINE_WIDTH = 1.0F;
	/** Bundan az saydamlıktaki dolgu görünmez; çizmeye değmez. */
	private static final int MIN_FILL_ALPHA = 6;
	/**
	 * Renklerin en düşük parlaklığı (0-255). Mağara ve Nether karanlıktır: koyu mor, kahverengi ya da (Block ESP'nin
	 * bloğun harita renginden türettiği) siyaha yakın renkler arka planda kaybolur.
	 */
	private static final int MIN_LUMINANCE = 110;
	/** Yön çizgileri hafif saydamdır: ekranın ortasında toplandıkları için opak çizildiklerinde görüşü kapatırlar. */
	private static final int TRACER_ALPHA = 0xC8;

	/** Mesafeyle soluklaşma bu uzaklıkta başlar ve FADE_END'de en soluk haline varır. */
	private static final double FADE_START = 24.0;
	private static final double FADE_END = 120.0;
	private static final double FAR_VISIBILITY = 0.5;
	/** Nişangaha bu açıdan (12 derece) yakın olanlar tam belirgin, 40 dereceden uzak olanlar en soluk çizilir. */
	private static final double FOCUS_INNER_COSINE = Math.cos(Math.toRadians(12.0));
	private static final double FOCUS_OUTER_COSINE = Math.cos(Math.toRadians(40.0));
	private static final double EDGE_VISIBILITY = 0.45;
	/** Çizgiler bundan saydam olmaz: daha soluğu hiç görünmez ve bilgi kaybolur. */
	private static final int MIN_STROKE_ALPHA = 80;

	/** Bu karenin kamerası; beginFrame çağrılmadıysa arkada kalanlar ayıklanmaz. */
	private static boolean frameKnown;
	private static double cameraX;
	private static double cameraY;
	private static double cameraZ;
	private static double forwardX;
	private static double forwardY;
	private static double forwardZ;
	/** Bu karenin görüş konisi; kamera merkezli koordinatlarla (kutu - kamera) sorulur. */
	private static final FrustumIntersection FRUSTUM = new FrustumIntersection();

	/** Ekran çözünürlüğüne göre kalınlık çarpanı; her karede yenilenir. */
	private static float lineScale = 1.0F;
	private static int cornered;
	private static int gradientTracers;

	private EspDraw() {
	}

	/**
	 * Her karede, modüller çizime başlamadan önce çağrılır. Kameranın bakış yönü burada saklanır ki her çizim
	 * çağrısı "bu kameranın arkasında mı" sorusunu kendisi cevaplasın; modüllerin tek tek kontrol etmesi gerekmez.
	 */
	public static void beginFrame(Camera camera) {
		Vec3 position = camera.position();
		Vector3fc forward = camera.forwardVector();
		cameraX = position.x;
		cameraY = position.y;
		cameraZ = position.z;
		forwardX = forward.x();
		forwardY = forward.y();
		forwardZ = forward.z();
		frameKnown = true;
		cornered = 0;
		lineScale = GlassHud.lineScale();
		gradientTracers = 0;
		WorldTags.clear();
		// HUD bu karenin matrisiyle dünyaya asılı kartlar çizer (bkz. Projector); görüş konisi de aynı matristen kurulur
		Projector.capture(camera);
		FRUSTUM.set(Projector.viewProjection(), false);
	}

	/**
	 * Kutu tamamen kameranın arkasındaki yarı uzayda mı? Arkadaki kutular zaten ekrana düşmez; onları hiç üretmemek
	 * her karede işlenen gizmo sayısını kabaca yarıya indirir. Pay sayesinde kameranın hemen yanındakiler elenmez.
	 */
	public static boolean isBehind(Camera camera, AABB box) {
		Vec3 cameraPos = camera.position();
		Vector3fc forward = camera.forwardVector();
		Vec3 center = box.getCenter();
		double depth = (center.x - cameraPos.x) * forward.x() + (center.y - cameraPos.y) * forward.y()
				+ (center.z - cameraPos.z) * forward.z();
		return depth < -(BEHIND_MARGIN + 0.5 * diagonal(box));
	}

	private static boolean isBehind(AABB box) {
		if (!frameKnown) {
			return false;
		}
		double depth = ((box.minX + box.maxX) * 0.5 - cameraX) * forwardX + ((box.minY + box.maxY) * 0.5 - cameraY) * forwardY
				+ ((box.minZ + box.maxZ) * 0.5 - cameraZ) * forwardZ;
		// Merkez arkada olsa bile büyük bir kutunun köşesi önde olabilir: yarı köşegen kadar pay bırak
		return depth < -(BEHIND_MARGIN + 0.5 * diagonal(box));
	}

	/**
	 * Kutu bu karede ekrana düşüyor mu? Arkadakiler kadar ekranın sağında, solunda, üstünde ve altında kalanlar da
	 * elenir; geniş bir ESP'de üretilen gizmo'ların çoğu bunlardır.
	 *
	 * @param margin kutunun her yönüne eklenen pay (blok); kutunun üstündeki yazı gibi dışa taşan çizimler için
	 */
	public static boolean isVisible(AABB box, double margin) {
		if (!frameKnown) {
			return true;
		}
		float pad = VIEW_MARGIN + (float) margin;
		return FRUSTUM.intersectAab(
				(float) (box.minX - cameraX) - pad, (float) (box.minY - cameraY) - pad, (float) (box.minZ - cameraZ) - pad,
				(float) (box.maxX - cameraX) + pad, (float) (box.maxY - cameraY) + pad, (float) (box.maxZ - cameraZ) + pad,
				VIEW_PLANES) < 0;
	}

	public static boolean isVisible(AABB box) {
		return isVisible(box, 0.0);
	}

	/**
	 * Chunk'ın sütunu kameraya yatayda menzilden yakın mı? Chunk başına isabet listesi tutan ESP'ler her karede önce
	 * buna bakar: menzil dışındaki chunk'ın isabetleri tek tek mesafe hesabına girmez. Yatay mesafe gerçek mesafeden
	 * büyük olamayacağı için hiçbir görünür isabet elenmez.
	 */
	public static boolean chunkInRange(long chunkKey, Vec3 cameraPos, double range) {
		double minX = ChunkPos.getX(chunkKey) * 16.0;
		double minZ = ChunkPos.getZ(chunkKey) * 16.0;
		double dx = Math.max(0.0, Math.max(minX - cameraPos.x, cameraPos.x - (minX + 16.0)));
		double dz = Math.max(0.0, Math.max(minZ - cameraPos.z, cameraPos.z - (minZ + 16.0)));
		return dx * dx + dz * dz <= range * range;
	}

	/** Kamera kutunun içinde ya da dibinde mi? (box.inflate(INSIDE_MARGIN).contains ile aynı, nesne üretmeden) */
	private static boolean isNear(AABB box, Vec3 cameraPos) {
		return cameraPos.x >= box.minX - INSIDE_MARGIN && cameraPos.x < box.maxX + INSIDE_MARGIN
				&& cameraPos.y >= box.minY - INSIDE_MARGIN && cameraPos.y < box.maxY + INSIDE_MARGIN
				&& cameraPos.z >= box.minZ - INSIDE_MARGIN && cameraPos.z < box.maxZ + INSIDE_MARGIN;
	}

	private static boolean isBehind(Vec3 point) {
		return frameKnown
				&& (point.x - cameraX) * forwardX + (point.y - cameraY) * forwardY + (point.z - cameraZ) * forwardZ < -BEHIND_MARGIN;
	}

	private static double diagonal(AABB box) {
		return Math.sqrt(box.getXsize() * box.getXsize() + box.getYsize() * box.getYsize() + box.getZsize() * box.getZsize());
	}

	/**
	 * Entity'nin bu karedeki kutusu. getBoundingBox() son tick'in konumundadır;
	 * kare arası (partial tick) konuma kaydırılmazsa kutu hareket eden canlının arkasından titreyerek gelir.
	 */
	public static AABB interpolatedBox(Entity entity, float partialTick) {
		return entity.getBoundingBox().move(entity.getPosition(partialTick).subtract(entity.position()));
	}

	/** Çizgili ve yarı saydam dolgulu kutu. */
	public static boolean box(AABB box, int color, Vec3 cameraPos) {
		return box(box, color, BOX_LINE_WIDTH, cameraPos);
	}

	public static boolean box(AABB box, int color, float lineWidth, Vec3 cameraPos) {
		return box(box, color, lineWidth, FILL_ALPHA, cameraPos);
	}

	/**
	 * @param fillAlpha dolgunun saydamlığı (0 = görünmez, 255 = opak)
	 * @return kutu ekrana düştüyse ve çizildiyse true; modüller kare başı sınırlarını buna göre sayar
	 */
	public static boolean box(AABB box, int color, float lineWidth, int fillAlpha, Vec3 cameraPos) {
		boolean near = isNear(box, cameraPos);
		if (!near && !isVisible(box)) {
			return false;
		}
		float visibility = near ? 1.0F : visibility(box, cameraPos);
		int stroke = styled(legible(color), visibility);
		double detail = near ? Double.MAX_VALUE : detail(box, cameraPos);
		float width = scaledWidth(lineWidth, detail);
		int alpha = (int) (fillAlpha * fillFactor(detail) * EspStyle.fill * visibility);
		GizmoStyle style = alpha < MIN_FILL_ALPHA
				? GizmoStyle.stroke(stroke, width)
				: GizmoStyle.strokeAndFill(stroke, width, (stroke & 0x00FFFFFF) | alpha << 24);
		Gizmos.cuboid(near ? box : pull(box, cameraPos), style).setAlwaysOnTop();
		return true;
	}

	/**
	 * Vurgulu kutu: mesafe/odak soluklaşması ve renk yumuşatması uygulanmaz, dolgu uzakta da kalır. Ekranda az sayıda
	 * bulunan ve hemen seçilmesi gereken hedefler (bastion sandıkları gibi) için; kalabalık ESP'lerde kullanma.
	 */
	public static boolean highlightBox(AABB box, int color, float lineWidth, int fillAlpha, Vec3 cameraPos) {
		boolean near = isNear(box, cameraPos);
		if (!near && !isVisible(box)) {
			return false;
		}
		int stroke = legible(color) | 0xFF000000;
		GizmoStyle style = GizmoStyle.strokeAndFill(stroke, Math.max(MIN_LINE_WIDTH, lineWidth * lineScale), (stroke & 0x00FFFFFF) | fillAlpha << 24);
		Gizmos.cuboid(near ? box : pull(box, cameraPos), style).setAlwaysOnTop();
		return true;
	}

	/** İçi boş çerçeve: köşeleri parlak ve kalın, aradaki kenarları ince ve soluk. */
	public static boolean frame(AABB box, int color, float lineWidth, Vec3 cameraPos) {
		return cornered(box, color, lineWidth, 0, cameraPos);
	}

	/** Hedef kutusu (oyuncu, mob): {@link #frame} gibi köşeli, içi çok hafif renkli. */
	public static boolean target(AABB box, int color, Vec3 cameraPos) {
		return cornered(box, color, 2.5F, TARGET_FILL_ALPHA, cameraPos);
	}

	private static boolean cornered(AABB box, int color, float lineWidth, int fillAlpha, Vec3 cameraPos) {
		boolean near = isNear(box, cameraPos);
		if (!near && !isVisible(box)) {
			return false;
		}
		float visibility = near ? 1.0F : visibility(box, cameraPos);
		int stroke = styled(legible(color), visibility);
		double detail = near ? Double.MAX_VALUE : detail(box, cameraPos);
		float width = scaledWidth(lineWidth, detail);
		boolean corners = detail > OUTLINE_ONLY_SIZE && cornered++ < MAX_CORNERED;
		int edge = corners ? stroke & 0x00FFFFFF | Math.round((stroke >>> 24) * EDGE_STRENGTH) << 24 : stroke;
		float edgeWidth = corners ? Math.max(MIN_LINE_WIDTH, width * 0.5F) : width;
		int alpha = (int) (fillAlpha * fillFactor(detail) * EspStyle.fill * visibility);
		AABB drawn = near ? box : pull(box, cameraPos);
		Gizmos.cuboid(drawn, alpha < MIN_FILL_ALPHA ? GizmoStyle.stroke(edge, edgeWidth)
				: GizmoStyle.strokeAndFill(edge, edgeWidth, stroke & 0x00FFFFFF | alpha << 24)).setAlwaysOnTop();
		if (corners) {
			// Küçültülen kutuda köşe uzunluğu da aynı oranda küçülür
			double shrink = drawn.getXsize() / Math.max(1.0E-6, box.getXsize());
			double x = cornerLength(drawn.getXsize(), shrink), y = cornerLength(drawn.getYsize(), shrink), z = cornerLength(drawn.getZsize(), shrink);
			for (int corner = 0; corner < 8; corner++) {
				boolean right = (corner & 1) != 0, upper = (corner & 2) != 0, back = (corner & 4) != 0;
				Vec3 point = new Vec3(right ? drawn.maxX : drawn.minX, upper ? drawn.maxY : drawn.minY, back ? drawn.maxZ : drawn.minZ);
				Gizmos.line(point, point.add(right ? -x : x, 0, 0), stroke, width).setAlwaysOnTop();
				Gizmos.line(point, point.add(0, upper ? -y : y, 0), stroke, width).setAlwaysOnTop();
				Gizmos.line(point, point.add(0, 0, back ? -z : z), stroke, width).setAlwaysOnTop();
			}
		}
		return true;
	}

	private static double cornerLength(double edge, double shrink) {
		return Math.min(edge * CORNER_FRACTION, CORNER_MAX * shrink);
	}

	/**
	 * Verilen renk ve kalınlıkta düz çizgi. Rengin tonu açılmaz (ör. can çubuğunun koyu, boş kısmı koyu kalır);
	 * sadece ortak görünüm ayarları (opaklık, canlılık, kalınlık) uygulanır.
	 */
	public static void line(Vec3 start, Vec3 end, int color, float width, Vec3 cameraPos) {
		// Çizginin iki ucu ekranın farklı yerlerinde olabilir; odak hesabı uzak uca göre yapılır
		int styled = styled(color, visibility(end.x, end.y, end.z, cameraPos));
		Gizmos.line(pull(start, cameraPos), pull(end, cameraPos), styled, Math.max(MIN_LINE_WIDTH, width * EspStyle.thickness * lineScale)).setAlwaysOnTop();
	}

	/**
	 * Vurgulu çizgi: soluklaşma ve renk yumuşatması uygulanmaz, rengin kendi saydamlığı kullanılır. Uzun çizgiler (alan sınırı, chunk
	 * ızgarası) için: kameranın arkasına uzanan kısım önce kırpılır, sonra uçlar kameraya çekilir. Kırpmadan çekilirse
	 * arkadaki uç ışını boyunca başka bir yere taşınır ve ekrandaki çizgi kayar.
	 */
	public static void highlightLine(Vec3 start, Vec3 end, int color, float width, Vec3 cameraPos) {
		if (frameKnown) {
			double startDepth = depth(start);
			double endDepth = depth(end);
			if (startDepth < LINE_NEAR_CLIP && endDepth < LINE_NEAR_CLIP) {
				return;
			}
			if (startDepth < LINE_NEAR_CLIP) {
				start = start.lerp(end, (LINE_NEAR_CLIP - startDepth) / (endDepth - startDepth));
			} else if (endDepth < LINE_NEAR_CLIP) {
				end = end.lerp(start, (LINE_NEAR_CLIP - endDepth) / (startDepth - endDepth));
			}
		}
		Gizmos.line(pull(start, cameraPos), pull(end, cameraPos), legible(color), Math.max(MIN_LINE_WIDTH, width * lineScale)).setAlwaysOnTop();
	}

	/**
	 * Vurgulu yatay daire (yere yatık halka ya da disk); soluklaşma yok. Uzaktaysa merkezi ve yarıçapı birlikte
	 * kameraya çekilir (ekrandaki görüntü aynı kalır, bkz. pull).
	 *
	 * @param fill dolgu rengi; alfası 0 ise yalnızca çizgi çizilir
	 */
	public static void highlightCircle(Vec3 center, float radius, int stroke, float width, int fill, Vec3 cameraPos) {
		AABB bounds = new AABB(center.x - radius, center.y, center.z - radius, center.x + radius, center.y, center.z + radius);
		boolean near = isNear(bounds, cameraPos);
		if (!near && !isVisible(bounds)) {
			return;
		}
		float lineWidth = Math.max(MIN_LINE_WIDTH, width * lineScale);
		GizmoStyle style = fill >>> 24 == 0 ? GizmoStyle.stroke(legible(stroke), lineWidth) : GizmoStyle.strokeAndFill(legible(stroke), lineWidth, fill);
		double factor = near ? 1.0 : pullFactor(center.distanceTo(cameraPos) + radius);
		Gizmos.circle(scaleAround(center, cameraPos, factor), (float) (radius * factor), style).setAlwaysOnTop();
	}

	/**
	 * Vurgulu dolgulu dörtgen (ör. ışıltı perdesi); soluklaşma yok, rengin kendi saydamlığı kullanılır. Dört köşe aynı
	 * oranla kameraya çekilir; bu yüzden yüzey kısa tutulmalı (bir chunk kenarı kadar).
	 */
	public static void highlightQuad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int fill, Vec3 cameraPos) {
		AABB bounds = new AABB(Math.min(Math.min(a.x, b.x), Math.min(c.x, d.x)), Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y)),
				Math.min(Math.min(a.z, b.z), Math.min(c.z, d.z)), Math.max(Math.max(a.x, b.x), Math.max(c.x, d.x)),
				Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y)), Math.max(Math.max(a.z, b.z), Math.max(c.z, d.z)));
		boolean near = isNear(bounds, cameraPos);
		if (!near && !isVisible(bounds)) {
			return;
		}
		double factor = near ? 1.0 : pullFactor(Math.max(Math.max(a.distanceTo(cameraPos), b.distanceTo(cameraPos)),
				Math.max(c.distanceTo(cameraPos), d.distanceTo(cameraPos))));
		Gizmos.rect(scaleAround(a, cameraPos, factor), scaleAround(b, cameraPos, factor), scaleAround(c, cameraPos, factor),
				scaleAround(d, cameraPos, factor), GizmoStyle.fill(fill)).setAlwaysOnTop();
	}

	private static Vec3 scaleAround(Vec3 point, Vec3 cameraPos, double factor) {
		return factor == 1.0 ? point : cameraPos.add(point.subtract(cameraPos).scale(factor));
	}

	/** Noktanın kameranın bakış yönündeki uzaklığı (arkadaysa negatif). */
	private static double depth(Vec3 point) {
		return (point.x - cameraX) * forwardX + (point.y - cameraY) * forwardY + (point.z - cameraZ) * forwardZ;
	}

	/** Çizgi tam kameradan başlarsa near plane tarafından kırpılır; biraz ileriden başlatılır. */
	public static Vec3 tracerStart(Camera camera) {
		Vector3fc forward = camera.forwardVector();
		return camera.position().add(forward.x() * 2.0, forward.y() * 2.0, forward.z() * 2.0);
	}

	/**
	 * Ekranın ortasından hedefe yön çizgisi: nişangahın yanında neredeyse görünmez, hedefe yaklaştıkça belirginleşir.
	 * Hedef arkada olsa da çizilir: hangi yöne dönüleceğini o gösterir.
	 */
	public static void tracer(Vec3 start, Vec3 target, int color, float width, Vec3 cameraPos) {
		int rgb = legible(color) & 0x00FFFFFF;
		if (gradientTracers++ >= MAX_GRADIENT_TRACERS) {
			line(start, target, rgb | TRACER_ALPHA / 2 << 24, width, cameraPos);
			return;
		}
		float visibility = visibility(target.x, target.y, target.z, cameraPos) * EspStyle.opacity;
		int tone = desaturate(rgb);
		float thickness = Math.max(MIN_LINE_WIDTH, width * EspStyle.thickness * lineScale);
		Vec3 from = pull(start, cameraPos), to = pull(target, cameraPos), last = from;
		for (int i = 1; i <= TRACER_PARTS; i++) {
			float t = i / (float) TRACER_PARTS;
			Vec3 next = from.lerp(to, t);
			int alpha = Math.round(Mth.lerp(t * t, TRACER_START_ALPHA, TRACER_ALPHA) * visibility);
			Gizmos.line(last, next, tone | alpha << 24, thickness).setAlwaysOnTop();
			last = next;
		}
	}

	/** Kutunun hemen üstünde küçük etiket. @param health can oranı; eksi ise çubuk çizilmez */
	public static void label(String title, String info, AABB box, Vec3 cameraPos, int color, float health) {
		tag(title, info, new Vec3((box.minX + box.maxX) * 0.5, box.maxY + LABEL_GAP, (box.minZ + box.maxZ) * 0.5), color, false, health, cameraPos);
	}

	/** Dünyadaki bir yerin (base, waypoint, hedef) etiketi. @param strong adı kalın, kenarı kendi renginde */
	public static void label(String title, String info, Vec3 pos, int color, boolean strong, Vec3 cameraPos) {
		tag(title, info, pos, color, strong, -1.0F, cameraPos);
	}

	private static void tag(String title, String info, Vec3 pos, int color, boolean strong, float health, Vec3 cameraPos) {
		if (!isBehind(pos)) {
			// Yazı okunmak içindir: soluklaşma ayarları açıkken bile yarıdan fazla silinmez
			float alpha = Math.max(0.6F, visibility(pos.x, pos.y, pos.z, cameraPos)) * (color >>> 24) / 255.0F;
			WorldTags.add(title, info, pos, pos.distanceTo(cameraPos), desaturate(legible(color)), strong, health, alpha);
		}
	}

	/**
	 * Bir çizimin ne kadar belirgin olacağı (0-1): uzaktakiler ve nişangahtan uzaktakiler soluklaşır.
	 * Ekrandaki onlarca kutunun hepsi aynı güçte çizilirse hiçbiri öne çıkmaz ve göz hepsini birden taramaya çalışır;
	 * bakılan yöndeki ve yakındaki birkaçı belirgin, gerisi soluk olunca ekran sakinleşir ve bilgi kaybolmaz.
	 *
	 * Kamera kutunun içindeyse soluklaştırılmaz; o durumu çağıran ayırır (bkz. isNear).
	 */
	private static float visibility(AABB box, Vec3 cameraPos) {
		return visibility((box.minX + box.maxX) * 0.5, (box.minY + box.maxY) * 0.5, (box.minZ + box.maxZ) * 0.5, cameraPos);
	}

	private static float visibility(double x, double y, double z, Vec3 cameraPos) {
		double dx = x - cameraPos.x;
		double dy = y - cameraPos.y;
		double dz = z - cameraPos.z;
		double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		float visibility = 1.0F;
		if (EspStyle.distanceFade) {
			visibility = Math.min(visibility, (float) Mth.lerp(Mth.clamp((distance - FADE_START) / (FADE_END - FADE_START), 0.0, 1.0), 1.0, FAR_VISIBILITY));
		}
		if (EspStyle.focus && frameKnown && distance > 1.0E-3) {
			// Bakış yönü ile hedefin yönü arasındaki açının kosinüsü: 1 tam karşıda, küçüldükçe kenara kayar
			double cosine = (dx * forwardX + dy * forwardY + dz * forwardZ) / distance;
			// İki soluklaştırma çarpılmaz, güçlü olanı geçerlidir: hem uzak hem kenarda olan kutu görünmez olmasın
			visibility = Math.min(visibility, (float) Mth.lerp(Mth.clamp((FOCUS_INNER_COSINE - cosine) / (FOCUS_INNER_COSINE - FOCUS_OUTER_COSINE), 0.0, 1.0), 1.0, EDGE_VISIBILITY));
		}
		return visibility;
	}

	/** Rengi ortak görünüm ayarlarına göre soluklaştırır ve saydamlaştırır; rengin kendi saydamlığı korunup çarpılır. */
	private static int styled(int color, float visibility) {
		int alpha = Math.max(MIN_STROKE_ALPHA, Math.round((color >>> 24) * EspStyle.opacity * visibility));
		return desaturate(color) & 0x00FFFFFF | alpha << 24;
	}

	/** Rengi kendi gri tonuna doğru çeker; parlaklığı aynı kalır, sadece "bağırması" azalır. */
	private static int desaturate(int color) {
		float saturation = EspStyle.saturation;
		if (saturation >= 1.0F) {
			return color;
		}
		int red = color >> 16 & 0xFF;
		int green = color >> 8 & 0xFF;
		int blue = color & 0xFF;
		double gray = 0.2126 * red + 0.7152 * green + 0.0722 * blue;
		red = (int) Math.round(gray + (red - gray) * saturation);
		green = (int) Math.round(gray + (green - gray) * saturation);
		blue = (int) Math.round(gray + (blue - gray) * saturation);
		return color & 0xFF000000 | red << 16 | green << 8 | blue;
	}

	/**
	 * Rengi, parlaklığı MIN_LUMINANCE'ın altındaysa beyaza doğru açar; tonu korunur, saydamlığı değişmez.
	 * Yeterince parlak renklere dokunulmaz.
	 */
	public static int legible(int color) {
		int red = color >> 16 & 0xFF;
		int green = color >> 8 & 0xFF;
		int blue = color & 0xFF;
		// Algılanan parlaklık: göz yeşile en duyarlı, maviye en az duyarlıdır
		double luminance = 0.2126 * red + 0.7152 * green + 0.0722 * blue;
		if (luminance >= MIN_LUMINANCE) {
			return color;
		}
		double lift = (MIN_LUMINANCE - luminance) / (255.0 - luminance);
		red += (int) Math.round((255 - red) * lift);
		green += (int) Math.round((255 - green) * lift);
		blue += (int) Math.round((255 - blue) * lift);
		return color & 0xFF000000 | red << 16 | green << 8 | blue;
	}

	/**
	 * Kutunun görünür boyutu (köşegen / uzaklık). Mesafe yerine bu kullanılır ki büyük kutular (base çerçevesi,
	 * chunk karesi) uzakta da ayrıntılı kalsın, küçükler (yerdeki eşya) yakında bile sade çizilsin.
	 */
	private static double detail(AABB box, Vec3 cameraPos) {
		return diagonal(box) / Math.sqrt(box.distanceToSqr(cameraPos));
	}

	/** Dolgunun ne kadarı kalsın: FULL_DETAIL_SIZE ve üstünde 1, OUTLINE_ONLY_SIZE ve altında 0. */
	private static double fillFactor(double detail) {
		return Mth.clamp((detail - OUTLINE_ONLY_SIZE) / (FULL_DETAIL_SIZE - OUTLINE_ONLY_SIZE), 0.0, 1.0);
	}

	private static float scaledWidth(float width, double detail) {
		float factor = (float) Mth.clamp(detail / FULL_DETAIL_SIZE, MIN_WIDTH_FACTOR, 1.0);
		// Zaten ince istenen çizgi (ör. eşya kutusu) olduğu gibi kalır
		return Math.max(Math.min(width, MIN_LINE_WIDTH), width * factor * EspStyle.thickness * lineScale);
	}

	private static double pullFactor(double distance) {
		return distance <= NEAR_SHELL ? 1.0 : NEAR_SHELL / distance;
	}

	private static Vec3 pull(Vec3 point, Vec3 cameraPos) {
		double factor = pullFactor(point.distanceTo(cameraPos));
		return factor == 1.0 ? point : cameraPos.add(point.subtract(cameraPos).scale(factor));
	}

	/** Kutuyu, en uzak köşesi NEAR_SHELL içinde kalacak şekilde kamera merkezli küçültür. */
	private static AABB pull(AABB box, Vec3 cameraPos) {
		double farX = Math.max(Math.abs(box.minX - cameraPos.x), Math.abs(box.maxX - cameraPos.x));
		double farY = Math.max(Math.abs(box.minY - cameraPos.y), Math.abs(box.maxY - cameraPos.y));
		double farZ = Math.max(Math.abs(box.minZ - cameraPos.z), Math.abs(box.maxZ - cameraPos.z));
		double factor = pullFactor(Math.sqrt(farX * farX + farY * farY + farZ * farZ));
		if (factor == 1.0) {
			return box;
		}
		return new AABB(
				cameraPos.x + (box.minX - cameraPos.x) * factor, cameraPos.y + (box.minY - cameraPos.y) * factor,
				cameraPos.z + (box.minZ - cameraPos.z) * factor, cameraPos.x + (box.maxX - cameraPos.x) * factor,
				cameraPos.y + (box.maxY - cameraPos.y) * factor, cameraPos.z + (box.maxZ - cameraPos.z) * factor);
	}
}
