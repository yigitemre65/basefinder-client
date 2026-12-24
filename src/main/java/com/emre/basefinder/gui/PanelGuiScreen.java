package com.emre.basefinder.gui;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.config.ConfigManager;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.modules.ThemeModule;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BlockListSetting;
import com.emre.basefinder.util.DiscordInvite;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.Setting;
import com.emre.basefinder.setting.StringSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Klasik panel arayüzü: her kategori ekranda ayrı, sürüklenebilir ve katlanabilir bir panel; yanlarında Menü (tema,
 * renk, menü tuşu, tercih edilen arayüz) ve Configler (profili yükle, yeni profil) panelleri. Üst ortada bütün
 * panellerde arayan bir arama çubuğu ve ana arayüze dönüş düğmesi durur.
 *
 * Satıra sol tık modülü açar/kapatır, sağ tık ayarlarını panelin içinde açar; üzerine gelince açıklama kutusu çıkar.
 * Panel başlığından sürüklenir, başlıktaki ok paneli katlar; tekerlek fare altındaki paneli kaydırır. Panellerin
 * yeri ve katlanma durumu oyun açık kaldıkça hatırlanır.
 *
 * ClickGuiScreen gibi "immediate mode" çizilir: her karede tıklanabilir alanlar listeye yazılır.
 */
public class PanelGuiScreen extends Screen {
	private static final int PANEL_WIDTH = 116;
	private static final int HEADER_HEIGHT = 16;
	private static final int ROW_HEIGHT = 14;
	private static final int SETTING_ROW_HEIGHT = 13;
	private static final int PANEL_GAP = 8;
	private static final int TOP_BAR = 26;
	private static final int SEARCH_WIDTH = 160;
	private static final int TOOLTIP_WIDTH = 170;
	private static final int SCROLL_STEP = 14;
	private static final int COLOR_PANEL = 0xF227223A;
	private static final int COLOR_HEADER = 0xFF312A47;

	private static final int BUTTON_PRIMARY = InputConstants.MOUSE_BUTTON_LEFT;
	private static final int BUTTON_SECONDARY = InputConstants.MOUSE_BUTTON_RIGHT;

	/** Bir panelin yeri ve hali; ekranlar arası korunur. */
	private static final class PanelState {
		private double x;
		private double y;
		private boolean collapsed;
		private double scroll;

		private PanelState(double x, double y) {
			this.x = x;
			this.y = y;
		}
	}

	@FunctionalInterface
	private interface RegionAction {
		void click(double mouseX, int button);
	}

	private record ClickRegion(int x0, int y0, int x1, int y1, RegionAction action) {
		boolean contains(double x, double y) {
			return x >= x0 && x < x1 && y >= y0 && y < y1;
		}
	}

	private static final Map<String, PanelState> STATES = new LinkedHashMap<>();

	private final ModuleManager modules;
	private final KeyMapping openKey;
	private final ConfigManager config;
	private final List<ClickRegion> regions = new ArrayList<>();
	/** Ayarları panelin içinde açık modüller. */
	private final Set<Module> expanded = new HashSet<>();
	private @Nullable Screen alternate;
	private EditBox searchBox;
	private String query = "";
	private @Nullable PanelState dragging;
	private @Nullable IntSetting draggingSlider;
	private int sliderLeft;
	private int sliderRight;
	private boolean bindingMenu;
	/** Bu karede fare altındaki modül (açıklama kutusu için) ve fare altındaki panel (tekerlek için). */
	private @Nullable Module hovered;
	private @Nullable PanelState hoveredPanel;
	private List<ConfigManager.Profile> profiles = List.of();
	// Panel gövdesi çizilirken tıklama alanlarının kırpılacağı dikey sınırlar
	private int clipTop = Integer.MIN_VALUE;
	private int clipBottom = Integer.MAX_VALUE;

	public PanelGuiScreen(ModuleManager modules, KeyMapping openKey, ConfigManager config) {
		super(Component.literal(Lang.t("BaseFinder Paneller")));
		this.modules = modules;
		this.openKey = openKey;
		this.config = config;
	}

