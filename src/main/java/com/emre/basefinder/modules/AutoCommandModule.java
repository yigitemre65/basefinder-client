package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * Ayarlarda yazılan komutu / mesajı senin yerine sohbete gönderir; her tetiklemede tam bir kez.
 * Tetikleyiciler: modül açıldığı an ve (ayar açıksa) bir dünyaya / sunucuya her giriş.
 * "/" ile başlayan metin komut, diğerleri normal sohbet mesajı olarak gider.
 */
public class AutoCommandModule extends Module {
	private static final int TICKS_PER_SECOND = 20;
	private static final int MAX_COMMAND_LENGTH = 256;
	private static final int NOT_SCHEDULED = -1;

	private final StringSetting command = addSetting(new StringSetting("command", "Komut", "", MAX_COMMAND_LENGTH));
	private final BooleanSetting onJoin = addSetting(new BooleanSetting("onjoin", "Sunucuya girince gönder", true));
	private final IntSetting joinDelay = addSetting(new IntSetting("joindelay", "Gecikme (sn)", 2, 0, 10, 1));

	/** Girişten sonra gönderime kalan tick; sunucu oyuncuyu tam içeri almadan gönderilen komut yutulabiliyor. */
	private int ticksUntilSend = NOT_SCHEDULED;

	public AutoCommandModule() {
		super("autocommand", "Oto Komut", "Yazdığın komutu açınca ve sunucuya girince bir kez gönderir (sağ tık > Komut)",
				Category.MISC, InputConstants.UNKNOWN.getValue());
		ClientPlayConnectionEvents.JOIN.register((listener, sender, mc) -> {
			if (isEnabled() && onJoin.get()) {
				ticksUntilSend = joinDelay.get() * TICKS_PER_SECOND;
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, mc) -> ticksUntilSend = NOT_SCHEDULED);
	}

	@Override
	protected void onEnable() {
		// Oyun açılışında config'den açılırken dünya yoktur; o durumda gönderimi giriş olayı tetikler
		if (Minecraft.getInstance().player != null) {
			ticksUntilSend = 0;
		}
	}

	@Override
	protected void onDisable() {
		ticksUntilSend = NOT_SCHEDULED;
	}

	@Override
	public void onTick(Minecraft mc) {
		if (ticksUntilSend == NOT_SCHEDULED || mc.player == null || ticksUntilSend-- > 0) {
			return;
		}
		ticksUntilSend = NOT_SCHEDULED;
		send(mc.player);
	}

	private void send(LocalPlayer player) {
		String text = command.get().trim();
		if (text.isEmpty()) {
			player.sendSystemMessage(Component.literal(Lang.t("§d[Oto Komut] §fKomut boş: ClickGUI'de karta sağ tıklayıp \"Komut\" satırından yaz")));
		} else if (text.startsWith("/")) {
			player.connection.sendCommand(text.substring(1));
		} else {
			player.connection.sendChat(text);
		}
	}
}
