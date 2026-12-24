package com.emre.basefinder.gui;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.render.HudLayout;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_BORDER;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_CARD;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_CARD_HOVER;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_HOVER;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT_DIM;

/**
 * HUD düzenleyici: modun ekrana çizdiği her parçayı fareyle sürükleyip yerleştirmeyi sağlar.
 * Kendi HUD kopyasını çizmez; gerçek HUD bu ekranın arkasında çizilmeye devam eder ve parçalar kapladıkları alanı
 * {@link HudLayout}'a bildirir. Burada sadece o alanların çerçevesi çizilir ve sürükleme kaymaya çevrilir:
 * böylece kullanıcı parçanın gerçek halini, gerçek içeriğiyle taşır.
 */
public class HudEditorScreen extends Screen {
	private static final String HINT = "Sürükle: taşı | Sağ tık: sıfırla | Esc: kaydet ve çık";
	private static final String RESET_ALL = "Hepsini sıfırla";
	private static final String EMPTY = "Taşınacak HUD parçası yok: önce HUD'u olan bir modül aç";

	/** ClickGUI'den hafif karartma: taşınan parçalar ve arkadaki dünya okunaklı kalmalı. */
	private static final int COLOR_DIM = 0x50000000;
	private static final int COLOR_OUTLINE = 0x90FFFFFF;
	private static final int COLOR_LABEL = 0xC0101016;
	/** Çerçeve parçanın bir piksel dışından geçer: yazının ilk ve son pikselini kapatmasın. */
	private static final int OUTLINE_GAP = 1;
	private static final int LABEL_PADDING = 2;
	private static final int BUTTON_PADDING_X = 8;
	private static final int BUTTON_HEIGHT = 16;
	private static final int HINT_BOTTOM_MARGIN = 6;
	private static final int BUTTON_GAP = 6;

	// 26.x'te fare tuşları GLFW'deki gibi 0'dan değil 1'den başlar (sol = 1, orta = 2, sağ = 3)
	private static final int BUTTON_PRIMARY = InputConstants.MOUSE_BUTTON_LEFT;
	private static final int BUTTON_SECONDARY = InputConstants.MOUSE_BUTTON_RIGHT;

	private final @Nullable Screen parent;
	/** Son karede çizilen parçalar; fare olayları kareler arasında geldiği için saklanır. */
	private final List<HudLayout.Element> elements = new ArrayList<>();
	private HudLayout.@Nullable Element dragging;
	/** Tutulan noktanın parçanın sol üst köşesine uzaklığı: parça tutulduğu yerden taşınır, köşesi fareye sıçramaz. */
	private double grabX;
	private double grabY;