	/** Üst çubuktaki "Ana arayüz" düğmesinin açacağı ekran. */
	public void setAlternate(Screen alternate) {
		this.alternate = alternate;
	}

	@Override
	protected void init() {
		// İlk açılışta paneller soldan sağa dizilir; sonra kullanıcının bıraktığı yerde kalır
		List<String> names = panelNames();
		for (int i = 0; i < names.size(); i++) {
			STATES.computeIfAbsent(names.get(i), ignored -> new PanelState(0, 0));
		}
		profiles = config.listProfiles();
		layoutIfFresh(names);
		bindingMenu = false;

		searchBox = new EditBox(font, 0, 0, SEARCH_WIDTH - 22, 10, Component.literal(Lang.t("Ara")));
		searchBox.setBordered(false);
		searchBox.setMaxLength(32);
		searchBox.setHint(Component.literal(Lang.t("Modül ara...")).withColor(ClickGuiScreen.COLOR_TEXT_FAINT));
		searchBox.setValue(query);
		searchBox.setResponder(text -> query = text);
		addRenderableWidget(searchBox);
		setInitialFocus(searchBox);
	}

	private static List<String> panelNames() {
		List<String> names = new ArrayList<>();
		for (Category category : Category.values()) {
			names.add(category.name());
		}
		names.add("MENU");
		names.add("CONFIGS");
		return names;
	}

	/** Hiç yerleştirilmemiş paneller (hepsi 0,0'da) yan yana dizilir; sığmayanlar alt satıra geçer. */
	private void layoutIfFresh(List<String> names) {
		boolean fresh = true;
		for (String name : names) {
			PanelState state = STATES.get(name);
			fresh &= state.x == 0 && state.y == 0;
		}
		if (!fresh) {
			return;
		}
		// Sığmayan paneller en kısa sütunun altına yerleşir: uzun bir kategori panelinin üstüne binmezler
		int columns = Math.max(1, Math.min(names.size(), (width - PANEL_GAP) / (PANEL_WIDTH + PANEL_GAP)));
		int rowWidth = columns * (PANEL_WIDTH + PANEL_GAP) - PANEL_GAP;
		int startX = Math.max(PANEL_GAP, (width - rowWidth) / 2);
		int[] columnBottoms = new int[columns];
		Arrays.fill(columnBottoms, TOP_BAR + 8);
		for (String name : names) {
			int column = 0;
			for (int c = 1; c < columns; c++) {
				if (columnBottoms[c] < columnBottoms[column]) {
					column = c;
				}
			}
			PanelState state = STATES.get(name);
			state.x = startX + column * (PANEL_WIDTH + PANEL_GAP);
			state.y = columnBottoms[column];
			columnBottoms[column] += estimatedHeight(name) + PANEL_GAP;
		}
	}

