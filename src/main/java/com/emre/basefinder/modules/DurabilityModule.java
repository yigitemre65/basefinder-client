package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Elindeki aletin ya da üstündeki zırhın dayanıklılığı azalınca uyarır ve azalanları HUD'da listeler.
 *
 * Uzun kazılarda kazma, farkına varılmadan kırılır; oyunun kendi göstergesi sadece hotbar'daki ince çubuktur.
 * Uyarı eşya başına bir kez verilir: eşya değiştirilince ya da tamir edilince yeniden kurulur.
 */
public class DurabilityModule extends Module {
	private static final int CHECK_INTERVAL_TICKS = 10;
	private static final int PERCENT = 100;
	private static final int HUD_TOP_OFFSET = 30;
	private static final int COLOR_LOW = 0xFFFFD166;
	private static final int COLOR_CRITICAL = 0xFFFF5C5C;
	/** Eşiğin yarısının altı "kritik": kırmızı yazılır. */
	private static final int CRITICAL_DIVISOR = 2;
	private static final EquipmentSlot[] SLOTS = {
			EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};

	private final IntSetting threshold = addSetting(new IntSetting("threshold", "Uyarı eşiği (%)", 10, 5, 50, 5));
	private final BooleanSetting armor = addSetting(new BooleanSetting("armor", "Zırhı da izle", true));
	private final BooleanSetting sound = addSetting(new BooleanSetting("sound", "Ses çal", true));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD listesi", true));

	/** Uyarısı verilmiş yuvalar; eşya eşiğin üstüne çıkınca (değişti ya da tamir edildi) yuvası buradan düşer. */
	private final Set<EquipmentSlot> warned = EnumSet.noneOf(EquipmentSlot.class);
	private List<HudList.Line> hudLines = List.of();
	private int ticksSinceCheck;

	public DurabilityModule() {
		super("durability", "Dayanıklılık Uyarısı", "Alet ya da zırh kırılmak üzereyken uyarır",
				Category.MISC, InputConstants.UNKNOWN.getValue());
	}

	@Override
	protected void onDisable() {
		warned.clear();
		hudLines = List.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || ++ticksSinceCheck < CHECK_INTERVAL_TICKS) {
			return;
		}
		ticksSinceCheck = 0;

		List<HudList.Line> lines = new ArrayList<>();
		for (EquipmentSlot slot : SLOTS) {
			if (slot.isArmor() && !armor.get()) {
				continue;
			}
			ItemStack stack = player.getItemBySlot(slot);
			if (stack.isEmpty() || !stack.isDamageableItem()) {
				warned.remove(slot);
				continue;
			}
			int remaining = stack.getMaxDamage() - stack.getDamageValue();
			int percent = remaining * PERCENT / stack.getMaxDamage();
			if (percent > threshold.get()) {
				warned.remove(slot);
				continue;
			}

			String name = stack.getHoverName().getString();
			lines.add(new HudList.Line(name + ": " + remaining + Lang.t(" kullanım (%") + percent + ")",
					percent <= threshold.get() / CRITICAL_DIVISOR ? COLOR_CRITICAL : COLOR_LOW));
			if (warned.add(slot)) {
				String warning = name + Lang.t(" kırılmak üzere: ") + Lang.count(remaining, " kullanım kaldı");
				if (slot.isArmor()) {
					// Zırh uyarısı totem uyarılarıyla birlikte sağ altta durur
					Toasts.showCorner(Lang.t("Zırh"), warning, percent <= threshold.get() / CRITICAL_DIVISOR ? COLOR_CRITICAL : COLOR_LOW);
				} else {
					player.sendOverlayMessage(Component.literal("§c" + warning));
				}
				if (sound.get()) {
					player.playSound(SoundEvents.ITEM_BREAK.value(), 0.7F, 1.0F);
				}
			}
		}
		hudLines = lines;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get() && !hudLines.isEmpty()) {
			// Nişangahın hemen altı: uyarı, bakılan yerin dibinde ama hotbar'ın üstünde durur
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "durability.list", Lang.t("Dayanıklılık Uyarısı"),
					graphics.guiWidth() / 2 + 8, graphics.guiHeight() / 2 + HUD_TOP_OFFSET, false);
		}
	}
}
