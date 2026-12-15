package com.emre.basefinder.modules.visual;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudDraw;
import com.emre.basefinder.render.HudLayout;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * Hedef kartı: son vurduğun canlının (istenirse nişangahındaki oyuncunun) adı, canı (emilim dahil), zırhı, uzaklığı
 * ve elindeki eşya. Vuruştan sonra ayarlanan süre kadar görünür kalır; hedef ölünce ya da uzaklaşınca kaybolur.
 * Konumu HUD düzenleyicide taşınabilir.
 */
public class TargetHudModule extends Module {
	private static final String HUD_ID = "targethud.panel";
	private static final int WIDTH = 120;
	private static final int HEIGHT = 38;
	private static final int PADDING = 4;
	private static final int COLOR_TEXT = 0xFFF2F2F7;
	private static final int COLOR_DIM = 0xFFB8B8C8;
	private static final int COLOR_ABSORPTION = 0xFFFFD040;
	private static final double MAX_DISTANCE = 32.0;

	private final IntSetting holdSeconds = addSetting(new IntSetting("hold", "Vuruştan sonra görünme (sn)", 5, 1, 30, 1));
	private final BooleanSetting crosshair = addSetting(new BooleanSetting("crosshair", "Nişangahtaki oyuncuyu da göster", true));
	private final BooleanSetting item = addSetting(new BooleanSetting("item", "Elindeki eşya", true));

	private @Nullable LivingEntity lastHit;
	private long lastHitAt;

	public TargetHudModule() {
		super("targethud", "Target HUD", "Vurduğun hedefin adını, canını, zırhını ve uzaklığını küçük bir kartta gösterir", Category.RENDER, NO_KEY);
	}

	@Override
	public void onAttackEntity(Minecraft mc, Entity target) {
		if (target instanceof LivingEntity living) {
			lastHit = living;
			lastHitAt = System.currentTimeMillis();
		}
	}

	private @Nullable LivingEntity target(Minecraft mc, LocalPlayer player) {
		if (lastHit != null && lastHit.isAlive() && !lastHit.isRemoved() && lastHit.distanceTo(player) <= MAX_DISTANCE
				&& System.currentTimeMillis() - lastHitAt <= holdSeconds.get() * 1000L) {
			return lastHit;
		}
		lastHit = null;
		if (crosshair.get() && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player other && other.isAlive()) {
			return other;
		}
		return null;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		LivingEntity target = target(mc, player);
		if (target == null) {
			return;
		}
		int left = graphics.guiWidth() / 2 + 12;
		int top = graphics.guiHeight() / 2 + 12;
		left += HudLayout.clampedX(HUD_ID, left, WIDTH, graphics.guiWidth());
		top += HudLayout.clampedY(HUD_ID, top, HEIGHT, graphics.guiHeight());
		HudLayout.report(HUD_ID, name(), left, top, left + WIDTH, top + HEIGHT);

		Font font = mc.font;
		HudDraw.panel(graphics, left, top, left + WIDTH, top + HEIGHT);
		int textLeft = left + PADDING;
		int right = left + WIDTH - PADDING;
		ItemStack held = target.getMainHandItem();
		if (item.get() && !held.isEmpty()) {
			graphics.fakeItem(held, right - 16, top + PADDING);
			right -= 18;
		}
		String name = font.plainSubstrByWidth(target.getName().getString(), right - textLeft);
		graphics.text(font, name, textLeft, top + PADDING, COLOR_TEXT, false);

		float health = target.getHealth();
		float absorption = target.getAbsorptionAmount();
		float max = Math.max(1.0F, target.getMaxHealth());
		String details = String.format(Locale.ROOT, "%.1f ❤", health + absorption) + "  " + Lang.t("Zırh ") + target.getArmorValue()
				+ "  " + String.format(Locale.ROOT, "%.1fm", target.distanceTo(player));
		HudDraw.small(graphics, font, details, textLeft, top + PADDING + font.lineHeight + 1, COLOR_DIM);

		int barTop = top + HEIGHT - PADDING - 5;
		int barRight = left + WIDTH - PADDING;
		HudDraw.bar(graphics, textLeft, barTop, barRight, 5, health / max, healthColor(health / max));
		if (absorption > 0.0F) {
			HudDraw.bar(graphics, textLeft, barTop - 3, barRight, 2, Math.min(1.0F, absorption / max), COLOR_ABSORPTION);
		}
	}

	/** Can azaldıkça yeşilden sarıya, sonra kırmızıya. */
	private static int healthColor(float fraction) {
		float clamped = Math.max(0.0F, Math.min(1.0F, fraction));
		int red = (int) (Math.min(1.0F, (1.0F - clamped) * 2.0F) * 255);
		int green = (int) (Math.min(1.0F, clamped * 2.0F) * 255);
		return 0xFF000000 | red << 16 | green << 8 | 0x30;
	}
}
