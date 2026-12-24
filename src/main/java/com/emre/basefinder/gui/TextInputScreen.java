package com.emre.basefinder.gui;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.setting.StringSetting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.Locale;

import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_BORDER;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT_DIM;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_WINDOW;

/**
 * Bir StringSetting'i düzenleyen küçük pencere: Enter kaydeder, Esc değiştirmeden çıkar.
 * ClickGUI'den açılır ve kapanınca ona geri döner.
 */
public class TextInputScreen extends Screen {
	private static final int MAX_WINDOW_WIDTH = 320;
	private static final int WINDOW_HEIGHT = 76;
	private static final int SCREEN_MARGIN = 10;
	private static final int HEADER_HEIGHT = 24;
	private static final int FOOTER_HEIGHT = 16;
	private static final int PADDING = 8;
	private static final int INPUT_HEIGHT = 18;

	private final Screen parent;
	private final StringSetting setting;
	private final Runnable onChanged;
	private EditBox input;

	/** @param onChanged metin kaydedildiğinde çağrılır (config'i kaydetmek için) */
	public TextInputScreen(Screen parent, StringSetting setting, Runnable onChanged) {
		super(Component.literal(setting.name()));
		this.parent = parent;
		this.setting = setting;
		this.onChanged = onChanged;
	}

	private int windowWidth() {
		return Math.min(MAX_WINDOW_WIDTH, width - SCREEN_MARGIN * 2);
	}

	@Override
	protected void init() {
		int left = (width - windowWidth()) / 2;
		int top = (height - WINDOW_HEIGHT) / 2;
		// Pencere yeniden boyutlanınca init tekrar çağrılır: yazılmakta olan metin kaybolmasın
		boolean firstOpen = input == null;
		String text = firstOpen ? setting.get() : input.getValue();

		input = new EditBox(font, left + PADDING, top + HEADER_HEIGHT + PADDING, windowWidth() - PADDING * 2, INPUT_HEIGHT,
				Component.literal(setting.name()));
		input.setMaxLength(setting.maxLength());
		input.setValue(text);
		if (firstOpen) {
			// Eski metin seçili gelir: yazmaya başlamak onu değiştirir, ok tuşları ise düzenlemeye izin verir
			input.moveCursorToEnd(false);
			input.setHighlightPos(0);
		}
		addRenderableWidget(input);
		setInitialFocus(input);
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
		int left = (width - windowWidth()) / 2;
		int top = (height - WINDOW_HEIGHT) / 2;
		int right = left + windowWidth();
		int bottom = top + WINDOW_HEIGHT;

		Ui.shadow(graphics, left, top, right, bottom);
		Ui.panel(graphics, left - 1, top - 1, right + 1, bottom + 1, COLOR_BORDER);
		Ui.panel(graphics, left, top, right, bottom, COLOR_WINDOW);
		graphics.fill(left, top + HEADER_HEIGHT - 1, right, top + HEADER_HEIGHT, ClickGuiScreen.COLOR_HAIRLINE);
		graphics.text(font, setting.name().toUpperCase(Locale.ROOT), left + PADDING, top + 8, Theme.accent());
		graphics.fill(left, bottom - FOOTER_HEIGHT, right, bottom - FOOTER_HEIGHT + 1, ClickGuiScreen.COLOR_HAIRLINE);
		graphics.text(font, Lang.t("Enter: kaydet  |  Esc: vazgeç"), left + PADDING, bottom - FOOTER_HEIGHT + 4, COLOR_TEXT_DIM);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation()) {
			setting.set(input.getValue().trim());
			onChanged.run();
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
