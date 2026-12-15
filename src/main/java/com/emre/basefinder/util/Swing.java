package com.emre.basefinder.util;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.InteractionHand;

/** El sallama animasyonu, oyunun kendi tıklamalarındaki gibi. */
public final class Swing {
	private Swing() {
	}

	/** Vuruş / kazma sallaması: animasyon ve sunucuya "yumruk" paketi (diğer oyuncular sallamayı görür). */
	public static void attack(LocalPlayer player) {
		player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
		player.connection.send(ServerboundPunchPacket.INSTANCE);
	}

	/** Sağ tık sallaması; sunucu kullanımı zaten tıklama paketinden bilir. */
	public static void interact(LocalPlayer player, InteractionHand hand) {
		player.swing(hand, player.getItemInHand(hand).getInteractAnimation(), false);
	}
}
