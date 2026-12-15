package com.emre.basefinder.gui;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.donut.DonutWheel;
import com.emre.basefinder.modules.DonutWheelModule;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;

import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_BORDER;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_CARD;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT_DIM;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_WINDOW;

/**
 * Donut Çarkı'nın ekranı: dilimler ekranın ortasındaki bir çemberin üzerine dizilir. Seçim fareyle yapılır ama
 * dilimin üstüne tam gelmek gerekmez: farenin merkeze göre yönü hangi dilime bakıyorsa o seçilir.
 * Basılı tutulan tuş bırakılınca (ya da tıklanınca) seçili dilim çalışır; merkezdeyken bırakmak hiçbir şey yapmaz.
 */
public class WheelScreen extends Screen {
	private static final int CARD_WIDTH = 88;
	private static final int CARD_HEIGHT = 20;
	/** Dilimler bir elips üzerine dizilir: ekran enine geniş olduğu için yatayda daha çok yer var. */
	private static final int MAX_RADIUS_Y = 100;
	private static final float RADIUS_ASPECT = 1.6F;
	/** Elipsin ekran kenarına bırakacağı pay: kartın yarısı ve alttaki ipucu satırı sığsın. */
	private static final int EDGE_MARGIN_X = 50;
	private static final int EDGE_MARGIN_Y = 30;
	/** Fare merkeze bu kadar yakınken hiçbir dilim seçili değildir: çarkı vazgeçip kapatmanın yolu. */
	private static final int DEAD_ZONE = 18;
	private static final int HUB_RADIUS = 34;
	private static final int FOOTER_MARGIN = 14;
	private static final float FULL_TURN = 360.0F;
	/** İlk dilim tam üstte (saat 12 yönünde) durur. */
	private static final float START_ANGLE = -90.0F;
	private static final int NONE = -1;

	private final DonutWheelModule module;
	private final KeyMapping holdKey;
	private int mouseX;
	private int mouseY;

	public WheelScreen(DonutWheelModule module, KeyMapping holdKey) {
		super(Component.literal(Lang.t("Donut Çarkı")));
		this.module = module;
		this.holdKey = holdKey;
	}

	private int radiusY() {
		return Math.min(height / 2 - EDGE_MARGIN_Y, MAX_RADIUS_Y);
	}

	private int radiusX() {
		return Math.min(width / 2 - EDGE_MARGIN_X, Math.round(radiusY() * RADIUS_ASPECT));
	}

	/** Farenin baktığı dilimin sırası; merkezdeyse ya da çark boşsa {@link #NONE}. */
	private int hovered(double x, double y) {
		int count = module.wheel().entries().size();
		double dx = x - width / 2.0;
		double dy = y - height / 2.0;
		if (count == 0 || dx * dx + dy * dy < DEAD_ZONE * DEAD_ZONE) {
			return NONE;
		}
		// Elips çembere geri gerilir: böylece yön dilimleri kartların durduğu açılarla örtüşür
		float angle = (float) Math.toDegrees(Math.atan2(dy / radiusY(), dx / radiusX())) - START_ANGLE;
		return Mth.positiveModulo(Math.round(angle / (FULL_TURN / count)), count);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, Theme.backdrop());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		UiFont.begin();
		try {
			extractScreen(graphics, mouseX, mouseY, partialTick);
		} finally {
			UiFont.end();
		}
	}

	private void extractScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		List<DonutWheel.Entry> entries = module.wheel().entries();
		int centerX = width / 2;
		int centerY = height / 2;
		int hovered = hovered(mouseX, mouseY);

		for (int i = 0; i < entries.size(); i++) {
			double angle = Math.toRadians(START_ANGLE + i * FULL_TURN / entries.size());
			int left = centerX + (int) Math.round(Math.cos(angle) * radiusX()) - CARD_WIDTH / 2;
			int top = centerY + (int) Math.round(Math.sin(angle) * radiusY()) - CARD_HEIGHT / 2;
			drawCard(graphics, entries.get(i), left, top, i == hovered);
		}

		Ui.panel(graphics, centerX - HUB_RADIUS - 1, centerY - 15, centerX + HUB_RADIUS + 1, centerY + 15, COLOR_BORDER);
		Ui.panel(graphics, centerX - HUB_RADIUS, centerY - 14, centerX + HUB_RADIUS, centerY + 14, COLOR_WINDOW);
		graphics.centeredText(font, "Donut", centerX, centerY - 10, Theme.accent());
		String hint = hovered == NONE ? Lang.t("Bir dilim seç") : font.plainSubstrByWidth(entries.get(hovered).action(), HUB_RADIUS * 2 - 6);
		graphics.centeredText(font, hint, centerX, centerY + 2, COLOR_TEXT_DIM);

		graphics.centeredText(font, Lang.t("Bırak: çalıştır  |  Esc: kapat  |  /wheel ile düzenle"), centerX, height - FOOTER_MARGIN, COLOR_TEXT_DIM);
	}

	private void drawCard(GuiGraphicsExtractor graphics, DonutWheel.Entry entry, int left, int top, boolean hovered) {
		Ui.round(graphics, left - 1, top - 1, left + CARD_WIDTH + 1, top + CARD_HEIGHT + 1, hovered ? Theme.accent() : COLOR_BORDER);
		Ui.round(graphics, left, top, left + CARD_WIDTH, top + CARD_HEIGHT, hovered ? Theme.accent() : COLOR_CARD);
		String label = font.plainSubstrByWidth(entry.label(), CARD_WIDTH - 8);
		graphics.centeredText(font, label, left + CARD_WIDTH / 2, top + (CARD_HEIGHT - font.lineHeight) / 2 + 1,
				hovered ? Theme.onAccent() : COLOR_TEXT);
	}

	/** Çarkı kapatır ve seçili dilimi çalıştırır. Önce kapatılır: komutun açtığı menü bu ekranın yerini alabilsin. */
	private void choose(int index) {
		List<DonutWheel.Entry> entries = module.wheel().entries();
		DonutWheel.Entry entry = index >= 0 && index < entries.size() ? entries.get(index) : null;
		onClose();
		if (entry != null) {
			module.run(entry);
		}
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (holdKey.matches(event)) {
			choose(hovered(mouseX, mouseY));
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		choose(hovered(event.x(), event.y()));
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
