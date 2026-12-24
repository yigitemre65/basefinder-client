package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.printer.Predictions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Kamerayı oyuncudan ayırıp serbestçe uçurur; oyuncu olduğu yerde kalır.
 *
 * Oyuncuya ve sunucuya hiçbir hareket gönderilmez, sadece görüntünün nereden çizildiği değişir:
 * - KeyboardInputMixin: hareket tuşlarını oyuncudan alıp buraya verir.
 * - MouseHandlerMixin: fare hareketini oyuncunun bakışı yerine kameraya uygular.
 * - CameraMixin: her karede kamerayı buradaki konuma/açıya taşır.
 * - MinecraftMixin: yerleştirme/saldırıyı engeller (oyuncunun nereye baktığını göremezsin). "Sol tıkla kazmaya devam et" açıksa
 *   sol tuş basılıyken oyuncu kendi baktığı bloğu kazmaya devam eder; kazılan blok dünyada çerçeveyle gösterilir.
 *
 * Mixin'ler statik metotlara eriştiği için kamera durumu statiktir; hepsi ana thread'de çalışır.
 */
public class FreecamModule extends Module {
	/** Entity.turn ile aynı çarpan: fare hassasiyeti normal bakışla aynı hissettirir. */
	private static final float TURN_SCALE = 0.15F;
	private static final double SPEED_PER_LEVEL = 0.15;
	private static final double SPRINT_MULTIPLIER = 2.5;

	private static boolean active;
	private static double x;
	private static double y;
	private static double z;
	private static double prevX;
	private static double prevY;
	private static double prevZ;
	private static float yaw;
	private static float pitch;
	private static Input input = Input.EMPTY;

	private final IntSetting speed = addSetting(new IntSetting("speed", "Hız", 4, 1, 10, 1));
	private final BooleanSetting keepMining = addSetting(new BooleanSetting("keepmining", "Sol tıkla kazmaya devam et", true));
	private final BooleanSetting showTarget = addSetting(new BooleanSetting("showtarget", "Kazılan bloğu göster", true));

	private final BooleanSetting keepKeys = addSetting(new BooleanSetting("keepkeys", "Geçerken basılı olan W / sol tık devam etsin", true));

	private final IntSetting breakDelay = addSetting(new IntSetting("breakdelay", "Kırma arası bekleme (tick)", 4, 0, 40, 1));
	private final BooleanSetting waitConfirm = addSetting(new BooleanSetting("waitconfirm", "Sunucu onaylamadan sonraki bloğa geçme", true));

	private static boolean miningAllowed;

	/** Sunucu kırmayı bu kadar sürede onaylamazsa beklemeyi bırak. */
	private static final long CONFIRM_TIMEOUT_MS = 1500;
	/** Sunucu aynı bloğu art arda geri koyarsa her seferinde eklenen bekleme. */
	private static final int REJECT_BACKOFF_TICKS = 10;
	private static final int MAX_REJECT_BACKOFF_TICKS = 60;

	/**
	 * Freecam'de blok kırma hızı: her kırılan bloktan sonra {@code breakdelay} tick beklenir ve (açıksa) sunucu o
	 * kırmayı onaylayana kadar sıradaki bloğa vurulmaz. Böylece sunucunun reddettiği blok istemcide hayalet boşluk olarak
	 * kalıp arkasındakine geçilmez; sunucu bloğu geri koyarsa bekleme her seferinde uzar ve log'a yazılır.
	 */
	private static int pauseTicks;
	private static @Nullable BlockPos pendingBreak;
	private static long pendingSince;
	private static @Nullable BlockPos lastRejected;
	private static int rejectStreak;
	private static int brokenCount;
	private static int rejectedCount;

	/**
	 * Freecam açılırken basılı olan hareket tuşları ve sol tık: oyuncu, sen tuşları bırakıp kamerayla uçarken de
	 * aynen yürümeye ve baktığı yeri kazmaya devam eder. Freecam'de sol tıklayınca ya da freecam kapanınca bırakılır.
	 */
	private static Input heldInput = Input.EMPTY;
	private static boolean heldAttack;

	private @Nullable CameraType previousCameraType;
	private boolean previousSmartCull;

