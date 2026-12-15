package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.Locale;

/**
 * Tek tuşla home'u bulunduğun yere taşır: önce "/delhome 3", sunucu silindi deyince "/sethome 3".
 *
 * Sunucu var olan home'un üstüne yazmadığı için iki komut gerekiyor; ikincisi ilkinin cevabı gelmeden gönderilirse
 * yutulabiliyor (loglarda elle yapılırken ikisi arasında hep 1-2 saniye var). Bu yüzden sohbetteki cevap beklenir:
 * "Home deleted" ya da "Home does not exist." (silinecek home yoksa da yenisi kurulur). Cevap hiç gelmezse süre
 * dolunca yine de devam edilir. İş bitince modül kendini kapatır; tuşa her basış bir kez çalıştırır.
 */
public class HomeResetModule extends Module {
	private static final String TITLE = "Home Yenile";
	private static final int COLOR_DONE = 0xFF86EFAC;
	private static final int COLOR_FAIL = 0xFFFCA5A5;
	/** Sunucunun cevabı bu kadar tick (3 sn) içinde gelmezse bir sonraki adıma geçilir / iş biter. */
	private static final int REPLY_TIMEOUT_TICKS = 60;
	private static final int MAX_NAME_LENGTH = 32;

	private enum Step { IDLE, DELETING, WAITING_TO_SET, SETTING }

	private final StringSetting homeName = addSetting(new StringSetting("home", "Home adı", "3", MAX_NAME_LENGTH));
	private final IntSetting setDelay = addSetting(new IntSetting("delay", "Silindikten sonra bekleme (tick)", 10, 0, 40, 5));
	private final StringSetting deleteCommand = addSetting(new StringSetting("delcmd", "Silme komutu", "delhome", MAX_NAME_LENGTH));
	private final StringSetting setCommand = addSetting(new StringSetting("setcmd", "Kurma komutu", "sethome", MAX_NAME_LENGTH));

	private Step step = Step.IDLE;
	private int ticksInStep;
	private boolean deleteReplied;
	private boolean setReplied;

	public HomeResetModule() {
		super("homereset", "Home Yenile", "Basınca home'u siler ve bulunduğun yere yeniden kurar (/delhome + /sethome)",
				Category.MISC, InputConstants.KEY_Y);
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> onServerMessage(message.getString()));
	}

	/** Oyuna girer girmez kendi kendine home taşımasın: her seferinde tuşla çalışır. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		LocalPlayer player = Minecraft.getInstance().player;
		String name = homeName.get().trim();
		if (player == null || name.isEmpty()) {
			if (player != null) {
				Toasts.show(TITLE, Lang.t("Home adı boş: ayarlardan yaz"), COLOR_FAIL);
			}
			step = Step.IDLE;
			return; // onTick modülü kapatır
		}
		deleteReplied = false;
		setReplied = false;
		send(player, deleteCommand.get(), name);
		enter(Step.DELETING);
	}

	@Override
	protected void onDisable() {
		step = Step.IDLE;
	}

	private void onServerMessage(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		if (step == Step.DELETING && (lower.contains("home deleted") || lower.contains("home does not exist"))) {
			deleteReplied = true;
		} else if (step == Step.SETTING && lower.contains("home set")) {
			setReplied = true;
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || step == Step.IDLE) {
			setEnabled(false);
			return;
		}
		ticksInStep++;
		switch (step) {
			case DELETING -> {
				if (deleteReplied || ticksInStep >= REPLY_TIMEOUT_TICKS) {
					enter(Step.WAITING_TO_SET);
				}
			}
			case WAITING_TO_SET -> {
				if (ticksInStep >= setDelay.get()) {
					send(player, setCommand.get(), homeName.get().trim());
					enter(Step.SETTING);
				}
			}
			case SETTING -> {
				if (setReplied) {
					Toasts.show(TITLE, Lang.f("Home %s yenilendi: %d %d %d", homeName.get().trim(),
							player.getBlockX(), player.getBlockY(), player.getBlockZ()), COLOR_DONE);
					setEnabled(false);
				} else if (ticksInStep >= REPLY_TIMEOUT_TICKS) {
					Toasts.show(TITLE, Lang.t("Sunucu \"Home set\" demedi, home'u kontrol et"), COLOR_FAIL);
					setEnabled(false);
				}
			}
			default -> setEnabled(false);
		}
	}

	private void enter(Step next) {
		step = next;
		ticksInStep = 0;
	}

	private static void send(LocalPlayer player, String command, String name) {
		String trimmed = command.trim();
		player.connection.sendCommand((trimmed.startsWith("/") ? trimmed.substring(1) : trimmed) + " " + name);
	}
}
