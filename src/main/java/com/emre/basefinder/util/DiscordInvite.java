package com.emre.basefinder.util;

import com.emre.basefinder.i18n.Lang;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import java.net.URI;

/**
 * Discord daveti: menülerdeki düğme ve oyun her açıldığında, girilen ilk dünyada bir kez çıkan sohbet mesajı.
 * Mesaj yalnızca oyuncunun kendi ekranında görünür, sunucuya gitmez; aynı oturumda sunucu değiştirmek onu yinelemez.
 */
public final class DiscordInvite {
	public static final URI LINK = URI.create("https://discord.gg/7cTvf3f2k6");
	/** Sunucunun karşılama mesajları mesajı yukarı itmesin diye girişten bu kadar tick sonra yazılır. */
	private static final int DELAY_TICKS = 100;
	private static final int NOT_SCHEDULED = -1;

	private static int ticksLeft = NOT_SCHEDULED;
	/** Bu oturumda gösterildi mi? */
	private static boolean shown;

	private DiscordInvite() {
	}

	public static void register() {
		ClientPlayConnectionEvents.JOIN.register((listener, sender, mc) -> schedule());
		ClientPlayConnectionEvents.DISCONNECT.register((listener, mc) -> ticksLeft = NOT_SCHEDULED);
	}

	private static void schedule() {
		if (!shown) {
			ticksLeft = DELAY_TICKS;
		}
	}

	public static void tick(Minecraft mc) {
		if (ticksLeft == NOT_SCHEDULED || mc.player == null || ticksLeft-- > 0) {
			return;
		}
		ticksLeft = NOT_SCHEDULED;
		shown = true;
		mc.player.sendSystemMessage(message());
	}

	private static Component message() {
		return Component.literal("§d[BaseFinder] §f" + Lang.t("Yeni sürümler ve yardım Discord sunucumuzda: "))
				.append(Component.literal(Lang.t("Discord'a katıl")).withStyle(style -> style.withColor(ChatFormatting.AQUA)
						.withUnderlined(true).withClickEvent(new ClickEvent.OpenUrl(LINK))));
	}

	/** Oyunun kendi bağlantı onayını açar; tarayıcı ancak oyuncu onaylarsa açılır, sonra menüye dönülür. */
	public static void open(Screen parent) {
		ConfirmLinkScreen.confirmLinkNow(parent, LINK, true);
	}

	/** Testler için: oyun yeni açılmış gibi yeniden başlatır. */
	public static void resetForTest() {
		shown = false;
		schedule();
	}

	/** Testler için: mesaj gösterildi ve bir dahaki girişte yeniden planlanmıyor mu? */
	public static boolean shownOnce() {
		schedule();
		return shown && ticksLeft == NOT_SCHEDULED;
	}
}
