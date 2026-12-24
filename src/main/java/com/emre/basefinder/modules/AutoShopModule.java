package com.emre.basefinder.modules;

import com.emre.basefinder.donut.MenuClicker;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.market.MenuDump;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * DonutSMP mağazasından (/shop) bir eşyayı oyuncunun yapacağı yoldan satın alır: komutu gönderir, ayarda "&gt;" ile
 * sıralanan adlara (kategori, eşya) sırayla tıklar, onay düğmesine basar ve istenen sayıda tekrarlar. Tıklanacak slot
 * numarayla değil adla bulunur (bkz. {@link MenuClicker}); bir ad bulunamazsa durur ve menüyü
 * config/basefinder/menu-dump.txt dosyasına yazar. Sohbete "yeterli para yok" ya da "envanter dolu" gelirse durur.
 *
 * Menü düzeni sunucuda doğrulanmadı; varsayılan adlar tahmindir ve ayarlardan değiştirilebilir.
 */
public class AutoShopModule extends Module {
	private enum State { OPEN, WAIT_MENU, CLICK, CONFIRM, NEXT, DONE }

	private static final int MENU_TIMEOUT = 60;
	private static final int FIND_TIMEOUT = 40;
	private static final String[] STOP_WORDS = {"not enough", "can't afford", "cannot afford", "inventory is full", "inventory full",
			"yeterli paran", "envanterin dolu"};

	// Varsayılan yol alt sınıftan geldiği için ayarlar constructor'da (bu sırayla) oluşturulur
	private final StringSetting command;
	private final StringSetting path;
	private final BooleanSetting confirm;
	private final IntSetting repeat;
	private final IntSetting stepDelay;
	private final BooleanSetting closeAfter;

	private State state = State.DONE;
	private List<String> steps = List.of();
	private int step;
	private int bought;
	private int wait;
	private int timer;
	private volatile boolean stopRequested;

	public AutoShopModule() {
		this("autoshop", "Auto Shop", "DonutSMP /shop'tan seçtiğin eşyayı adlarına tıklayarak istediğin kadar satın alır", "");
	}

