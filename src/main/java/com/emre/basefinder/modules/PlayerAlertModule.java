package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.render.Compass;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Başka bir oyuncu görüş alanına (sunucunun canlıları gönderdiği mesafeye) girince haber verir ve yakındaki
 * oyuncuları mesafe ve yönleriyle HUD'da listeler.
 *
 * Kazı yaparken ya da base'de ekran başka yerdeyken yaklaşanı fark etmenin yolu budur: sunucu, yakındaki her
 * oyuncunun konumunu client'a zaten gönderir; modül sadece o listedeki değişimi izler.
 * Sunucuların sahte oyuncuları (NPC, hologram) sayılmaz: gerçek oyuncular sekme (Tab) listesinde de bulunur.
 */
public class PlayerAlertModule extends Module {
	private static final String TITLE = "Oyuncu";
	private static final int MAX_HUD_ROWS = 5;
	private static final int HUD_MARGIN = 4;
	/** Sağ kenardaki Base Finder haritasının hemen üstü; liste oradan yukarı doğru uzar. */
	private static final int HUD_OFFSET_FROM_CENTER = 42;
	private static final int HUD_ROW_HEIGHT = 8;
	private static final int COLOR_TITLE = 0xFFFF5C5C;
	private static final int COLOR_PLAYER = 0xFFFFD166;

	private final BooleanSetting chat = addSetting(new BooleanSetting("chat", "Sohbete yaz", true));
	private final BooleanSetting sound = addSetting(new BooleanSetting("sound", "Ses çal", true));
	private final BooleanSetting leaving = addSetting(new BooleanSetting("leaving", "Uzaklaşınca da yaz", false));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD listesi", true));
	private final IntSetting range = addSetting(new IntSetting("range", "Uyarı menzili", 256, 16, 256, 16));

	/** Bir önceki tick'te görüş alanında olan oyuncular; haber sadece değişimde verilir. */
	private Set<UUID> visible = new HashSet<>();
	private List<HudList.Line> hudLines = List.of();

	public PlayerAlertModule() {
		super("playeralert", "Oyuncu Uyarısı", "Yakına başka bir oyuncu girince haber verir ve yakındakileri listeler",
				Category.FINDER, InputConstants.UNKNOWN.getValue());
	}

	@Override
	protected void onDisable() {
		visible = new HashSet<>();
		hudLines = List.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer self = mc.player;
		if (mc.level == null || self == null) {
			return;
		}

		double maxDistanceSqr = (double) range.get() * range.get();
		List<AbstractClientPlayer> nearby = new ArrayList<>();
		Set<UUID> now = new HashSet<>();
		for (AbstractClientPlayer player : mc.level.players()) {
			if (player != self && player.distanceToSqr(self) <= maxDistanceSqr && self.connection.getPlayerInfo(player.getUUID()) != null) {
				nearby.add(player);
				now.add(player.getUUID());
			}
		}
		nearby.sort(Comparator.comparingDouble(player -> player.distanceToSqr(self)));

		for (AbstractClientPlayer player : nearby) {
			if (!visible.contains(player.getUUID())) {
				announce(self, player);
			}
		}
		if (leaving.get() && chat.get()) {
			for (UUID previous : visible) {
				if (!now.contains(previous)) {
					var info = self.connection.getPlayerInfo(previous);
					// Tab listesinde de yoksa sunucudan çıkmıştır; onu oyun zaten duyurur
					if (info != null) {
						Toasts.show(TITLE, "§7" + info.getProfile().name() + Lang.t(" uzaklaştı"), COLOR_PLAYER);
					}
				}
			}
		}
		visible = now;

		if (hud.get()) {
			hudLines = buildHudLines(self, nearby);
		}
	}

	private void announce(LocalPlayer self, AbstractClientPlayer player) {
		if (chat.get()) {
			float yaw = Compass.yawTo(self.getX(), self.getZ(), player.getX(), player.getZ());
			Toasts.show(TITLE, "§e" + player.getGameProfile().name() + Lang.t("§f yakında: ")
					+ Math.round(player.distanceTo(self)) + "m " + Compass.name(yaw) + " §7"
					+ player.getBlockX() + " " + player.getBlockY() + " " + player.getBlockZ(), COLOR_PLAYER);
		}
		if (sound.get()) {
			self.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 0.6F);
		}
	}

	private static List<HudList.Line> buildHudLines(LocalPlayer self, List<AbstractClientPlayer> nearby) {
		if (nearby.isEmpty()) {
			return List.of();
		}
		List<HudList.Line> lines = new ArrayList<>(MAX_HUD_ROWS + 1);
		lines.add(new HudList.Line(Lang.t("Yakında ") + Lang.count(nearby.size(), " oyuncu"), COLOR_TITLE));
		for (AbstractClientPlayer player : nearby.subList(0, Math.min(nearby.size(), MAX_HUD_ROWS))) {
			float yaw = Compass.yawTo(self.getX(), self.getZ(), player.getX(), player.getZ());
			lines.add(new HudList.Line(player.getGameProfile().name() + " " + Math.round(player.distanceTo(self)) + "m "
					+ Compass.name(yaw) + " " + Compass.arrow(yaw, self.getYRot()), COLOR_PLAYER));
		}
		return lines;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get() && !hudLines.isEmpty()) {
			int top = graphics.guiHeight() / 2 - HUD_OFFSET_FROM_CENTER - hudLines.size() * HUD_ROW_HEIGHT;
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "playeralert.list", Lang.t("Oyuncu Uyarısı"),
					graphics.guiWidth() - HUD_MARGIN, top, true);
		}
	}
}
