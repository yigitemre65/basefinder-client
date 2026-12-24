package com.emre.basefinder.gui;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.setting.BlockListSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_BORDER;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_CARD;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_CARD_HOVER;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT_DIM;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TRACK;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_WINDOW;

/**
 * Bir BlockListSetting'i görsel olarak düzenleyen ekran: oyundaki tüm bloklar ikonlarıyla bir ızgarada listelenir,
 * tıklanan blok listeye eklenir / listeden çıkar. Üstteki kutuyla isme ya da id'ye göre aranır.
 * ClickGUI'den açılır ve kapanınca ona geri döner.
 */
public class BlockPickerScreen extends Screen {
	private static final int MAX_WINDOW_WIDTH = 380;
	private static final int MAX_WINDOW_HEIGHT = 280;
	private static final int SCREEN_MARGIN = 10;
	private static final int HEADER_HEIGHT = 24;
	private static final int TAB_ROW_HEIGHT = 20;
	private static final int FOOTER_HEIGHT = 16;
	private static final int PADDING = 8;
	private static final int SEARCH_WIDTH = 120;
	private static final int SEARCH_HEIGHT = 12;
	private static final int ICON_SIZE = 16;
	private static final int CELL_SIZE = 22;
	private static final int CELL_INSET = (CELL_SIZE - ICON_SIZE) / 2;
	private static final int SCROLL_STEP = CELL_SIZE;
	/** Seçili hücrenin dolgusu: tema vurgu renginin saydam hali. */
	private static final int CELL_SELECTED_ALPHA = 0x50000000;

	/** Tüm bloklar bir kez listelenir: ikon ItemStack'i ve aranacak metin her karede yeniden üretilmesin. */
	private static @Nullable List<Entry> allEntries;

	private final Screen parent;
	private final BlockListSetting setting;
	private final Runnable onChanged;

	private EditBox searchBox;
	private String query = "";
	private boolean selectedOnly;
	private List<Entry> shown = List.of();
	private double scroll;
	private double maxScroll;

	// Bu karedeki yerleşim: tıklamalar aynı sayılarla hücreye çevrilir
	private int windowLeft;
	private int windowTop;
	private int windowWidth;
	private int windowHeight;
	private int gridLeft;
	private int gridTop;
	private int gridBottom;
	private int columns = 1;
	private final List<Button> buttons = new ArrayList<>();

	/** @param searchText küçük harfli "görünen ad + id"; arama bunun içinde yapılır */
	private record Entry(Block block, ItemStack icon, String name, String id, String searchText) {
	}

	private record Button(int x0, int y0, int x1, int y1, Runnable action) {
		boolean contains(double x, double y) {
			return x >= x0 && x < x1 && y >= y0 && y < y1;
		}
	}

	/** @param onChanged liste her değiştiğinde çağrılır (config'i kaydetmek için) */
	public BlockPickerScreen(Screen parent, BlockListSetting setting, Runnable onChanged) {
		super(Component.literal(Lang.t("Blok seç")));
		this.parent = parent;
		this.setting = setting;
		this.onChanged = onChanged;
	}

	public int gridLeft() {
		return gridLeft;
	}

	public int gridTop() {
		return gridTop;
	}

	private static List<Entry> allEntries() {
		if (allEntries == null) {
			List<Entry> entries = new ArrayList<>();
			for (Block block : BuiltInRegistries.BLOCK) {
				if (block.defaultBlockState().isAir()) {
					continue;
				}
				String name = block.getName().getString();
				String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
				entries.add(new Entry(block, new ItemStack(block), name, id, (name + " " + id).toLowerCase(Locale.ROOT)));
			}
			allEntries = List.copyOf(entries);
		}
		return allEntries;
	}

	@Override
	protected void init() {
		windowWidth = Math.min(MAX_WINDOW_WIDTH, width - SCREEN_MARGIN * 2);
		windowHeight = Math.min(MAX_WINDOW_HEIGHT, height - SCREEN_MARGIN * 2);
		windowLeft = (width - windowWidth) / 2;
		windowTop = (height - windowHeight) / 2;

		searchBox = new EditBox(font, 0, 0, SEARCH_WIDTH - 8, SEARCH_HEIGHT, Component.literal(Lang.t("Ara")));
		searchBox.setBordered(false);
		searchBox.setMaxLength(32);
		searchBox.setHint(Component.literal(Lang.t("Blok ara...")));
		searchBox.setValue(query);
		searchBox.setResponder(text -> {
			query = text;
			refilter();
		});
		addRenderableWidget(searchBox);
		setInitialFocus(searchBox);
		refilter();
	}