	protected AutoShopModule(String id, String name, String description, String defaultPath) {
		super(id, name, description, Category.MISC, NO_KEY);
		command = addSetting(new StringSetting("command", "Menü komutu", "/shop", 64));
		path = addSetting(new StringSetting("path", "Tıklanacak adlar (> ile ayır)", defaultPath, 128));
		confirm = addSetting(new BooleanSetting("confirm", "Onay düğmesine bas", true));
		repeat = addSetting(new IntSetting("repeat", "Kaç kez satın al", 1, 1, 64, 1));
		stepDelay = addSetting(new IntSetting("delay", "Tıklamalar arası (tick)", 5, 1, 40, 1));
		closeAfter = addSetting(new BooleanSetting("close", "Bitince menüyü kapat", true));
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay && isEnabled() && isStopMessage(message)) {
				stopRequested = true;
			}
		});
	}

	private static boolean isStopMessage(Component message) {
		String text = message.getString().toLowerCase(Locale.ROOT);
		for (String word : STOP_WORDS) {
			if (text.contains(word)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		LocalPlayer player = Minecraft.getInstance().player;
		steps = parse(path.get());
		if (player == null || steps.isEmpty()) {
			if (player != null) {
				player.sendOverlayMessage(Component.literal(Lang.t("§cÖnce ayarlarda tıklanacak adları yaz (ör. End > Shulker Box)")));
			}
			setEnabled(false);
			return;
		}
		state = State.OPEN;
		bought = 0;
		wait = 0;
		stopRequested = false;
	}

	private static List<String> parse(String raw) {
		List<String> parts = new ArrayList<>();
		for (String part : raw.split(">")) {
			if (!part.isBlank()) {
				parts.add(part.trim());
			}
		}
		return parts;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.getConnection() == null) {
			setEnabled(false);
			return;
		}
		if (stopRequested) {
			finish(mc, player, Lang.t("§eSunucu durdurdu (para ya da envanter)"));
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		AbstractContainerMenu menu = player.containerMenu;
		switch (state) {
			case OPEN -> {
				String text = command.get().trim();
				mc.getConnection().sendCommand(text.startsWith("/") ? text.substring(1) : text);
				state = State.WAIT_MENU;
				step = 0;
				timer = 0;
			}
			case WAIT_MENU -> {
				if (menuReady(mc, player, menu)) {
					state = State.CLICK;
					timer = 0;
					wait = stepDelay.get();
				} else if (++timer > MENU_TIMEOUT) {
					finish(mc, player, Lang.t("§cMenü açılmadı"));
				}
			}
			case CLICK -> {
				int slot = MenuClicker.find(player, menu, steps.get(step));
				if (slot == MenuClicker.NOT_FOUND) {
					if (++timer > FIND_TIMEOUT) {
						fail(mc, player, steps.get(step));
					}
					return;
				}
				MenuClicker.click(mc, player, menu, slot);
				step++;
				timer = 0;
				wait = stepDelay.get();
				state = step >= steps.size() ? (confirm.get() ? State.CONFIRM : State.NEXT) : State.CLICK;
			}
			case CONFIRM -> {
				int slot = MenuClicker.findConfirm(player, menu);
				if (slot == MenuClicker.NOT_FOUND) {
					// Bazı mağazalar onaysız satar: bir süre onay çıkmazsa satın alma tamam sayılır
					if (++timer > FIND_TIMEOUT) {
						state = State.NEXT;
					}
					return;
				}
				MenuClicker.click(mc, player, menu, slot);
				timer = 0;
				wait = stepDelay.get();
				state = State.NEXT;
			}
			case NEXT -> {
				bought++;
				if (bought >= repeat.get()) {
					finish(mc, player, Lang.f("§a%d kez satın alındı", bought));
					return;
				}
				// Onaydan sonra menü eşyanın listesine döndüyse oradan sürülür, dönmediyse menü baştan açılır
				int again = MenuClicker.find(player, menu, steps.get(steps.size() - 1));
				if (again != MenuClicker.NOT_FOUND && mc.gui.screen() instanceof AbstractContainerScreen<?>) {
					step = steps.size() - 1;
					state = State.CLICK;
				} else {
					player.closeContainer();
					state = State.OPEN;
				}
				timer = 0;
				wait = stepDelay.get();
			}
			case DONE -> setEnabled(false);
		}
	}

	private static boolean menuReady(Minecraft mc, LocalPlayer player, AbstractContainerMenu menu) {
		if (menu == player.inventoryMenu || !(mc.gui.screen() instanceof AbstractContainerScreen<?>)) {
			return false;
		}
		for (Slot slot : menu.slots) {
			if (slot.container != player.getInventory() && slot.hasItem()) {
				return true;
			}
		}
		return false;
	}

	private void fail(Minecraft mc, LocalPlayer player, String missing) {
		MenuDump.write(mc, player, getClass().getSimpleName() + ": '" + missing + "' bulunamadı");
		finish(mc, player, Lang.t("§cMenüde bulunamadı: ") + missing + Lang.t(" §7(menü config/basefinder/menu-dump.txt dosyasına yazıldı)"));
	}

	private void finish(Minecraft mc, LocalPlayer player, String message) {
		if (closeAfter.get() && mc.gui.screen() instanceof AbstractContainerScreen<?>) {
			player.closeContainer();
		}
		player.sendSystemMessage(Component.literal("§d[" + name() + "] §f" + message));
		state = State.DONE;
		setEnabled(false);
	}

	/** Auto Shop'un shulker kutusu için hazır ayarlı hali. */
	public static class AutoShulkerBuyModule extends AutoShopModule {
		public AutoShulkerBuyModule() {
			super("autoshulkerbuy", "Auto Shulker Buy", "DonutSMP /shop'tan art arda shulker kutusu satın alır", "End > Shulker Box");
		}
	}
}
