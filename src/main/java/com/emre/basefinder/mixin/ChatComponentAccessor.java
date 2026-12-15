package com.emre.basefinder.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Sohbet geçmişi (AntiSpam aynı mesajın eski kopyasını silip sayaç ekler). En yeni mesaj listenin başındadır. */
@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
	@Accessor("allMessages")
	List<GuiMessage> basefinder$getAllMessages();

	@Invoker("refreshTrimmedMessages")
	void basefinder$refreshTrimmedMessages();
}
