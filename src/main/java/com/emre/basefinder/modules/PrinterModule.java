package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.printer.ForcedSneak;
import com.emre.basefinder.printer.MaterialScan;
import com.emre.basefinder.printer.PlacementPlanner;
import com.emre.basefinder.printer.Printable;
import com.emre.basefinder.printer.SchematicSource;
import com.emre.basefinder.printer.SchematicSources;
import com.emre.basefinder.printer.ServerLook;
import com.emre.basefinder.printer.StateMatcher;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * Litematica şemasını basar: uzanabildiğin yerdeki eksik blokları şemadaki yönleriyle kendisi koyar. Yürümek
 * oyuncunun işi; yazıcı yanından geçtiğin her yeri doldurur.
 *
 * Her blok için oyunun kendi yerleştirme kuralıyla doğru tıklama bulunur ({@link PlacementPlanner}). Bakışa bağlı
 * bloklarda bakış sunucuya birkaç tick önceden bildirilir ({@link ServerLook}), ekrandaki bakış değişmez. Sandık,
 * huni gibi bloklara eğilerek tıklanır. Varsayılan olarak katman katman ilerler: en alttaki bitmemiş katman
 * tamamlanmadan üstüne geçilmez. Yerinde başka blok olan yerlere dokunulmaz (kırmaz), sayısı HUD'da "yanlış" diye
 * gösterilir. Konan her blok sonradan sunucudan gelen haliyle denetlenir; üst üste yanlış çıkarsa yazıcı durur.
 */