	public FreecamModule() {
		super("freecam", "Freecam", "Kamerayı oyuncudan ayırır; WASD/Boşluk/Shift ile uç, Ctrl ile hızlan",
				Category.RENDER, InputConstants.KEY_V);
		instance = this;
	}

	private static void resetBreaks() {
		pauseTicks = 0;
		pendingBreak = null;
		lastRejected = null;
		rejectStreak = 0;
		brokenCount = 0;
		rejectedCount = 0;
	}

	public static boolean isActive() {
		return active;
	}

	/** Freecam açıkken sol tuş oyuncunun baktığı bloğu kazmaya devam etsin mi? (MinecraftMixin) */
	public static boolean allowsMining() {
		return active && miningAllowed;
	}

	/** Freecam açılırken basılı olan ve oyuncuya verilmeye devam eden hareket tuşları (KeyboardInputMixin). */
	public static Input heldInput() {
		return active ? heldInput : Input.EMPTY;
	}

	public static Vec2 heldMoveVector() {
		Input held = heldInput();
		float strafe = (held.left() ? 1 : 0) - (held.right() ? 1 : 0);
		float forward = (held.forward() ? 1 : 0) - (held.backward() ? 1 : 0);
		return new Vec2(strafe, forward).normalized();
	}

	/** Freecam açılırken sol tık basılıydı: oyuncu baktığı bloğu kazmaya devam eder (MinecraftMixin). */
	public static boolean holdsAttack() {
		return active && heldAttack;
	}

	/** Kırılan bloktan sonraki bekleme ya da sunucu onayı sürüyor: bu tick bloğa vurulmaz (MinecraftMixin). */
	public static boolean miningPaused() {
		return active && (pauseTicks > 0 || pendingBreak != null);
	}

	/** İstemci bir bloğu kırdı (MultiPlayerGameModeMixin.destroyBlock). */
	public static void onBlockDestroyed(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (!active || mc.player == null) {
			return;
		}
		FreecamModule module = instance;
		if (module == null) {
			return;
		}
		brokenCount++;
		pauseTicks = Math.max(pauseTicks, module.breakDelay.get());
		if (module.waitConfirm.get()) {
			pendingBreak = pos.immutable();
			pendingSince = System.currentTimeMillis();
		}
	}

	private static @Nullable FreecamModule instance;

	/** Sunucu kırmayı onayladı mı, yoksa bloğu geri mi koydu? */
	private void trackBreaks(Minecraft mc) {
		if (pauseTicks > 0) {
			pauseTicks--;
		}
		BlockPos pos = pendingBreak;
		if (pos == null || mc.level == null) {
			return;
		}
		boolean timedOut = System.currentTimeMillis() - pendingSince > CONFIRM_TIMEOUT_MS;
		if (Predictions.isUnconfirmed(mc.level, pos) && !timedOut) {
			return;
		}
		pendingBreak = null;
		BlockState state = mc.level.getBlockState(pos);
		boolean broken = state.isAir() || state.getCollisionShape(mc.level, pos).isEmpty();
		if (broken) {
			rejectStreak = 0;
			lastRejected = null;
			return;
		}
		rejectedCount++;
		rejectStreak = pos.equals(lastRejected) ? rejectStreak + 1 : 1;
		lastRejected = pos;
		int extra = Math.min(MAX_REJECT_BACKOFF_TICKS, REJECT_BACKOFF_TICKS * rejectStreak);
		pauseTicks = Math.max(pauseTicks, breakDelay.get() + extra);
		BaseFinderClient.LOGGER.info("[Freecam] sunucu kırmayı geri aldı: {} {} {} {} ({}. kez art arda, {}), {} tick bekleniyor",
				state.getBlock().getName().getString(), pos.getX(), pos.getY(), pos.getZ(), rejectStreak,
				timedOut ? "onay gelmedi" : "blok geri geldi", pauseTicks);
	}

	/** Freecam'de sol tık: basılı tutulan tuşları bırakır, oyuncu durur. */
	public static void onAttackClick() {
		if (active && (heldAttack || heldInput != Input.EMPTY)) {
			heldAttack = false;
			heldInput = Input.EMPTY;
		}
	}

	/** Oyuncunun bu tick'teki tuş durumunu alır; oyuncu yerine kamera hareket edecek. */
	public static void captureInput(Input keyPresses) {
		input = keyPresses;
	}

