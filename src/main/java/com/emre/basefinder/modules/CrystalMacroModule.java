package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.crystal.CrystalDamage;
import com.emre.basefinder.crystal.CrystalPlanner;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Rotations;
import com.emre.basefinder.util.Swing;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Elde end crystal varken sağ tık: baktığın yer obsidyen / bedrock değilse hotbar'daki obsidyeni oraya koyar, üstüne
 * kristali koyar ve kristal sunucuda belirince ona vurup patlatır. Basılı tutulursa ayardaki aralıkla tekrarlar.
 *
 * Obsidyen ve kristal aynı tick'te, sırayla gönderilir: sunucu paketleri sırayla işlediği için kristal tıklaması
 * geldiğinde obsidyen çoktan konmuştur. Kristal ise ancak sunucu varlığı yollayınca vurulabilir; o yüzden kırma,
 * kristal görünene kadar (en fazla {@link #BREAK_WAIT_TICKS}) her tick denenir.
 *
 * Sağ tık Minecraft.startUseItem'in başında yakalanır (MinecraftMixin); makro işi üstlendiyse oyunun kendi sağ tıkı
 * iptal edilir, üstlenmediyse (kristal elde değil, bloğa bakılmıyor, yer uygun değil) oyun normal davranır.
 */
public class CrystalMacroModule extends Module {
	private static final String TITLE = "Kristal Makrosu";
	private static final int COLOR_TOAST = 0xFFF0ABFC;
	/** Kristal bu kadar tick içinde görünmezse (sunucu reddetti, gecikme çok yüksek) beklemekten vazgeçilir. */
	private static final int BREAK_WAIT_TICKS = 20;
	/** Patlama sonrası canın en az bu kadar kalmalı. */
	private static final float SUICIDE_MARGIN = 1.0F;
	/** Vurulan kristal bu kadar tick sonra hâlâ duruyorsa yeniden vurulur. */
	private static final int REHIT_TICKS = 3;
	/** Vurulan kristal bu kadar ms boyunca yok sayılır (sunucunun silme paketi yolda). */
	private static final long JUST_HIT_MS = 600;

	private static @Nullable CrystalMacroModule instance;

	private final BooleanSetting placeObsidian = addSetting(new BooleanSetting("obsidian", "Gerekirse obsidyen koy", true));
	private final BooleanSetting breakCrystal = addSetting(new BooleanSetting("break", "Kristali patlat", true));
	private final BooleanSetting antiSuicide = addSetting(new BooleanSetting("antisuicide", "Kendini öldürecekse patlatma", true));
	private final BooleanSetting totemOverride = addSetting(new BooleanSetting("totemok", "Elde totem varsa yine de patlat", true));
	private final IntSetting repeatDelay = addSetting(new IntSetting("repeat", "Basılı tutunca tekrar aralığı (tick)", 2, 1, 20, 1));
	/**
	 * Kristal sunucudan geldiği an (yaşı 0) vurulursa DonutSMP onu patlatmadan siliyor gibi: kristal bu kadar tick yaşamadan
	 * vurulmaz. 0 = geldiği an.
	 */
	private final IntSetting minAge = addSetting(new IntSetting("minage", "Kristal en az kaç tick sonra vurulsun", 2, 0, 10, 1));

	private int cooldown;
	private @Nullable BlockPos pendingBase;
	private int pendingTicks;
	/** Bekleyen kristale vurulduğu tick (pendingTicks cinsinden); -1 = henüz vurulmadı. */
	private int hitTick = -1;
	/** En son vurduğumuz kristal ve zamanı (bkz. justHit). */
	private int lastHitId = -1;
	private long lastHitAt;

	/** Teşhis: vurduğumuz kristaller (id → vurulduğu yaş), silinenler ve gelen patlama paketleri. */
	private final Map<Integer, Integer> hitAges = new HashMap<>();
	private final List<Removal> removals = new ArrayList<>();
	private final Queue<Removal> explosions = new ConcurrentLinkedQueue<>();
	private int exploded;
	private int silent;

	private record Removal(long time, Vec3 center, int age) {
	}

	public CrystalMacroModule() {
		super("crystalmacro", TITLE, "Kristalle sağ tıkta gerekirse obsidyen koyar, kristali koyar ve patlatır",
				Category.COMBAT, InputConstants.UNKNOWN.getValue());
		instance = this;
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (isEnabled() && entity instanceof EndCrystal crystal) {
				onCrystalSpawn(Minecraft.getInstance(), crystal);
			}
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			Integer age = hitAges.remove(entity.getId());
			if (age != null && entity.getRemovalReason() != Entity.RemovalReason.UNLOADED_TO_CHUNK) {
				removals.add(new Removal(System.currentTimeMillis(), entity.position(), age));
			}
		});
	}

	@Override
	public boolean onReceivePacket(Packet<?> packet) {
		// Ağ iş parçacığı: yalnızca kaydedilir
		if (packet instanceof ClientboundExplodePacket explode) {
			explosions.add(new Removal(System.currentTimeMillis(), explode.center(), 0));
		} else if (packet instanceof ClientboundBundlePacket bundle) {
			for (Packet<?> inner : bundle.subPackets()) {
				if (inner instanceof ClientboundExplodePacket explode) {
					explosions.add(new Removal(System.currentTimeMillis(), explode.center(), 0));
				}
			}
		}
		return false;
	}

	/**
	 * Vurduğumuz kristal silindiyse yakınında patlama paketi geldi mi? Gelmediyse sunucu kristali patlatmadan silmiştir;
	 * sebebi (vuruş yaşı) log'a yazılır.
	 */
	private void reportRemovals() {
		long now = System.currentTimeMillis();
		explosions.removeIf(e -> now - e.time() > 2000);
		for (Iterator<Removal> it = removals.iterator(); it.hasNext(); ) {
			Removal removal = it.next();
			if (now - removal.time() < 500) {
				continue;
			}
			it.remove();
			boolean boom = explosions.stream().anyMatch(e -> Math.abs(e.time() - removal.time()) < 500
					&& e.center().distanceToSqr(removal.center()) < 4.0);
			if (boom) {
				exploded++;
			} else {
				silent++;
				debug("kristal patlamadan silindi (vurulduğu yaş " + removal.age() + " tick); patlayan " + exploded + ", patlamayan " + silent);
			}
		}
		if (hitAges.size() > 64) {
			hitAges.clear();
		}
	}

	@Override
	protected void onEnable() {
		cooldown = 0;
		pendingBase = null;
	}

	@Override
	protected void onDisable() {
		pendingBase = null;
	}

	/**
	 * MinecraftMixin'den, oyunun sağ tık işleminden önce çağrılır.
	 *
	 * @return true ise oyunun kendi sağ tıkı iptal edilmeli
	 */
	public static boolean onUseKey(Minecraft mc) {
		CrystalMacroModule module = instance;
		return module != null && module.isEnabled() && !com.emre.basefinder.modules.pvp.ProPvpModule.isActive() && module.handleUse(mc);
	}

	private boolean handleUse(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null || mc.gameMode == null || mc.gameMode.isSpectator() || player.isHandsBusy()) {
			return false;
		}
		InteractionHand crystalHand = player.getMainHandItem().is(Items.END_CRYSTAL) ? InteractionHand.MAIN_HAND
				: player.getOffhandItem().is(Items.END_CRYSTAL) ? InteractionHand.OFF_HAND : null;
		// Elde obsidyen varken de devreye girer: obsidyen konur, hotbar'daki kristale geçilir ve kristal konur
		boolean fromObsidian = crystalHand == null && player.getMainHandItem().is(Items.OBSIDIAN);
		if (crystalHand == null && !fromObsidian) {
			return false;
		}
		// Nişangah kristalin kendisindeyse (ilki hemen kırılamadıysa kristal obsidyenin önünü kapatır) sağ tık onu kırar; yoksa
		// sağ tık boşa gider ve makro ancak kristal kendiliğinden kırılınca devam ederdi
		if (breakCrystal.get() && mc.hitResult instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof EndCrystal target) {
			if (cooldown == 0) {
				pendingBase = target.blockPosition().below();
				pendingTicks = 0;
				hitTick = -1;
				tryBreak(mc, player, target, false);
				cooldown = repeatDelay.get();
			}
			return true;
		}
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return false;
		}
		if (cooldown > 0) {
			// Basılı tutarken aradaki tick'lerde oyun kendi başına kristal koymasın: tempo makronun
			return true;
		}
		// Bakılan tabanda kırılmamış bir kristal kaldıysa (sunucu vuruşu reddetti, gecikti) önce o kırılır; yoksa taban
		// "üstü dolu" sayılıp makro orada sonsuza kadar durur
		BlockPos looked = hit.getBlockPos();
		if (breakCrystal.get() && CrystalPlanner.isCrystalBase(level.getBlockState(looked)) && crystalOn(level, looked) != null) {
			pendingBase = looked.immutable();
			pendingTicks = 0;
			hitTick = -1;
			cooldown = repeatDelay.get();
			return true;
		}
		BlockPos base = chooseBase(level, player, hit);
		if (base == null) {
			debug("taban yok (yer dolu ya da obsidyen konamaz): " + looked);
			return false;
		}

		Inventory inventory = player.getInventory();
		int crystalSlot = fromObsidian ? findHotbar(inventory, Items.END_CRYSTAL) : inventory.getSelectedSlot();
		if (crystalSlot < 0) {
			// Hotbar'da kristal yok: obsidyen oyunun kendi sağ tıkıyla normal konsun
			debug("hotbar'da kristal yok");
			return false;
		}
		boolean needsObsidian = !CrystalPlanner.isCrystalBase(level.getBlockState(base));
		InteractionHand obsidianHand = InteractionHand.MAIN_HAND;
		int obsidianSlot = -1;
		if (needsObsidian) {
			obsidianSlot = findHotbar(inventory, Items.OBSIDIAN);
			if (obsidianSlot < 0 && player.getOffhandItem().is(Items.OBSIDIAN)) {
				obsidianHand = InteractionHand.OFF_HAND;
			} else if (obsidianSlot < 0) {
				obsidianSlot = fetchObsidian(player, crystalSlot);
			}
			if (obsidianHand == InteractionHand.MAIN_HAND && obsidianSlot < 0) {
				// Envanterden getirme sunucunun cevabını bekliyorsa obsidyen birazdan hotbar'da olur
				if (!Inventories.swapPending()) {
					Toasts.show(TITLE, Lang.t("Hotbar'da obsidyen yok"), COLOR_TOAST);
				}
				cooldown = repeatDelay.get();
				return true;
			}
		}

		// Oyuncunun kendi bakışı tabana değiyor ve sunucu da o bakışı biliyorsa koyma hemen, hareket paketinden önce gider
		// (oyunun kendi sağ tıkı gibi). Hareket paketinden sonra giden koymayı DonutSMP'nin hile koruması yok sayıyor: üstten
		// tek bakışla koyulan kristaller hiç patlamıyordu
		BlockHitResult ownRay = Rotations.clientRay(base, player.blockInteractionRange());
		Vec3 eyes = player.getEyePosition();
		Vec3 top = new Vec3(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
		// Sunucunun bildiği bakış tıklanan yüzlere gerçekten değmeli; "15 derece yakın" yetmez: yandan bakarken kristale
		// çevrilmiş bakış obsidyenin üstünden geçer, yan yüzüne değmez ve sunucu koymayı reddeder
		BlockHitResult serverBase = Rotations.serverRay(base, player.blockInteractionRange());
		boolean serverAgrees = ownRay != null && sameFace(serverBase, ownRay)
				&& (!needsObsidian || sameFace(Rotations.serverRay(hit.getBlockPos(), player.blockInteractionRange()), hit));
		boolean direct = serverAgrees;
		if (ownRay != null && !direct) {
			// Bakış tabana değiyor ama sunucu başka yere bakıyor sanıyor (kristale vuruş için çevrilmişti): bu tick gerçek
			// bakış geri gönderilir, kristal gelecek tick hemen konur. Tek bakışla (hareket paketinden sonra) koymak yandan
			// bakarken DonutSMP'de 3-4 kristalden sonra makroyu durduruyordu
			Rotations.faceServer(player.getYRot(), player.getXRot());
			return true;
		}
		// Tek bakış (yalnızca kendi bakış tabana değmiyorsa): tabanın üst yüzü gözün altındaysa sunucuya bildirilen bakış üst
		// yüzün ortasına çevrilir. O ışın obsidyenin konacağı zemine, kristalin konacağı üst yüze ve kristalin kutusuna birden
		// değer. Kamera dönmez.
		float[] aim = Rotations.needed(top);
		boolean unified = !direct && eyes.y > top.y + 0.05;
		BlockHitResult obsidianClick = hit;
		BlockHitResult crystalClick = new BlockHitResult(top, Direction.UP, base, false);
		if (unified && needsObsidian) {
			// Obsidyen, oyuncunun tıkladığı bloğun aynı yüzüne bu bakışla tıklanarak konur; ışın o yüze değmiyorsa tek bakış olmaz
			Vec3 end = eyes.add(Rotations.lookVec(aim[0], aim[1]).scale(player.blockInteractionRange() + 2.0));
			BlockHitResult support = base.equals(hit.getBlockPos()) ? null
					: AABB.clip(List.of(new AABB(BlockPos.ZERO)), eyes, end, hit.getBlockPos());
			if (support != null && support.getDirection() == hit.getDirection()) {
				obsidianClick = support;
			} else {
				unified = false;
			}
		}
		if (!unified) {
			// Tabanın üstü görünmüyor: oyuncunun kendi bakışı; kristal, bakışın tabana gerçekten değdiği yüze konur
			aim = new float[] {player.getYRot(), player.getXRot()};
			obsidianClick = hit;
			// Sunucunun doğrulayacağı ışın: tıklama noktası onun bakışından
			crystalClick = serverBase != null && direct ? serverBase : ownRay;
			if (crystalClick == null) {
				debug("bakış tabana değmiyor: " + base);
				cooldown = repeatDelay.get();
				return true;
			}
		}

		BlockHitResult obsidianHit = obsidianClick;
		BlockHitResult crystalHit = crystalClick;
		InteractionHand placeObsidianHand = obsidianHand;
		int placeObsidianSlot = obsidianSlot;
		Runnable place = () -> {
			if (needsObsidian) {
				if (placeObsidianHand == InteractionHand.MAIN_HAND) {
					inventory.setSelectedSlot(placeObsidianSlot);
				}
				ItemStack obsidian = player.getItemInHand(placeObsidianHand);
				InteractionResult placed = mc.gameMode.useItemOn(player, placeObsidianHand, obsidianHit);
				swingIfPredicted(player, placeObsidianHand, placed, obsidian);
				inventory.setSelectedSlot(crystalSlot);
				if (!placed.consumesAction() || !CrystalPlanner.isCrystalBase(level.getBlockState(base))) {
					// Obsidyen konamadı (oyuncu orada duruyor, yer dolu): kristal boşa gitmesin
					debug("obsidyen konamadı: " + placed + " " + base);
					return;
				}
			}
			if (fromObsidian) {
				inventory.setSelectedSlot(crystalSlot);
			}
			InteractionHand hand = fromObsidian ? InteractionHand.MAIN_HAND : crystalHand;
			// Eski kristal istemcide hâlâ duruyorsa istemcinin tahmini "konamaz" der; paket yine gider, sunucu koyar
			boolean overHit = !level.getEntitiesOfClass(EndCrystal.class, new AABB(base.above()), this::justHit).isEmpty();
			ItemStack crystal = player.getItemInHand(hand);
			InteractionResult result = mc.gameMode.useItemOn(player, hand, crystalHit);
			swingIfPredicted(player, hand, result, crystal);
			if (!result.consumesAction() && !overHit) {
				debug("kristal konamadı: " + result + " " + base);
			} else if (breakCrystal.get()) {
				pendingBase = base;
				pendingTicks = 0;
				hitTick = -1;
			}
		};
		// Gerçek bakışla tıklanacaksa ve sunucu da o bakışı biliyorsa hemen; değilse bakış bu tick'in hareket paketiyle
		// gider, tıklama paketten hemen sonra (tick kaybı yok)
		if (direct) {
			place.run();
		} else if (!Rotations.faceThen(aim[0], aim[1], place)) {
			return true;
		}
		cooldown = repeatDelay.get();
		return true;
	}

	/**
	 * Kristalin konacağı taban: bakılan blok obsidyen / bedrock ise kendisi; değilse ayar açıkken obsidyenin oyunun
	 * kurallarına göre gideceği yer (bakılan blok çimen gibi üstüne konabilirse kendisi, değilse bakılan yüzün önü).
	 * Kristal sığmayacaksa null.
	 */
	private @Nullable BlockPos chooseBase(ClientLevel level, LocalPlayer player, BlockHitResult hit) {
		BlockPos base;
		if (CrystalPlanner.isCrystalBase(level.getBlockState(hit.getBlockPos()))) {
			// Oyunun vuruş sonucundaki konum değişken (MutableBlockPos); bekleyen taban olarak saklanacağı için kopyalanır
			base = hit.getBlockPos().immutable();
		} else {
			if (!placeObsidian.get()) {
				return null;
			}
			BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(Items.OBSIDIAN), hit);
			if (!context.canPlace()) {
				return null;
			}
			base = context.getClickedPos();
		}
		BlockPos above = base.above();
		if (!level.isEmptyBlock(above) || !level.getWorldBorder().isWithinBounds(above)) {
			return null;
		}
		AABB space = new AABB(above.getX(), above.getY(), above.getZ(), above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0);
		return level.getEntities((Entity) null, space, e -> e.isAlive() && !justHit(e)).isEmpty() ? base : null;
	}

	/**
	 * Hareket paketinden hemen önce. Sunucunun bildiği bakış kristale değiyorsa hemen vurulur; değmiyorsa (obsidyenin yan
	 * yüzüne bakarken kristal nişangahın üstünde kalır) bakış bu paketle kristale çevrilir ve vuruş paketten hemen sonra
	 * gider. Bakmadan vurmak hile korumalarında Hitbox / Reach sayılır.
	 */
	@Override
	public void onPreMotion(Minecraft mc) {
		if (cooldown > 0) {
			cooldown--;
		}
		reportRemovals();
		BlockPos base = pendingBase;
		LocalPlayer player = mc.player;
		if (base == null || player == null || mc.level == null || mc.gameMode == null) {
			pendingBase = null;
			return;
		}
		if (++pendingTicks > BREAK_WAIT_TICKS) {
			debug("kristal görünmedi ya da kırılamadı: " + base);
			pendingBase = null;
			return;
		}
		EndCrystal crystal = crystalOn(mc.level, base);
		if (crystal == null) {
			if (hitTick >= 0) {
				// Vurulan kristal sunucudan silindi: iş bitti
				pendingBase = null;
				return;
			}
			// Kristal henüz gelmedi: sunucuya bildirilen bakış şimdiden kristalin geleceği kutuya çevrilir; kristal belirdiği
			// anda (onCrystalSpawn) tick beklemeden vurulabilsin
			AABB expected = expectedBox(base);
			if (cooldown > 0 && !Rotations.hasPending() && !Rotations.serverFacing(expected, player.entityInteractionRange())) {
				float[] aim = aimInto(player, expected);
				Rotations.faceServer(aim[0], aim[1]);
			}
			return;
		}
		// Vuruldu ama hâlâ duruyor (sunucu reddetti ya da gecikti): birkaç tick sonra yeniden vurulur
		if (hitTick >= 0 && pendingTicks - hitTick < REHIT_TICKS) {
			return;
		}
		tryBreak(mc, player, crystal, false);
	}

	/**
	 * Konulan kristal dünyaya girdi (ClientEntityEvents.ENTITY_LOAD, paket işlenirken): bir sonraki tick beklenmeden
	 * vurulur. Yalnızca sunucuya bildirilen bakış kristale değiyorsa; değmiyorsa onPreMotion bakışı çevirip vurur.
	 */
	private void onCrystalSpawn(Minecraft mc, EndCrystal crystal) {
		BlockPos base = pendingBase;
		LocalPlayer player = mc.player;
		if (base == null || player == null || mc.level == null || mc.gameMode == null || hitTick >= 0) {
			return;
		}
		if (crystal.position().distanceToSqr(CrystalPlanner.crystalCenter(base)) > 0.01) {
			return;
		}
		tryBreak(mc, player, crystal, true);
	}

	/** Kendini öldürmeyecekse kristali kırar; bakış değmiyorsa (ve hemen vurmak gerekmiyorsa) önce bakışı çevirir. */
	private void tryBreak(Minecraft mc, LocalPlayer player, EndCrystal crystal, boolean immediateOnly) {
		if (!player.isWithinEntityInteractionRange(crystal, 0.0)) {
			if (!immediateOnly) {
				debug("kristal vuruş menzili dışında: " + crystal.blockPosition());
			}
			return;
		}
		float selfDamage = CrystalDamage.damage(mc.level, player, crystal.position());
		if (antiSuicide.get() && !(totemOverride.get() && holdsTotem(player)) && selfDamage >= player.getHealth() + player.getAbsorptionAmount() - SUICIDE_MARGIN) {
			pendingBase = null;
			Toasts.show(TITLE, String.format(Lang.t("Patlatılmadı: seni öldürürdü (%.1f hasar)"), selfDamage), COLOR_TOAST);
			return;
		}
		AABB box = crystal.getBoundingBox();
		if (crystal.tickCount < minAge.get()) {
			// Henüz çok genç: bakış şimdiden çevrilir, vuruş onPreMotion'da yaşı dolunca
			if (!immediateOnly && !Rotations.hasPending() && !Rotations.serverFacing(box, player.entityInteractionRange())) {
				float[] aim = aimInto(player, box);
				Rotations.faceServer(aim[0], aim[1]);
			}
			return;
		}
		float[] aim = aimInto(player, box);
		if (Rotations.serverFacing(box, player.entityInteractionRange())) {
			hit(mc, player, crystal);
			hitTick = pendingTicks;
		} else if (!immediateOnly && Rotations.faceThen(aim[0], aim[1], () -> hit(mc, player, crystal))) {
			hitTick = pendingTicks;
		}
	}

	/**
	 * Kutuda oyuncunun gerçek bakışına en yakın nokta için {yaw, pitch}; bakış kutuya zaten değiyorsa bakışın kendisi.
	 * Kutunun ortasına çevrilen bakış yandan bakarken gerçek bakıştan çok uzaklaşıyor, sonraki kristal gerçek bakışla
	 * konamıyordu.
	 */
	private static float[] aimInto(LocalPlayer player, AABB box) {
		double range = player.entityInteractionRange();
		Vec3 eyes = player.getEyePosition();
		if (box.contains(eyes) || box.clip(eyes, eyes.add(player.getViewVector(1.0F).scale(range))).isPresent()) {
			return new float[] {player.getYRot(), player.getXRot()};
		}
		AABB inner = box.deflate(0.05);
		float[] best = Rotations.needed(box.getCenter());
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

	/** Tabana konacak kristalin kutusu (kristal 2x2x2, tabanın üst yüzünün ortasında durur). */
	private static AABB expectedBox(BlockPos base) {
		Vec3 center = CrystalPlanner.crystalCenter(base);
		return new AABB(center.x - 1.0, center.y, center.z - 1.0, center.x + 1.0, center.y + 2.0, center.z + 1.0);
	}

	/** Totem ölümcül patlamadan kurtarır: elde (ya da sol elde) totem varken patlama intihar sayılmaz. */
	private static boolean holdsTotem(LocalPlayer player) {
		return player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) || player.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
	}

	/** Tabanın üstünde duran canlı kristal; yoksa null. */
	private @Nullable EndCrystal crystalOn(ClientLevel level, BlockPos base) {
		Vec3 center = CrystalPlanner.crystalCenter(base);
		for (EndCrystal crystal : level.getEntitiesOfClass(EndCrystal.class, new AABB(base.above()).inflate(0.25), Entity::isAlive)) {
			if (crystal.position().distanceToSqr(center) <= 0.01 && !justHit(crystal)) {
				return crystal;
			}
		}
		return null;
	}

	/**
	 * Hotbar'da obsidyen yoksa ana envanterdeki obsidyeni boş bir hotbar slotuna (yoksa kristalin yanındaki slota)
	 * getirir. Getirilen slot; envanterde de yoksa -1.
	 */
	private static int fetchObsidian(LocalPlayer player, int crystalSlot) {
		Inventory inventory = player.getInventory();
		if (player.containerMenu != player.inventoryMenu || !player.containerMenu.getCarried().isEmpty()) {
			return -1;
		}
		for (int stored = Inventory.getSelectionSize(); stored < Inventory.INVENTORY_SIZE; stored++) {
			if (!inventory.getItem(stored).is(Items.OBSIDIAN)) {
				continue;
			}
			int target = (crystalSlot + 1) % Inventory.getSelectionSize();
			for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
				if (inventory.getItem(slot).isEmpty()) {
					target = slot;
					break;
				}
			}
			// Envanter menüsünde ana envanter slotları (9-35) envanterdeki numaralarıyla aynıdır
			Inventories.swapUnopenedUnpredicted(stored, target);
			return inventory.getItem(target).is(Items.OBSIDIAN) ? target : -1;
		}
		return -1;
	}

	/** Makronun neden vazgeçtiği oyun log'una yazılır (sunucuda çalışmadığında sebebi görmek için). */
	private static void debug(String message) {
		BaseFinderClient.LOGGER.info("[Kristal Makrosu] {}", message);
	}

	private void hit(Minecraft mc, LocalPlayer player, EndCrystal crystal) {
		if (crystal.isAlive()) {
			mc.gameMode.attack(player, crystal);
			Swing.attack(player);
			hitAges.put(crystal.getId(), crystal.tickCount);
			lastHitId = crystal.getId();
			lastHitAt = System.currentTimeMillis();
		}
	}

	/**
	 * Az önce vurduğumuz kristal mi? Sunucu onu vuruşu işlerken siler ama istemciden silinmesi bir ping sürer. O arada
	 * kristal yok sayılır: yenisi beklemeden konur (sunucu paketleri sırayla işler, koyma geldiğinde eskisi çoktan
	 * gitmiştir). Sunucu vuruşu reddettiyse süre dolunca kristal yeniden görünür ve yeniden vurulur.
	 */
	private boolean justHit(Entity entity) {
		return entity instanceof EndCrystal && entity.getId() == lastHitId && System.currentTimeMillis() - lastHitAt < JUST_HIT_MS;
	}

	/** Oyunun sağ tıkta yaptığı gibi: sonuç istemcide tahmin edildiyse el sallanır. */
	private static void swingIfPredicted(LocalPlayer player, InteractionHand hand, InteractionResult result, ItemStack used) {
		if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
			player.swing(hand, used.getInteractAnimation(), false);
		}
	}

	/** İki ışın aynı bloğun aynı yüzüne mi değiyor? */
	private static boolean sameFace(@Nullable BlockHitResult a, BlockHitResult b) {
		return a != null && a.getBlockPos().equals(b.getBlockPos()) && a.getDirection() == b.getDirection();
	}

	private static int findHotbar(Inventory inventory, Item item) {
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (inventory.getItem(slot).is(item)) {
				return slot;
			}
		}
		return -1;
	}
}