public class PrinterModule extends Module {
	private static final String TITLE = "Yazıcı";
	private static final int COLOR_TEXT = 0xFFE0E7FF;
	private static final int COLOR_HINT = 0xFFB8B8C8;
	private static final int COLOR_MISSING = 0xFFFCA5A5;
	private static final int COLOR_DONE = 0xFF86EFAC;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP = 120;
	private static final int MAX_RANGE = 5;
	/** Koyulan ya da koyulamayan bir yere bu kadar tick tekrar dokunulmaz: sunucunun cevabı beklenir, boşa deneme yapılmaz. */
	private static final int RETRY_TICKS = 10;
	/** Bir tick'te en çok bu kadar bloğun tıklaması hesaplanır (her biri birkaç yüz deneme). */
	private static final int MAX_PLANS_PER_TICK = 6;
	/** Eksik malzeme sayımının tick başına taradığı konum sayısı. */
	private static final int SCAN_BUDGET = 20_000;
	private static final int HUD_REFRESH_TICKS = 10;
	private static final int MAX_MISSING_LINES = 3;
	/**
	 * Bakış bildirildikten kaç tick sonra tıklanır. Sunucu kafa yönünü kendi oyuncu tick'inde günceller; bakış paketiyle
	 * tıklama aynı sunucu tick'ine düşmesin diye arada boşluk bırakılır.
	 */
	private static final int LOOK_SETTLE_TICKS = 4;
	/** Envanterden hotbar'a taşımadan sonra beklenen süre: sunucu taşımayı reddettiyse geri alması bu sürede gelir. */
	private static final int SWAP_SETTLE_TICKS = 6;
	/** Taşıma bu kadar kez geri alınırsa sunucunun engellediği sayılır ve envanterden getirme bırakılır. */
	private static final int MAX_SWAP_FAILURES = 3;
	/** Konan blok bu kadar tick sonra sunucudan gelen haliyle denetlenir. */
	private static final int VERIFY_TICKS = 20;
	/** Üst üste bu kadar blok yanlış çıkarsa yazıcı durur (yanlış blok koymaya devam etmesin). */
	private static final int MAX_WRONG_IN_A_ROW = 3;
	/** Tabela konduktan sonra bu süre içinde açılan yazı ekranı kendiliğinden kapatılır. */
	private static final int SIGN_SCREEN_TICKS = 60;
	private static final double STILL_SPEED_SQ = 1.0E-4;

	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 4, 2, MAX_RANGE, 1));
	private final IntSetting perTick = addSetting(new IntSetting("pertick", "Tick başına blok", 1, 1, 4, 1));
	private final IntSetting delay = addSetting(new IntSetting("delay", "Koymalar arası bekleme (tick)", 2, 0, 10, 1));
	private final BooleanSetting rotate = addSetting(new BooleanSetting("rotate", "Yönlü bloklarda bakışı çevir", true));
	private final BooleanSetting visibleFaces = addSetting(new BooleanSetting("visible", "Yalnızca görünen yüzlere tıkla", true));
	private final BooleanSetting fromInventory = addSetting(new BooleanSetting("inventory", "Envanterden hotbar'a getir", true));
	private final IntSetting hotbarSlot = addSetting(new IntSetting("slot", "Yazıcı hotbar yuvası", 9, 1, 9, 1));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD'da göster", true));
	private final ColorSetting textColor = addSetting(new ColorSetting("color", "Yazı rengi", COLOR_TEXT));
	private final BooleanSetting layered = addSetting(new BooleanSetting("layered", "Katman katman bas", true));
	private final BooleanSetting swapWhenStill = addSetting(new BooleanSetting("swapstill", "Envanterden yalnızca dururken getir", true));
	private final BooleanSetting water = addSetting(new BooleanSetting("water", "Su kaynaklarını kovayla koy", true));
	private final BooleanSetting adjust = addSetting(new BooleanSetting("adjust", "Karşılaştırıcı / tekrarlayıcı ayarla", true));

	/** Oyuncunun gözüne göre denenecek konumlar: önce alttakiler (üsttekiler onlara tutunur), sonra yakındakiler. */
	private static final List<BlockPos> OFFSETS = buildOffsets();

	private final MaterialScan scan = new MaterialScan();
	/** Konum → son dokunulduğu tick. */
	private final Long2LongOpenHashMap touched = new Long2LongOpenHashMap();
	private final Deque<Check> checks = new ArrayDeque<>();
	private long tick;
	private int cooldown;
	private int placedTotal;
	private int wrongPlaced;
	private int wrongInARow;
	private @Nullable Pending pending;
	private int pendingTicks;
	private int pendingEpoch;
	/** Envanterden getirilip sunucu onayı beklenen eşya; 0 = bekleyen yok. */
	private @Nullable Item swapping;
	private int swapTicks;
	private int swapFailures;
	private boolean swapBlocked;
	private long lastSignTick = Long.MIN_VALUE / 2;
	private boolean announcedDone;
	private List<HudList.Line> hudLines = List.of();

	public PrinterModule() {
		super("printer", "Yazıcı", "Litematica şemasındaki eksik blokları yanından geçerken doğru yönleriyle koyar",
				Category.MISC, InputConstants.KEY_U);
	}

	/** Oyuna girer girmez kendi kendine blok koymasın: her seferinde elle açılır. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		scan.reset();
		touched.clear();
		checks.clear();
		cooldown = 0;
		placedTotal = 0;
		wrongPlaced = 0;
		wrongInARow = 0;
		pending = null;
		pendingTicks = 0;
		swapping = null;
		swapFailures = 0;
		swapBlocked = false;
		ServerLook.clear();
		announcedDone = false;
		hudLines = List.of();
		if (SchematicSources.get() == null) {
			Toasts.show(TITLE, Lang.t("Litematica yüklü değil"), COLOR_MISSING);
			setEnabled(false);
		}
	}

	@Override
	protected void onDisable() {
		hudLines = List.of();
		pending = null;
		swapping = null;
		ServerLook.clear();
	}

	/** Testler için: modül açıldığından beri konan blok sayısı. */
	public int placedTotal() {
		return placedTotal;
	}

	/** Testler için: sunucudan şemadakinden farklı gelen konmuş blok sayısı. */
	public int wrongPlaced() {
		return wrongPlaced;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		SchematicSource source = SchematicSources.get();
		if (player == null || level == null || mc.gameMode == null || source == null) {
			return;
		}
		tick++;
		scan.setIncludeWater(water.get());
		scan.step(level, source, SCAN_BUDGET, player.position());
		if (tick % HUD_REFRESH_TICKS == 0) {
			hudLines = hud.get() ? buildHudLines(player) : List.of();
			announceIfDone();
		}
		verifyPlaced(level);
		if (!isEnabled()) {
			return;
		}
		Screen screen = mc.gui.screen();
		if (screen instanceof AbstractSignEditScreen && tick - lastSignTick < SIGN_SCREEN_TICKS) {
			// Konan tabelanın yazı ekranı: şemadaki yazı aktarılmaz, boş bırakılıp devam edilir
			screen.onClose();
			return;
		}
		// Menü açıkken (envanter, sandık) tıklama başka yere gider; ölüyken / izleyiciyken de konmaz
		if (screen != null || !player.isAlive() || player.isSpectator()) {
			pending = null;
			pendingTicks = 0;
			ServerLook.clear();
			return;
		}
		if (pending != null) {
			finishPending(mc, player, level);
			return;
		}
		if (swapping != null) {
			if (++swapTicks < SWAP_SETTLE_TICKS) {
				return;
			}
			if (!player.getInventory().getSelectedItem().is(swapping) && ++swapFailures >= MAX_SWAP_FAILURES && !swapBlocked) {
				swapBlocked = true;
				Toasts.show(TITLE, Lang.t("Sunucu envanterden taşımayı geri alıyor; malzemeleri hotbar'a koy"), COLOR_MISSING);
			}
			swapping = null;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		printNearby(mc, player, level, source);
		if (tick % (RETRY_TICKS * 20) == 0) {
			// Uzakta kalan eski kayıtlar birikmesin
			touched.long2LongEntrySet().removeIf(entry -> tick - entry.getLongValue() > RETRY_TICKS);
		}
	}

	private void printNearby(Minecraft mc, LocalPlayer player, ClientLevel level, SchematicSource source) {
		int layerLimit = Integer.MAX_VALUE;
		if (layered.get()) {
			if (!scan.hasResult()) {
				return;
			}
			layerLimit = scan.result().openLayer();
		}
		int placed = 0;
		int plans = 0;
		BlockPos waterTarget = null;
		int lowestOutstandingY = Integer.MAX_VALUE;
		Vec3 eyePos = player.getEyePosition();
		BlockPos eye = BlockPos.containing(eyePos);
		double maxDistanceSq = (double) range.get() * range.get();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (BlockPos offset : OFFSETS) {
			pos.setWithOffset(eye, offset);
			if (pos.getY() > layerLimit || Vec3.atCenterOf(pos).distanceToSqr(eyePos) > maxDistanceSq) {
				continue;
			}
			BlockState target = source.target(pos);
			Item item = target == null ? null : Printable.item(target);
			if (item == null) {
				continue;
			}
			BlockState actual = level.getBlockState(pos);
			long key = pos.asLong();
			boolean recent = tick - touched.getOrDefault(key, Long.MIN_VALUE / 2) < RETRY_TICKS;
			if (StateMatcher.matches(actual, target)) {
				if (adjust.get() && !recent && StateMatcher.needsAdjust(actual, target) && !player.isShiftKeyDown()
						&& player.isWithinBlockInteractionRange(pos, 0.0)) {
					touched.put(key, tick);
					clickToAdjust(mc, player, pos.immutable());
					cooldown = delay.get();
					return;
				}
				continue;
			}
			if (StateMatcher.awaitsPartner(level, pos, actual, target) || !(actual.canBeReplaced() || actual.is(target.getBlock()))) {
				continue;
			}
			if (Printable.isWaterSource(target)) {
				if (waterTarget == null && water.get() && !recent) {
					waterTarget = pos.immutable();
				}
				continue;
			}
			lowestOutstandingY = Math.min(lowestOutstandingY, pos.getY());
			if (recent || !player.isWithinBlockInteractionRange(pos, 0.0)) {
				continue;
			}
			if (++plans > MAX_PLANS_PER_TICK) {
				break;
			}
			PlacementPlanner.Plan plan = PlacementPlanner.plan(level, player, pos.immutable(), target, new ItemStack(item), visibleFaces.get());
			if (plan == null || (plan.rotate() && !rotate.get())) {
				touched.put(key, tick);
				continue;
			}
			Hand hand = takeInHand(mc, player, item);
			if (hand == Hand.MISSING) {
				continue;
			}
			if (hand == Hand.MOVED) {
				return;
			}
			touched.put(key, tick);
			if (plan.rotate()) {
				// Önce sunucu bakışı çevirsin; tıklama birkaç tick sonra, o sırada başka blok konmaz (bakış onlara uymaz)
				ServerLook.set(plan.yaw(), plan.pitch());
				pending = new Pending(pos.immutable(), target, item, plan);
				pendingTicks = 0;
				pendingEpoch = ServerLook.epoch();
				return;
			}
			if (place(mc, player, plan, pos.immutable(), target)) {
				placed++;
				if (placed >= perTick.get()) {
					break;
				}
			}
		}
		if (placed > 0) {
			cooldown = delay.get();
			return;
		}
		// Su en son: kendi katmanındaki bloklar bitmeden dökülürse akıp yapının içine dolar
		// Şemanın tamamında suyun katmanı ve altı bitmiş olmalı: menzil dışındaki eksik bir duvardan taşan su aşağı akıp
		// kızıltaşı söker (gerçek şemayla yapılan testte alt katman böyle sular altında kaldı)
		boolean belowComplete = scan.hasResult() && waterTarget != null && waterTarget.getY() < scan.result().lowestSolidWork();
		if (belowComplete && waterTarget.getY() < lowestOutstandingY && player.isWithinBlockInteractionRange(waterTarget, 0.0)) {
			pourWater(mc, player, level, waterTarget);
		}
	}

	/** Bakışı sunucuya bildirilmiş, tıklanmayı bekleyen blok. */
	private record Pending(BlockPos pos, BlockState target, Item item, PlacementPlanner.Plan plan) {
	}

	/** Konmuş, sunucudan gelecek haliyle denetlenecek blok. */
	private record Check(BlockPos pos, BlockState target, long dueTick) {
	}

	/**
	 * Bakış tutulurken beklenir, süre dolunca tıklanır ve bakış bırakılır. Bu arada blok başka yoldan konduysa, eşya
	 * elden çıktıysa ya da menü açıldıysa tıklanmadan vazgeçilir.
	 */
	private void finishPending(Minecraft mc, LocalPlayer player, ClientLevel level) {
		Pending job = pending;
		if (pendingEpoch != ServerLook.epoch()) {
			// Sunucu bu arada oyuncuyu ışınladı / döndürdü: bakış yeniden yollanıyor, süre baştan
			pendingEpoch = ServerLook.epoch();
			pendingTicks = 0;
		}
		if (++pendingTicks < LOOK_SETTLE_TICKS) {
			return;
		}
		pending = null;
		pendingTicks = 0;
		boolean stillNeeded = !StateMatcher.matches(level.getBlockState(job.pos()), job.target());
		if (stillNeeded && player.getMainHandItem().is(job.item())) {
			place(mc, player, job.plan(), job.pos(), job.target());
		}
		ServerLook.clear();
		cooldown = delay.get();
	}

	private enum Hand { READY, MOVED, MISSING }

	/**
	 * Eşyayı ana ele alır: hotbar'daysa o yuvaya geçer, değilse envanterden (yaratıcıda yoktan) hotbar'a getirir.
	 * Envanterden getirilen eşyayla hemen tıklanmaz: sunucu taşımayı işleyene (ya da reddedip geri alana) kadar
	 * beklenir. Aksi halde sunucu elde eski eşya varken tıklamayı alır ve yanlış blok koyar.
	 */
	private Hand takeInHand(Minecraft mc, LocalPlayer player, Item item) {
		Inventory inventory = player.getInventory();
		if (inventory.getSelectedItem().is(item)) {
			return Hand.READY;
		}
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (inventory.getItem(slot).is(item)) {
				inventory.setSelectedSlot(slot);
				return Hand.READY;
			}
		}
		int hotbar = freeHotbarSlot(inventory);
		if (player.hasInfiniteMaterials()) {
			ItemStack stack = new ItemStack(item);
			inventory.setItem(hotbar, stack);
			// Envanter menüsünde hotbar yuvaları 36'dan başlar
			mc.gameMode.handleCreativeModeItemAdd(stack, 36 + hotbar);
			inventory.setSelectedSlot(hotbar);
			return Hand.READY;
		}
		if (!fromInventory.get() || swapBlocked || player.containerMenu != player.inventoryMenu) {
			return Hand.MISSING;
		}
		if (swapWhenStill.get() && player.getDeltaMovement().horizontalDistanceSqr() > STILL_SPEED_SQ) {
			// Yürürken envanter tıklaması bazı anti-cheat'lerce reddediliyor; durunca getirilir
			return Hand.MISSING;
		}
		for (int slot = Inventory.getSelectionSize(); slot < Inventory.INVENTORY_SIZE; slot++) {
			if (inventory.getItem(slot).is(item)) {
				// Envanter menüsünde ana envanter yuvaları (9-35) envanterdeki numaralarıyla aynıdır
				mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, slot, hotbar, ContainerInput.SWAP, player);
				inventory.setSelectedSlot(hotbar);
				swapping = item;
				swapTicks = 0;
				return Hand.MOVED;
			}
		}
		return Hand.MISSING;
	}

	/** Boş bir hotbar yuvası; yoksa ayardaki yazıcı yuvası (içindeki eşya envantere gider). */
	private int freeHotbarSlot(Inventory inventory) {
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (inventory.getItem(slot).isEmpty()) {
				return slot;
			}
		}
		return hotbarSlot.get() - 1;
	}

	/**
	 * Planı uygular. Bakış gerektiren planlarda sunucu bakışı önceden almıştır ({@link ServerLook}); istemcideki tahmin
	 * de aynı bakışla yapılsın diye oyuncu tıklama süresince o yöne çevrilip hemen geri alınır (kare çizilmeden).
	 * Eğilerek tıklanacaksa sunucuya yalnızca tıklama süresince "shift basılı" bildirilir.
	 */
	private boolean place(Minecraft mc, LocalPlayer player, PlacementPlanner.Plan plan, BlockPos pos, BlockState target) {
		float yaw = player.getYRot();
		float pitch = player.getXRot();
		ItemStack held = player.getMainHandItem();
		boolean sendSneak = plan.sneak() && !player.isShiftKeyDown();
		if (plan.rotate()) {
			player.setYRot(plan.yaw());
			player.setXRot(plan.pitch());
		}
		if (sendSneak) {
			player.connection.send(new ServerboundPlayerInputPacket(withShift(player.input.keyPresses, true)));
		}
		ForcedSneak.set(plan.sneak());
		try {
			InteractionResult result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, plan.hit());
			if (result instanceof InteractionResult.Success success) {
				if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
					player.swing(InteractionHand.MAIN_HAND, held.getInteractAnimation(), false);
				}
				placedTotal++;
				checks.addLast(new Check(pos, target, tick + VERIFY_TICKS));
				if (target.getBlock() instanceof SignBlock) {
					lastSignTick = tick;
				}
				return true;
			}
			return false;
		} finally {
			ForcedSneak.set(false);
			if (sendSneak) {
				player.connection.send(new ServerboundPlayerInputPacket(withShift(player.input.keyPresses, false)));
			}
			if (plan.rotate()) {
				player.setYRot(yaw);
				player.setXRot(pitch);
			}
		}
	}

	private static Input withShift(Input input, boolean shift) {
		return new Input(input.forward(), input.backward(), input.left(), input.right(), input.jump(), shift, input.sprint());
	}

	/** Karşılaştırıcı modu / tekrarlayıcı gecikmesi: eğilmeden sağ tıklanır, her tık bir adım ilerletir. */
	private static void clickToAdjust(Minecraft mc, LocalPlayer player, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
		InteractionResult result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
		if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
			player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
		}
	}

	/**
	 * Su kaynağını kovayla döker. Kovada tıklama paketi yok: sunucu, kova paketindeki bakıştan ışın atar. Bakış hem
	 * istemcide (tahmin) hem pakette aynı olsun diye oyuncu o anlık çevrilir, hemen ardından gerçek bakış bildirilir.
	 */
	private void pourWater(Minecraft mc, LocalPlayer player, ClientLevel level, BlockPos target) {
		touched.put(target.asLong(), tick);
		PlacementPlanner.BucketPlan plan = PlacementPlanner.planBucket(level, player, target);
		if (plan == null) {
			return;
		}
		Hand hand = takeInHand(mc, player, Items.WATER_BUCKET);
		if (hand != Hand.READY) {
			return;
		}
		float yaw = player.getYRot();
		float pitch = player.getXRot();
		player.setYRot(plan.yaw());
		player.setXRot(plan.pitch());
		try {
			if (mc.gameMode.useItem(player, InteractionHand.MAIN_HAND) instanceof InteractionResult.Success) {
				placedTotal++;
				player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
			}
		} finally {
			player.setYRot(yaw);
			player.setXRot(pitch);
			player.connection.send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, player.onGround(), player.horizontalCollision));
		}
		cooldown = delay.get();
	}

	/**
	 * Konan blokları sunucudan gelen halleriyle karşılaştırır. Yeri boş kaldıysa sunucu reddetmiştir (yazıcı tekrar
	 * dener); başka bir blok ya da yön geldiyse yanlış sayılır. Üst üste yanlışlarda yazıcı durur: sunucu ya da bir
	 * anti-cheat tıklamaları bozuyorsa yapıyı mahvetmeye devam etmesin.
	 */
	private void verifyPlaced(ClientLevel level) {
		while (!checks.isEmpty() && checks.peekFirst().dueTick() <= tick) {
			Check check = checks.pollFirst();
			BlockState actual = level.getBlockState(check.pos());
			if (actual.isAir() || actual.canBeReplaced()) {
				continue;
			}
			if (StateMatcher.matchesStep(level, check.pos(), actual, check.target())) {
				wrongInARow = 0;
				continue;
			}
			wrongPlaced++;
			BaseFinderClient.LOGGER.warn("Yazıcı: yanlış konan blok {} şemada={} olan={}", check.pos().toShortString(), check.target(), actual);
			if (++wrongInARow >= MAX_WRONG_IN_A_ROW && isEnabled()) {
				Toasts.show(TITLE, Lang.f("Durdu: üst üste %d blok yanlış kondu (sunucu engelliyor olabilir)", wrongInARow), COLOR_MISSING);
				setEnabled(false);
			}
		}
	}

	private void announceIfDone() {
		if (!scan.hasResult()) {
			return;
		}
		MaterialScan.Result result = scan.result();
		boolean done = result.missing() == 0 && result.openLayer() == MaterialScan.NO_LAYER && placedTotal > 0;
		if (done && !announcedDone) {
			Toasts.show(TITLE, result.wrong() == 0 ? Lang.t("Şema tamamlandı") : Lang.f("Şema tamamlandı, %d yanlış blok var", result.wrong()), COLOR_DONE);
		}
		announcedDone = done;
	}

	private List<HudList.Line> buildHudLines(LocalPlayer player) {
		List<HudList.Line> lines = new ArrayList<>();
		lines.add(new HudList.Line(Lang.t(TITLE), textColor.get()));
		if (!scan.hasResult()) {
			lines.add(new HudList.Line(Lang.t("Şema taranıyor..."), COLOR_HINT));
			return lines;
		}
		MaterialScan.Result result = scan.result();
		if (result.missing() == 0 && result.wrong() == 0 && result.openLayer() == MaterialScan.NO_LAYER) {
			lines.add(new HudList.Line(placedTotal > 0 ? Lang.t("Şema tamam") : Lang.t("Yakında basılacak şema yok"), COLOR_HINT));
			return lines;
		}
		String remaining = Lang.f("Kalan %d blok", result.missing());
		if (result.wrong() > 0) {
			remaining += Lang.f(" · yanlış %d", result.wrong());
		}
		lines.add(new HudList.Line(remaining, textColor.get()));
		if (layered.get() && result.openLayer() != MaterialScan.NO_LAYER) {
			lines.add(new HudList.Line(Lang.f("Katman Y %d · %d blok", result.openLayer(), result.layerMissing()), textColor.get()));
			BlockPos next = result.layerNearest();
			if (next != null && !player.isWithinBlockInteractionRange(next, 0.0)) {
				int distance = (int) Math.round(Math.sqrt(next.distToCenterSqr(player.position())));
				lines.add(new HudList.Line(Lang.f("Sıradaki: %d %d %d (%dm)", next.getX(), next.getY(), next.getZ(), distance), COLOR_HINT));
			}
		}
		BlockPos floating = result.floatingNearest();
		if (result.floating() > 0 && floating != null) {
			// Şemada da havada duran blok: yazıcı koyamaz, elle konmalı (su da o konmadan dökülmez)
			lines.add(new HudList.Line(Lang.f("Elle koy (havada): %d · %d %d %d", result.floating(), floating.getX(), floating.getY(), floating.getZ()),
					COLOR_MISSING));
		}
		if (wrongPlaced > 0) {
			lines.add(new HudList.Line(Lang.f("Hatalı konan: %d", wrongPlaced), COLOR_MISSING));
		}

		// Envanterde yetmeyenler, en çok eksik olan önce
		Inventory inventory = player.getInventory();
		List<Map.Entry<Item, Integer>> shortages = new ArrayList<>();
		if (!player.hasInfiniteMaterials()) {
			for (Map.Entry<Item, Integer> entry : result.needed().entrySet()) {
				int lacking = entry.getValue() - inventory.countItem(entry.getKey());
				if (lacking > 0) {
					shortages.add(Map.entry(entry.getKey(), lacking));
				}
			}
		}
		shortages.sort(Map.Entry.<Item, Integer>comparingByValue().reversed());
		for (int i = 0; i < Math.min(MAX_MISSING_LINES, shortages.size()); i++) {
			Map.Entry<Item, Integer> entry = shortages.get(i);
			lines.add(new HudList.Line(Lang.t("Eksik: ") + entry.getKey().getName(new ItemStack(entry.getKey())).getString() + " x" + entry.getValue(), COLOR_MISSING));
		}
		if (shortages.size() > MAX_MISSING_LINES) {
			lines.add(new HudList.Line(Lang.f("+%d çeşit daha", shortages.size() - MAX_MISSING_LINES), COLOR_MISSING));
		}
		return lines;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "printer.list", Lang.t(TITLE), HUD_LEFT, HUD_TOP, false);
		}
	}

	private static List<BlockPos> buildOffsets() {
		List<BlockPos> offsets = new ArrayList<>();
		for (int dy = -MAX_RANGE; dy <= MAX_RANGE; dy++) {
			for (int dx = -MAX_RANGE; dx <= MAX_RANGE; dx++) {
				for (int dz = -MAX_RANGE; dz <= MAX_RANGE; dz++) {
					if (dx * dx + dy * dy + dz * dz <= (MAX_RANGE + 1) * (MAX_RANGE + 1)) {
						offsets.add(new BlockPos(dx, dy, dz));
					}
				}
			}
		}
		offsets.sort(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingDouble(offset -> offset.distSqr(BlockPos.ZERO)));
		return List.copyOf(offsets);
	}
}
