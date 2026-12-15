package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.BlockActions;
import com.emre.basefinder.util.Inventories;
import com.emre.basefinder.util.Rotations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tek tuşla doğma çapası: nişangahındaki bloğun üstüne (ya da baktığın çapaya) çapa koyar, ışık taşıyla doldurur ve
 * patlatır; patlatırken eline belirlediğin slottaki eşyayı (totem önerilir) alır. Adımlar arası rastgele beklenir.
 * Nether'da çapa patlamaz, orada kullanılmaz. Modülün tuşuna bir kez basınca bir tur çalışır.
 *
 * Double Anchor iki çapayı yan yana koyup ikisini de doldurur, sonra arka arkaya patlatır (çapanın patlama direnci
 * yüksek: ilki ikincinin patlamasından sağ çıkar). Safe Anchor patlatmadan önce çapayla oyuncunun arasına ışık taşı
 * bloğu koyar; patlamanın oyuncuya gelen kısmı bloğa çarpar (hasar bloklar kırılmadan önce hesaplanır). Bloklar hep
 * zemine tıklanarak konur: dolu çapanın yüzüne tıklamak onu patlatır (bkz. BlockActions.isInteractive).
 */
public class AnchorMacroModule extends Module {
	private enum Stage { PLACE, CHARGE, SHIELD, EXPLODE, DONE }

	private final BooleanSetting place = addSetting(new BooleanSetting("place", "Çapa koy", true));
	private final BooleanSetting charge = addSetting(new BooleanSetting("charge", "Işık taşıyla doldur", true));
	private final BooleanSetting explode = addSetting(new BooleanSetting("explode", "Patlat", true));
	private final IntSetting explodeSlot = addSetting(new IntSetting("explodeslot", "Patlatırken tutulacak slot (0 = elde ne varsa)", 0, 0, 9, 1));
	private final IntSetting randomMin = addSetting(new IntSetting("randmin", "Adımlar arası en az (ms)", 30, 0, 300, 10));
	private final IntSetting randomMax = addSetting(new IntSetting("randmax", "Adımlar arası en çok (ms)", 80, 0, 300, 10));
	private final BooleanSetting swapBack = addSetting(new BooleanSetting("swapback", "Sonra eski slota dön", true));

	/** Kaç çapa kullanılır (Double Anchor'da 2). */
	private final int count;
	/** Patlatmadan önce araya ışık taşı bloğu konsun mu (Safe Anchor). */
	private final boolean shield;

	/** Bir aşamada en fazla bu kadar adım denenir. */
	private static final int MAX_STAGE_STEPS = 20;

	private Stage stage = Stage.DONE;
	private Stage lastStage = Stage.DONE;
	private int stageSteps;
	private final List<BlockPos> anchors = new ArrayList<>();
	/** Şu an üzerinde çalışılan çapanın sırası; patlatırken sondan başa iner. */
	private int current;
	private long nextAt;
	private int oldSlot;

	public AnchorMacroModule() {
		this("anchormacro", "Anchor Macro", "Tek tuşla doğma çapasını koyar, doldurur ve patlatır", 1, false);
	}