	/** İlk yerleşim için panelin yaklaşık yüksekliği (ayarları kapalıyken). */
	private int estimatedHeight(String name) {
		int rows = switch (name) {
			case "MENU" -> 6;
			case "CONFIGS" -> profiles.size() + 1;
			default -> modules.byCategory(Category.valueOf(name)).size();
		};
		return HEADER_HEIGHT + 2 + rows * ROW_HEIGHT + 3;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, Theme.backdrop());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// Bütün menü metni (widget'lar dahil) yumuşak yazı tipiyle çizilir ve ölçülür
		UiFont.begin();
		try {
			extractScreen(graphics, mouseX, mouseY, partialTick);
		} finally {
			UiFont.end();
		}
	}

	private void extractScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		regions.clear();
		hovered = null;
		hoveredPanel = null;

		for (Category category : Category.values()) {
			List<Module> list = filtered(modules.byCategory(category));
			drawPanel(graphics, STATES.get(category.name()), category.label(), Integer.toString(list.size()), mouseX, mouseY,
					(left, top, right) -> drawModules(graphics, list, left, top, right, mouseX, mouseY));
		}
		drawPanel(graphics, STATES.get("MENU"), Lang.t("Menü"), "", mouseX, mouseY, (left, top, right) -> drawMenu(graphics, left, top, right, mouseX, mouseY));
		drawPanel(graphics, STATES.get("CONFIGS"), "Configler", Integer.toString(profiles.size()), mouseX, mouseY,
				(left, top, right) -> drawProfiles(graphics, left, top, right, mouseX, mouseY));

		drawTopBar(graphics, mouseX, mouseY);
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		if (hovered != null && dragging == null && draggingSlider == null) {
			drawTooltip(graphics, hovered, mouseX, mouseY);
		}
	}

	private List<Module> filtered(List<Module> list) {
		if (query.isBlank()) {
			return list;
		}
		String needle = query.trim().toLowerCase(Locale.ROOT);
		return list.stream().filter(module -> module.name().toLowerCase(Locale.ROOT).contains(needle)).toList();
	}

	/** Üst ortada arama çubuğu ve ana arayüze dönüş düğmesi. */
	private void drawTopBar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		String back = Lang.t("Ana arayüz");
		int buttonWidth = font.width(back) + 14;
		int discordWidth = font.width(ClickGuiScreen.DISCORD_LABEL) + 14;
		int total = SEARCH_WIDTH + 6 + buttonWidth + 6 + discordWidth;
		int left = (width - total) / 2;
		int top = 6;
		Ui.bordered(graphics, left, top, left + SEARCH_WIDTH, top + 16, ClickGuiScreen.COLOR_CARD_BORDER, COLOR_PANEL);
		Ui.magnifier(graphics, left + 6, top + 4, ClickGuiScreen.COLOR_TEXT_DIM);
		searchBox.setX(left + 18);
		searchBox.setY(top + 4);
		int buttonLeft = left + SEARCH_WIDTH + 6;
		boolean over = mouseX >= buttonLeft && mouseX < buttonLeft + buttonWidth && mouseY >= top && mouseY < top + 16;
		Ui.bordered(graphics, buttonLeft, top, buttonLeft + buttonWidth, top + 16, Theme.accent(), over ? Ui.blend(Theme.accent(), 0xFFFFFFFF, 0.15F) : Theme.accent());
		graphics.text(font, back, buttonLeft + 7, top + 4, Theme.onAccent(), false);
		addRegion(new ClickRegion(buttonLeft, top, buttonLeft + buttonWidth, top + 16, (x, button) -> {
			if (button == BUTTON_PRIMARY && alternate != null) {
				minecraft.gui.setScreen(alternate);
			}
		}));

		int discordLeft = buttonLeft + buttonWidth + 6;
		boolean overDiscord = mouseX >= discordLeft && mouseX < discordLeft + discordWidth && mouseY >= top && mouseY < top + 16;
		Ui.bordered(graphics, discordLeft, top, discordLeft + discordWidth, top + 16, ClickGuiScreen.COLOR_DISCORD,
				overDiscord ? Ui.blend(ClickGuiScreen.COLOR_DISCORD, 0xFFFFFFFF, 0.15F) : ClickGuiScreen.COLOR_DISCORD);
		graphics.text(font, ClickGuiScreen.DISCORD_LABEL, discordLeft + 7, top + 4, 0xFFFFFFFF, false);
		addRegion(new ClickRegion(discordLeft, top, discordLeft + discordWidth, top + 16, (x, button) -> {
			if (button == BUTTON_PRIMARY) {
				DiscordInvite.open(this);
			}
		}));
	}

	@FunctionalInterface
	private interface BodyPainter {
		/** @return gövdenin alt kenarı */
		int paint(int left, int top, int right);
	}

	/**
	 * Panel: başlık (ad, sayı, katlama oku) ve altında gövde. Gövde ekrandan taşarsa kesilir ve tekerlekle kaydırılır.
	 */
	private void drawPanel(GuiGraphicsExtractor graphics, PanelState state, String title, String count, int mouseX, int mouseY, BodyPainter body) {
		int left = (int) state.x;
		int top = (int) state.y;
		int right = left + PANEL_WIDTH;
		int headerBottom = top + HEADER_HEIGHT;
		int maxBottom = height - 4;

		// Gövdenin yüksekliği önce ölçülür (görünmez alana çizilip atılmaz: gövde kesik çizilir, sonra çerçeve kapanır)
		int bodyBottom = headerBottom;
		if (!state.collapsed) {
			clipTop = headerBottom;
			clipBottom = maxBottom;
			graphics.enableScissor(left, headerBottom, right, maxBottom);
			bodyBottom = body.paint(left, headerBottom - (int) state.scroll, right) + (int) state.scroll;
			graphics.disableScissor();
			clipTop = Integer.MIN_VALUE;
			clipBottom = Integer.MAX_VALUE;
		}
		int visibleBottom = Math.min(bodyBottom + 3, maxBottom);
		double maxScroll = Math.max(0, bodyBottom + 3 - maxBottom);
		state.scroll = Mth.clamp(state.scroll, 0, maxScroll);

		// Çerçeve gövdenin arkasında kalmasın diye kenarlar en son, ince çizgi olarak çizilir
		graphics.fill(left, top, left + 1, visibleBottom, ClickGuiScreen.COLOR_BORDER);
		graphics.fill(right - 1, top, right, visibleBottom, ClickGuiScreen.COLOR_BORDER);
		graphics.fill(left, visibleBottom - 1, right, visibleBottom, ClickGuiScreen.COLOR_BORDER);
		Ui.round(graphics, left, top, right, headerBottom, ClickGuiScreen.COLOR_BORDER);
		Ui.round(graphics, left + 1, top + 1, right - 1, headerBottom, COLOR_HEADER);
		graphics.fillGradient(left + 1, headerBottom - 1, right - 1, headerBottom, Theme.accent(), Theme.accent2());
		graphics.text(font, Component.literal(title).withStyle(ChatFormatting.BOLD), left + 6, top + 4, ClickGuiScreen.COLOR_TEXT, false);
		if (!count.isEmpty()) {
			Ui.small(graphics, font, count, right - 20 - Ui.smallWidth(font, count), top + 6, ClickGuiScreen.COLOR_TEXT_FAINT);
		}
		Ui.chevron(graphics, right - 12, top + 6, !state.collapsed, ClickGuiScreen.COLOR_TEXT_DIM);

		if (mouseX >= left && mouseX < right && mouseY >= top && mouseY < visibleBottom) {
			hoveredPanel = state;
		}
		// Başlık: sürükleme; ok: katlama. Ok başlıktan sonra eklenir ki tıklama ona gitsin
		addRegion(new ClickRegion(left, top, right, headerBottom, (x, button) -> {
			if (button == BUTTON_PRIMARY) {
				dragging = state;
			} else if (button == BUTTON_SECONDARY) {
				state.collapsed = !state.collapsed;
			}
		}));
		addRegion(new ClickRegion(right - 16, top, right, headerBottom, (x, button) -> state.collapsed = !state.collapsed));
	}

	private int drawModules(GuiGraphicsExtractor graphics, List<Module> list, int left, int top, int right, int mouseX, int mouseY) {
		int y = top;
		graphics.fill(left + 1, y, right - 1, y + 2, COLOR_PANEL);
		y += 2;
		for (Module module : list) {
			int bottom = y + ROW_HEIGHT;
			graphics.fill(left + 1, y, right - 1, bottom, COLOR_PANEL);
			boolean over = inside(mouseX, mouseY, left, y, right, bottom);
			if (module.isEnabled()) {
				graphics.fill(left + 1, y, right - 1, bottom, Theme.accent() & 0x00FFFFFF | 0x22000000);
				graphics.fill(left + 1, y + 2, left + 3, bottom - 2, Theme.accent());
			} else if (over) {
				graphics.fill(left + 1, y, right - 1, bottom, ClickGuiScreen.COLOR_HOVER);
			}
			graphics.text(font, module.name(), left + 7, y + 3, module.isEnabled() ? ClickGuiScreen.COLOR_TEXT : ClickGuiScreen.COLOR_TEXT_DIM, false);
			if (!module.settings().isEmpty()) {
				Ui.chevron(graphics, right - 10, y + 5, expanded.contains(module), ClickGuiScreen.COLOR_TEXT_FAINT);
			}
			if (over) {
				hovered = module;
			}
			addRegion(new ClickRegion(left, Math.max(y, top), right, bottom, (x, button) -> {
				if (button == BUTTON_PRIMARY) {
					modules.toggle(module);
				} else if (button == BUTTON_SECONDARY && !expanded.remove(module)) {
					expanded.add(module);
				}
			}));
			y = bottom;
			if (expanded.contains(module)) {
				for (Setting<?> setting : module.settings()) {
					y = drawSettingRow(graphics, setting, left, y, right, mouseX, mouseY);
				}
			}
		}
		if (list.isEmpty()) {
			graphics.fill(left + 1, y, right - 1, y + ROW_HEIGHT, COLOR_PANEL);
			Ui.small(graphics, font, Lang.t("Sonuç yok"), left + 7, y + 4, ClickGuiScreen.COLOR_TEXT_FAINT);
			y += ROW_HEIGHT;
		}
		return y;
	}

	/** Panelin içinde küçük ayar satırı: ad solda, değer ya da kontrol sağda. @return satırın alt kenarı */
	private int drawSettingRow(GuiGraphicsExtractor graphics, Setting<?> setting, int left, int top, int right, int mouseX, int mouseY) {
		int bottom = top + SETTING_ROW_HEIGHT;
		graphics.fill(left + 1, top, right - 1, bottom, 0xF21E192F);
		graphics.fill(left + 4, top + 2, left + 5, bottom - 2, Theme.guide());
		Ui.small(graphics, font, fitSmall(setting.name(), PANEL_WIDTH - 52), left + 8, top + 4, ClickGuiScreen.COLOR_TEXT_DIM);
		int controlRight = right - 6;
		Runnable save = config::save;
		switch (setting) {
			case BooleanSetting toggle -> {
				int dotLeft = controlRight - 8;
				Ui.round(graphics, dotLeft, top + 3, dotLeft + 8, top + 10, toggle.get() ? Theme.accent() : ClickGuiScreen.COLOR_TRACK);
				addRegion(new ClickRegion(left, top, right, bottom, (x, button) -> {
					if (button == BUTTON_PRIMARY) {
						toggle.toggle();
						save.run();
					}
				}));
			}
			case IntSetting slider -> {
				String value = slider.display();
				Ui.small(graphics, font, value, controlRight - Ui.smallWidth(font, value), top + 4, ClickGuiScreen.COLOR_TEXT);
				int trackLeft = left + 8;
				int trackRight = right - 8;
				int knob = trackLeft + (int) Math.round(slider.fraction() * (trackRight - trackLeft));
				graphics.fill(trackLeft, bottom - 2, trackRight, bottom - 1, ClickGuiScreen.COLOR_TRACK);
				graphics.fill(trackLeft, bottom - 2, knob, bottom - 1, Theme.accent());
				addRegion(new ClickRegion(left, top, right, bottom, (x, button) -> {
					if (button == BUTTON_PRIMARY) {
						draggingSlider = slider;
						sliderLeft = trackLeft;
						sliderRight = trackRight;
						slider.setFraction((x - trackLeft) / (trackRight - trackLeft));
					}
				}));
			}
			case ColorSetting color -> {
				Ui.round(graphics, controlRight - 12, top + 3, controlRight, top + 10, color.get());
				addRegion(cycleRegion(left, top, right, bottom, forward -> color.cycle(forward), save));
			}
			case ChoiceSetting choice -> {
				String value = choice.display();
				Ui.small(graphics, font, value, controlRight - Ui.smallWidth(font, value), top + 4, Theme.accent());
				addRegion(cycleRegion(left, top, right, bottom, forward -> choice.cycle(forward), save));
			}
			case BlockListSetting list -> {
				Ui.chevron(graphics, controlRight - 4, top + 4, false, Theme.accent());
				addRegion(new ClickRegion(left, top, right, bottom, (x, button) -> minecraft.gui.setScreen(new BlockPickerScreen(this, list, save))));
			}
			case StringSetting text -> {
				Ui.chevron(graphics, controlRight - 4, top + 4, false, Theme.accent());
				addRegion(new ClickRegion(left, top, right, bottom, (x, button) -> minecraft.gui.setScreen(new TextInputScreen(this, text, save))));
			}
			default -> {
			}
		}
		return bottom;
	}

	@FunctionalInterface
	private interface Cycler {
		void cycle(boolean forward);
	}

	private static ClickRegion cycleRegion(int left, int top, int right, int bottom, Cycler cycler, Runnable save) {
		return new ClickRegion(left, top, right, bottom, (x, button) -> {
			if (button == BUTTON_PRIMARY || button == BUTTON_SECONDARY) {
				cycler.cycle(button == BUTTON_PRIMARY);
				save.run();
			}
		});
	}

	/** Menü paneli: hazır tema, menü tuşu, açılışta hangi arayüzün geleceği. */
	private int drawMenu(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		ThemeModule theme = null;
		for (Module module : modules.all()) {
			if (module instanceof ThemeModule found) {
				theme = found;
			}
		}
		int y = top;
		graphics.fill(left + 1, y, right - 1, y + 2, COLOR_PANEL);
		y += 2;
		if (theme != null) {
			ThemeModule current = theme;
			String presetName = Lang.t(ThemePresets.optionNames()[current.presetIndex()]);
			y = menuRow(graphics, Lang.t("Tema"), presetName, left, y, right, mouseX, mouseY, (x, button) -> {
				int count = ThemePresets.COUNT;
				current.selectPreset(Math.floorMod(current.presetIndex() + (button == BUTTON_SECONDARY ? -1 : 1), count));
				config.save();
			});
			for (Setting<?> setting : current.settings()) {
				if (setting.id().equals("accent") || setting.id().equals("accent2") || setting.id().equals("preferpanels")
						|| setting.id().equals("language")) {
					y = drawSettingRow(graphics, setting, left, y, right, mouseX, mouseY);
				}
			}
		}
		String key = bindingMenu ? Lang.t("tuşa bas...") : openKey.getTranslatedKeyMessage().getString();
		y = menuRow(graphics, Lang.t("Menü tuşu"), key, left, y, right, mouseX, mouseY, (x, button) -> bindingMenu = true);
		return y;
	}

	private int menuRow(GuiGraphicsExtractor graphics, String name, String value, int left, int top, int right, int mouseX, int mouseY, RegionAction action) {
		int bottom = top + ROW_HEIGHT;
		graphics.fill(left + 1, top, right - 1, bottom, COLOR_PANEL);
		if (inside(mouseX, mouseY, left, top, right, bottom)) {
			graphics.fill(left + 1, top, right - 1, bottom, ClickGuiScreen.COLOR_HOVER);
		}
		Ui.small(graphics, font, name, left + 7, top + 4, ClickGuiScreen.COLOR_TEXT_DIM);
		String shown = fitSmall(value, PANEL_WIDTH - 20 - Ui.smallWidth(font, name));
		Ui.small(graphics, font, shown, right - 6 - Ui.smallWidth(font, shown), top + 4, Theme.accent());
		addRegion(new ClickRegion(left, top, right, bottom, action));
		return bottom;
	}

	/** Configler paneli: kayıtlı profiller (tıkla yükle) ve en altta "+ Kaydet". */
	private int drawProfiles(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		int y = top;
		graphics.fill(left + 1, y, right - 1, y + 2, COLOR_PANEL);
		y += 2;
		for (ConfigManager.Profile profile : profiles) {
			y = menuRow(graphics, profile.name(), Lang.t("Yükle"), left, y, right, mouseX, mouseY, (x, button) -> {
				if (button == BUTTON_PRIMARY && config.applyProfile(profile)) {
					Toasts.show("Config", profile.name() + Lang.t(" yüklendi"), Theme.accent());
				}
			});
		}
		y = menuRow(graphics, Lang.t("+ Şu anki ayarları kaydet"), "", left, y, right, mouseX, mouseY, (x, button) -> {
			StringSetting name = new StringSetting("name", "Profil adı", "", 32);
			minecraft.gui.setScreen(new TextInputScreen(this, name, () -> {
				if (config.saveProfile(name.get())) {
					Toasts.show("Config", name.get().trim() + Lang.t(" kaydedildi"), Theme.accent());
				}
				profiles = config.listProfiles();
			}));
		});
		return y;
	}

	/** Fare altındaki modülün açıklama kutusu: ad, açıklama ve kullanım ipucu. */
	private void drawTooltip(GuiGraphicsExtractor graphics, Module module, int mouseX, int mouseY) {
		List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(module.description()), Math.round((TOOLTIP_WIDTH - 12) / 0.75F));
		int height = 14 + lines.size() * 8 + 12;
		int left = Math.min(mouseX + 10, width - TOOLTIP_WIDTH - 4);
		int top = Math.min(mouseY + 6, this.height - height - 4);
		Ui.bordered(graphics, left, top, left + TOOLTIP_WIDTH, top + height, ClickGuiScreen.COLOR_BORDER, 0xF0252037);
		graphics.text(font, Component.literal(module.name()).withStyle(ChatFormatting.BOLD), left + 6, top + 4, ClickGuiScreen.COLOR_TEXT, false);
		graphics.pose().pushMatrix();
		graphics.pose().translate(left + 6, top + 15);
		graphics.pose().scale(0.75F, 0.75F);
		for (int i = 0; i < lines.size(); i++) {
			graphics.text(font, lines.get(i), 0, i * 11, ClickGuiScreen.COLOR_TEXT_DIM, false);
		}
		graphics.pose().popMatrix();
		Ui.small(graphics, font, Lang.t("Sol tık: aç/kapat  |  Sağ tık: ayarlar"), left + 6, top + height - 9, ClickGuiScreen.COLOR_TEXT_FAINT);
	}

	/** Tıklama alanını ekler; panel gövdesi çizilirken gövdenin görünen kısmına kırpılır (kaydırılıp gizlenen satır tıklanmasın). */
	private void addRegion(ClickRegion region) {
		int top = Math.max(region.y0(), clipTop);
		int bottom = Math.min(region.y1(), clipBottom);
		if (top < bottom) {
			regions.add(new ClickRegion(region.x0(), top, region.x1(), bottom, region.action()));
		}
	}

	private static boolean inside(int mouseX, int mouseY, int left, int top, int right, int bottom) {
		return mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
	}

	private String fitSmall(String text, int maxWidth) {
		if (Ui.smallWidth(font, text) <= maxWidth) {
			return text;
		}
		String cut = text;
		while (!cut.isEmpty() && Ui.smallWidth(font, cut + "...") > maxWidth) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut + "...";
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		bindingMenu = false;
		if (searchBox.isMouseOver(event.x(), event.y())) {
			return super.mouseClicked(event, doubleClick);
		}
		for (int i = regions.size() - 1; i >= 0; i--) {
			ClickRegion region = regions.get(i);
			if (region.contains(event.x(), event.y())) {
				region.action().click(event.x(), event.button());
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (draggingSlider != null) {
			draggingSlider.setFraction((event.x() - sliderLeft) / (sliderRight - sliderLeft));
			return true;
		}
		if (dragging != null) {
			dragging.x = Mth.clamp(dragging.x + deltaX, 0, width - PANEL_WIDTH);
			dragging.y = Mth.clamp(dragging.y + deltaY, 0, height - HEADER_HEIGHT);
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (draggingSlider != null) {
			config.save();
		}
		draggingSlider = null;
		dragging = null;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (hoveredPanel != null) {
			hoveredPanel.scroll -= scrollY * SCROLL_STEP;
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (bindingMenu) {
			if (!event.isEscape()) {
				openKey.setKey(InputConstants.getKey(event));
				KeyMapping.resetMapping();
				minecraft.options.save();
			}
			bindingMenu = false;
			return true;
		}
		if (openKey.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