	/**
	 * Gösterilecek blokları yeniden hesaplar. Tıklamayla seçim değişince çağrılmaz: "Seçili" sekmesinde
	 * yanlışlıkla çıkarılan blok kaybolmasın, tekrar tıklanıp geri alınabilsin.
	 */
	private void refilter() {
		String needle = query.trim().toLowerCase(Locale.ROOT);
		shown = allEntries().stream()
				.filter(entry -> !selectedOnly || setting.contains(entry.block()))
				.filter(entry -> needle.isEmpty() || entry.searchText().contains(needle))
				.toList();
		scroll = 0;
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
		buttons.clear();
		int left = windowLeft;
		int top = windowTop;
		int right = left + windowWidth;
		int bottom = top + windowHeight;
		int footerTop = bottom - FOOTER_HEIGHT;

		Ui.shadow(graphics, left, top, right, bottom);
		Ui.panel(graphics, left - 1, top - 1, right + 1, bottom + 1, COLOR_BORDER);
		Ui.panel(graphics, left, top, right, bottom, COLOR_WINDOW);

		drawHeader(graphics, left, top, right);
		drawTabs(graphics, left + PADDING, top + HEADER_HEIGHT + 4, right - PADDING, mouseX, mouseY);
		Entry hovered = drawGrid(graphics, left + PADDING, top + HEADER_HEIGHT + TAB_ROW_HEIGHT + 4, right - PADDING, footerTop - PADDING,
				mouseX, mouseY);
		drawFooter(graphics, left, footerTop, right, bottom, hovered);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private void drawHeader(GuiGraphicsExtractor graphics, int left, int top, int right) {
		int bottom = top + HEADER_HEIGHT;
		graphics.fill(left, bottom - 1, right, bottom, ClickGuiScreen.COLOR_HAIRLINE);
		graphics.text(font, "< " + setting.name().toUpperCase(Locale.ROOT), left + PADDING, top + 8, Theme.accent());
		buttons.add(new Button(left, top, left + PADDING * 2 + font.width("< " + setting.name()), bottom, this::onClose));

		int searchLeft = right - PADDING - SEARCH_WIDTH;
		int searchTop = top + (HEADER_HEIGHT - SEARCH_HEIGHT) / 2 - 1;
		graphics.fill(searchLeft, searchTop - 2, right - PADDING, searchTop + SEARCH_HEIGHT, COLOR_CARD);
		searchBox.setX(searchLeft + 4);
		searchBox.setY(searchTop);
	}

	private void drawTabs(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		int x = drawChip(graphics, Lang.t("Tümü"), left, top, !selectedOnly, COLOR_TEXT, mouseX, mouseY, () -> setSelectedOnly(false));
		drawChip(graphics, Lang.t("Seçili (") + setting.get().size() + ")", x + 4, top, selectedOnly, COLOR_TEXT, mouseX, mouseY,
				() -> setSelectedOnly(true));

		String clear = Lang.t("Hepsini kaldır");
		drawChip(graphics, clear, right - font.width(clear) - 12, top, false, COLOR_TEXT_DIM, mouseX, mouseY, () -> {
			setting.clear();
			onChanged.run();
			refilter();
		});
	}

	/** @return çipin sağ kenarı */
	private int drawChip(GuiGraphicsExtractor graphics, String label, int left, int top, boolean active, int textColor,
			int mouseX, int mouseY, Runnable action) {
		int right = left + font.width(label) + 12;
		int bottom = top + TAB_ROW_HEIGHT - 6;
		boolean hovered = mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
		graphics.fill(left, top, right, bottom, active ? Theme.selected() : hovered ? COLOR_CARD_HOVER : COLOR_CARD);
		if (active) {
			graphics.fill(left, bottom - 1, right, bottom, Theme.accent());
		}
		graphics.text(font, label, left + 6, top + 3, active ? COLOR_TEXT : textColor);
		buttons.add(new Button(left, top, right, bottom, action));
		return right;
	}

	private void setSelectedOnly(boolean selectedOnly) {
		this.selectedOnly = selectedOnly;
		refilter();
	}

	/** @return farenin üzerindeki blok; yoksa null */
	private @Nullable Entry drawGrid(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int mouseX, int mouseY) {
		columns = Math.max(1, (right - left) / CELL_SIZE);
		// Izgarayı ortala: sağda yarım hücrelik boşluk kalmasın
		gridLeft = left + (right - left - columns * CELL_SIZE) / 2;
		gridTop = top;
		gridBottom = bottom;

		int rows = (shown.size() + columns - 1) / columns;
		maxScroll = Math.max(0, rows * CELL_SIZE - (bottom - top));
		scroll = Mth.clamp(scroll, 0, maxScroll);

		if (shown.isEmpty()) {
			graphics.text(font, selectedOnly && query.isBlank() ? Lang.t("Henüz blok seçilmedi") : Lang.t("Sonuç yok"), left + 4, top + 4, COLOR_TEXT_DIM);
			return null;
		}

		Entry hovered = null;
		boolean mouseInGrid = mouseY >= top && mouseY < bottom;
		graphics.enableScissor(left, top, right, bottom);
		// Sadece görünen satırlar çizilir: 1000+ blok için her karede ikon hazırlamak pahalı
		int firstRow = (int) scroll / CELL_SIZE;
		int lastRow = Math.min(rows - 1, ((int) scroll + bottom - top) / CELL_SIZE);
		for (int row = firstRow; row <= lastRow; row++) {
			int y = top + row * CELL_SIZE - (int) scroll;
			for (int column = 0; column < columns; column++) {
				int index = row * columns + column;
				if (index >= shown.size()) {
					break;
				}
				Entry entry = shown.get(index);
				int x = gridLeft + column * CELL_SIZE;
				boolean cellHovered = mouseInGrid && mouseX >= x && mouseX < x + CELL_SIZE && mouseY >= y && mouseY < y + CELL_SIZE;
				if (cellHovered) {
					hovered = entry;
				}
				drawCell(graphics, entry, x, y, cellHovered);
			}
		}
		graphics.disableScissor();

		if (maxScroll > 0) {
			int trackHeight = bottom - top;
			int thumbHeight = Math.max(12, trackHeight * trackHeight / (rows * CELL_SIZE));
			int thumbTop = top + (int) ((trackHeight - thumbHeight) * (scroll / maxScroll));
			graphics.fill(right + 3, thumbTop, right + 5, thumbTop + thumbHeight, COLOR_TRACK);
		}
		return hovered;
	}

	private void drawCell(GuiGraphicsExtractor graphics, Entry entry, int x, int y, boolean hovered) {
		boolean selected = setting.contains(entry.block());
		int inner = CELL_SIZE - 1;
		graphics.fill(x, y, x + inner, y + inner, selected ? Theme.accent() & 0x00FFFFFF | CELL_SELECTED_ALPHA : hovered ? COLOR_CARD_HOVER : COLOR_CARD);
		if (selected) {
			graphics.outline(x, y, inner, inner, Theme.accent());
		} else if (hovered) {
			graphics.outline(x, y, inner, inner, COLOR_TRACK);
		}

		if (entry.icon().isEmpty()) {
			// Eşyası olmayan bloklar (su, ateş, portal...): ikon yerine adının baş harfleri
			String initials = entry.name().substring(0, Math.min(2, entry.name().length()));
			graphics.centeredText(font, initials, x + inner / 2, y + (inner - font.lineHeight) / 2 + 1, COLOR_TEXT_DIM);
		} else {
			graphics.fakeItem(entry.icon(), x + CELL_INSET, y + CELL_INSET);
		}
	}

	private void drawFooter(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, @Nullable Entry hovered) {
		graphics.fill(left, top, right, top + 1, ClickGuiScreen.COLOR_HAIRLINE);
		if (hovered == null) {
			graphics.text(font, Lang.t("Sol tık: ekle / çıkar  |  Esc: geri"), left + PADDING, top + 4, COLOR_TEXT_DIM);
			String count = Lang.count(shown.size(), " blok");
			graphics.text(font, count, right - PADDING - font.width(count), top + 4, COLOR_TEXT_DIM);
			return;
		}
		graphics.text(font, hovered.name(), left + PADDING, top + 4, setting.contains(hovered.block()) ? Theme.accent() : COLOR_TEXT);
		graphics.text(font, hovered.id(), right - PADDING - font.width(hovered.id()), top + 4, COLOR_TEXT_DIM);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (searchBox.isMouseOver(event.x(), event.y())) {
			return super.mouseClicked(event, doubleClick);
		}
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}

		for (Button button : buttons) {
			if (button.contains(event.x(), event.y())) {
				button.action().run();
				return true;
			}
		}

		Entry entry = entryAt(event.x(), event.y());
		if (entry != null) {
			if (!setting.remove(entry.block())) {
				setting.add(entry.block());
			}
			onChanged.run();
			return true;
		}
		return false;
	}

	private @Nullable Entry entryAt(double mouseX, double mouseY) {
		if (mouseY < gridTop || mouseY >= gridBottom || mouseX < gridLeft) {
			return null;
		}
		int column = (int) (mouseX - gridLeft) / CELL_SIZE;
		int row = (int) (mouseY - gridTop + (int) scroll) / CELL_SIZE;
		int index = row * columns + column;
		return column < columns && index < shown.size() ? shown.get(index) : null;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scroll = Mth.clamp(scroll - scrollY * SCROLL_STEP, 0, maxScroll);
		return true;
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