	public static void turn(double deltaX, double deltaY) {
		yaw += (float) deltaX * TURN_SCALE;
		pitch = Mth.clamp(pitch + (float) deltaY * TURN_SCALE, -90.0F, 90.0F);
	}

	/** Kamera tick'te hareket eder, kareler arasında yumuşak görünsün diye iki tick arası interpolasyon yapılır. */
	public static Vec3 position(float partialTicks) {
		return new Vec3(Mth.lerp(partialTicks, prevX, x), Mth.lerp(partialTicks, prevY, y), Mth.lerp(partialTicks, prevZ, z));
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return; // dünya yok: onTick modülü geri kapatacak
		}

		Camera camera = mc.gameRenderer.mainCamera();
		Vec3 start = camera.position();
		x = prevX = start.x;
		y = prevY = start.y;
		z = prevZ = start.z;
		yaw = camera.yRot();
		pitch = camera.xRot();
		input = Input.EMPTY;
		heldInput = Input.EMPTY;
		heldAttack = false;
		resetBreaks();
		if (keepKeys.get()) {
			// Zıplama hariç: sürekli zıplayarak kazmak istenmez
			Input keys = mc.player.input.keyPresses;
			heldInput = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), false, keys.shift(), keys.sprint());
			if (heldInput.equals(new Input(false, false, false, false, false, false, false))) {
				heldInput = Input.EMPTY;
			}
			heldAttack = mc.options.keyAttack.isDown();
		}

		// Üçüncü şahıs: oyun kendi oyuncu modelini çizer ve eldeki eşyayı ekrana yapıştırmaz
		previousCameraType = mc.options.getCameraType();
		mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		// Duvarların içinden geçerken arkası çizilsin diye occlusion culling'i kapat (izleyici modundaki gibi)
		previousSmartCull = mc.smartCull;
		mc.smartCull = false;
		active = true;
	}

	@Override
	protected void onDisable() {
		if (!active) {
			return;
		}
		active = false;
		input = Input.EMPTY;
		heldInput = Input.EMPTY;
		heldAttack = false;
		if (brokenCount > 0) {
			BaseFinderClient.LOGGER.info("[Freecam] {} blok kırıldı, sunucu {} tanesini geri aldı", brokenCount, rejectedCount);
		}
		resetBreaks();

		Minecraft mc = Minecraft.getInstance();
		mc.smartCull = previousSmartCull;
		if (previousCameraType != null) {
			mc.options.setCameraType(previousCameraType);
			previousCameraType = null;
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !active) {
			setEnabled(false);
			return;
		}
		miningAllowed = keepMining.get();
		trackBreaks(mc);

		prevX = x;
		prevY = y;
		prevZ = z;

		int forward = (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0);
		int strafe = (input.left() ? 1 : 0) - (input.right() ? 1 : 0);
		int vertical = (input.jump() ? 1 : 0) - (input.shift() ? 1 : 0);
		if (forward == 0 && strafe == 0 && vertical == 0) {
			return;
		}

		// Yaratıcı moddaki uçuş gibi: yatay hareket bakış yönüne (yaw) göre, dikey hareket ayrı tuşlarla
		float yawRadians = yaw * Mth.DEG_TO_RAD;
		double forwardX = -Mth.sin(yawRadians);
		double forwardZ = Mth.cos(yawRadians);
		Vec3 direction = new Vec3(forwardX * forward + forwardZ * strafe, vertical, forwardZ * forward - forwardX * strafe).normalize();

		double distance = speed.get() * SPEED_PER_LEVEL * (input.sprint() ? SPRINT_MULTIPLIER : 1.0);
		x += direction.x * distance;
		y += direction.y * distance;
		z += direction.z * distance;
	}

	/** Kamera oyuncudan uzaktayken nişangah işe yaramaz; oyuncunun kazdığı (baktığı) blok çerçeveyle gösterilir. */
	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Minecraft mc = Minecraft.getInstance();
		if (!active || !keepMining.get() || !showTarget.get() || !(mc.hitResult instanceof BlockHitResult hit)
				|| hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		int color = mc.options.keyAttack.isDown() ? 0xFFFFB347 : 0xFFE5E7EB;
		EspDraw.box(new AABB(hit.getBlockPos()), color, 2.0F, 0, context.camera().position());
	}
}
