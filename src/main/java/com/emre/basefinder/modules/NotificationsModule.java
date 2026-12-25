package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.AlertSounds;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/**
 * Modüllerin haberlerini sohbet yerine küçük kutularda gösterir (genel haberler sohbete, totem uyarıları sağ altta kartla) (bkz. {@link Toasts}).
 * Kapatılırsa haberler eskisi gibi sohbete yazılır.
 *
 * Ayrıca totemi haber verir: totem patlayınca envanterde kaç totem kaldığını, elinde (iki elden hiçbirinde) totem
 * yokken de bunu yazar ve isteğe bağlı olarak belli aralıkla hatırlatır. Sadece haber verir; totemi ele almak
 * oyuncuya kalır.
 */
public class NotificationsModule extends Module {
	private static final String TITLE = "Totem";
	private static final int COLOR_TOTEM = 0xFFFDE047;
	private static final int COLOR_NO_TOTEM = 0xFFFF5C5C;
	/**
	 * Patlamadan sonra envanter bu kadar tick sonra sayılır: sunucu önce patlamayı, ardından boşalan yuvayı bildirir;
	 * hemen sayılırsa kullanılan totem de "kaldı" sayılırdı.
	 */
	private static final int POP_COUNT_DELAY_TICKS = 3;
	private static final int TICKS_PER_SECOND = 20;

	/** LocalPlayerMixin'den, oyun totem animasyonunu başlatınca (ana thread) işaretlenir; sıradaki tick işler. */
	private static boolean totemUsed;

	private final IntSetting duration = addSetting(new IntSetting("duration", "Ekranda kalma süresi (sn)", 4, 2, 10, 1));
	private final BooleanSetting totem = addSetting(new BooleanSetting("totem", "Totem patlayınca haber ver", true));
	private final BooleanSetting handWarning = addSetting(new BooleanSetting("totemhand", "Elde totem yokken haber ver", true));
	private final IntSetting reminder = addSetting(new IntSetting("totemreminder", "Totemsizken hatırlatma (sn, 0 = bir kez)", 30, 0, 120, 10));
	private final BooleanSetting sound = addSetting(new BooleanSetting("totemsound", "Totem bildirim sesi", true));

	/** Patlamadan sonra envanterin sayılmasına kalan tick; -1: bekleyen patlama yok. */
	private int popCountdown = -1;
	/** Elde totem olmayalı kaç tick oldu (son hatırlatmadan beri); -1: elde totem var ya da henüz bakılmadı. */
	private int emptyTicks = -1;

	public NotificationsModule() {
		super("notifications", "Bildirimler", "Modül haberlerini sohbet yerine ekranda kısa süre görünen kutularla gösterir; totem patlayınca ve elde totem yokken haber verir",
				Category.MISC, InputConstants.UNKNOWN.getValue());
	}

	public static void onTotemUsed() {
		totemUsed = true;
	}

	@Override
	public boolean enabledByDefault() {
		return true;
	}

	/** Hep açık duran bir görünüm ayarı: Modül Listesi'nde kalıcı gürültü olmasın. */
	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	protected void onEnable() {
		Toasts.configure(true, duration.get());
	}

	@Override
	protected void onDisable() {
		Toasts.configure(false, duration.get());
		popCountdown = -1;
		emptyTicks = -1;
	}

	@Override
	public void onTick(Minecraft mc) {
		Toasts.configure(true, duration.get());
		LocalPlayer player = mc.player;
		if (player == null) {
			totemUsed = false;
			popCountdown = -1;
			emptyTicks = -1;
			return;
		}
		if (totemUsed) {
			totemUsed = false;
			popCountdown = POP_COUNT_DELAY_TICKS;
		}
		if (popCountdown >= 0 && --popCountdown < 0 && totem.get()) {
			int left = countTotems(player.getInventory());
			notify(player, left > 0 ? Lang.t("Totem patladı! Envanterde ") + Lang.count(left, " totem kaldı") : Lang.t("Totem patladı! Envanterde totem YOK"),
					left > 0 ? COLOR_TOTEM : COLOR_NO_TOTEM);
		}
		checkHands(player);
	}

	/**
	 * Elde totem yokken: eller boşaldığı an (ya da dünyaya girerken zaten boşsa) bir kez, sonra ayardaki aralıkla haber
	 * verir. Totem patlayarak boşaldıysa patlama haberi zaten söyler; ilk uyarı o zaman atlanır.
	 */
	private void checkHands(LocalPlayer player) {
		boolean holding = player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) || player.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
		if (holding || !handWarning.get() || player.isDeadOrDying()) {
			emptyTicks = -1;
			return;
		}
		if (emptyTicks < 0) {
			emptyTicks = 0;
			if (popCountdown < 0) {
				warnEmptyHands(player);
			}
		} else if (reminder.get() > 0 && ++emptyTicks >= reminder.get() * TICKS_PER_SECOND) {
			emptyTicks = 0;
			warnEmptyHands(player);
		}
	}

	private void warnEmptyHands(LocalPlayer player) {
		int inInventory = countTotems(player.getInventory());
		notify(player, inInventory > 0 ? Lang.t("Elinde totem yok! Envanterde ") + inInventory + Lang.t(" totem var") : Lang.t("Elinde ve envanterde totem yok!"),
				COLOR_NO_TOTEM);
	}

	private void notify(LocalPlayer player, String text, int color) {
		Toasts.showCorner(TITLE, text, color);
		if (sound.get()) {
			AlertSounds.play(color == COLOR_NO_TOTEM ? AlertSounds.Alert.NO_TOTEM : AlertSounds.Alert.TOTEM_POP);
		}
	}

	private static int countTotems(Inventory inventory) {
		int count = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (inventory.getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
				count += inventory.getItem(slot).getCount();
			}
		}
		return count;
	}
}
