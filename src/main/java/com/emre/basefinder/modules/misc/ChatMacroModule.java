package com.emre.basefinder.modules.misc;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Keybinds;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.StringSetting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/**
 * Beş hazır mesaj; her birinin kendi tuşu var (Ayarlar > Kontroller > BaseFinder > "Sohbet makrosu N"). "/" ile
 * başlayan mesaj komut olarak gönderilir. Bir menü ya da sohbet açıkken tuş yok sayılır, yazı yazarken kaçmasın.
 */
public class ChatMacroModule extends Module {
	private static final int COUNT = 5;

	private final StringSetting[] messages = new StringSetting[COUNT];
	private final KeyMapping[] keys = new KeyMapping[COUNT];

	public ChatMacroModule() {
		super("chatmacro", "Chat Macro", "Tuşlara hazır sohbet mesajı ya da komut atar (Kontroller'de 'Sohbet makrosu')", Category.MISC, NO_KEY);
		for (int i = 0; i < COUNT; i++) {
			messages[i] = addSetting(new StringSetting("message" + (i + 1), "Mesaj " + (i + 1), i == 0 ? "/home" : "", 256));
			keys[i] = Keybinds.register("chatmacro" + (i + 1), NO_KEY);
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		ClientPacketListener connection = mc.getConnection();
		for (int i = 0; i < COUNT; i++) {
			while (keys[i].consumeClick()) {
				String text = messages[i].get().trim();
				if (connection == null || mc.gui.screen() != null || text.isEmpty()) {
					continue;
				}
				if (text.startsWith("/")) {
					connection.sendCommand(text.substring(1));
				} else {
					connection.sendChat(text);
				}
			}
		}
	}
}