	/** @param parent kapanınca dönülecek ekran; null ise oyuna dönülür */
	public HudEditorScreen(@Nullable Screen parent) {
		super(Component.literal(Lang.t("HUD Düzenleyici")));
		this.parent = parent;
		// "Bildirildi" işaretleri sadece düzenleyici okurken silinir; açılıştan önce birikenler bir kez boşaltılır ki
		// kapatılmış bir modülün eski yeri ilk karede çerçeve olarak görünmesin
		HudLayout.collectReported(new ArrayList<>());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// Varsayılan bulanıklık yerine hafif karartma: arkada çizilen HUD net görünmeli
		graphics.fill(0, 0, width, height, COLOR_DIM);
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
		// HUD her karede yeniden bildirir: kapatılan modülün parçası bir sonraki karede listeden düşer
		HudLayout.collectReported(elements);

		boolean overButton = isOverResetAll(mouseX, mouseY);
		HudLayout.Element hovered = dragging != null ? dragging : overButton ? null : elementAt(mouseX, mouseY);
		for (HudLayout.Element element : elements) {
			if (element != hovered) {
				drawElement(graphics, element, false);
			}
		}
		// Üzerine gelinen parça en son çizilir: üst üste binen parçalarda çerçevesi ve adı üstte kalır.
		// Sürüklenen parçanın modülü o sırada kapanmış olabilir; artık bildirilmiyorsa çizilmez
		if (hovered != null && elements.contains(hovered)) {
			drawElement(graphics, hovered, true);
		}

		int hintY = height - HINT_BOTTOM_MARGIN - font.lineHeight;
		if (elements.isEmpty()) {
			graphics.centeredText(font, Lang.t(EMPTY), width / 2, height / 2, COLOR_TEXT);
		}
		graphics.centeredText(font, Lang.t(HINT), width / 2, hintY, COLOR_TEXT);

		int left = resetAllLeft();
		int top = resetAllTop();
		int right = left + resetAllWidth();
		Ui.round(graphics, left - 1, top - 1, right + 1, top + BUTTON_HEIGHT + 1, COLOR_BORDER);
		Ui.round(graphics, left, top, right, top + BUTTON_HEIGHT, overButton ? COLOR_CARD_HOVER : COLOR_CARD);
		graphics.text(font, Lang.t(RESET_ALL), left + BUTTON_PADDING_X, top + (BUTTON_HEIGHT - font.lineHeight) / 2 + 1,
				overButton ? Theme.accent() : COLOR_TEXT, false);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private void drawElement(GuiGraphicsExtractor graphics, HudLayout.Element element, boolean hovered) {
		int left = element.left() - OUTLINE_GAP;
		int top = element.top() - OUTLINE_GAP;
		int boxWidth = element.width() + OUTLINE_GAP * 2;
		int boxHeight = element.height() + OUTLINE_GAP * 2;
		if (hovered) {
			graphics.fill(left, top, left + boxWidth, top + boxHeight, COLOR_HOVER);
		}
		graphics.outline(left, top, boxWidth, boxHeight, hovered ? Theme.accent() : COLOR_OUTLINE);

		// Ad çerçevenin üstünde durur; yer yoksa (ekranın tepesindeki parça) altına iner. Ekran dışına taşmaz
		int labelWidth = font.width(element.name()) + LABEL_PADDING * 2;
		int labelHeight = font.lineHeight + LABEL_PADDING;
		int labelLeft = Mth.clamp(left, 0, Math.max(0, width - labelWidth));
		int labelTop = top - labelHeight >= 0 ? top - labelHeight : Math.min(top + boxHeight, height - labelHeight);
		graphics.fill(labelLeft, labelTop, labelLeft + labelWidth, labelTop + labelHeight, COLOR_LABEL);
		graphics.text(font, element.name(), labelLeft + LABEL_PADDING, labelTop + LABEL_PADDING, hovered ? COLOR_TEXT : COLOR_TEXT_DIM, false);
	}

	/**
	 * Fare altındaki parça. Üst üste binenlerde en küçüğü seçilir: büyük bir listenin içinde kalan küçük parça
	 * (ör. tek satırlık bir uyarı) başka türlü tutulamaz.
	 */
	private HudLayout.@Nullable Element elementAt(double x, double y) {
		HudLayout.Element best = null;
		for (HudLayout.Element element : elements) {
			if (contains(element, x, y) && (best == null || area(element) < area(best))) {
				best = element;
			}
		}
		return best;
	}

	/** Çerçevesi de parçaya dahil sayılır: tek satırlık ince parçalar daha kolay tutulur. */
	private static boolean contains(HudLayout.Element element, double x, double y) {
		return x >= element.left() - OUTLINE_GAP && x < element.right() + OUTLINE_GAP
				&& y >= element.top() - OUTLINE_GAP && y < element.bottom() + OUTLINE_GAP;
	}

	private static int area(HudLayout.Element element) {
		return element.width() * element.height();
	}

	private int resetAllWidth() {
		return font.width(Lang.t(RESET_ALL)) + BUTTON_PADDING_X * 2;
	}

	private int resetAllLeft() {
		return (width - resetAllWidth()) / 2;
	}

	/** Düğme ipucu satırının hemen üstünde durur: ekranın o şeridinde varsayılan konumlu HUD parçası yoktur. */
	private int resetAllTop() {
		return height - HINT_BOTTOM_MARGIN - font.lineHeight - BUTTON_GAP - BUTTON_HEIGHT;
	}

	private boolean isOverResetAll(double x, double y) {
		int left = resetAllLeft();
		int top = resetAllTop();
		return x >= left && x < left + resetAllWidth() && y >= top && y < top + BUTTON_HEIGHT;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (isOverResetAll(event.x(), event.y())) {
			if (event.button() == BUTTON_PRIMARY) {
				HudLayout.resetAll();
			}
			return true;
		}

		HudLayout.Element element = elementAt(event.x(), event.y());
		if (element == null) {
			return super.mouseClicked(event, doubleClick);
		}
		if (event.button() == BUTTON_PRIMARY) {
			dragging = element;
			grabX = event.x() - element.left();
			grabY = event.y() - element.top();
		} else if (event.button() == BUTTON_SECONDARY) {
			HudLayout.reset(element.id());
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (dragging == null) {
			return super.mouseDragged(event, deltaX, deltaY);
		}
		// Kayma, parçanın varsayılan konumuna göre hesaplanır ve kaydedilmeden önce sınırlanır: ekran dışına
		// sürüklenen fare kaymayı şişirmez, geri çekince parça hemen fareyi izler
		int baseLeft = dragging.baseLeft();
		int baseTop = dragging.baseTop();
		int offsetX = HudLayout.clamp((int) Math.round(event.x() - grabX) - baseLeft, baseLeft, dragging.width(), width);
		int offsetY = HudLayout.clamp((int) Math.round(event.y() - grabY) - baseTop, baseTop, dragging.height(), height);
		HudLayout.setOffset(dragging.id(), offsetX, offsetY);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging != null && event.button() == BUTTON_PRIMARY) {
			dragging = null;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void removed() {
		// Sürükleme boyunca değil, ekran kapanırken bir kez yazılır; Esc dışında bir yolla kapanırsa da kaydedilir
		dragging = null;
		HudLayout.save();
	}

	@Override
	public boolean isPauseScreen() {
		// Tek oyunculuda oyun durmasın: HUD arkada gerçek verisiyle güncellenmeye devam etsin
		return false;
	}
}
