package com.emre.basefinder.market;

import com.emre.basefinder.BaseFinderClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Açık olan sunucu menüsünün (ihale evi, siparişler, onay ekranı) içeriğini metin dosyasına yazar.
 * Sunucunun menü düzeni dışarıdan bilinemez; otomasyon yanlış gittiğinde ya da yeni bir menü desteklenecekken
 * gerçek düzen bu dosyadan okunur.
 */
public final class MenuDump {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("basefinder").resolve("menu-dump.txt");
	/** Dosya bundan büyükse baştan başlanır: açık unutulan kayıt diski doldurmasın. */
	private static final long MAX_BYTES = 1_000_000L;

	private MenuDump() {
	}

	/** @param reason kaydın neden alındığı (dosyada başlığa yazılır) */
	public static void write(Minecraft mc, LocalPlayer player, String reason) {
		AbstractContainerMenu menu = player.containerMenu;
		Screen screen = mc.gui.screen();
		List<String> lines = new ArrayList<>();
		lines.add("=== " + LocalTime.now().truncatedTo(ChronoUnit.SECONDS) + " | " + reason + " | başlık: "
				+ (screen == null ? "(ekran yok)" : screen.getTitle().getString()) + " | menü " + menu.containerId);
		for (Slot slot : menu.slots) {
			if (slot.container == player.getInventory() || !slot.hasItem()) {
				continue;
			}
			ItemStack stack = slot.getItem();
			lines.add(slot.index + "\t" + BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount() + "\t" + stack.getHoverName().getString());
			for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
				lines.add("\t\t" + line.getString());
			}
		}
		try {
			Files.createDirectories(FILE.getParent());
			boolean restart = Files.exists(FILE) && Files.size(FILE) > MAX_BYTES;
			Files.write(FILE, lines, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
					restart ? StandardOpenOption.TRUNCATE_EXISTING : StandardOpenOption.APPEND);
		} catch (IOException e) {
			BaseFinderClient.LOGGER.warn("Menü kaydı yazılamadı: {}", FILE, e);
		}
	}
}
