package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.crystal.CrystalDamage;
import com.emre.basefinder.crystal.CrystalPlanner;
import com.emre.basefinder.crystal.CrystalTargets;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.DecimalSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Keys;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.Swing;
import com.emre.basefinder.util.Threats;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Tuşa basılıyken çalışan tek parça crystal PvP sistemi. Her tick öncelik sırasıyla tek iş yapar:
 * <ol>
 * <li>Hayatta kal: sol elde totem (Otomatik Totem kapalıysa), ölümcül patlama ya da topuz dalışı görünce ana ele de totem.</li>
 * <li>Kaç: son totemde ve can azken rakipten uzağa, kısa ve hızlı bir pearl.</li>
 * <li>İyileş: totem patlayınca, emicilik bitince ya da can azken (rakip uzaktaysa) altın elma.</li>
 * <li>Saldır: elde dolu kılıç varsa vur; yoksa kristal kır, hazır tabana kristal koy, taban yoksa rakibin yanına
 * obsidyen + kristal; kristal yolu yoksa kılıca geç.</li>
 * </ol>
 *
 * DonutSMP kuralı (bkz. CrystalMacro / PearlThrows): blok koyma ve eşya kullanma, bakış bir hareket paketiyle gittikten
 * sonraki tick'te, o tick'in hareket paketinden önce yapılır. Bu yüzden bakış gerektiren her iş iki adımdır: bu tick
 * bakış ({@link Rotations#faceServer}), gelecek tick sunucunun bildiği bakış gerçekten hedefe değiyorsa iş.
 */
public class ProPvpModule extends Module {
	private static final String TITLE = "Pro PvP";
	private static final int COLOR_TEXT = 0xFFF1F2FA;
	private static final int COLOR_DIM = 0xFF9EA2C2;
	private static final int COLOR_WARN = 0xFFFCA5A5;
	private static final int COLOR_GOOD = 0xFF86EFAC;
	private static final int COLOR_PLACE = 0xFFE879F9;
	private static final int COLOR_TARGET = 0xFFF87171;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP_OFFSET = 8;
	private static final int OFFHAND_BUTTON = 40;
	private static final int MAX_TARGETS = 3;
	/** Bakış istendikten sonra iş en fazla bu kadar tick bekler; sunucu bakışı hâlâ değmiyorsa vazgeçilir. */
	private static final int PENDING_TICKS = 3;
	/** Vurulan kristal sunucudan silinene kadar (bir ping) yok sayılır. */
	private static final long JUST_HIT_MS = 600;
	private static final int REPLACE_TICKS = 4;
	/** Kılıca geçince dolum dolana kadar kristal yoluna dönülmez (geçiş dolumu sıfırlar, gidip gelmek hiç vurdurmaz). */
	private static final int SWORD_COMMIT_TICKS = 20;
	private static final int POP_RECENT_TICKS = 40;
	/**
	 * İstemci yemeyi sunucudan önce bitirir; emicilik efekti bir ping sonra gelir. Bu arada "emicilik bitti" sanılıp ikinci
	 * elma başlatılıyordu.
	 */
	private static final int GAPPLE_SETTLE_TICKS = 20;
	/** Kombonun bir adımı (kılıç / 1. kristal / 2. kristal) en fazla bu kadar sürer; sonra kombo bırakılır. */
	private static final int COMBO_STEP_TICKS = 40;
	/** Kritik için zıplayıp düşmeyi en fazla bu kadar bekle; sonra yerden vur. */
	private static final int CRIT_WAIT_TICKS = 24;
	/** 1. kristalden sonra 2.'si en erken bu kadar tick sonra (rakibin hasar sayacı hiç gelmese de). */
	private static final int MIN_DTAP_TICKS = 3;
	/** Rakibin hasar sayacı hiç yükselmezse 2. kristal bu kadar tick sonra patlatılır (hasarsızlık 10 tick + pay). */
	private static final int DTAP_FALLBACK_TICKS = 12;
	/** Konan kristal sunucudan bu kadar tick içinde gelmezse yenisi konur (o arada ikincisi konmaz). */
	private static final int PLACE_WAIT_TICKS = 6;
	private static final double DANGER_RANGE = 8.0;
	private static final double PEARL_MIN = 12.0;
	private static final double PEARL_MAX = 35.0;
	private static final double PEARL_BEST = 20.0;
	private static final double PEARL_ENEMY_MIN = 14.0;
	private static final double PEARL_MAX_DROP = 10.0;
	private static final float PERCENT = 100.0F;
	private static final float HEARTS = 2.0F;

	private static @Nullable ProPvpModule instance;

	private final IntSetting targetRange = addSetting(new IntSetting("targetrange", "Hedef menzili (blok)", 10, 4, 16, 1));
	// DonutSMP: gizli (sessiz) bakışla konan kristallerin ~%88'i geri alındı; gerçek bakışla (Kristal Makrosu) çalışıyordu
	private final BooleanSetting realRotate = addSetting(new BooleanSetting("realrotate", "Gerçek bakışla çevir (kamera döner)", true));
	private final BooleanSetting swapBack = addSetting(new BooleanSetting("swapback", "Tuşu bırakınca eski slota dön", true));

	private final BooleanSetting totem = addSetting(new BooleanSetting("totem", "Sol elde totem tut (Otomatik Totem kapalıysa)", true));
	private final BooleanSetting doubleHand = addSetting(new BooleanSetting("doublehand", "Ölümcül tehlikede ana ele de totem al", true));

	private final BooleanSetting crystal = addSetting(new BooleanSetting("crystal", "Kristal koy ve patlat", true));
	private final BooleanSetting obsidian = addSetting(new BooleanSetting("obsidian", "Taban yoksa rakibin yanına obsidyen koy", true));
	private final IntSetting minDamage = addSetting(new IntSetting("mindamage", "En az hedef hasarı", 6, 0, 36, 1));
	// Anahtar v2: eski kayıtlı 8 değeri yeni varsayılanı ezmesin (DonutSMP'de kendi kristallerin 9 can götürdü)
	private final IntSetting maxSelf = addSetting(new IntSetting("maxselfv3", "En fazla kendi hasarın", 10, 0, 36, 1));
	private final BooleanSetting antiSuicide = addSetting(new BooleanSetting("antisuicide", "Kendini öldürecekse yapma", true));
	private final IntSetting selfMargin = addSetting(new IntSetting("selfmargin", "Kendi hasarından sonra en az kalacak can", 4, 1, 20, 1));
	private final DecimalSetting minRatio = addSetting(new DecimalSetting("ratiov2", "Hedef hasarı kendi hasarının en az kaç katı", 1.5, 0.0, 5.0, 0.5, 1));
	private final IntSetting placeRange = addSetting(new IntSetting("placerange", "Koyma menzili (blok)", 5, 1, 6, 1));
	private final IntSetting minAge = addSetting(new IntSetting("minage", "Kristal en az kaç tick sonra vurulsun", 2, 0, 10, 1));

	private final BooleanSetting sword = addSetting(new BooleanSetting("sword", "Kılıçla vur", true));
	private final IntSetting cooldown = addSetting(new IntSetting("cooldown", "Saldırı dolumu (%)", 95, 80, 100, 5));
	private final BooleanSetting combo = addSetting(new BooleanSetting("combo", "Kombo: kılıçla havaya kaldır, ardından 2 kristal", true));
	private final BooleanSetting critJump = addSetting(new BooleanSetting("critjump", "Kombo vuruşu için zıpla (kritik)", true));
	private final IntSetting dtapEarly = addSetting(new IntSetting("dtapearly", "2. kristali hasarsızlık bitmeden kaç tick önce patlat", 0, 0, 5, 1));

	private final BooleanSetting gapple = addSetting(new BooleanSetting("gapple", "Altın elma ye", true));
	private final BooleanSetting gappleAfterPop = addSetting(new BooleanSetting("gapplepop", "Totem patlayınca elma ye", true));
	private final BooleanSetting gappleRefresh = addSetting(new BooleanSetting("gapplerefresh", "Emicilik bitince elma ye (rakip uzaktayken)", true));
	private final DecimalSetting gappleHealth = addSetting(new DecimalSetting("gapplehealth", "Can bu kadar kalbin altına inince elma ye", 6.0, 1.0, 10.0, 0.5, 1));
	private final DecimalSetting safeDistance = addSetting(new DecimalSetting("safedistance", "Rakip bu kadar blok uzaktaysa güvende say", 4.5, 2.0, 10.0, 0.5, 1));
	private final BooleanSetting food = addSetting(new BooleanSetting("food", "Açlık azalınca normal yemek ye (rakip uzaktayken)", true));
	private final IntSetting foodLevel = addSetting(new IntSetting("foodlevel", "Açlık bu değerin altına inince ye (20 = tam)", 18, 1, 20, 1));
	private final BooleanSetting detail = addSetting(new BooleanSetting("detail", "Ayrıntılı log (her eylem)", true));
	private final BooleanSetting preferEnchanted = addSetting(new BooleanSetting("enchanted", "Büyülü elmayı tercih et", false));

	private final BooleanSetting pearl = addSetting(new BooleanSetting("pearl", "Son totemde pearl ile kaç", true));
	private final IntSetting pearlTotems = addSetting(new IntSetting("pearltotems", "Kaç totem kalınca kaç", 1, 0, 5, 1));
	private final DecimalSetting pearlHealth = addSetting(new DecimalSetting("pearlhealth", "Can bu kadar kalbin altındaysa", 5.0, 1.0, 10.0, 0.5, 1));

	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD bilgisi", true));
	private final BooleanSetting render = addSetting(new BooleanSetting("render", "Hedefi ve yeri çiz", true));

	/** Bakışı gönderilmiş, gelecek tick yapılacak iş. */
	private record Pending(String name, float yaw, float pitch, BooleanSupplier ready, Runnable action, int tick) {
	}

	private enum ComboState {
		IDLE("bekliyor"), PREP("kılıç"), CRYSTAL1("1. kristal"), CRYSTAL2("2. kristal");

		final String name;

		ComboState(String name) {
			this.name = name;
		}
	}

	private ComboState comboState = ComboState.IDLE;
	private @Nullable Player comboTarget;
	private int comboStateTick;
	private int comboStartTick;
	private int comboHitTick;
	private int comboCrystal1Tick;
	private boolean jumped;
	/** Vuruştan önce rakibin yanına kristal hazırlandı (ya da yer yok, hazırlıksız vurulacak). */
	private boolean comboPrepared;
	private int comboPrevHurt;
	private boolean comboSawHurt;
	/** Son kombonun 1. ve 2. kristali arasındaki tick (test ve log için). */
	private int lastComboGap = -1;
	private int lastSwordHitTick = -1000;
	private int lastCrystalHitTick = -1000;

	private @Nullable Pending pending;
	private int ticks;
	private int startSlot = -1;
	private boolean eating;
	private int eatStartTick;
	/** Elma bittikten sonra bu tick'e kadar yenisi yenmez (bkz. GAPPLE_SETTLE_TICKS). */
	private int gappleAfter;
	private int lastOwnPopTick = -1000;
	private final Map<Integer, Integer> enemyPops = new HashMap<>();
	private int lastHitId = -1;
	private long lastHitAt;
	private @Nullable BlockPos lastPlaced;
	private int lastPlacedTick;
	private int swordUntil;
	private int totemWaited;
	private String lastAction = "";
	private @Nullable Player shownTarget;
	private @Nullable BlockPos shownBase;
	private final List<HudList.Line> hudLines = new ArrayList<>();
	private final int[] stats = new int[7];
	private float sumTargetDamage;
	private float sumSelfDamage;
	/** Ölüm anında özet bir kez yazılsın (modül ClickGUI'den açıksa hiç kapanmaz, "bitti" özeti gelmez). */
	private boolean deathLogged;
	private int foodEaten;
	private int foodRetryAfter;
	/** Yeme başladığında eldeki sayı ve slot: gerçekten yendi mi, yarıda mı kesildi. */
	private int eatStartCount;
	private int eatSlot = -1;
	private int comboRetryAfter;
	/** Yeme kesildiğinde kimin kestiği (stopUsingItem çağıranı). */
	private String eatStopCause = "";
	/** Yerken seçili slot değişimleri (tick:slot). */
	private final StringBuilder eatSlotTrail = new StringBuilder();
	private int lastEatSelected = -1;
	/** Yeni konan obsidyenler: sunucu (ve hile koruması) onları görmeden üstüne kristal konursa reddediliyor. */
	private final Map<BlockPos, Integer> freshObsidian = new HashMap<>();
	private int dangerHoldUntil;
	/** Sunucunun geri aldığı koymalar: bu tabanlar bir süre denenmez; art arda ret olunca koyma bir süre durur. */
	private final Map<BlockPos, Integer> rejectedBases = new HashMap<>();
	private int placeBlockedUntil;
	private int nextPlaceTick;
	private int placeRejectStreak;
	private int placeRejectTotal;
	private @Nullable PlaceCheck placeCheck;
	private @Nullable BlockPos lastHitCrystalPos;

	/** Koyulan obsidyen/kristal sunucuda gerçekten oldu mu: süre dolana kadar görülmezse ret sayılır. */
	private record PlaceCheck(BlockPos base, boolean crystal, int tick) {
	}
	/** Yenen şey altın elma değil normal yemek (sayaç ve log için). */
	private boolean eatingFood;
	private String eatingName = "";
	private String lastLoggedAction = "";
	private int lastLoggedActionTick = -1000;
	private int lastTargetId = -1;
	/** Son birkaç eylem (tick + ad): sunucu konum düzeltmesi gelince hangi eylemlerin ardından geldiği loglanır. */
	private final java.util.ArrayDeque<String> recentActions = new java.util.ArrayDeque<>();
	private int setbacks;
	/** Kendi hasarı yüzünden atlanan kristaller: her biri bir kez loglansın. */
	private final java.util.Set<Integer> skippedCrystals = new java.util.HashSet<>();
	private static final int STAT_CRYSTAL = 0;
	private static final int STAT_OBSIDIAN = 1;
	private static final int STAT_SWORD = 2;
	private static final int STAT_GAPPLE = 3;
	private static final int STAT_PEARL = 4;
	/** Yemeği yeniden denemeden önce (rakip yaklaşıp bırakıldıysa). */
	private static final int FOOD_RETRY_TICKS = 60;
	/** Yeme yarıda kesilince (elle slot değişimi) yeniden denemeden önce. */
	private static final int EAT_INTERRUPT_TICKS = 20;
	/** Kombo bırakılınca yenisine başlamadan önce (menzil sınırında başla/bırak döngüsü olmasın). */
	private static final int COMBO_RETRY_TICKS = 20;
	/** Obsidyen konduktan sonra üstüne kristal için beklenen tick (DonutSMP RTT ~150 ms + pay). */
	private static final int OBSIDIAN_SETTLE_TICKS = 5;
	/** Totem patladıktan sonra elmaya başlamadan önce: AutoTotem'in F değişimi sunucuda yemeyi durduruyor. */
	private static final int EAT_AFTER_POP_TICKS = 6;
	/** Çift el açılınca en az bu kadar tick totem elde kalır (totem/kılıç arasında gidip gelmesin). */
	private static final int DANGER_HOLD_TICKS = 20;
	private static final double FOOD_START_EXTRA = 3.0;
	/** İki koyma (kristal ya da obsidyen+kristal) arası en az tick. */
	private static final int PLACE_GAP_TICKS = 3;
	/** Koyma bu kadar tick içinde sunucuda görünmezse ret sayılır (DonutSMP RTT ~150 ms). */
	private static final int PLACE_CONFIRM_TICKS = 10;
	private static final int REJECTED_BASE_TICKS = 40;
	private static final int PLACE_PAUSE_TICKS = 10;
	private static final int PLACE_PAUSE_MAX_TICKS = 40;
	private static final int STAT_BREAK = 5;
	private static final int STAT_COMBO = 6;

	public ProPvpModule() {
		super("propvp", TITLE, "Tuşa basılıyken totem, kristal, obsidyen, kılıç, altın elma ve pearl'ü birlikte kullanır",
				Category.COMBAT, NO_KEY);
		instance = this;
	}

	/** Pro PvP şu an savaşıyor mu? Açıkken PvP, Kristal Makrosu ve Oto Kristal kendini susturur. */
	public static boolean isActive() {
		return instance != null && instance.isEnabled();
	}

	/**
	 * MultiPlayerGameModeMixin.releaseUsingItem: elma yenirken oyun "sağ tık bırakıldı" deyip yemeyi kesmesin. Sağ tık
	 * bastırılmaz: basılı sağ tık elma bitince aynı tick'te ikinci elmayı başlatıyordu.
	 */
	public static boolean keepsEating() {
		ProPvpModule module = instance;
		return module != null && module.isEnabled() && module.eating;
	}

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			setEnabled(false);
			return;
		}
		startSlot = player.getInventory().getSelectedSlot();
		pending = null;
		eating = false;
		swordUntil = 0;
		gappleAfter = 0;
		totemWaited = 0;
		lastAction = "";
		java.util.Arrays.fill(stats, 0);
		sumTargetDamage = 0.0F;
		sumSelfDamage = 0.0F;
		deathLogged = false;
		foodEaten = 0;
		foodRetryAfter = 0;
		comboRetryAfter = 0;
		freshObsidian.clear();
		dangerHoldUntil = 0;
		eatSlot = -1;
		lastHitCrystalPos = null;
		recentActions.clear();
		setbacks = 0;
		rejectedBases.clear();
		placeBlockedUntil = 0;
		nextPlaceTick = 0;
		placeRejectStreak = 0;
		placeRejectTotal = 0;
		placeCheck = null;
		eatingFood = false;
		lastLoggedAction = "";
		lastTargetId = -1;
		skippedCrystals.clear();
		comboState = ComboState.IDLE;
		comboTarget = null;
		lastSwordHitTick = -1000;
		lastCrystalHitTick = -1000;
		lastComboGap = -1;
		log("başladı (totem {}, kristal {}, obsidyen {}, elma {}, pearl {})", totalTotems(player), count(player, Items.END_CRYSTAL),
				count(player, Items.OBSIDIAN), count(player, Items.GOLDEN_APPLE) + count(player, Items.ENCHANTED_GOLDEN_APPLE),
				count(player, Items.ENDER_PEARL));
	}

	@Override
	protected void onDisable() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		stopEating(mc);
		pending = null;
		if (player != null && swapBack.get() && startSlot >= 0) {
			player.getInventory().setSelectedSlot(startSlot);
		}
		startSlot = -1;
		shownTarget = null;
		shownBase = null;
		hudLines.clear();
		comboState = ComboState.IDLE;
		comboTarget = null;
		logSummary("bitti");
	}

	private void logSummary(String when) {
		log("{}: {} kombo, {} kristal, {} obsidyen, {} kristal kırma, {} kılıç, {} elma, {} yemek, {} pearl, sunucunun geri aldığı koyma {}; kırılan kristallerin tahmini hasarı: rakibe {}, sana {}",
				when + " (konum düzeltmesi " + setbacks + ")", stats[STAT_COMBO], stats[STAT_CRYSTAL], stats[STAT_OBSIDIAN], stats[STAT_BREAK], stats[STAT_SWORD], stats[STAT_GAPPLE],
				foodEaten, stats[STAT_PEARL], placeRejectTotal, String.format("%.1f", sumTargetDamage), String.format("%.1f", sumSelfDamage));
	}

	/** Ayrıntılı log (ayar kapalıysa yazılmaz). */
	private void detail(String format, Object... args) {
		if (detail.get()) {
			log(format, args);
		}
	}

	private static String num(double value) {
		return String.format("%.1f", value);
	}

	/** Oyuncunun durumu: can, emilim, açlık, eller, totem sayısı. */
	private static String me(LocalPlayer player) {
		return String.format("can %.1f+%.1f, açlık %d, elde %s, sol el %s, totem %d", player.getHealth(), player.getAbsorptionAmount(),
				player.getFoodData().getFoodLevel(), itemName(player.getMainHandItem()), itemName(player.getOffhandItem()), totalTotems(player));
	}

	private static String who(LocalPlayer player, @Nullable Entity target) {
		if (target == null) {
			return "-";
		}
		if (target instanceof Player other) {
			return String.format("%s %.2f blok, can %.1f+%.1f, hasar sayacı %d, elde %s, sol el %s", other.getName().getString(), player.distanceTo(other),
					other.getHealth(), other.getAbsorptionAmount(), other.hurtTime, itemName(other.getMainHandItem()), itemName(other.getOffhandItem()));
		}
		return String.format("%s %.2f blok", target.getType().toShortString(), player.distanceTo(target));
	}

	private static String itemName(ItemStack stack) {
		if (stack.isEmpty()) {
			return "boş";
		}
		String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return stack.getCount() > 1 ? stack.getCount() + "x " + id : id;
	}

	/** Kırılan kristal başına tahmin (sunucunun [Hasar] satırlarıyla karşılaştırmak için). */
	private CrystalPlanner.Limits limits() {
		return new CrystalPlanner.Limits(minDamage.get(), maxSelf.get(), antiSuicide.get(), true, selfMargin.get(), minRatio.getFloat());
	}

	/** ClientPacketListenerMixin.handleEntityEvent TAIL: totem patlaması (benim ya da rakibin). */
	public static void onEntityEvent(ClientboundEntityEventPacket packet) {
		ProPvpModule module = instance;
		Minecraft mc = Minecraft.getInstance();
		if (module == null || mc.level == null || mc.player == null || packet.getEventId() != EntityEvent.PROTECTED_FROM_DEATH) {
			return;
		}
		Entity entity = packet.getEntity(mc.level);
		if (entity == mc.player) {
			module.lastOwnPopTick = module.ticks;
			module.detail("benim totemim patladı ({}; kombo {})", me(mc.player), module.comboState.name);
		} else if (entity instanceof Player other) {
			int pops = module.enemyPops.merge(other.getId(), 1, Integer::sum);
			module.log("rakibin totemi patladı: {} ({}. kez; {})", other.getName().getString(), pops, who(mc.player, other));
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		ticks++;
		LocalPlayer player = mc.player;
		// Basılı tutma: tuş bırakılınca kapanır. Tuş atanmamışsa (ClickGUI'den açıldıysa) açık kalır
		if (player == null || !keyMapping().isUnbound() && !Keys.isPhysicallyDown(keyMapping())) {
			setEnabled(false);
			return;
		}
		if (!player.isAlive() || player.getHealth() <= 0.0F) {
			if (!deathLogged) {
				deathLogged = true;
				logSummary("öldün, şimdiye kadar");
			}
			return;
		}
		deathLogged = false;
		if (mc.level == null || mc.gameMode == null) {
			return;
		}
		if (totem.get() && !siblingOn("autototem") && refillTotem(player)) {
			act("Totem sol ele");
		}
		if (eating) {
			continueEating(mc, player);
		}
		buildHud(player);
	}

	@Override
	public void onPreMotion(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null || mc.gameMode == null || !player.isAlive() || player.isSpectator()
				|| mc.gui.screen() != null || player.containerMenu != player.inventoryMenu) {
			return;
		}
		checkPlacement(level, player);
		if (eating || player.isUsingItem()) {
			return;
		}
		Pending waiting = pending;
		if (waiting != null) {
			if (waiting.ready().getAsBoolean()) {
				pending = null;
				detail("bakış hazır ({}): {} tick bekledi, sunucu bakışı {}", waiting.name(), ticks - waiting.tick(), Rotations.describeServerLook());
				waiting.action().run();
				return;
			}
			if (ticks - waiting.tick() > PENDING_TICKS) {
				log("vazgeçildi ({}): sunucunun bildiği bakış hedefe değmedi (istenen {}/{}, sunucu {})", waiting.name(),
						String.format("%.1f", waiting.yaw()), String.format("%.1f", waiting.pitch()), Rotations.describeServerLook());
				pending = null;
			} else {
				// Başka bir modül bu tick'in bakışını aldıysa yeniden iste
				Rotations.faceServer(waiting.yaw(), waiting.pitch());
				return;
			}
		}

		List<Player> targets = CrystalTargets.find(level, player, targetRange.get(), CrystalTargets.PRIORITY_CLOSEST, MAX_TARGETS);
		shownTarget = targets.isEmpty() ? null : targets.getFirst();
		shownBase = null;
		int targetId = shownTarget == null ? -1 : shownTarget.getId();
		if (targetId != lastTargetId) {
			lastTargetId = targetId;
			detail(shownTarget == null ? "hedef yok ({})" : "hedef: {} ({})", shownTarget == null ? me(player) : who(player, shownTarget), me(player));
		}

		if (handleDanger(player) || tryPearl(mc, player, level, targets) || tryGapple(mc, player, targets) || targets.isEmpty()) {
			return;
		}
		tryAttack(mc, player, level, targets);
	}

	// --- 1) Hayatta kal ---

	private boolean refillTotem(LocalPlayer player) {
		// Elma yenirken de: sol el boşken yemek, düello testinde 6 totemle ölmeye yol açtı (ana eldeki elmaya dokunmaz)
		if (player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
			totemWaited = 0;
			return false;
		}
		if (player.containerMenu != player.inventoryMenu || !player.containerMenu.getCarried().isEmpty() || Inventories.swapPending()) {
			return false;
		}
		// Bir tick bekle: patlamadan sonra sunucunun "sol el boş" bildirimi gelmeden tıklanırsa DonutSMP yok sayıyor
		if (totemWaited++ < 1) {
			return false;
		}
		for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++) {
			if (player.inventoryMenu.getSlot(i).getItem().is(Items.TOTEM_OF_UNDYING)) {
				totemWaited = 0;
				boolean sent = Inventories.swapUnopenedUnpredicted(i, OFFHAND_BUTTON);
				detail("sol ele totem: slot {} {} ({})", i, sent ? "gönderildi" : "gönderilemedi (önceki değişim bekleniyor)", me(player));
				return sent;
			}
		}
		return false;
	}

	/** Ölümcül tehlike varken ana elde totem tutulur ve saldırılmaz. true: bu tick başka iş yok. */
	private boolean handleDanger(LocalPlayer player) {
		if (PredictDoubleHandModule.isHolding()) {
			return true;
		}
		boolean holding = player.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
		if (doubleHand.get() && holding && ticks < dangerHoldUntil) {
			// Tehlike az önce vardı: totemi hemen bırakıp kılıca geçme (her slot değişimi kılıç dolumunu sıfırlar)
			return true;
		}
		if (!doubleHand.get() || !danger()) {
			return false;
		}
		dangerHoldUntil = ticks + DANGER_HOLD_TICKS;
		if (holding) {
			return true;
		}
		int slot = Inventories.hotbarIndexOf(stack -> stack.is(Items.TOTEM_OF_UNDYING));
		if (slot < 0) {
			return false;
		}
		player.getInventory().setSelectedSlot(slot);
		act("Çift el totem");
		log("çift el: ölümcül tehlike (can {}; mace dalışı {}, en kötü patlama {}; slot {}; {})", String.format("%.1f", player.getHealth() + player.getAbsorptionAmount()),
				Threats.maceDive(DANGER_RANGE), num(Threats.worstExplosion(DANGER_RANGE, true, true)), slot, me(player));
		return true;
	}

	private static boolean danger() {
		return Threats.maceDive(DANGER_RANGE) || Threats.lethal(Threats.worstExplosion(DANGER_RANGE, true, true));
	}

	// --- 2) Kaç ---

	private boolean tryPearl(Minecraft mc, LocalPlayer player, ClientLevel level, List<Player> targets) {
		if (!pearl.get() || targets.isEmpty() || totalTotems(player) > pearlTotems.get()
				|| player.getHealth() + player.getAbsorptionAmount() > pearlHealth.getFloat() * HEARTS) {
			return false;
		}
		int slot = Inventories.hotbarIndexOf(stack -> stack.is(Items.ENDER_PEARL));
		if (slot < 0 || player.getCooldowns().isOnCooldown(player.getInventory().getItem(slot)) || PearlThrows.ownPearlInFlight(level, player)) {
			return false;
		}
		Player enemy = targets.getFirst();
		PearlThrows.Throw plan = planEscape(level, player, enemy);
		if (plan == null) {
			return false;
		}
		Rotations.faceServer(plan.yaw(), plan.pitch());
		pending = new Pending("pearl", plan.yaw(), plan.pitch(), () -> Rotations.serverLookNear(plan.yaw(), plan.pitch(), 1.0), () -> {
			int previous = PearlThrows.useAimed(mc, player, slot, plan);
			player.getInventory().setSelectedSlot(previous);
			stats[STAT_PEARL]++;
			act("Pearl ile kaç");
			log("pearl: {} blok uzağa ({} totem, can {})", String.format("%.0f", PearlThrows.horizontalDistance(player.position(), plan.landing())),
					totalTotems(player), String.format("%.1f", player.getHealth() + player.getAbsorptionAmount()));
		}, ticks);
		return true;
	}

	/**
	 * Rakibin ters yönüne, 12-35 blok arası, 20 bloğa en yakın iniş. Uzun yüksek atışlar (eski Oto Pearl'ün sorunu) havada
	 * 3-4 saniye kalıyordu; burada pitch -45'ten dik atılmaz.
	 */
	private static PearlThrows.@Nullable Throw planEscape(ClientLevel level, LocalPlayer player, Player enemy) {
		float away = PearlThrows.yawTowards(enemy.position(), player.position());
		PearlThrows.Throw best = null;
		double bestScore = Double.MAX_VALUE;
		for (int yawOffset = -60; yawOffset <= 60; yawOffset += 20) {
			for (int pitch = -45; pitch <= 5; pitch += 5) {
				float yaw = Mth.wrapDegrees(away + yawOffset);
				Vec3 landing = PearlThrows.simulate(level, player, yaw, pitch);
				if (landing == null || PearlThrows.unsafe(level, landing) || player.getY() - landing.y > PEARL_MAX_DROP) {
					continue;
				}
				double distance = PearlThrows.horizontalDistance(player.position(), landing);
				if (distance < PEARL_MIN || distance > PEARL_MAX || PearlThrows.horizontalDistance(enemy.position(), landing) < PEARL_ENEMY_MIN) {
					continue;
				}
				double score = Math.abs(distance - PEARL_BEST) + Math.abs(yawOffset) * 0.05;
				if (score < bestScore) {
					bestScore = score;
					best = new PearlThrows.Throw(yaw, pitch, landing);
				}
			}
		}
		return best;
	}

	// --- 3) İyileş ---

	private boolean tryGapple(Minecraft mc, LocalPlayer player, List<Player> targets) {
		if (ticks < gappleAfter) {
			return false;
		}
		// Önce totem: sol el boşken (yenisi gelmeden) yemeye başlama
		if (totem.get() && !player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && totalTotems(player) > 0) {
			return false;
		}
		boolean enemyNear = !targets.isEmpty() && player.distanceTo(targets.getFirst()) < safeDistance.getDouble();
		float health = player.getHealth() + player.getAbsorptionAmount();
		int slot = gapple.get() ? gappleSlot(player) : -1;
		if (slot >= 0) {
			String reason = null;
			if (gappleAfterPop.get() && ticks - lastOwnPopTick < POP_RECENT_TICKS) {
				reason = "totem patladı";
			} else if (!enemyNear && health <= gappleHealth.getFloat() * HEARTS) {
				reason = "can az";
			} else if (gappleRefresh.get() && !enemyNear && !player.hasEffect(MobEffects.ABSORPTION)) {
				reason = "emicilik bitti";
			}
			// Totem patlayınca 45 sn Yenilenme II + 8 emilim gelir; altın elma (5 sn Yenilenme II, 4 emilim) bunlar sürerken
			// hiçbir şey eklemez, yalnızca saldırıyı durdurur. Önceki dövüşte 2,5 dakikada 22 kez elmaya başlandı
			boolean enchantedApple = player.getInventory().getItem(slot).is(Items.ENCHANTED_GOLDEN_APPLE);
			if (reason != null && !enchantedApple && player.hasEffect(MobEffects.REGENERATION) && player.getAbsorptionAmount() >= 4.0F) {
				if (ticks % 40 == 0) {
					detail("elma atlandı ({}): yenilenme ve emilim zaten var, elma bir şey katmaz", reason);
				}
				reason = null;
			}
			if (reason != null && ticks - lastOwnPopTick < EAT_AFTER_POP_TICKS) {
				// AutoTotem bu tick'lerde F ile sol ele totem alıyor; F sunucuda yemeyi durduruyor (vanilla). Biraz bekle
				return false;
			}
			if (reason != null && (Inventories.swapPending() || !player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && totalTotems(player) > 0)) {
				return false;
			}
			if (reason != null) {
				return startEating(mc, player, slot, false, reason, targets);
			}
		}
		return tryFood(mc, player, targets, enemyNear);
	}

	/**
	 * Normal yemek (altın elma dışı): açlık {@link #foodLevel} altına inince, rakip güvenli uzaklıktayken. Açlık 18 altında doğal
	 * can yenilenmesi durur; dövüşte can yalnızca elma ve totemden gelir. Zararlı (zehir, açlık, ışınlanma...) yiyecekler yenmez.
	 */
	private boolean tryFood(Minecraft mc, LocalPlayer player, List<Player> targets, boolean enemyNear) {
		int hunger = player.getFoodData().getFoodLevel();
		if (!food.get() || enemyNear || ticks < foodRetryAfter || hunger >= foodLevel.get() || !player.canEat(false) || mc.level == null) {
			return false;
		}
		// Bırakma mesafesinden 3 blok fazla boşluk olmadan başlama: sınırdaki rakip başla/bırak döngüsüne sokuyordu
		if (!CrystalTargets.find(mc.level, player, safeDistance.getDouble() + FOOD_START_EXTRA, CrystalTargets.PRIORITY_CLOSEST, 1).isEmpty()) {
			return false;
		}
		int slot = foodSlot(player);
		if (slot < 0) {
			if (ticks % 200 == 0) {
				detail("yemek yok: açlık {}, hotbar'da yenebilecek normal yemek bulunamadı", hunger);
			}
			return false;
		}
		return startEating(mc, player, slot, true, "açlık " + hunger, targets);
	}

	private boolean startEating(Minecraft mc, LocalPlayer player, int slot, boolean normalFood, String reason, List<Player> targets) {
		int previous = player.getInventory().getSelectedSlot();
		player.getInventory().setSelectedSlot(slot);
		ItemStack eaten = player.getMainHandItem();
		String name = itemName(eaten);
		InteractionResult result = mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
		if (!result.consumesAction()) {
			detail("{} başlatılamadı: {} ({}; slot {} -> {})", normalFood ? "yemek" : "elma", name, result, previous, slot);
			return false;
		}
		eating = true;
		eatingFood = normalFood;
		eatingName = name;
		eatStartTick = ticks;
		eatSlot = slot;
		eatStartCount = player.getInventory().getItem(slot).getCount();
		eatStopCause = "";
		eatSlotTrail.setLength(0);
		lastEatSelected = slot;
		if (!normalFood) {
			lastOwnPopTick = -1000;
		}
		act(normalFood ? "Yemek yeniyor" : "Elma yeniyor");
		log("{}: {} ({}; slot {} -> {}; {}; en yakın rakip: {})", normalFood ? "yemek" : "elma", name, reason, previous, slot, me(player),
				targets.isEmpty() ? "yok" : who(player, targets.getFirst()));
		return true;
	}

	private void continueEating(Minecraft mc, LocalPlayer player) {
		int nowSelected = player.getInventory().getSelectedSlot();
		if (nowSelected != lastEatSelected) {
			eatSlotTrail.append(ticks - eatStartTick).append(". tick: slot ").append(lastEatSelected).append(" -> ").append(nowSelected).append("; ");
			lastEatSelected = nowSelected;
		}
		if (!player.isUsingItem() && ticks - eatStartTick > 1) {
			stopEating(mc);
			int took = ticks - eatStartTick;
			int selected = player.getInventory().getSelectedSlot();
			ItemStack inSlot = eatSlot >= 0 ? player.getInventory().getItem(eatSlot) : ItemStack.EMPTY;
			boolean consumed = eatSlot >= 0 && inSlot.getCount() < eatStartCount;
			if (consumed) {
				if (eatingFood) {
					foodEaten++;
				} else {
					stats[STAT_GAPPLE]++;
				}
				gappleAfter = ticks + GAPPLE_SETTLE_TICKS;
				act(eatingFood ? "Yemek yendi" : "Elma yendi");
				detail("{} yendi: {} ({} tick sürdü; {})", eatingFood ? "yemek" : "elma", eatingName, took, me(player));
			} else {
				// Yarıda kesildi: çoğunlukla elle slot değiştirildi (pearl, kılıç...). Hemen yeniden başlamak oyuncuyla kavga ediyordu
				String why = selected != eatSlot ? "slot değişti (" + eatSlot + " -> " + selected + ", elde " + itemName(player.getMainHandItem()) + ")"
						: "sunucu ya da oyun yemeyi bitirdi";
				gappleAfter = ticks + EAT_INTERRUPT_TICKS;
				log("{} yarıda kesildi: {} ({} tick, gereken ~32; {}); kesen: {}; yerken slotlar: {}; {} tick yeniden denenmeyecek; {}", eatingFood ? "yemek" : "elma",
						eatingName, took, why, eatStopCause.isEmpty() ? "bilinmiyor" : eatStopCause, eatSlotTrail.length() == 0 ? "değişmedi" : eatSlotTrail,
						EAT_INTERRUPT_TICKS, me(player));
			}
			eatSlot = -1;
			return;
		}
		if (doubleHand.get() && danger()) {
			// Ölümcül tehlike: yemeyi bırakıp ana ele totem
			stopEating(mc);
			log("{} bırakıldı: ölümcül tehlike ({})", eatingFood ? "yemek" : "elma", me(player));
			return;
		}
		if (eatingFood && mc.level != null) {
			// Normal yemek uzun sürer ve can vermez: rakip yaklaşınca bırak, savaşa dön
			List<Player> near = CrystalTargets.find(mc.level, player, safeDistance.getDouble(), CrystalTargets.PRIORITY_CLOSEST, 1);
			if (!near.isEmpty()) {
				stopEating(mc);
				foodRetryAfter = ticks + FOOD_RETRY_TICKS;
				log("yemek bırakıldı: rakip yaklaştı ({})", who(player, near.getFirst()));
			}
		}
	}

	/** Hotbar'daki en doyurucu güvenli normal yemek; yoksa -1. */
	private static int foodSlot(LocalPlayer player) {
		Inventory inventory = player.getInventory();
		int bestSlot = -1;
		float bestScore = 0.0F;
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
				continue;
			}
			net.minecraft.world.food.FoodProperties props = stack.get(net.minecraft.core.component.DataComponents.FOOD);
			if (props == null || !safeFood(stack.get(net.minecraft.core.component.DataComponents.CONSUMABLE))) {
				continue;
			}
			float score = props.nutrition() + props.saturation();
			if (score > bestScore) {
				bestScore = score;
				bestSlot = slot;
			}
		}
		return bestSlot;
	}

	private static boolean safeFood(net.minecraft.world.item.component.@Nullable Consumable consumable) {
		if (consumable == null) {
			return true;
		}
		for (net.minecraft.world.item.consume_effects.ConsumeEffect effect : consumable.onConsumeEffects()) {
			if (effect instanceof net.minecraft.world.item.consume_effects.TeleportRandomlyConsumeEffect) {
				return false;
			}
			if (effect instanceof net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect apply) {
				for (net.minecraft.world.effect.MobEffectInstance instance : apply.effects()) {
					if (!instance.getEffect().value().isBeneficial()) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private void stopEating(Minecraft mc) {
		if (!eating) {
			return;
		}
		// Önce bayrak: releaseUsingItem artık engellenmesin (bkz. keepsEating)
		eating = false;
		LocalPlayer player = mc.player;
		if (player != null && mc.gameMode != null && player.isUsingItem() && !mc.options.keyUse.isDown()) {
			mc.gameMode.releaseUsingItem(player);
		}
	}

	private int gappleSlot(LocalPlayer player) {
		Item first = preferEnchanted.get() ? Items.ENCHANTED_GOLDEN_APPLE : Items.GOLDEN_APPLE;
		Item second = preferEnchanted.get() ? Items.GOLDEN_APPLE : Items.ENCHANTED_GOLDEN_APPLE;
		int slot = Inventories.hotbarIndexOf(stack -> stack.is(first));
		return slot >= 0 ? slot : Inventories.hotbarIndexOf(stack -> stack.is(second));
	}

	// --- 4) Saldır ---

	private void tryAttack(Minecraft mc, LocalPlayer player, ClientLevel level, List<Player> targets) {
		Player melee = meleeTarget(player, targets);
		if (combo.get() && sword.get() && crystal.get() && runCombo(mc, player, level, targets, melee)) {
			return;
		}
		boolean holdingWeapon = isWeapon(player.getMainHandItem());
		// Elde dolu kılıç varsa önce o: geçiş dolumu sıfırlar, hazır vuruş boşa gitmesin
		if (sword.get() && melee != null && holdingWeapon && canSwing(player)) {
			attackEntity(mc, player, melee, "Kılıç", STAT_SWORD);
			return;
		}
		boolean swordCommitted = sword.get() && melee != null && holdingWeapon && ticks < swordUntil;
		if (crystal.get() && !swordCommitted) {
			CrystalPlanner.Limits limits = limits();
			if (tryBreak(mc, player, level, targets, limits) || tryPlace(mc, player, level, targets, limits)
					|| (obsidian.get() && tryObsidian(mc, player, level, targets, limits))) {
				return;
			}
		}
		if (sword.get() && melee != null && !holdingWeapon && switchToWeapon(player)) {
			swordUntil = ticks + SWORD_COMMIT_TICKS;
			act("Kılıca geç");
		}
	}

	/**
	 * Kombo: büyülü kılıçla (zıplayıp düşerken, kritik) vur, rakip havaya kalksın; hemen 1. kristal; 2. kristal konur ama
	 * rakibin hasarsızlığı bitince patlatılır (d-tap). Hasarsızlık (vuruştan sonraki 10 tick) içinde gelen hasarın yalnızca
	 * öncekini aşan kısmı işlenir: 2. kristal 1.'nin hemen ardından patlarsa neredeyse boşa gider.
	 *
	 * @return true: bu tick'in işi komboda yapıldı (ya da kombo bekliyor); false: kombo yok, normal saldırı
	 */
	private boolean runCombo(Minecraft mc, LocalPlayer player, ClientLevel level, List<Player> targets, @Nullable Player melee) {
		Player target = comboTarget;
		if (comboState != ComboState.IDLE) {
			String abort = null;
			if (target == null || !target.isAlive() || target.isRemoved() || player.distanceTo(target) > targetRange.get()) {
				abort = "hedef gitti";
			} else if (ticks - comboStateTick > COMBO_STEP_TICKS) {
				abort = comboState.name + " adımı çok uzun sürdü";
			} else if (comboState == ComboState.PREP && !player.isWithinEntityInteractionRange(target, 0.0)) {
				abort = "hedef kılıç menzilinden çıktı";
			}
			if (abort != null) {
				log("kombo bırakıldı ({}): {}; {} tick yeni kombo yok; hedef {}", comboState.name, abort, COMBO_RETRY_TICKS, who(player, target));
				comboState = ComboState.IDLE;
				comboTarget = null;
				comboRetryAfter = ticks + COMBO_RETRY_TICKS;
				return false;
			}
		}
		if (comboState == ComboState.IDLE) {
			if (melee == null || ticks < comboRetryAfter || Inventories.hotbarIndexOf(ProPvpModule::isWeapon) < 0
					|| Inventories.hotbarIndexOf(stack -> stack.is(Items.END_CRYSTAL)) < 0) {
				return false;
			}
			comboTarget = melee;
			target = melee;
			setCombo(ComboState.PREP);
			comboStartTick = ticks;
			jumped = false;
			comboPrepared = false;
		}
		List<Player> focus = List.of(target);
		CrystalPlanner.Limits limits = limits();
		shownTarget = target;
		switch (comboState) {
			case PREP -> {
				if (lastSwordHitTick >= comboStateTick) {
					comboHitTick = lastSwordHitTick;
					setCombo(ComboState.CRYSTAL1);
					return runCombo(mc, player, level, targets, melee);
				}
				// Vuruştan önce hazırlık: rakibin yanında obsidyen + kristal dursun; vuruştan sonra yalnızca kırmak kalır (bakış
				// çevir + vur, 1-2 tick). Kılıca sonra geçilir: başka eşyaya geçmek kılıcın dolumunu sıfırlar
				if (!comboPrepared) {
					if (bestCrystal(level, player, focus, limits, false) != null) {
						comboPrepared = true;
					} else if (crystalComing(level, player)) {
						return true;
					} else if (tryPlace(mc, player, level, focus, limits) || (obsidian.get() && tryObsidian(mc, player, level, focus, limits))) {
						act("Kombo: hazırlık");
						return true;
					} else {
						// Yer yok: yine de vurulur, 1. kristal vuruştan sonra aranır
						comboPrepared = true;
					}
				}
				if (!isWeapon(player.getMainHandItem())) {
					switchToWeapon(player);
					act("Kombo: kılıca geç");
					return true;
				}
				boolean ready = canSwing(player);
				if (critJump.get() && ticks - comboStateTick < CRIT_WAIT_TICKS) {
					// Kritik: dolum dolunca zıpla, düşerken vur (1.5 kat hasar ve daha çok savrulma)
					if (player.onGround()) {
						if (ready && !jumped && !player.isInWater() && !player.onClimbable()) {
							player.jumpFromGround();
							jumped = true;
							act("Kombo: zıpla");
						}
						if (jumped && ticks - comboStateTick < CRIT_WAIT_TICKS / 2) {
							return true;
						}
					} else if (player.getDeltaMovement().y >= 0.0 || player.fallDistance <= 0.0) {
						return true;
					}
				}
				if (ready) {
					attackEntity(mc, player, target, "Kombo: kılıç", STAT_SWORD);
				}
				return true;
			}
			case CRYSTAL1 -> {
				if (lastCrystalHitTick >= comboStateTick) {
					setCombo(ComboState.CRYSTAL2);
					comboCrystal1Tick = lastCrystalHitTick;
					comboPrevHurt = target.hurtTime;
					comboSawHurt = false;
					return runCombo(mc, player, level, targets, melee);
				}
				if (tryBreak(mc, player, level, focus, limits)) {
					act("Kombo: 1. kristal");
					return true;
				}
				// Az önce konan kristal henüz gelmedi ya da vurulamayacak kadar genç: ikincisini koyma, bekle
				if (crystalComing(level, player)) {
					return true;
				}
				if (tryPlace(mc, player, level, focus, limits) || (obsidian.get() && tryObsidian(mc, player, level, focus, limits))) {
					return true;
				}
				// Kristal koyulan yerin üstünde az önce vurulan kristal istemcide hâlâ duruyor olabilir: bir ping beklenir
				return ticks - comboStateTick < 6 || abortNoSpot();
			}
			case CRYSTAL2 -> {
				if (lastCrystalHitTick >= comboStateTick) {
					stats[STAT_COMBO]++;
					lastComboGap = lastCrystalHitTick - comboCrystal1Tick;
					log("kombo: kılıç -> 1. kristal {} tick -> 2. kristal {} tick (hedef {}, can {})", comboCrystal1Tick - comboHitTick,
							lastCrystalHitTick - comboCrystal1Tick, target.getName().getString(),
							String.format("%.1f", target.getHealth() + target.getAbsorptionAmount()));
					act("Kombo tamam");
					comboState = ComboState.IDLE;
					comboTarget = null;
					return true;
				}
				// Rakibin istemcideki "hasar aldı" sayacı: hasar paketi gelince 10 olur, her tick 1 iner; 0 olunca sunucu tam
				// hasarı yeniden işler. 1. kristalin hasarı bir ping sonra gelir: sayaç yeniden yükselmeden (kılıcın kalan
				// sayacı inerken) patlatmak erken olur. Hasar hiç görünmezse (paket yok) DTAP_FALLBACK_TICKS sonra patlatılır.
				if (target.hurtTime > comboPrevHurt) {
					comboSawHurt = true;
				}
				comboPrevHurt = target.hurtTime;
				int sinceFirst = ticks - comboCrystal1Tick;
				boolean vulnerable = sinceFirst >= MIN_DTAP_TICKS
						&& ((comboSawHurt && target.hurtTime <= dtapEarly.get()) || sinceFirst >= DTAP_FALLBACK_TICKS);
				if (tryBreak(mc, player, level, focus, limits, vulnerable)) {
					act(vulnerable ? "Kombo: 2. kristal" : "Kombo: hasarsızlık bekleniyor");
					return true;
				}
				if (crystalComing(level, player)) {
					return true;
				}
				if (tryPlace(mc, player, level, focus, limits) || (obsidian.get() && tryObsidian(mc, player, level, focus, limits))) {
					return true;
				}
				return ticks - comboStateTick < 6 || abortNoSpot();
			}
			default -> {
				return false;
			}
		}
	}

	/** Vurulabilecek en iyi kristal; requireAge: en az {@link #minAge} tick yaşamış olsun. */
	private CrystalPlanner.@Nullable Break bestCrystal(ClientLevel level, LocalPlayer player, List<Player> targets, CrystalPlanner.Limits limits,
			boolean requireAge) {
		CrystalPlanner.Break best = null;
		for (EndCrystal candidate : level.getEntitiesOfClass(EndCrystal.class, player.getBoundingBox().inflate(6.0), Entity::isAlive)) {
			if (justHit(candidate) || (requireAge && candidate.tickCount < minAge.get()) || !player.isWithinEntityInteractionRange(candidate, 0.0)) {
				continue;
			}
			CrystalPlanner.Outcome outcome = CrystalPlanner.evaluate(level, player, targets, candidate.position(), limits);
			if (outcome == null) {
				logSkipped(level, player, targets, candidate, limits);
			}
			if (outcome != null && (best == null || outcome.targetDamage() > best.outcome().targetDamage())) {
				best = new CrystalPlanner.Break(candidate, outcome);
			}
		}
		return best;
	}

	/** Kristal yolda: az önce kondu (sunucudan henüz gelmedi) ya da geldi ama vurulamayacak kadar genç. */
	private boolean crystalComing(ClientLevel level, LocalPlayer player) {
		if (lastPlaced != null && ticks - lastPlacedTick < PLACE_WAIT_TICKS) {
			return true;
		}
		if (obsidianSettling(level)) {
			return true;
		}
		for (EndCrystal candidate : level.getEntitiesOfClass(EndCrystal.class, player.getBoundingBox().inflate(6.0), Entity::isAlive)) {
			if (!justHit(candidate) && candidate.tickCount < minAge.get()) {
				return true;
			}
		}
		return false;
	}

	private boolean abortNoSpot() {
		// Neden yer yok: hedefin çevresindeki tabanların durumu (üstü dolu mu, ne duruyor)
		StringBuilder why = new StringBuilder();
		Minecraft mc = Minecraft.getInstance();
		Player target = comboTarget;
		if (mc.level != null && target != null) {
			for (BlockPos pos : BlockPos.betweenClosed(target.blockPosition().offset(-3, -3, -3), target.blockPosition().offset(3, 1, 3))) {
				if (!CrystalPlanner.isCrystalBase(mc.level.getBlockState(pos))) {
					continue;
				}
				AABB space = new AABB(pos.above()).expandTowards(0.0, 1.0, 0.0);
				List<Entity> inside = mc.level.getEntities((Entity) null, space, Entity::isAlive);
				why.append(' ').append(pos.toShortString()).append(inside.isEmpty() ? (mc.level.isEmptyBlock(pos.above()) ? "=boş" : "=üstü blok")
						: "=" + inside.getFirst().getType().toShortString());
				Vec3 center = CrystalPlanner.crystalCenter(pos);
				why.append(String.format(" (hedef %.1f, sen %.1f)", CrystalDamage.damage(mc.level, target, center), CrystalDamage.damage(mc.level, mc.player, center)));
			}
		}
		if (mc.level != null && mc.player != null) {
			for (EndCrystal c : mc.level.getEntitiesOfClass(EndCrystal.class, mc.player.getBoundingBox().inflate(6.0), Entity::isAlive)) {
				why.append(String.format(" | kristal %s yaş %d%s%s", c.blockPosition().toShortString(), c.tickCount, justHit(c) ? " az önce vuruldu" : "",
						mc.player.isWithinEntityInteractionRange(c, 0.0) ? "" : " menzil dışı"));
			}
		}
		log("kombo bırakıldı ({}): kristal koyacak yer yok;{}", comboState.name, why.length() == 0 ? " yakında taban yok" : why);
		comboState = ComboState.IDLE;
		comboTarget = null;
		comboRetryAfter = ticks + COMBO_RETRY_TICKS;
		return false;
	}

	private void setCombo(ComboState state) {
		if (comboState != state) {
			detail("kombo adımı: {} -> {} (hedef {}; {})", comboState.name, state.name, comboTarget == null ? "-" : comboTarget.getName().getString(),
					Minecraft.getInstance().player == null ? "-" : me(Minecraft.getInstance().player));
		}
		comboState = state;
		comboStateTick = ticks;
	}

	private boolean tryBreak(Minecraft mc, LocalPlayer player, ClientLevel level, List<Player> targets, CrystalPlanner.Limits limits) {
		return tryBreak(mc, player, level, targets, limits, true);
	}

	/**
	 * @param mayHit false: kristal kırılmaz, yalnızca sunucuya bildirilen bakış ona çevrilir (vakti gelince bakış beklemeden
	 *               aynı tick'te vurulsun diye); kırılacak kristal varsa yine true döner
	 */
	private boolean tryBreak(Minecraft mc, LocalPlayer player, ClientLevel level, List<Player> targets, CrystalPlanner.Limits limits, boolean mayHit) {
		CrystalPlanner.Break best = bestCrystal(level, player, targets, limits, true);
		if (best == null) {
			return false;
		}
		shownTarget = best.outcome().target();
		if (!mayHit) {
			AABB box = best.crystal().getBoundingBox();
			if (!Rotations.sentFacing(box, player.entityInteractionRange())) {
				float[] aim = aimInto(player, box);
				Rotations.faceServer(aim[0], aim[1]);
			}
			return true;
		}
		attackEntity(mc, player, best.crystal(), "Kristal kır", STAT_BREAK, best.outcome());
		return true;
	}

	/** Hazır obsidyen / bedrock tabana kristal. */
	private boolean tryPlace(Minecraft mc, LocalPlayer player, ClientLevel level, List<Player> targets, CrystalPlanner.Limits limits) {
		if (!mayPlace()) {
			return false;
		}
		CrystalPlanner.Placement best = CrystalPlanner.bestPlacement(level, player, targets, placeRange.get(), limits,
				base -> breakable(player, base) && !isRejected(base) && !isFresh(base));
		if (best == null || (best.base().equals(lastPlaced) && ticks - lastPlacedTick < REPLACE_TICKS)) {
			return false;
		}
		int crystalSlot = Inventories.hotbarIndexOf(stack -> stack.is(Items.END_CRYSTAL));
		if (crystalSlot < 0) {
			return false;
		}
		BlockPos base = best.base();
		shownBase = base;
		shownTarget = best.outcome().target();
		Vec3 aimPoint = faceCenter(player, base);
		float[] aim = Rotations.needed(aimPoint);
		// Taban koyma menzilinde (5 blok) seçilir; ışın en az o kadar uzun olmalı
		double range = player.blockInteractionRange() + 1.0;
		BooleanSupplier ready = () -> {
			BlockHitResult ray = Rotations.sentRay(base, range);
			return ray != null && ray.getBlockPos().equals(base);
		};
		Runnable place = () -> {
			BlockHitResult ray = Rotations.sentRay(base, range);
			if (ray == null || !CrystalPlanner.canPlace(level, base)) {
				return;
			}
			placeCrystal(mc, player, crystalSlot, ray, base);
		};
		schedule("kristal", aim, ready, place);
		return true;
	}

	/**
	 * Rakibin yanına, zemine obsidyen; aynı bakışla aynı tick'te üstüne kristal. Bakış altındaki bloğun üst yüzünün
	 * ortasına çevrilir: o ışın önce obsidyenin konacağı boş hücreden geçer, sonra zeminin üst yüzüne değer (obsidyen
	 * tıklaması). Obsidyen konunca aynı ışın onun bir yüzüne değer; kristal o yüze konur (kristal tabanın hangi yüzüne
	 * tıklandığına bakmaz). Obsidyenin üst yüzüne çevrilen ışın, hedef 2-3 blok ötedeyken zemine hiç değmiyordu.
	 */
	private boolean tryObsidian(Minecraft mc, LocalPlayer player, ClientLevel level, List<Player> targets, CrystalPlanner.Limits limits) {
		int obsidianSlot = Inventories.hotbarIndexOf(stack -> stack.is(Items.OBSIDIAN));
		int crystalSlot = Inventories.hotbarIndexOf(stack -> stack.is(Items.END_CRYSTAL));
		if (obsidianSettling(level)) {
			return true;
		}
		if (!mayPlace() || obsidianSlot < 0 || crystalSlot < 0) {
			return false;
		}
		BlockPos base = bestObsidianSpot(level, player, targets, limits);
		if (base == null) {
			return false;
		}
		shownBase = base;
		BlockPos support = base.below();
		float[] aim = Rotations.needed(new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5));
		double range = player.blockInteractionRange() + 1.0;
		BooleanSupplier ready = () -> {
			BlockHitResult supportRay = Rotations.sentRay(support, range);
			return supportRay != null && supportRay.getDirection() == Direction.UP && Rotations.sentRay(base, range) != null;
		};
		Runnable place = () -> {
			BlockHitResult supportRay = Rotations.sentRay(support, range);
			BlockHitResult baseRay = Rotations.sentRay(base, range);
			if (supportRay == null || supportRay.getDirection() != Direction.UP || baseRay == null || !level.getBlockState(base).canBeReplaced()) {
				return;
			}
			Inventory inventory = player.getInventory();
			inventory.setSelectedSlot(obsidianSlot);
			ItemStack held = player.getMainHandItem();
			InteractionResult placed = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, supportRay);
			swingIfPredicted(player, placed, held);
			if (!placed.consumesAction() || !CrystalPlanner.isCrystalBase(level.getBlockState(base))) {
				log("obsidyen konamadı: {} {}", placed, base.toShortString());
				return;
			}
			stats[STAT_OBSIDIAN]++;
			placeCheck = new PlaceCheck(base, false, ticks);
			freshObsidian.put(base.immutable(), ticks);
			nextPlaceTick = ticks + PLACE_GAP_TICKS;
			// Kristal aynı tick konmaz: sunucu obsidyeni görmeden gelen kristali reddediyordu (yan yüze konanların çoğu)
			detail("obsidyen kondu: {} (zemin {}, hedef {}); kristal {} tick sonra", base.toShortString(), support.toShortString(), who(player, shownTarget),
					OBSIDIAN_SETTLE_TICKS);
		};
		schedule("obsidyen", aim, ready, place);
		return true;
	}

	private void placeCrystal(Minecraft mc, LocalPlayer player, int crystalSlot, BlockHitResult click, BlockPos base) {
		player.getInventory().setSelectedSlot(crystalSlot);
		ItemStack held = player.getMainHandItem();
		InteractionResult result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, click);
		swingIfPredicted(player, result, held);
		lastPlaced = base;
		lastPlacedTick = ticks;
		nextPlaceTick = ticks + PLACE_GAP_TICKS;
		if (result.consumesAction()) {
			stats[STAT_CRYSTAL]++;
			placeCheck = new PlaceCheck(base, true, ticks);
			act("Kristal koy");
		}
		if (detail.get() && mc.level != null) {
			Vec3 center = CrystalPlanner.crystalCenter(base);
			log("kristal {}: taban {} yüz {}, tıklama {} blok uzakta, sunucu bakışı {}, gerçek bakış {}/{}; tahmini hasar hedefe {}, sana {} ({}; hedef {})",
					result.consumesAction() ? "kondu" : "konamadı (" + result + ")", base.toShortString(), click.getDirection(),
					num(player.getEyePosition().distanceTo(click.getLocation())), Rotations.describeServerLook(), num(player.getYRot()), num(player.getXRot()), shownTarget == null ? "-" : num(CrystalDamage.damage(mc.level, shownTarget, center)),
					num(CrystalDamage.damage(mc.level, player, center)), me(player), who(player, shownTarget));
		}
	}

	/**
	 * Obsidyen konabilecek en iyi yer: rakibin 2 blok çevresinde, ayak hizasından 3 blok aşağıya kadar (rakip kombo vuruşuyla havadayken zemin); altı sağlam, kendisi
	 * boş, içinde varlık yok, üstünde kristale yer var, zeminin üst yüzü gözün altında (tek bakış için).
	 */
	private @Nullable BlockPos bestObsidianSpot(ClientLevel level, LocalPlayer player, List<Player> targets, CrystalPlanner.Limits limits) {
		Vec3 eyes = player.getEyePosition();
		double rangeSq = placeRange.get() * (double) placeRange.get();
		BlockPos best = null;
		float bestDamage = 0.0F;
		for (Player target : targets) {
			BlockPos feet = target.blockPosition();
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					for (int dy = -3; dy <= 0; dy++) {
						BlockPos base = feet.offset(dx, dy, dz);
						Vec3 top = CrystalPlanner.crystalCenter(base);
						if (base.getY() > eyes.y - 0.05 || eyes.distanceToSqr(top) > rangeSq || !player.isWithinBlockInteractionRange(base.below(), 0.0)
								|| !breakable(player, base) || isRejected(base)) {
							continue;
						}
						if (!level.getBlockState(base).canBeReplaced() || !level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)
								|| !level.isEmptyBlock(base.above()) || !level.isUnobstructed(Blocks.OBSIDIAN.defaultBlockState(), base, CollisionContext.empty())) {
							continue;
						}
						AABB space = new AABB(base.above()).expandTowards(0.0, 1.0, 0.0);
						if (!level.getEntities((Entity) null, space, Entity::isAlive).isEmpty()) {
							continue;
						}
						CrystalPlanner.Outcome outcome = CrystalPlanner.evaluate(level, player, targets, top, limits);
						if (outcome != null && outcome.targetDamage() > bestDamage) {
							bestDamage = outcome.targetDamage();
							best = base.immutable();
							shownTarget = outcome.target();
						}
					}
				}
			}
		}
		return best;
	}

	/** Varlığa vuruş: sunucunun bildiği bakış kutuya değiyorsa hemen, değmiyorsa önce bakış (vuruşlar faceThen'le de çalışıyor). */
	private void attackEntity(Minecraft mc, LocalPlayer player, Entity target, String name, int stat) {
		attackEntity(mc, player, target, name, stat, null);
	}

	private void attackEntity(Minecraft mc, LocalPlayer player, Entity target, String name, int stat, CrystalPlanner.@Nullable Outcome outcome) {
		AABB box = target.getBoundingBox();
		double range = player.entityInteractionRange();
		Runnable hit = () -> {
			if (!target.isAlive() || !player.isWithinEntityInteractionRange(target, 0.0)) {
				return;
			}
			float strength = player.getAttackStrengthScale(0.0F);
			boolean falling = !player.onGround() && player.getDeltaMovement().y < 0.0 && player.fallDistance > 0.0;
			mc.gameMode.attack(player, target);
			Swing.attack(player);
			if (target instanceof EndCrystal crystalEntity) {
				if (outcome != null) {
					sumTargetDamage += outcome.targetDamage();
					sumSelfDamage += outcome.selfDamage();
				}
				log("kristal kırıldı ({}): {} yaş {} tick, {} blok; tahmini hasar hedefe {}, sana {}; {}; hedef {}", name,
						crystalEntity.blockPosition().toShortString(), crystalEntity.tickCount, num(player.distanceTo(crystalEntity)),
						outcome == null ? "-" : num(outcome.targetDamage()), outcome == null ? "-" : num(outcome.selfDamage()), me(player),
						who(player, outcome == null ? shownTarget : outcome.target()));
			} else {
				detail("vuruş ({}): dolum %{}, {}; {}; hedef {}", name, Math.round(strength * 100.0F), falling ? "kritik (düşerken)" : "kritik değil",
						me(player), who(player, target));
			}
			if (target instanceof EndCrystal) {
				lastHitCrystalPos = target.blockPosition();
				lastHitId = target.getId();
				lastHitAt = System.currentTimeMillis();
				lastCrystalHitTick = ticks;
			} else if (stat == STAT_SWORD) {
				lastSwordHitTick = ticks;
			}
			stats[stat]++;
			act(name);
		};
		if (Rotations.sentFacing(box, range)) {
			hit.run();
			return;
		}
		float[] aim = aimInto(player, box);
		// Sunucu vuruşu menzille doğrular; hile korumaları kutuyu biraz genişletir: küçük kayma vuruşu bozmasın
		schedule(name, aim, () -> Rotations.sentFacing(box.inflate(0.1), range + 0.25), hit);
	}

	private void schedule(String name, float[] aim, BooleanSupplier ready, Runnable action) {
		detail("bakış isteniyor ({}): {}/{} (sunucu {})", name, num(aim[0]), num(aim[1]), Rotations.describeServerLook());
		recentActions.addLast(ticks + ":bakış " + name);
		while (recentActions.size() > 8) {
			recentActions.removeFirst();
		}
		Rotations.faceServer(aim[0], aim[1]);
		LocalPlayer self = Minecraft.getInstance().player;
		if (realRotate.get() && self != null) {
			// Kamerayı da çevir: sunucuya giden bakış ile oyuncunun bakışı aynı olsun
			self.setYRot(aim[0]);
			self.setXRot(aim[1]);
		}
		pending = new Pending(name, aim[0], aim[1], ready, action, ticks);
	}

	private @Nullable Player meleeTarget(LocalPlayer player, List<Player> targets) {
		Player best = null;
		double bestDist = Double.MAX_VALUE;
		for (Player target : targets) {
			if (!player.isWithinEntityInteractionRange(target, 0.0) || !player.hasLineOfSight(target)) {
				continue;
			}
			double dist = player.distanceToSqr(target);
			if (dist < bestDist) {
				best = target;
				bestDist = dist;
			}
		}
		return best;
	}

	private boolean canSwing(LocalPlayer player) {
		return player.getAttackStrengthScale(0.0F) * PERCENT >= cooldown.get();
	}

	private boolean justHit(Entity entity) {
		return entity.getId() == lastHitId && System.currentTimeMillis() - lastHitAt < JUST_HIT_MS;
	}

	/**
	 * Tabana konacak kristal vurulabilecek mi? Koyma menzili (blok, 4.5-5) vuruş menzilinden (varlık, 3) uzun: uzağa konan
	 * kristal kırılamıyor, 2x2 kutusu yanındaki tabanları da kapatıyordu.
	 */
	private static boolean breakable(LocalPlayer player, BlockPos base) {
		Vec3 center = CrystalPlanner.crystalCenter(base);
		AABB box = new AABB(center.x - 1.0, center.y, center.z - 1.0, center.x + 1.0, center.y + 2.0, center.z + 1.0);
		Vec3 eyes = player.getEyePosition();
		double range = player.entityInteractionRange() - 0.2;
		Vec3 nearest = new Vec3(Mth.clamp(eyes.x, box.minX, box.maxX), Mth.clamp(eyes.y, box.minY, box.maxY), Mth.clamp(eyes.z, box.minZ, box.maxZ));
		return nearest.distanceToSqr(eyes) <= range * range;
	}

	/** Tabanın oyuncuya bakan yüzünün ortası; üstü gözün altındaysa üst yüzün ortası. */
	private static Vec3 faceCenter(LocalPlayer player, BlockPos base) {
		Vec3 eyes = player.getEyePosition();
		Vec3 top = CrystalPlanner.crystalCenter(base);
		if (eyes.y > top.y + 0.05) {
			return top;
		}
		Vec3 center = Vec3.atCenterOf(base);
		Direction side = Direction.getApproximateNearest(eyes.x - center.x, 0.0, eyes.z - center.z);
		return center.add(side.getStepX() * 0.5, 0.0, side.getStepZ() * 0.5);
	}

	/** Kutuda oyuncunun gerçek bakışına en yakın nokta; bakış kutuya zaten değiyorsa bakışın kendisi (bkz. CrystalMacro). */
	private static float[] aimInto(LocalPlayer player, AABB box) {
		double range = player.entityInteractionRange();
		Vec3 eyes = player.getEyePosition();
		if (box.contains(eyes) || box.clip(eyes, eyes.add(player.getViewVector(1.0F).scale(range))).isPresent()) {
			return new float[] {player.getYRot(), player.getXRot()};
		}
		// Kenardan içeride: kenara çevrilen bakış, oyuncu bir tick sonra birkaç santim kayınca kutuyu sıyırıp geçiyordu
		AABB inner = box.deflate(Math.min(0.3, Math.min(box.getXsize(), box.getYsize()) * 0.25));
		// Menzil içinde iç nokta yoksa (kristal menzilin kenarında): kutunun göze en yakın noktası. Ortası menzil dışında kalır,
		// ışın kutuya hiç ulaşmazdı
		AABB edge = box.deflate(0.05);
		float[] best = Rotations.needed(new Vec3(Mth.clamp(eyes.x, edge.minX, edge.maxX), Mth.clamp(eyes.y, edge.minY, edge.maxY),
				Mth.clamp(eyes.z, edge.minZ, edge.maxZ)));
		double bestAngle = Double.MAX_VALUE;
		for (int i = 0; i <= 4; i++) {
			for (int j = 0; j <= 4; j++) {
				for (int k = 0; k <= 4; k++) {
					Vec3 point = new Vec3(Mth.lerp(i / 4.0, inner.minX, inner.maxX), Mth.lerp(j / 4.0, inner.minY, inner.maxY),
							Mth.lerp(k / 4.0, inner.minZ, inner.maxZ));
					if (point.distanceToSqr(eyes) > range * range) {
						continue;
					}
					float[] rot = Rotations.needed(point);
					double angle = Rotations.angle(rot[0], rot[1], player.getYRot(), player.getXRot());
					if (angle < bestAngle) {
						bestAngle = angle;
						best = rot;
					}
				}
			}
		}
		return best;
	}

	private static void swingIfPredicted(LocalPlayer player, InteractionResult result, ItemStack used) {
		if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
			player.swing(InteractionHand.MAIN_HAND, used.getInteractAnimation(), false);
		}
	}

	private static boolean isWeapon(ItemStack stack) {
		return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES);
	}

	private static boolean switchToWeapon(LocalPlayer player) {
		int slot = Inventories.hotbarIndexOf(ProPvpModule::isWeapon);
		if (slot < 0) {
			return false;
		}
		player.getInventory().setSelectedSlot(slot);
		return true;
	}

	private static int count(LocalPlayer player, Item item) {
		Inventory inventory = player.getInventory();
		int total = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(item)) {
				total += stack.getCount();
			}
		}
		return total;
	}

	private static int totalTotems(LocalPlayer player) {
		return count(player, Items.TOTEM_OF_UNDYING);
	}

	private static boolean siblingOn(String id) {
		ModuleManager manager = ModuleManager.instance();
		if (manager == null) {
			return false;
		}
		for (Module module : manager.all()) {
			if (module.id().equals(id) && module.isEnabled()) {
				return true;
			}
		}
		return false;
	}

	private boolean isFresh(BlockPos base) {
		Integer at = freshObsidian.get(base);
		return at != null && ticks - at < OBSIDIAN_SETTLE_TICKS;
	}

	/** Yeni konmuş ve hâlâ duran bir obsidyen bekleniyor mu (üstüne kristal konacak). */
	private boolean obsidianSettling(ClientLevel level) {
		freshObsidian.entrySet().removeIf(e -> ticks - e.getValue() >= OBSIDIAN_SETTLE_TICKS * 4);
		for (Map.Entry<BlockPos, Integer> e : freshObsidian.entrySet()) {
			if (ticks - e.getValue() < OBSIDIAN_SETTLE_TICKS && CrystalPlanner.isCrystalBase(level.getBlockState(e.getKey()))) {
				return true;
			}
		}
		return false;
	}

	/** LocalPlayerMixin.stopUsingItem HEAD: Pro PvP yerken yeme kesildiyse çağıranı kaydet. */
	public static void onStopUsingItem() {
		ProPvpModule module = instance;
		if (module == null || !module.isEnabled() || !module.eating) {
			return;
		}
		String cause = StackWalker.getInstance().walk(frames -> frames.skip(2).limit(6)
				.map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName())
				.collect(java.util.stream.Collectors.joining(" < ")));
		if (cause.contains("onSyncedDataUpdated")) {
			cause = "sunucu yemeyi durdurdu (slot değişimi / F değişimi / sunucu kuralı) [" + cause + "]";
		}
		module.eatStopCause = cause;
	}

	private boolean mayPlace() {
		return ticks >= placeBlockedUntil && ticks >= nextPlaceTick;
	}

	private boolean isRejected(BlockPos base) {
		Integer until = rejectedBases.get(base);
		return until != null && ticks < until;
	}

	/**
	 * DonutSMP koymayı geri alabiliyor (blok geri boşalır, kristal hiç doğmaz, eldeki sayı geri gelir). Aynı yere her tick
	 * yeniden koymak hem boşa gidiyor hem de konum düzeltmelerine (takılma) yol açıyordu: geri alınan taban bir süre denenmez,
	 * art arda retlerde koyma artan süre durur.
	 */
	private void checkPlacement(ClientLevel level, LocalPlayer player) {
		PlaceCheck check = placeCheck;
		if (check == null) {
			return;
		}
		boolean done;
		if (check.crystal()) {
			// Yalnızca tam o tabanın üstündeki kristal: kutuyu genişletmek komşu tabanlardaki kristalleri de sayıyor, retler görünmüyordu
			BlockPos spot = check.base().above();
			done = !level.getEntitiesOfClass(EndCrystal.class, new AABB(spot).inflate(1.0), c -> c.blockPosition().equals(spot)).isEmpty()
					|| (lastHitCrystalPos != null && lastHitCrystalPos.equals(spot) && lastCrystalHitTick >= check.tick());
		} else {
			// Kristal de aynı tick konduysa onun denetimi bunu ezer; obsidyen yalnızca kristalsiz kalırsa burada sayılır
			done = CrystalPlanner.isCrystalBase(level.getBlockState(check.base())) && ticks - check.tick() >= PLACE_CONFIRM_TICKS;
		}
		if (done) {
			placeCheck = null;
			placeRejectStreak = 0;
			return;
		}
		if (ticks - check.tick() < PLACE_CONFIRM_TICKS) {
			return;
		}
		placeCheck = null;
		placeRejectStreak++;
		placeRejectTotal++;
		rejectedBases.put(check.base(), ticks + REJECTED_BASE_TICKS);
		int pause = Math.min(PLACE_PAUSE_MAX_TICKS, PLACE_PAUSE_TICKS * placeRejectStreak);
		placeBlockedUntil = ticks + pause;
		log("sunucu {} geri aldı: {} ({}. kez art arda, toplam {}); bu taban {} tick, koyma {} tick bekleyecek; şimdiki blok {}; {}",
				check.crystal() ? "kristali" : "obsidyeni", check.base().toShortString(), placeRejectStreak, placeRejectTotal, REJECTED_BASE_TICKS, pause,
				level.getBlockState(check.base()).getBlock().getName().getString(), me(player));
	}

	/** LagWatch: sunucu oyuncunun konumunu düzeltti (takılma). Pro PvP açıksa son eylemlerle birlikte loglanır. */
	public static void onSetback(double distance) {
		ProPvpModule module = instance;
		LocalPlayer player = Minecraft.getInstance().player;
		if (module == null || !module.isEnabled() || player == null) {
			return;
		}
		module.setbacks++;
		module.log("sunucu konum düzeltmesi ({} blok, bu oturumda {}. kez); son eylemler: [{}]; bekleyen {}; {}", num(distance), module.setbacks,
				String.join(", ", module.recentActions), module.pending == null ? "yok" : module.pending.name(), me(player));
	}

	private void act(String action) {
		recentActions.addLast(ticks + ":" + action);
		while (recentActions.size() > 8) {
			recentActions.removeFirst();
		}
		lastAction = Lang.t(action);
		if (detail.get() && (!action.equals(lastLoggedAction) || ticks - lastLoggedActionTick >= 20)) {
			lastLoggedAction = action;
			lastLoggedActionTick = ticks;
			log("eylem: {} (kombo {})", action, comboState.name);
		}
	}

	/** Kendi hasarı (ya da oran) yüzünden kırılmayan kristal: her biri bir kez loglanır. */
	private void logSkipped(ClientLevel level, LocalPlayer player, List<Player> targets, EndCrystal crystal, CrystalPlanner.Limits limits) {
		if (!detail.get() || targets.isEmpty() || !skippedCrystals.add(crystal.getId())) {
			return;
		}
		if (skippedCrystals.size() > 512) {
			skippedCrystals.clear();
		}
		float self = CrystalDamage.damage(level, player, crystal.position());
		float target = CrystalDamage.damage(level, targets.getFirst(), crystal.position());
		String why;
		if (self > limits.maxSelfDamage()) {
			why = "kendi hasarın sınırı aşıyor (" + num(self) + " > " + limits.maxSelfDamage() + ")";
		} else if (limits.antiSuicide() && self > 0.0F && self >= player.getHealth() + player.getAbsorptionAmount() - limits.suicideMargin()) {
			why = "seni ya da totemini patlatır (" + num(self) + ", pay " + limits.suicideMargin() + ")";
		} else if (target < limits.minDamage()) {
			why = "hedefe az hasar (" + num(target) + " < " + limits.minDamage() + ")";
		} else {
			why = "oran düşük (hedef " + num(target) + " / sen " + num(self) + " < " + limits.minRatio() + ")";
		}
		log("kristal kırılmadı: {} yaş {}; {}; {}", crystal.blockPosition().toShortString(), crystal.tickCount, why, me(player));
	}

	private static void log(String format, Object... args) {
		BaseFinderClient.LOGGER.info("[Pro PvP] " + format, args);
	}

	// --- Görünüm ---

	private void buildHud(LocalPlayer player) {
		hudLines.clear();
		if (!hud.get()) {
			return;
		}
		Player target = shownTarget;
		if (target == null || !target.isAlive()) {
			hudLines.add(new HudList.Line(Lang.t("Hedef yok"), COLOR_DIM));
		} else {
			hudLines.add(new HudList.Line(String.format("%s: %s  %.1f ❤  %.1f m", Lang.t("Hedef"), target.getName().getString(),
					target.getHealth() + target.getAbsorptionAmount(), player.distanceTo(target)), COLOR_TEXT));
			int pops = enemyPops.getOrDefault(target.getId(), 0);
			if (pops > 0) {
				hudLines.add(new HudList.Line(String.format("%s: %d", Lang.t("Rakibin patlayan totemi"), pops), COLOR_GOOD));
			}
		}
		int totems = totalTotems(player);
		int crystals = count(player, Items.END_CRYSTAL);
		int obsidians = count(player, Items.OBSIDIAN);
		int apples = count(player, Items.GOLDEN_APPLE) + count(player, Items.ENCHANTED_GOLDEN_APPLE);
		int pearls = count(player, Items.ENDER_PEARL);
		hudLines.add(new HudList.Line(String.format("%s %d  %s %d  %s %d", Lang.t("Totem"), totems, Lang.t("Kristal"), crystals,
				Lang.t("Obsidyen"), obsidians), totems == 0 ? COLOR_WARN : COLOR_TEXT));
		hudLines.add(new HudList.Line(String.format("%s %d  %s %d", Lang.t("Elma"), apples, Lang.t("Pearl"), pearls), COLOR_TEXT));
		if (crystal.get() && Inventories.hotbarIndexOf(stack -> stack.is(Items.END_CRYSTAL)) < 0) {
			hudLines.add(new HudList.Line(Lang.t("Hotbar'da kristal yok"), COLOR_WARN));
		}
		if (!lastAction.isEmpty()) {
			hudLines.add(new HudList.Line(String.format("%s: %s", Lang.t("Son"), lastAction), COLOR_DIM));
		}
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		if (!render.get()) {
			return;
		}
		Vec3 cameraPos = context.camera().position();
		BlockPos base = shownBase;
		if (base != null) {
			EspDraw.box(new AABB(base), COLOR_PLACE, cameraPos);
		}
		Player target = shownTarget;
		if (target != null && target.isAlive()) {
			EspDraw.box(EspDraw.interpolatedBox(target, context.deltaTracker().getGameTimeDeltaPartialTick(false)), COLOR_TARGET, cameraPos);
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "propvp.list", Lang.t(TITLE),
					HUD_LEFT, graphics.guiHeight() / 2 + HUD_TOP_OFFSET, false);
		}
	}

	// --- Test için ---

	/** Testler: bu oturumda yapılan işlerin sayıları {kristal, obsidyen, kılıç, elma, pearl, kristal kırma, kombo}. */
	/** Testler ve tanı: o anki durum (kombo adımı, son eylem, bekleyen iş, tehlike). */
	public static String describeState() {
		ProPvpModule module = instance;
		if (module == null || !module.isEnabled()) {
			return "kapalı";
		}
		Pending waiting = module.pending;
		return String.format("kombo=%s son=%s bekleyen=%s tehlike=%s yiyor=%s", module.comboState.name, module.lastAction,
				waiting == null ? "-" : waiting.name(), danger(), module.eating);
	}

	public static int[] stats() {
		return instance == null ? new int[7] : instance.stats.clone();
	}

	/** Testler: son kombonun 1. ve 2. kristali arasındaki tick; kombo olmadıysa -1. */
	public static int lastComboGap() {
		return instance == null ? -1 : instance.lastComboGap;
	}
}
