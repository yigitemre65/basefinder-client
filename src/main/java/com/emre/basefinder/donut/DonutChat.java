package com.emre.basefinder.donut;

import net.minecraft.client.player.LocalPlayer;

/** Modüllerin oyuncu adına gönderdiği metinlerin ortak yolu: "/" ile başlayan komut, diğeri sohbet mesajı olarak gider. */
public final class DonutChat {
	private DonutChat() {
	}

	/** @return bir şey gönderildi mi (boş metin gönderilmez) */
	public static boolean send(LocalPlayer player, String text) {
		String trimmed = text.trim();
		if (trimmed.isEmpty()) {
			return false;
		}
		if (trimmed.startsWith("/")) {
			player.connection.sendCommand(trimmed.substring(1));
		} else {
			player.connection.sendChat(trimmed);
		}
		return true;
	}
}
