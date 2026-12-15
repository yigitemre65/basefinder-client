package com.emre.basefinder.modules.misc;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Tek basışta koordinatları panoya kopyalar (istenirse sohbete de yazar), sonra kendiliğinden kapanır. Modülün tuşuna
 * ya da ClickGUI'deki kartına basmak yeter.
 */
public class CoordSnapperModule extends Module {
	private static final int ACCENT = 0xFF55C8FF;

	private final ChoiceSetting format = addSetting(new ChoiceSetting("format", "Biçim", 0, "x y z", "X: x Y: y Z: z", "x, y, z"));
	private final BooleanSetting dimension = addSetting(new BooleanSetting("dimension", "Boyutu da yaz", false));
	private final BooleanSetting chat = addSetting(new BooleanSetting("chat", "Sohbete de gönder", false));

	public CoordSnapperModule() {
		super("coordsnapper", "Coord Snapper", "Koordinatlarını tek tuşla panoya kopyalar", Category.MISC, NO_KEY);
	}

	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	protected void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player != null) {
			String text = format(player.getBlockX(), player.getBlockY(), player.getBlockZ());
			if (dimension.get()) {
				text += " (" + dimensionName(player.level().dimension()) + ")";
			}
			mc.keyboardHandler.setClipboard(text);
			if (chat.get() && mc.getConnection() != null) {
				mc.getConnection().sendChat(text);
			}
			Toasts.show("Coord Snapper", Lang.t("Panoya kopyalandı: ") + text, ACCENT);
		}
		setEnabled(false);
	}

	private String format(int x, int y, int z) {
		return switch (format.get()) {
			case 1 -> "X: " + x + " Y: " + y + " Z: " + z;
			case 2 -> x + ", " + y + ", " + z;
			default -> x + " " + y + " " + z;
		};
	}

	private static String dimensionName(ResourceKey<Level> dimension) {
		if (dimension == Level.NETHER) {
			return "Nether";
		}
		if (dimension == Level.END) {
			return "End";
		}
		return dimension == Level.OVERWORLD ? "Overworld" : dimension.identifier().getPath();
	}
}
