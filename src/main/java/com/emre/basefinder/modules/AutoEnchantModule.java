package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.enchant.EnchantPlanner;
import com.emre.basefinder.enchant.EnchantSeedCracker;
import com.emre.basefinder.enchant.EnchantStations;
import com.emre.basefinder.enchant.JunkBooks;
import com.emre.basefinder.enchant.StationErrands;
import com.emre.basefinder.enchant.EnchantTargets;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.phys.BlockHitResult;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Büyü masası açıkken envanterdeki büyülenmemiş eşyaları sırayla masaya koyar, istenen büyü çıkana kadar bekler ve
 * büyüler; lapisi kendisi doldurur, biten eşyayı envantere geri alır.
 *
 * Masa her satır için çıkacak büyülerden yalnızca birini (ipucu) gösterir; modül ise büyü tohumunu çözerek
 * ({@link EnchantSeedCracker}) her satırın büyülerinin tamamını önceden bilir. Kazmalar için iki ayrı tam set aranır
 * (Fortune seti, Silk Touch seti: birbirini dışlarlar); set tamamen çıkan en ucuz satıra tıklanır. Diğer eşyalarda
 * hedef listesindeki bir büyü çıkan satır alınır (tohum çözülemezse ipucuna bakılır). Uymuyorsa ayara göre:
 * <ul>
 * <li>Kitapla yenile: eşya kenara alınır, masaya düz bir kitap konup en ucuz satırla büyülenir. Oyun büyü tohumunu
 * yalnızca bir büyüleme yapılınca değiştirdiğinden bütün ipuçları yenilenir; eşya geri konup yeniden bakılır.
 * Yan ürün olarak büyülü kitap da birikir.</li>
 * <li>En yükseği al: ne çıkarsa en yüksek satırdan büyüler.</li>
 * <li>Atla: eşyayı bırakır, sıradakine geçer.</li>
 * </ul>
 *
 * XP yetmezse (kayıtlıysa) önce yenileme kitaplarını öğütme taşında söküp XP toplar, yine yetmezse XP farmında
 * endermanları kesip seviye kazanır, sonra masaya döner ({@link StationErrands}). Değersiz yenileme kitapları
 * birikince ya da iş bitince de taşta sökülür; kitaplar düz kitaba döner ve yeniden yenilemede kullanılır.
 *
 * Büyü masasında sadece oyuncunun kendi açtığı (ya da Oto Büyü'nün kayıtlı masayı yeniden açtığı) ekranda çalışır; başka hiçbir menüye dokunmaz. Her adım ekranda bir
 * tıklamaya denk gelir ve adımlar arasında ayarlanabilir bir bekleme vardır.
 */
public class AutoEnchantModule extends Module {
	private static final int TARGETS_MAX_LENGTH = 256;
	/** Varsayılan hedefler: her eşya türü için genelde istenen masadan çıkabilen büyüler. */
	private static final String DEFAULT_TARGETS = "efficiency:4,fortune:3,silk_touch,sharpness:4,looting:3,"
			+ "protection:4,feather_falling:4,power:4,unbreaking:3";
	private static final int ROW_ITEM = 0;
	private static final int ROW_LAPIS = 1;
	/** Envanter gözleri menüde lapis gözünden sonra başlar: 27 ana envanter, sonra 9 hotbar. */
	private static final int FIRST_INVENTORY_SLOT = 2;
	private static final int HOTBAR_SIZE = 9;
	/** Masada en az bu kadar lapis tutulur: en üst satır 3 tane ister. */
	private static final int LAPIS_KEEP = 3;
	/** Tıklamadan sonra büyülü eşyanın sunucudan gelmesi en fazla bu kadar beklenir. */
	private static final int ENCHANT_TIMEOUT_TICKS = 40;
	/** Masaya konan eşyanın ipuçları bu kadar tick içinde gelmezse masa o eşyayı büyüleyemiyor sayılır. */
	private static final int CLUE_TIMEOUT_TICKS = 40;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP_OFFSET = -60;
	private static final int COLOR_LINE = 0xFFE5E7EB;
	private static final int COLOR_HIT = 0xFF86EFAC;
	private static final int COLOR_WARN = 0xFFFCA5A5;
	private static final int COLOR_TOAST = 0xFFC084FC;

	private static final int ITEMS_GEAR = 0;
	private static final int ITEMS_TOOLS = 1;
	private static final int ITEMS_ARMOR = 2;
	private static final int ITEMS_BOOKS = 3;
	private static final int ITEMS_ALL = 4;
	private static final int MISS_REROLL = 0;
	private static final int MISS_HIGHEST = 1;
	private static final int MISS_SKIP = 2;
	private static final int BOOKS_KEEP = 0;
	private static final int BOOKS_DROP_JUNK = 1;
	private static final int BOOKS_DROP_ALL = 2;
	private static final int BOOKS_GRIND = 3;
	private static final int TICKS_PER_MINUTE = 20 * 60;
	/** Yere atma: oyunun Q tuşuyla bütün yığını atmasındaki düğme numarası. */
	private static final int THROW_STACK = 1;
	private static final int PICK_GENERAL = 0;
	private static final int PICK_FORTUNE = 1;
	private static final int PICK_SILK = 2;
	private static final int PICK_BOTH = 3;
	/** Aynı tohum için bu kadar aday bulunursa (tahminleri ayrışıyorsa) çözülmemiş sayılır. */
	private static final int MAX_SOLUTIONS = 8;
	/** Üst üste bu kadar tohum çözülemezse sunucu masayı farklı hesaplıyordur: boşa yenileme yapılmaz. */
	private static final int MAX_CRACK_FAILURES = 3;
	private static final int LOW_MASK = 0xFFFF;

	private final StringSetting targets = addSetting(new StringSetting("targets", "Hedef büyüler", DEFAULT_TARGETS, TARGETS_MAX_LENGTH));
	private final ChoiceSetting items = addSetting(new ChoiceSetting("items", "Büyülenecek eşyalar", ITEMS_GEAR,
			"Alet + zırh", "Alet / silah", "Zırh", "Kitap", "Hepsi (kitap dahil)"));
	private final ChoiceSetting onMiss = addSetting(new ChoiceSetting("onmiss", "Hedef çıkmazsa", MISS_REROLL,
			"Kitapla yenile", "En yükseği al", "Atla"));
	private final IntSetting minCost = addSetting(new IntSetting("mincost", "En düşük masa seviyesi", 30, 1, 30, 1));
	private final IntSetting maxRerolls = addSetting(new IntSetting("maxrerolls", "Eşya başına yenileme", 100, 1, 500, 1));
	private final IntSetting keepLevels = addSetting(new IntSetting("keeplevels", "Saklanacak XP seviyesi", 0, 0, 100, 1));
	private final IntSetting stepDelay = addSetting(new IntSetting("delay", "Adım arası (tick)", 2, 1, 20, 1));
	private final BooleanSetting hotbar = addSetting(new BooleanSetting("hotbar", "Hotbar'dakileri de büyüle", true));
	private final BooleanSetting closeWhenDone = addSetting(new BooleanSetting("close", "Bitince masayı kapat", false));
	private final BooleanSetting showHud = addSetting(new BooleanSetting("hud", "HUD sayacı", true));
	private final ColorSetting titleColor = addSetting(new ColorSetting("titlecolor", "Başlık rengi", 0xFFC084FC));
	private final ChoiceSetting pickaxeMode = addSetting(new ChoiceSetting("pickaxe", "Kazma hedefi", PICK_BOTH,
			"Genel hedefler", "Fortune seti", "Silk Touch seti", "İkisi de (sırayla)"));
	/** Elmas kazmada masadan çıkabilecek en iyi set; Verimlilik V yalnızca demir/altın/netherit kazmada (çok nadir) çıkar. */
	private final StringSetting fortuneSet = addSetting(new StringSetting("fortuneset", "Fortune seti", "fortune:3,efficiency:4,unbreaking:3", TARGETS_MAX_LENGTH));
	private final StringSetting silkSet = addSetting(new StringSetting("silkset", "Silk Touch seti", "silk_touch,efficiency:4,unbreaking:3", TARGETS_MAX_LENGTH));
	private final ChoiceSetting rerollBooks = addSetting(new ChoiceSetting("rerollbooks", "Yenileme kitapları", BOOKS_GRIND,
			"Sakla", "Değersizleri at", "Hepsini at", "Değersizleri taşta sök"));
	private final BooleanSetting farmXp = addSetting(new BooleanSetting("farmxp", "XP bitince farmda kes", true));
	private final IntSetting farmTarget = addSetting(new IntSetting("farmtarget", "Farmda hedef seviye", 50, 10, 300, 5));
	private final IntSetting grindAt = addSetting(new IntSetting("grindat", "Taşa gitmek için kitap sayısı", 12, 1, 27, 1));
	private final IntSetting farmTimeout = addSetting(new IntSetting("farmtimeout", "Farmda XP gelmezse bırak (dk)", 5, 1, 30, 1));

	/** Açık masa ekranının menü numarası; değişince yeni oturum başlar. -1 = masa açık değil. */
	private int sessionMenu = -1;
	private int shelves = -1;
	private int stepTicks;
	/** Tıklanan satır; sonucu (büyülü eşya) gelene kadar başka adım atılmaz. NONE = beklenen yok. */
	private int awaitingRow = EnchantPlanner.NONE;
	private boolean awaitingReroll;
	private int awaitTicks;
	private int clueWaitTicks;
	/** Kitapla yenileme sürüyor: masadaki eşya kenara alındı, sırada kitap var. */
	private boolean rerolling;
	private boolean rerollBookUsed;
	private @Nullable ItemStack setAside;
	/** Kenara alınan eşyanın masadaki görüntüsü: kitapla çözülen tohumla onun sonucunu hesaplamak için. */
	private EnchantSeedCracker.@Nullable Observation setAsideObservation;
	/** Sonda kitabı tohumu çözdü ve kenardaki eşyaya istenen sonuç çıkıyor: kitap büyülenmeden geri alınır. */
	private boolean probeHit;
	/** Masadaki eşya ve onun için yapılan yenileme sayısı. */
	private @Nullable ItemStack current;
	private int currentRerolls;
	/** Yenileme sınırına ulaşıp bu oturumda bırakılan eşyalar. */
	private final List<ItemStack> givenUp = new ArrayList<>();
	/** "Atla" ile bırakılanlar: tohum değişince (bir büyüleme yapılınca) yeniden denenebilir. */
	private final List<ItemStack> skippedUntilReroll = new ArrayList<>();
	private @Nullable String pauseReason;
	private boolean announcedDone;

	private @Nullable EnchantSeedCracker cracker;
	private @Nullable Registry<Enchantment> crackerRegistry;
	/** Çözülen tohum: bir büyüleme yapılana kadar geçerli. */
	private EnchantSeedCracker.@Nullable Solution solution;
	/** Çözülemeyen son görüntü: aynı görüntü için arama tekrar tekrar yapılmasın. */
	private String failedKey = "";
	private int crackFailures;
	/** Son adımda okunan satırlar; tıklanan satırın tahmini sonuçla karşılaştırılmak üzere saklanır. */
	private List<EnchantPlanner.Offer> lastOffers = List.of();
	private @Nullable Map<String, Integer> pendingPrediction;
	/** Son tıklamadaki ekran görüntüsü: sunucunun yanıtı gelmeden eski değerlerle karar verilmesin. */
	private String actionObservation = "";
	private int ticksSinceAction;
	private String lastObservation = "";

	private final EnchantStations stations = new EnchantStations();
	private final JunkBooks junk = new JunkBooks();
	private final StationErrands errands = new StationErrands(stations, junk);
	/** Masa dışındaki son iş neden yarıda kaldı (HUD'da gösterilir); masa yeniden açılınca silinir. */
	private @Nullable String errandFailure;
	/** Gametest sayaçları okuyabilsin diye; modülün tek örneği vardır. */
	private static @Nullable AutoEnchantModule instance;

	private int enchanted;
	private int fortuneMade;
	private int booksDropped;
	private int silkMade;
	/** Tahmin edilen ve gerçekleşen sonuçların tutup tutmadığı (gametest bunları okur). */
	private static int predictionsOk;
	private static int predictionsWrong;
	private int hits;
	private int rerolls;
	private int levelsSpent;
	private String lastResult = "";
	private List<HudList.Line> hudLines = List.of();

	public AutoEnchantModule() {
		super("autoenchant", "Oto Büyü", "Büyü masasında istenen büyü çıkana kadar yeniler ve eşyaları sırayla büyüler",
				Category.MISC, InputConstants.UNKNOWN.getValue());
		instance = this;
	}

	/** Oyuna girer girmez kendiliğinden çalışmasın: masada elle büyü yapmak isteyen şaşırmasın. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		endSession();
		errands.cancel();
		errands.resetStats();
		errandFailure = null;
		enchanted = 0;
		fortuneMade = 0;
		booksDropped = 0;
		silkMade = 0;
		predictionsOk = 0;
		predictionsWrong = 0;
		hits = 0;
		rerolls = 0;
		levelsSpent = 0;
		lastResult = "";
		hudLines = List.of();
	}

	@Override
	protected void onDisable() {
		endSession();
		errands.cancel();
		hudLines = List.of();
	}

	public EnchantTargets targets() {
		return EnchantTargets.parse(targets.get());
	}

	public void setTargets(EnchantTargets updated) {
		targets.set(updated.format());
	}

	public int enchantedCount() {
		return enchanted;
	}

	public int targetHits() {
		return hits;
	}

	public int rerollCount() {
		return rerolls;
	}

	public int levelsSpent() {
		return levelsSpent;
	}

	public int fortunePickaxes() {
		return fortuneMade;
	}

	public int silkPickaxes() {
		return silkMade;
	}

	public EnchantStations stations() {
		return stations;
	}

	/** [taşta sökülen kitap, farmda vuruş, sökülmeyi bekleyen kitap]. */
	public static int[] errandStats() {
		return instance == null ? new int[3] : new int[] {instance.errands.booksGround(), instance.errands.attacks(), instance.junk.size()};
	}

	/** [doğru, yanlış] tahmin sayısı. */
	public static int[] predictionStats() {
		return new int[] {predictionsOk, predictionsWrong};
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null || mc.level == null) {
			return;
		}
		if (errands.active()) {
			errands.tick(mc);
			if (!errands.active() && errands.failure() != null) {
				errandFailure = errands.failure();
				Toasts.show(Lang.t("Büyü"), Lang.t("Durdu: ") + errandFailure, COLOR_WARN);
			}
			hudLines = showHud.get() ? buildHud() : List.of();
			return;
		}
		if (!(player.containerMenu instanceof EnchantmentMenu menu) || !(mc.gui.screen() instanceof EnchantmentScreen)) {
			if (sessionMenu != -1) {
				endSession();
			}
			hudLines = showHud.get() && (enchanted + rerolls > 0 || errandFailure != null) ? buildHud() : List.of();
			return;
		}
		if (menu.containerId != sessionMenu) {
			startSession(mc, menu);
		}
		ticksSinceAction++;
		try {
			step(mc, player, menu);
		} finally {
			hudLines = showHud.get() ? buildHud() : List.of();
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "autoenchant.list", Lang.t("Oto Büyü"),
					HUD_LEFT, graphics.guiHeight() / 2 + HUD_TOP_OFFSET, false);
		}
	}

	private void startSession(Minecraft mc, EnchantmentMenu menu) {
		endSession();
		sessionMenu = menu.containerId;
		errandFailure = null;
		BlockPos table = mc.hitResult instanceof BlockHitResult hit && mc.level.getBlockState(hit.getBlockPos()).is(Blocks.ENCHANTING_TABLE)
				? hit.getBlockPos()
				: EnchantStations.findNearby(mc, Blocks.ENCHANTING_TABLE);
		shelves = table == null ? -1 : countShelves(mc, table);
		if (table != null) {
			// Farmdan / taştan dönünce açılacak masa
			stations.setTable(mc, table);
		}
		warnUnreachableTargets(mc.level);
	}

	private void endSession() {
		sessionMenu = -1;
		shelves = -1;
		stepTicks = 0;
		awaitingRow = EnchantPlanner.NONE;
		clueWaitTicks = 0;
		rerolling = false;
		setAside = null;
		setAsideObservation = null;
		probeHit = false;
		current = null;
		currentRerolls = 0;
		givenUp.clear();
		skippedUntilReroll.clear();
		pauseReason = null;
		announcedDone = false;
		failedKey = "";
		crackFailures = 0;
		lastOffers = List.of();
		pendingPrediction = null;
		actionObservation = "";
		lastObservation = "";
	}

	private void step(Minecraft mc, LocalPlayer player, EnchantmentMenu menu) {
		if (pauseReason != null || !menu.getCarried().isEmpty()) {
			return;
		}
		ItemStack inTable = menu.getSlot(ROW_ITEM).getItem();
		if (awaitingRow != EnchantPlanner.NONE) {
			if (EnchantmentHelper.hasAnyEnchantments(inTable)) {
				onEnchanted(player, inTable);
			} else if (--awaitTicks <= 0) {
				pause(Lang.t("masa büyüyü kabul etmedi"));
			}
			return;
		}
		if (stepTicks > 0) {
			stepTicks--;
			return;
		}
		stepTicks = stepDelay.get();

		if (!rerolling && junk.size() >= grindAt.get() && canGrind(mc)) {
			beginErrands(mc, player, true, 0, true);
			return;
		}

		boolean infinite = player.hasInfiniteMaterials();
		if (!infinite && menu.getSlot(ROW_LAPIS).getItem().getCount() < LAPIS_KEEP) {
			int lapis = findInventorySlot(menu, player, stack -> stack.is(Items.LAPIS_LAZULI));
			if (lapis >= 0) {
				// markAction yok: lapis satırların değerlerini değiştirmez, "yeni görüntü" beklemek boşa gecikme olur
				mc.gameMode.handleContainerInput(menu.containerId, lapis, 0, ContainerInput.QUICK_MOVE, player);
				return;
			}
		}

		if (inTable.isEmpty()) {
			fillTable(mc, player, menu);
			return;
		}
		if (rerolling && rerollBookUsed && inTable.is(Items.ENCHANTED_BOOK)) {
			// Yenilemeden kalan değersiz kitap ya taşta sökülmek üzere kaydedilir ya da atılır: büyülü kitaplar üst üste
			// binmez, envanter birkaç düzine yenilemede dolar
			int action = bookAction(mc, inTable);
			if (action == BOOKS_DROP_ALL) {
				// Q tuşuyla atılmış gibi öne fırlar (40 tick boyunca geri toplanmaz)
				mc.gameMode.handleContainerInput(menu.containerId, ROW_ITEM, THROW_STACK, ContainerInput.THROW, player);
				markAction(menu);
				booksDropped++;
				return;
			}
			if (action == BOOKS_GRIND) {
				if (hasFreeSlot(menu, player)) {
					junk.add(inTable);
					quickMove(mc, player, menu, ROW_ITEM);
				} else {
					inventoryFull(mc, player);
				}
				return;
			}
		}
		if (EnchantmentHelper.hasAnyEnchantments(inTable) || !inTable.isEnchantable()) {
			// Biten (ya da oyuncunun koyduğu büyülenemeyen) eşya masadan alınır
			takeOut(mc, player, menu);
			return;
		}

		EnchantSeedCracker.Observation observation = observe(menu);
		String observationKey = observation.key();
		// Karar için görüntü iki adım boyunca aynı kalmalı (veri paketleri tek tek gelir) ve son tıklamadan sonra
		// değişmiş olmalı: yoksa sunucunun yanıtı gelmeden önceki eşyanın değerleriyle karar verilir
		boolean stable = observationKey.equals(lastObservation);
		boolean fresh = !observationKey.equals(actionObservation) || ticksSinceAction >= CLUE_TIMEOUT_TICKS / 2;
		lastObservation = observationKey;
		if (!EnchantPlanner.anyOpen(readOffers(mc.level, menu, inTable, observation, false))) {
			clueWaitTicks += stepDelay.get();
			if (clueWaitTicks > CLUE_TIMEOUT_TICKS) {
				// Masa bu eşyaya hiç satır açmıyor: aynı eşya tekrar tekrar konmasın
				givenUp.add(inTable.copy());
				takeOut(mc, player, menu);
			}
			return;
		}
		if (!stable || !fresh) {
			return;
		}
		clueWaitTicks = 0;
		List<EnchantPlanner.Offer> offers = readOffers(mc.level, menu, inTable, observation, observation.complete());
		lastOffers = offers;
		EnchantPlanner.Budget budget = new EnchantPlanner.Budget(player.experienceLevel,
				menu.getSlot(ROW_LAPIS).getItem().getCount(), keepLevels.get(), infinite);

		if (rerolling) {
			// Kitap aynı tohumla "sonda" görevi görür: büyü havuzu geniş olduğundan kitabın görüntüsü tohumu çoğu zaman
			// tek başına belirler (kazmanınki belirlemez). Tohum çözüldüyse kenardaki eşyanın tam sonucu hesaplanır;
			// istenen çıkıyorsa kitap büyülenmeden alınır, eşya geri konup büyülenir.
			if (setAside != null && setAsideObservation != null && solution != null && cracker != null
					&& cracker.matches(solution, setAside, setAsideObservation)) {
				List<EnchantPlanner.Offer> asideOffers = buildOffers(mc.level, setAsideObservation,
						predictionsFor(solution.seed(), setAside, setAsideObservation));
				if (wouldAccept(setAside, asideOffers)) {
					probeHit = true;
					currentRerolls = Math.max(0, currentRerolls - 1);
					takeOut(mc, player, menu);
					return;
				}
			}
			// Masada yenileme kitabı var: ne çıkarsa çıksın en ucuz satır
			int row = EnchantPlanner.cheapestAffordable(offers, budget);
			if (row == EnchantPlanner.NONE) {
				needResources(mc, player, menu, cheapestOpen(offers));
			} else {
				click(mc, menu, row, true);
			}
			return;
		}

		if (current == null || !ItemStack.isSameItemSameComponents(current, inTable)) {
			current = inTable.copy();
			currentRerolls = 0;
		}
		List<EnchantTargets> sets = pickaxeSets(inTable);
		if (!sets.isEmpty()) {
			if (EnchantPlanner.resultsKnown(offers)) {
				for (EnchantTargets set : sets) {
					int row = EnchantPlanner.cheapestComplete(offers, set);
					if (row != EnchantPlanner.NONE) {
						if (budget.canAfford(offers.get(row))) {
							click(mc, menu, row, false);
						} else {
							needResources(mc, player, menu, offers.get(row));
						}
						return;
					}
				}
			} else if (crackFailures >= MAX_CRACK_FAILURES) {
				pause(Lang.t("tohum çözülemedi; sunucu masayı farklı hesaplıyor olabilir"));
				return;
			}
			handleMiss(mc, player, menu, inTable, offers, budget);
			return;
		}

		EnchantTargets wanted = targets();
		int requiredCost = effectiveMinCost();
		int match = EnchantPlanner.bestMatch(offers, wanted, requiredCost);
		if (match != EnchantPlanner.NONE) {
			if (budget.canAfford(offers.get(match))) {
				click(mc, menu, match, false);
			} else {
				needResources(mc, player, menu, offers.get(match));
			}
			return;
		}

		handleMiss(mc, player, menu, inTable, offers, budget);
	}

	private void handleMiss(Minecraft mc, LocalPlayer player, EnchantmentMenu menu, ItemStack inTable,
			List<EnchantPlanner.Offer> offers, EnchantPlanner.Budget budget) {
		switch (onMiss.get()) {
			case MISS_HIGHEST -> {
				int row = EnchantPlanner.highestAffordable(offers, budget, 1);
				if (row == EnchantPlanner.NONE) {
					needResources(mc, player, menu, cheapestOpen(offers));
				} else {
					click(mc, menu, row, false);
				}
			}
			case MISS_SKIP -> {
				skippedUntilReroll.add(inTable.copy());
				takeOut(mc, player, menu);
			}
			default -> startReroll(mc, player, menu, inTable, offers, budget);
		}
	}

	private void startReroll(Minecraft mc, LocalPlayer player, EnchantmentMenu menu, ItemStack inTable,
			List<EnchantPlanner.Offer> offers, EnchantPlanner.Budget budget) {
		if (currentRerolls >= maxRerolls.get()) {
			givenUp.add(inTable.copy());
			Toasts.show(Lang.t("Büyü"), inTable.getHoverName().getString() + ": " + currentRerolls + Lang.t(" yenilemede hedef çıkmadı"), COLOR_WARN);
			takeOut(mc, player, menu);
			return;
		}
		if (EnchantPlanner.cheapestAffordable(offers, budget) == EnchantPlanner.NONE) {
			needResources(mc, player, menu, cheapestOpen(offers));
			return;
		}
		if (inTable.is(Items.BOOK)) {
			currentRerolls++;
			// Masadaki zaten kitap: kendisi en ucuz satırla büyülenir, sıradaki kitap yeni tohumla bakar
			click(mc, menu, EnchantPlanner.cheapestAffordable(offers, budget), true);
			return;
		}
		if (findInventorySlot(menu, player, stack -> stack.is(Items.BOOK)) < 0) {
			if (!junk.isEmpty() && canGrind(mc)) {
				// Değersiz kitaplar taşta düz kitaba döner: yenilemeye devam edilebilir
				beginErrands(mc, player, true, 0, true);
				return;
			}
			givenUp.add(inTable.copy());
			Toasts.show(Lang.t("Büyü"), Lang.t("Yenileme için kitap yok; ") + inTable.getHoverName().getString() + Lang.t(" atlandı"), COLOR_WARN);
			takeOut(mc, player, menu);
			return;
		}
		if (!hasFreeSlot(menu, player)) {
			inventoryFull(mc, player);
			return;
		}
		currentRerolls++;
		setAside = inTable.copy();
		setAsideObservation = observe(menu);
		probeHit = false;
		rerolling = true;
		rerollBookUsed = false;
		quickMove(mc, player, menu, ROW_ITEM);
	}

	/** Masa boşken: yenileme sırasındaysa kitabı ya da kenardaki eşyayı, değilse sıradaki eşyayı koyar. */
	private void fillTable(Minecraft mc, LocalPlayer player, EnchantmentMenu menu) {
		if (rerolling) {
			if (!rerollBookUsed && !probeHit) {
				int book = findInventorySlot(menu, player, stack -> stack.is(Items.BOOK));
				if (book >= 0) {
					quickMove(mc, player, menu, book);
					return;
				}
				// Kitap araya giren bir şeyle bitti: yenileme yapılamadı, eşya geri konur
			}
			rerolling = false;
			probeHit = false;
			setAsideObservation = null;
			if (setAside != null) {
				ItemStack aside = setAside;
				setAside = null;
				int slot = findInventorySlot(menu, player, stack -> ItemStack.isSameItemSameComponents(stack, aside));
				if (slot >= 0) {
					quickMove(mc, player, menu, slot);
					return;
				}
			}
		}
		int next = findInventorySlot(menu, player, this::isCandidate);
		if (next < 0) {
			// Kitaplar en sona bırakılır: alet/zırh varken yenileme kitaplarına dokunulmasın
			next = items.get() == ITEMS_ALL ? findInventorySlot(menu, player, stack -> stack.is(Items.BOOK) && isNotSkipped(stack)) : -1;
		}
		if (next >= 0) {
			announcedDone = false;
			quickMove(mc, player, menu, next);
			return;
		}
		if (!announcedDone) {
			announcedDone = true;
			if (enchanted + rerolls > 0) {
				Toasts.show(Lang.t("Büyü"), Lang.t("Bitti: ") + Lang.count(enchanted, " eşya, ") + Lang.count(hits, " hedef, ") + Lang.count(rerolls, " yenileme"), COLOR_TOAST);
			}
			if (!junk.isEmpty() && canGrind(mc)) {
				// Son temizlik: biriken değersiz kitaplar taşta sökülür, masaya dönülmez
				beginErrands(mc, player, true, 0, false);
			} else if (closeWhenDone.get()) {
				player.closeContainer();
			}
		}
	}

	private void onEnchanted(LocalPlayer player, ItemStack result) {
		levelsSpent += awaitingRow + 1;
		awaitingRow = EnchantPlanner.NONE;
		Map<String, Integer> actual = resultMap(result);
		if (pendingPrediction != null) {
			if (pendingPrediction.equals(actual)) {
				predictionsOk++;
			} else {
				predictionsWrong++;
				BaseFinderClient.LOGGER.warn("Oto Büyü tahmini tutmadı: beklenen {}, gelen {}", pendingPrediction, actual);
			}
		}
		pendingPrediction = null;
		// Büyüleme oyuncunun tohumunu yeniledi: eski çözüm artık geçersiz
		solution = null;
		// Büyüleme tohumu değiştirdi: daha önce uymadığı için atlanan eşyalar artık farklı ipucu alır
		skippedUntilReroll.clear();
		if (awaitingReroll) {
			rerolls++;
			if (rerolling) {
				rerollBookUsed = true;
			}
			return;
		}
		enchanted++;
		EnchantTargets wanted = targets();
		boolean hit = false;
		StringBuilder names = new StringBuilder();
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : EnchantmentHelper.getEnchantmentsForCrafting(result).entrySet()) {
			hit |= !wanted.isEmpty() && wanted.accepts(entry.getKey().getRegisteredName(), entry.getIntValue());
			if (!names.isEmpty()) {
				names.append(", ");
			}
			names.append(Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString());
		}
		if (hit) {
			hits++;
		}
		String label = result.getHoverName().getString();
		if (result.is(ItemTags.PICKAXES)) {
			if (EnchantTargets.parse(fortuneSet.get()).satisfiedBy(actual)) {
				fortuneMade++;
				hit = true;
				label = Lang.t("Fortune kazma");
			} else if (EnchantTargets.parse(silkSet.get()).satisfiedBy(actual)) {
				silkMade++;
				hit = true;
				label = Lang.t("Silk Touch kazma");
			}
		}
		lastResult = label + ": " + names;
		Toasts.show(Lang.t("Büyü"), lastResult, hit ? COLOR_HIT : COLOR_TOAST);
	}

	private void click(Minecraft mc, EnchantmentMenu menu, int row, boolean reroll) {
		mc.gameMode.handleInventoryButtonClick(menu.containerId, row);
		pendingPrediction = row < lastOffers.size() ? lastOffers.get(row).result() : null;
		markAction(menu);
		awaitingRow = row;
		awaitingReroll = reroll;
		awaitTicks = ENCHANT_TIMEOUT_TICKS;
	}

	private void takeOut(Minecraft mc, LocalPlayer player, EnchantmentMenu menu) {
		if (!hasFreeSlot(menu, player)) {
			inventoryFull(mc, player);
			return;
		}
		quickMove(mc, player, menu, ROW_ITEM);
	}

	/**
	 * Satırın bedeli ödenemiyor. Lapis bittiyse durulur; XP eksikse önce kitaplar taşta sökülür (XP verir), yine
	 * yetmezse farmda hedef seviyeye kadar kesilir ve masaya dönülür. İkisi de kayıtlı değilse durulur.
	 */
	private void needResources(Minecraft mc, LocalPlayer player, EnchantmentMenu menu, EnchantPlanner.@Nullable Offer offer) {
		if (offer == null) {
			pause(Lang.t("XP ya da lapis yetmiyor"));
			return;
		}
		if (!player.hasInfiniteMaterials() && menu.getSlot(ROW_LAPIS).getItem().getCount() < offer.spend()) {
			pause(Lang.t("lapis bitti"));
			return;
		}
		int needed = Math.max(offer.cost(), offer.spend() + keepLevels.get());
		boolean grind = !junk.isEmpty() && canGrind(mc);
		boolean farm = farmXp.get() && stations.farm(mc) != null;
		if (!grind && !farm) {
			pause(Lang.t("XP yetmiyor (") + needed + Lang.t(" seviye gerek)") + (farmXp.get() ? Lang.t("; farm için /buyu farm") : ""));
			return;
		}
		beginErrands(mc, player, grind, farm ? Math.max(farmTarget.get(), needed) : 0, true);
	}

	/** Envanter dolu: biriken değersiz kitaplar taşta sökülerek yer açılır (düz kitaplar yığılır), yoksa durulur. */
	private void inventoryFull(Minecraft mc, LocalPlayer player) {
		if (!junk.isEmpty() && canGrind(mc)) {
			beginErrands(mc, player, true, 0, true);
		} else {
			pause(Lang.t("envanter dolu"));
		}
	}

	private void beginErrands(Minecraft mc, LocalPlayer player, boolean grind, int farmToLevel, boolean returnToTable) {
		errandFailure = null;
		player.closeContainer();
		errands.start(grind, farmToLevel, farmTimeout.get() * TICKS_PER_MINUTE, returnToTable);
		Toasts.show(Lang.t("Büyü"), grind ? Lang.count(junk.size(), " kitap taşta sökülecek") : Lang.t("XP için farma geçildi (hedef ") + farmToLevel + ")", COLOR_TOAST);
	}

	private boolean canGrind(Minecraft mc) {
		return stations.grindstone(mc) != null;
	}

	/** Açık satırlardan en ucuzu (yenileme için bedeli bilinmesi gereken satır). */
	private static EnchantPlanner.@Nullable Offer cheapestOpen(List<EnchantPlanner.Offer> offers) {
		EnchantPlanner.Offer best = null;
		for (EnchantPlanner.Offer offer : offers) {
			if (offer.open() && (best == null || offer.cost() < best.cost())) {
				best = offer;
			}
		}
		return best;
	}

	private void pause(String reason) {
		pauseReason = reason;
		Toasts.show(Lang.t("Büyü"), Lang.t("Durdu: ") + reason, COLOR_WARN);
	}

	private void quickMove(Minecraft mc, LocalPlayer player, EnchantmentMenu menu, int slot) {
		mc.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.QUICK_MOVE, player);
		markAction(menu);
	}

	private void markAction(EnchantmentMenu menu) {
		actionObservation = observe(menu).key();
		ticksSinceAction = 0;
	}

	/**
	 * Yenilemeden kalan kitaba ne yapılacağı: BOOKS_KEEP (envantere al), BOOKS_DROP_ALL (at) ya da BOOKS_GRIND (taşta
	 * sökülmek üzere al). "Değersiz": hiçbir büyüsü en yüksek seviyesinde değil (Tüy Düşüşü I gibi); değerliler
	 * hep saklanır. Taşın yeri bilinmiyorsa sökülecek kitap atılır.
	 */
	private int bookAction(Minecraft mc, ItemStack book) {
		return switch (rerollBooks.get()) {
			case BOOKS_KEEP -> BOOKS_KEEP;
			case BOOKS_DROP_ALL -> BOOKS_DROP_ALL;
			case BOOKS_GRIND -> !isJunk(book) ? BOOKS_KEEP : canGrind(mc) ? BOOKS_GRIND : BOOKS_DROP_ALL;
			default -> isJunk(book) ? BOOKS_DROP_ALL : BOOKS_KEEP;
		};
	}

	private static boolean isJunk(ItemStack book) {
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : EnchantmentHelper.getEnchantmentsForCrafting(book).entrySet()) {
			if (entry.getIntValue() >= entry.getKey().value().getMaxLevel()) {
				return false;
			}
		}
		return true;
	}

	/** Ayarlarda seçilen türden, büyülenmemiş ve bu oturumda bırakılmamış bir eşya mı? */
	private boolean isCandidate(ItemStack stack) {
		if (!stack.isEnchantable() || !isNotSkipped(stack)) {
			return false;
		}
		boolean book = stack.is(Items.BOOK);
		boolean armor = stack.has(DataComponents.EQUIPPABLE);
		return switch (items.get()) {
			case ITEMS_TOOLS -> !book && !armor;
			case ITEMS_ARMOR -> armor;
			case ITEMS_BOOKS -> book;
			// "Hepsi"de de kitaplar burada değil sona bırakılır (fillTable)
			default -> !book;
		};
	}

	private boolean isNotSkipped(ItemStack stack) {
		for (ItemStack skipped : givenUp) {
			if (ItemStack.isSameItemSameComponents(skipped, stack)) {
				return false;
			}
		}
		for (ItemStack skipped : skippedUntilReroll) {
			if (ItemStack.isSameItemSameComponents(skipped, stack)) {
				return false;
			}
		}
		return true;
	}

	private int findInventorySlot(EnchantmentMenu menu, LocalPlayer player, Predicate<ItemStack> filter) {
		for (int i = FIRST_INVENTORY_SLOT; i < menu.slots.size(); i++) {
			Slot slot = menu.slots.get(i);
			if (slot.container != player.getInventory() || !slot.hasItem()) {
				continue;
			}
			if (!hotbar.get() && slot.getContainerSlot() < HOTBAR_SIZE && !slot.getItem().is(Items.LAPIS_LAZULI)
					&& !slot.getItem().is(Items.BOOK)) {
				continue;
			}
			if (filter.test(slot.getItem())) {
				return i;
			}
		}
		return -1;
	}

	private static boolean hasFreeSlot(EnchantmentMenu menu, LocalPlayer player) {
		for (int i = FIRST_INVENTORY_SLOT; i < menu.slots.size(); i++) {
			Slot slot = menu.slots.get(i);
			if (slot.container == player.getInventory() && !slot.hasItem()) {
				return true;
			}
		}
		return false;
	}

	/** Ayarlanan en düşük seviye, masanın raf sayısıyla ulaşılabilecek en yüksek seviyeyi aşmasın (yoksa hiç çıkmaz). */
	private int effectiveMinCost() {
		return shelves < 0 ? minCost.get() : Math.min(minCost.get(), EnchantPlanner.maxCost(shelves));
	}

	private static EnchantSeedCracker.Observation observe(EnchantmentMenu menu) {
		return new EnchantSeedCracker.Observation(menu.costs.clone(), menu.enchantClue.clone(), menu.levelClue.clone());
	}

	/** @param predict tohum çözülüp satırların tam sonucu da hesaplansın mı */
	private List<EnchantPlanner.Offer> readOffers(ClientLevel level, EnchantmentMenu menu, ItemStack item,
			EnchantSeedCracker.Observation observation, boolean predict) {
		Registry<Enchantment> registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		return buildOffers(level, observation, predict ? predict(registry, menu, item, observation) : null);
	}

	private static List<EnchantPlanner.Offer> buildOffers(ClientLevel level, EnchantSeedCracker.Observation observation,
			@Nullable List<Map<String, Integer>> predictions) {
		Registry<Enchantment> registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		List<EnchantPlanner.Offer> offers = new ArrayList<>(EnchantPlanner.ROWS);
		for (int row = 0; row < EnchantPlanner.ROWS; row++) {
			int clueId = observation.clueIds()[row];
			Optional<Holder.Reference<Enchantment>> clue = clueId < 0 ? Optional.empty() : registry.get(clueId);
			offers.add(new EnchantPlanner.Offer(row, observation.costs()[row],
					clue.map(Holder::getRegisteredName).orElse(""), observation.clueLevels()[row],
					predictions == null ? null : predictions.get(row)));
		}
		return offers;
	}

	/**
	 * Satır başına tahmin edilen sonuç (kapalı satırda null); tohum çözülemezse null.
	 * Çözülen tohum bir büyüleme yapılana kadar saklanır; yeni eşyada yalnızca hâlâ tuttuğu doğrulanır.
	 */
	private @Nullable List<Map<String, Integer>> predict(Registry<Enchantment> registry, EnchantmentMenu menu, ItemStack item,
			EnchantSeedCracker.Observation observation) {
		if (cracker == null || crackerRegistry != registry) {
			cracker = new EnchantSeedCracker(registry);
			crackerRegistry = registry;
			solution = null;
		}
		int low = menu.getEnchantmentSeed() & LOW_MASK;
		if (solution != null && (solution.seed() & LOW_MASK) == low && cracker.matches(solution, item, observation)) {
			return predictionsFor(solution.seed(), item, observation);
		}
		solution = null;
		String key = low + "|" + item.getItem() + "|" + observation.key();
		if (key.equals(failedKey)) {
			return null;
		}
		List<EnchantSeedCracker.Solution> found = cracker.crack(low, item, shelves, observation, MAX_SOLUTIONS);
		if (found.isEmpty() && shelves >= 0) {
			// Sayılan raf sayısı sunucununkinden farklı olabilir (ör. araya konmuş bir blok): hepsi denenir
			found = cracker.crack(low, item, EnchantSeedCracker.UNKNOWN_SHELVES, observation, MAX_SOLUTIONS);
		}
		if (found.isEmpty()) {
			failedKey = key;
			crackFailures++;
			BaseFinderClient.LOGGER.warn("Oto Büyü tohumu çözülemedi: {} ({}. kez)", key, crackFailures);
			return null;
		}
		List<Map<String, Integer>> first = predictionsFor(found.getFirst().seed(), item, observation);
		for (EnchantSeedCracker.Solution other : found.subList(1, found.size())) {
			if (!predictionsFor(other.seed(), item, observation).equals(first)) {
				// Birden çok tohum ekranı açıklıyor ve sonuçları ayrışıyor: tahmine güvenilmez
				failedKey = key;
				return null;
			}
		}
		crackFailures = 0;
		if (found.size() == 1) {
			solution = found.getFirst();
			shelves = solution.shelves();
		}
		return first;
	}

	private List<Map<String, Integer>> predictionsFor(int seed, ItemStack item, EnchantSeedCracker.Observation observation) {
		List<Map<String, Integer>> predictions = new ArrayList<>(EnchantPlanner.ROWS);
		for (int row = 0; row < EnchantPlanner.ROWS; row++) {
			int cost = observation.costs()[row];
			predictions.add(cost > 0 ? cracker.predict(seed, item, row, cost) : null);
		}
		return predictions;
	}

	/** Eşyanın büyüleri tahminle aynı biçimde: kısa kayıt adı → seviye. */
	private static Map<String, Integer> resultMap(ItemStack stack) {
		Map<String, Integer> result = new LinkedHashMap<>();
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
			result.put(EnchantTargets.path(entry.getKey().getRegisteredName()), entry.getIntValue());
		}
		return result;
	}

	/** Bu satırlarla eşya büyülenir miydi (yenileme yerine)? Karar step'tekiyle aynı kurallarla verilir. */
	private boolean wouldAccept(ItemStack item, List<EnchantPlanner.Offer> offers) {
		List<EnchantTargets> sets = pickaxeSets(item);
		if (!sets.isEmpty()) {
			for (EnchantTargets set : sets) {
				if (EnchantPlanner.cheapestComplete(offers, set) != EnchantPlanner.NONE) {
					return true;
				}
			}
			return false;
		}
		return EnchantPlanner.bestMatch(offers, targets(), effectiveMinCost()) != EnchantPlanner.NONE;
	}

	/** Kazma ise aranacak tam set; ikisi birden isteniyorsa o ana kadar daha az yapılmış olan. */
	private List<EnchantTargets> pickaxeSets(ItemStack item) {
		if (!item.is(ItemTags.PICKAXES)) {
			return List.of();
		}
		EnchantTargets fortune = EnchantTargets.parse(fortuneSet.get());
		EnchantTargets silk = EnchantTargets.parse(silkSet.get());
		List<EnchantTargets> sets = switch (pickaxeMode.get()) {
			case PICK_FORTUNE -> List.of(fortune);
			case PICK_SILK -> List.of(silk);
			// Sırayla: biri Fortune, biri Silk Touch; az yapılmış olan çıkana kadar diğeri kabul edilmez
			case PICK_BOTH -> fortuneMade <= silkMade ? List.of(fortune) : List.of(silk);
			default -> List.of();
		};
		return sets.stream().filter(set -> !set.isEmpty()).toList();
	}

	/** Masanın etrafındaki geçerli kitaplıklar. */
	private static int countShelves(Minecraft mc, BlockPos pos) {
		int count = 0;
		for (BlockPos offset : EnchantingTableBlock.BOOKSHELF_OFFSETS) {
			if (EnchantingTableBlock.isValidBookShelf(mc.level, pos, offset)) {
				count++;
			}
		}
		return count;
	}

	/** Mending gibi hazine büyüleri masadan hiç çıkmaz; listede durursa boşuna yenileme yapılır. */
	private void warnUnreachableTargets(ClientLevel level) {
		Registry<Enchantment> registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		List<String> unreachable = new ArrayList<>();
		List<String> ids = new ArrayList<>(targets().entries().keySet());
		if (pickaxeMode.get() != PICK_GENERAL) {
			ids.addAll(EnchantTargets.parse(fortuneSet.get()).entries().keySet());
			ids.addAll(EnchantTargets.parse(silkSet.get()).entries().keySet());
		}
		for (String id : ids.stream().distinct().toList()) {
			Optional<Holder.Reference<Enchantment>> holder = registry.get(Identifier.withDefaultNamespace(id));
			if (holder.isEmpty() || !holder.get().is(EnchantmentTags.IN_ENCHANTING_TABLE)) {
				unreachable.add(id);
			}
		}
		if (!unreachable.isEmpty()) {
			Toasts.show(Lang.t("Büyü"), Lang.t("Masadan çıkmaz: ") + String.join(", ", unreachable), COLOR_WARN);
		}
	}

	private List<HudList.Line> buildHud() {
		List<HudList.Line> lines = new ArrayList<>();
		String title = Lang.t("Oto Büyü");
		if (shelves >= 0) {
			title += Lang.t(" · raf ") + Math.min(shelves, EnchantPlanner.MAX_SHELVES) + "/" + EnchantPlanner.MAX_SHELVES;
		}
		lines.add(new HudList.Line(title, titleColor.get()));
		lines.add(new HudList.Line(Lang.t("Büyülenen ") + enchanted + Lang.t(" · hedef ") + hits, COLOR_LINE));
		lines.add(new HudList.Line(Lang.t("Yenileme ") + rerolls + " · XP -" + levelsSpent
				+ (booksDropped > 0 ? Lang.t(" · atılan kitap ") + booksDropped : ""), COLOR_LINE));
		if (pickaxeMode.get() != PICK_GENERAL) {
			lines.add(new HudList.Line(Lang.t("Fortune kazma ") + fortuneMade + " · Silk " + silkMade, COLOR_HIT));
		}
		if (sessionMenu != -1 && !errands.active()) {
			lines.add(new HudList.Line(solution != null ? Lang.t("Tohum çözüldü · tahmin ") + predictionsOk + "/" + (predictionsOk + predictionsWrong)
					: Lang.t("Tohum çözülmedi (ipucu kullanılıyor)"), solution != null ? COLOR_LINE : COLOR_WARN));
		}
		if (errands.active() && Minecraft.getInstance().player != null) {
			lines.add(new HudList.Line(errands.status(Minecraft.getInstance().player), COLOR_TOAST));
		} else if (errandFailure != null) {
			lines.add(new HudList.Line(Lang.t("Durdu: ") + errandFailure, COLOR_WARN));
		}
		if (!junk.isEmpty() && !errands.active()) {
			lines.add(new HudList.Line(Lang.t("Sökülecek kitap ") + junk.size() + "/" + grindAt.get(), COLOR_LINE));
		}
		if (pauseReason != null) {
			lines.add(new HudList.Line(Lang.t("Durdu: ") + pauseReason, COLOR_WARN));
		} else if (sessionMenu != -1 && current != null && currentRerolls > 0) {
			lines.add(new HudList.Line(current.getHoverName().getString() + " " + currentRerolls + "/" + maxRerolls.get(), COLOR_LINE));
		}
		if (!lastResult.isEmpty()) {
			lines.add(new HudList.Line(lastResult, COLOR_HIT));
		}
		return lines;
	}
}