	protected AnchorMacroModule(String id, String name, String description, int count, boolean shield) {
		super(id, name, description, Category.COMBAT, NO_KEY);
		this.count = count;
		this.shield = shield;
	}

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	protected void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			setEnabled(false);
			return;
		}
		// Çapanın doğma noktası olarak çalıştığı boyutta (Nether) patlamaz; patlama yalnızca öteki boyutlarda olur
		if (mc.level.environmentAttributes().getDimensionValue(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS)) {
			mc.player.sendOverlayMessage(Component.literal(Lang.t("§cNether'da çapa patlamaz")));
			setEnabled(false);
			return;
		}
		oldSlot = mc.player.getInventory().getSelectedSlot();
		anchors.clear();
		BlockPos looked = hit.getBlockPos();
		boolean existing = mc.level.getBlockState(looked).is(Blocks.RESPAWN_ANCHOR);
		BlockPos first = existing ? looked : looked.relative(hit.getDirection());
		anchors.add(first);
		if (count > 1) {
			// İkinci çapa birincinin yanına, oyuncunun bakışına dik yöne (orası doluysa öbür yana)
			Direction side = mc.player.getDirection().getClockWise();
			BlockPos second = mc.level.getBlockState(first.relative(side)).canBeReplaced() ? first.relative(side) : first.relative(side.getOpposite());
			anchors.add(second);
		}
		current = 0;
		stage = existing ? Stage.CHARGE : (place.get() ? Stage.PLACE : Stage.DONE);
		nextAt = 0;
	}

	/** Hareket paketinden hemen önce: tıklamanın bakışı bu paketle gider, tıklama paketten hemen sonra (Rotations.faceThen). */
	@Override
	public void onPreMotion(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || anchors.isEmpty() || System.currentTimeMillis() < nextAt || Rotations.hasQueued()) {
			return;
		}
		if (stage != lastStage) {
			lastStage = stage;
			stageSteps = 0;
		} else if (++stageSteps > MAX_STAGE_STEPS) {
			// Sunucu tıklamayı hep reddediyor (yer dolu, menzil dışı): sonsuza kadar tıklanmasın
			stage = Stage.DONE;
		}
		BlockPos anchor = anchors.get(current);
		switch (stage) {
			case PLACE -> {
				if (mc.level.getBlockState(anchor).is(Blocks.RESPAWN_ANCHOR)) {
					stage = Stage.CHARGE;
				} else if (useOn(player, Items.RESPAWN_ANCHOR, anchor, true)) {
					stage = charge.get() ? Stage.CHARGE : nextAfterCharge();
				} else {
					stage = Stage.DONE;
				}
			}
			case CHARGE -> {
				if (!mc.level.getBlockState(anchor).is(Blocks.RESPAWN_ANCHOR)) {
					// Koyma sunucudan henüz dönmediyse bir sonraki tick yeniden bakılır
					return;
				}
				if (mc.level.getBlockState(anchor).getValue(RespawnAnchorBlock.CHARGE) > 0 || !charge.get()) {
					stage = nextAfterCharge();
					return;
				}
				if (!useOn(player, Items.GLOWSTONE, anchor, false)) {
					stage = Stage.DONE;
				}
			}
			case SHIELD -> {
				BlockPos shieldPos = shieldPos(player, anchor);
				// Yer doluysa (ya da oyuncunun içine düşüyorsa) kalkansız patlatılır
				if (shieldPos != null && hasRoom(mc, player, shieldPos)) {
					useOn(player, Items.GLOWSTONE, shieldPos, true);
				}
				stage = Stage.EXPLODE;
			}
			case EXPLODE -> {
				if (mc.level.getBlockState(anchor).is(Blocks.RESPAWN_ANCHOR)) {
					// Elde ışık taşı varken tıklamak patlatmaz, bir dolum daha ekler
					int slot = explodeSlot.get() - 1;
					if (slot >= 0) {
						player.getInventory().setSelectedSlot(slot);
					}
					if (player.getMainHandItem().is(Items.GLOWSTONE)) {
						Inventories.select(stack -> !stack.is(Items.GLOWSTONE), 9);
					}
					click(anchor);
				}
				if (current > 0) {
					current--;
				} else {
					stage = Stage.DONE;
				}
			}
			case DONE -> {
				if (swapBack.get()) {
					player.getInventory().setSelectedSlot(oldSlot);
				}
				setEnabled(false);
				return;
			}
		}
		int min = Math.min(randomMin.get(), randomMax.get());
		int max = Math.max(randomMin.get(), randomMax.get());
		nextAt = System.currentTimeMillis() + (max > 0 ? ThreadLocalRandom.current().nextInt(min, max + 1) : 0);
	}

	/** Bu çapa dolduktan sonra: sıradaki çapa varsa ona geçilir, yoksa (kalkan ve) patlatma; en son konan önce patlar. */
	private Stage nextAfterCharge() {
		if (current + 1 < anchors.size()) {
			current++;
			return place.get() ? Stage.PLACE : Stage.CHARGE;
		}
		if (!explode.get()) {
			return Stage.DONE;
		}
		return shield ? Stage.SHIELD : Stage.EXPLODE;
	}

	/** Çapanın oyuncuya bakan yan yüzündeki komşu blok: patlamayla oyuncunun arasına girer. */
	private static @Nullable BlockPos shieldPos(LocalPlayer player, BlockPos anchor) {
		Vec3 toPlayer = player.position().subtract(Vec3.atCenterOf(anchor));
		if (toPlayer.horizontalDistanceSqr() < 0.25) {
			return null;
		}
		return anchor.relative(Direction.getApproximateNearest(toPlayer.x, 0.0, toPlayer.z));
	}

	private static boolean hasRoom(Minecraft mc, LocalPlayer player, BlockPos pos) {
		return mc.level.getBlockState(pos).canBeReplaced() && !player.getBoundingBox().intersects(new AABB(pos));
	}

	/** Eşyaya geçip bloğa (koyma ise boşluğa) tıklar; eşya yoksa false. */
	private boolean useOn(LocalPlayer player, Item item, BlockPos pos, boolean placing) {
		int slot = Inventories.hotbarIndexOf(stack -> stack.is(item));
		if (slot < 0) {
			player.sendOverlayMessage(Component.literal(Lang.t("§cHotbar'da gerekli eşya yok: ") + item.getDefaultInstance().getHoverName().getString()));
			return false;
		}
		player.getInventory().setSelectedSlot(slot);
		return placing ? clickTarget(BlockActions.placeTarget(pos)) : click(pos);
	}

	private static boolean click(BlockPos pos) {
		return clickTarget(BlockActions.breakTarget(pos));
	}

	/** Sunucuya bildirilen bakış önce tıklanacak yüze döner, tıklama hareket paketinden hemen sonra gider. */
	private static boolean clickTarget(BlockActions.@Nullable Target target) {
		if (target == null) {
			return false;
		}
		return Rotations.faceThen(target.hitVec(), () -> BlockActions.rightClick(target.hitResult()));
	}

	/** İki çapa: yan yana koyup ikisini de doldurur, arka arkaya patlatır. */
	public static class DoubleAnchorModule extends AnchorMacroModule {
		public DoubleAnchorModule() {
			super("doubleanchor", "Double Anchor", "İki çapayı yan yana koyup doldurur ve arka arkaya patlatır (çift patlama)", 2, false);
		}
	}

	/** Patlatmadan önce çapayla arana ışık taşı bloğu koyar; patlamanın sana gelen kısmı bloğa çarpar. */
	public static class SafeAnchorModule extends AnchorMacroModule {
		public SafeAnchorModule() {
			super("safeanchor", "Safe Anchor", "Çapayı patlatmadan önce arana ışık taşı koyup kendini korur", 1, true);
		}
	}
}
