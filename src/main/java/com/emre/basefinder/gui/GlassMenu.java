package com.emre.basefinder.gui;

import com.emre.basefinder.gui.ClickGuiScreen.View;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.i18n.ModuleInfo;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.module.ModuleManager;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

import static com.emre.basefinder.gui.GlassMotion.*;

/** ClickGuiScreen'in modül tarayıcısı. Ayar kontrolleri ve kayıt yolu klasik ekranla ortaktır. */
public final class GlassMenu {
	private static final int TEXT = 0xFFFAF7FF, DIM = 0xFFCCC6DD, LINE = 0x29F6ECFF;
	private static final int GAP = 7, HEADER = 32;
	private final ClickGuiScreen host;
	private final ModuleManager modules;
	private final Slide tabX = new Slide(), tabWidth = new Slide(), tileX = new Slide(), tileY = new Slide();
	private final Slide tabLine = new Slide(), cells = new Slide();
	private final Scroll grid = new Scroll(), details = new Scroll(), pageScroll = new Scroll();
	private static final View[] PAGES = {View.THEMES, View.CONFIGS, View.KEYBINDS, View.SETTINGS};
	private static final String[] PAGE_ICONS = {"theme_page", "configs", "keyboard", "gear"};
	private boolean tabIcons;
	/** Sol panelin o anki görünürlüğü; arama kutusu da onunla belirir. */
	float gridFade = 1;
	private static final String[] PAGE_NAMES = {"Temalar", "Configler", "Tuşlar", "Ayarlar"};
	View section;
	int[] tabLefts = new int[4], tabWidths = new int[4];
	/** Kart satırının yüksekliği; alçak pencerede ikon adın yanına geçer. */
	private int cardRow = 58;
	private final Slide navWidth = new Slide();
	private long sectionAt;
	private Category category = Category.FINDER;
	private List<Module> visible = List.of();
	private Module current, beforeSearch;
	private boolean favorites, onlyEnabled, how, compact, focused, full, first = true, intro;
	private int columns = 1, split, gridHeight, gridWidth, mouseX, mouseY;
	private long opened, cardsAt, selectedAt, pulseAt, favoriteAt, pageAt, frame;
	private int direction = 1;
	private String lastQuery = "";
	private double priorScroll;
	private Font font;
	private EditBox search;
	private boolean englishHint;
	int settingsLeft, settingsRight;
	/** Son çizimdeki konumlar: testler aynı öğelere tıklar. */
	int gridLeft, gridTop, headerRight, headerTop, discordLeft, discordTop;
	boolean active = true;

	GlassMenu(ClickGuiScreen screen, ModuleManager manager) {
		host = screen;
		modules = manager;
	}

	private static final class Scroll {
		double y, target, limit;
		void reset() { y = target = 0; }
		void update(double factor) {
			target = Math.clamp(target, 0, limit);
			y += (target - y) * factor;
			if (Math.abs(target - y) < .25) y = target;
		}
		void bar(GuiGraphicsExtractor g, int right, int top, int height, int total) {
			limit = Math.max(0, total - height);
			if (limit == 0 || height < 10) return;
			int length = Math.max(8, height * height / total);
			int pos = top + (int) ((height - length) * Math.min(y, limit) / limit);
			Smooth.round(g, right - 4, pos, right - 2, pos + length, 1, 0x55F3E9FF);
		}
	}

	void open(EditBox box) {
		search = box;
		englishHint = Lang.isEnglish();
		intro = first && Theme.animations();
		first = false;
		opened = now();
		cardsAt = opened + (intro ? 790 : 0);
		frame = 0;
		resetTabs();
		tileX.reset();
		tileY.reset();
	}

	private void resetTabs() {
		tabX.reset();
		navWidth.reset();
	}

	private static Component bold(String text) {
		return UiFont.bold(text);
	}

	/** Yazıyı, tarayıcının yaptığı gibi satırın ortasına göre yerleştirir ve ekran pikseline oturtur. @param em yazı boyu */
	private void put(GuiGraphicsExtractor g, Component text, float x, float middle, float em, int color) {
		float s = Smooth.scale(), k = UiFont.glass() ? 1 : em / 9;
		g.pose().pushMatrix();
		g.pose().translate(Math.round(x * s) / s, Math.round((middle + (UiFont.glass() ? .414f * em - 7 : -4 * k)) * s) / s);
		g.pose().scale(k, k);
		g.text(font, text, 0, 0, color, false);
		g.pose().popMatrix();
	}

	private int width(Component text, float em) {
		return UiFont.glass() ? font.width(text) : Math.round(font.width(text) * em / 9);
	}

	/** Harf aralığı daraltılmış başlık yazısı. */
	private void tight(GuiGraphicsExtractor g, java.util.function.Function<String, Component> kind, String text, float x, float middle, float em, float gap, int color) {
		for (int i = 0; i < text.length(); i++) {
			put(g, kind.apply(text.substring(i, i + 1)), x, middle, em, color);
			x += width(kind.apply(text.substring(i, i + 1)), em) - gap;
		}
	}

	private String cut(String text, int max) {
		while (text.length() > 1 && width(bold(text), 7) > max) text = text.substring(0, text.length() - 1);
		return text;
	}

	boolean skip() {
		if (!intro || !Theme.animations() || now() - opened >= 1165) return false;
		intro = false;
		cardsAt = opened = now() - 1500;
		return true;
	}

	private static String tr(String turkish, String english) {
		return Lang.isEnglish() ? english : turkish;
	}

	private void select(Module module, boolean open) {
		if (current != module) {
			direction = module == null || current == null || visible.indexOf(module) >= visible.indexOf(current) ? 1 : -1;
			current = module;
			favoriteAt = 0;
			selectedAt = now();
			details.reset();
		}
		if (open && module != null) {
			focused = true;
			full = false;
			search.setFocused(false);
		}
	}

	private void filter(Category next, boolean favorite, boolean enabled) {
		category = next;
		favorites = favorite;
		onlyEnabled = enabled;
		focused = full = false;
		search.setValue("");
		lastQuery = "";
		beforeSearch = null;
		current = null;
		grid.reset();
		details.reset();
		tileX.reset();
		tileY.reset();
		cardsAt = now();
	}

	private void refresh() {
		String query = search.getValue().trim();
		if (!query.equals(lastQuery)) {
			if (lastQuery.isEmpty()) {
				beforeSearch = current;
				priorScroll = grid.y;
			}
			grid.reset();
			if (query.isEmpty()) {
				if (current != beforeSearch) details.reset();
				current = beforeSearch;
				grid.y = grid.target = priorScroll;
			}
			lastQuery = query;
			focused = false;
			tileX.reset();
			tileY.reset();
		}
		visible = query.isEmpty() && !favorites && !onlyEnabled
				? modules.byCategory(category).stream().sorted(java.util.Comparator.comparingInt(GlassMenu::order)).toList()
				: modules.all().stream().filter(m -> !favorites || m.isFavorite())
				.filter(m -> !onlyEnabled || m.isEnabled())
				.filter(m -> query.isEmpty() || ClickGuiScreen.searchMatches(m, query)).toList();
		if (current == null || !visible.contains(current)) select(visible.isEmpty() ? null : visible.getFirst(), false);
		if (current == null) focused = false;
	}

	private boolean over(int l, int t, int r, int b) {
		return l <= mouseX && mouseX < r && t <= mouseY && mouseY < b;
	}

	private void hit(int l, int t, int r, int b, Runnable action) {
		host.glassHit(l, t, r, b, action);
	}

	/** Taslaktan alınmış modül sırası; listede olmayanlar kendi sırasıyla sona kalır. */
	private static final List<String> ORDER = List.of("basefinder", "blockesp", "autortp", "entityesp", "storageesp", "baseesp", "basemap", "bastion",
			"debrisfinder", "f3radar", "itemesp", "naturalchunks", "playeralert", "signals", "specialchunks", "tunnelesp", "lightfinder", "oresim",
			"playerchunks", "suspiciousesp");

	private static int order(Module module) {
		int index = ORDER.indexOf(module.id());
		return index < 0 ? ORDER.size() : index;
	}

	/** Taslağın ekran görüntüsünden örneklenen panel renkleri. */
	private static final int[][] BAR = {{0x231F3A, 0x27213E, 0x2D2443, 0x372C4A, 0x362A4A}, {0x231F3B, 0x28213E, 0x2D2443, 0x382D4B, 0x372A4B}};
	private static final int[][] LEFT = {{0x332949, 0x2E2645, 0x2B2341, 0x28213D}, {0x342A4B, 0x302648, 0x2D2443, 0x2A223D},
			{0x35294A, 0x332848, 0x2F2544, 0x2B223C}, {0x2F2645, 0x2A2541, 0x28223D, 0x241F38}, {0x24213B, 0x24213B, 0x221F38, 0x1E1B33},
			{0x1F1D35, 0x1E1C34, 0x1A1930, 0x16152A}};
	private static final int[][] RIGHT = {{0x302847, 0x382E4E, 0x3E3350, 0x3C3150}, {0x342A4A, 0x3E3250, 0x443858, 0x3C3155},
			{0x392E4D, 0x41354C, 0x453C4C, 0x332942}, {0x382D4B, 0x372C47, 0x392E45, 0x28233C}, {0x312948, 0x24223C, 0x221F38, 0x1D1A33},
			{0x27223F, 0x1F1C34, 0x1F1D36, 0x1B1A31}, {0x211E37, 0x1D1B33, 0x1A192F, 0x17162B}};

	private static int menuWidth(int w) {
		return Math.min(595, w - Math.max(12, w * 6 / 100));
	}

	private static int menuHeight(int h) {
		return Math.min(348, h - Math.max(12, Math.min(27, h / 12)));
	}

	private static int splitWidth(int width) {
		return Math.round((width - GAP) * 1.08f / 2.08f);
	}

	private static int headingHeight(boolean shortPanel, int lines) {
		return shortPanel ? 47 : 72 + lines * 11;
	}

	private static int preparedWidth, preparedHeight;
	private static boolean prepared;

	/**
	 * Menünün büyük arka planlarını ilk açılıştan önce arka planda hesaplatır; pencere boyutu değişince yeniler. Her tick
	 * çağrılır, boyut aynıysa bir şey yapmaz.
	 */
	public static void prepare(net.minecraft.client.Minecraft mc) {
		int pixelWidth = mc.getWindow().getWidth(), pixelHeight = mc.getWindow().getHeight();
		if (mc.level == null || mc.gui.screen() != null || pixelWidth <= 0 || pixelHeight <= 0
				|| pixelWidth == preparedWidth && pixelHeight == preparedHeight) {
			return;
		}
		preparedWidth = pixelWidth;
		preparedHeight = pixelHeight;
		int scale = Smooth.glassScale(), before = Smooth.override;
		int w = (pixelWidth + scale - 1) / scale, h = (pixelHeight + scale - 1) / scale;
		int width = menuWidth(w), height = menuHeight(h), body = height - HEADER - GAP, left = splitWidth(width);
		boolean narrow = width < 458;
		Smooth.dropPrepared();
		Smooth.override = scale;
		try {
			Smooth.prepareSurface("bar", BAR, width, HEADER, 9);
			Smooth.prepareSurface("grid", LEFT, narrow ? width : left, body, 9);
			Smooth.prepareSurface("detail", RIGHT, narrow ? width : width - left - GAP, body, 9);
			if (Theme.animations()) Smooth.prepareVeil(w, h);
			GlassHud.prepare();
			if (!narrow) Smooth.prepareSurface("grid", LEFT, width, body, 9);
		} finally {
			Smooth.override = before;
		}
	}

	/** Açılış oynarken seçili modülün başlık eğrileri hazırlanır; yükseklikleri açıklamanın satır sayısına bağlıdır. */
	private void prepareHeading(int width, int height) {
		prepared = true;
		refresh();
		if (current == null || width < 458) return;
		int panel = width - splitWidth(width) - GAP, body = height - HEADER - GAP;
		boolean shortPanel = body < 230;
		int lines = shortPanel ? 0 : wrap(current.description(), Math.min(panel - 28, 166)).size();
		Smooth.prepareTerrain(panel, headingHeight(shortPanel, lines), 9);
	}

	void draw(GuiGraphicsExtractor g, Font f, int mx, int my, int w, int h) {
		font = f;
		mouseX = mx;
		mouseY = my;
		long time = now(), age = time - opened;
		menuFrame(time);
		if (!Theme.animations() || age >= 1165) intro = false;
		int width = menuWidth(w), height = menuHeight(h);
		int left = (w - width) / 2, top = (h - height) / 2, right = left + width, bottom = top + height;
		if (intro && age < 790) {
			search.visible = false;
			if (!prepared) prepareHeading(width, height);
			opening(g, font, w, h, left + 10, top + 9, age);
			return;
		}
		double factor = frame == 0 || !Theme.animations() ? 1 : 1 - Math.exp(-(time - frame) * .021);
		frame = time;
		grid.update(factor);
		details.update(factor);
		compact = width < 458;
		if (section == null) refresh();
		long elapsed = Theme.animations() ? age - (intro ? 790 : 0) : 2000;
		enter(g, elapsed, 285, 0, -6, () -> header(g, left, top, right, time));
		int body = top + HEADER + GAP;
		split = left + splitWidth(width);
		gridFade = ease(elapsed - 36, 310);
		if (section != null) {
			search.visible = false;
			pageScroll.update(factor);
			enter(g, Math.min(elapsed, time - sectionAt), 285, 0, 4, () -> drawSection(g, left, body, right, bottom, time));
			return;
		}
		boolean showGrid = !compact || !focused;
		boolean showDetail = compact ? focused : !full;
		search.visible = showGrid;
		if (showGrid) enter(g, elapsed - 36, 310, -6, 3.5f, () -> drawGrid(g, left, body, showDetail ? split : right, bottom, time));
		if (showDetail) enter(g, elapsed - 64, 350, 8, 4, () -> detail(g, compact ? left : split + GAP, body, right, bottom, time));
		if (!intro) Smooth.dropVeil();
		if (intro) opening(g, font, w, h, left + 10, top + 9, age);
	}

	/** Paneli saydamdan ve verilen uzaklıktan yerine getirir. */
	private static void enter(GuiGraphicsExtractor g, long age, int duration, float dx, float dy, Runnable draw) {
		float t = Theme.animations() ? ease(age, duration) : 1;
		if (t <= 0) return;
		g.pose().pushMatrix();
		g.pose().translate(dx * (1 - t), dy * (1 - t));
		Smooth.fade = t;
		try {
			draw.run();
		} finally {
			Smooth.fade = 1;
			g.pose().popMatrix();
		}
	}

	private void header(GuiGraphicsExtractor g, int left, int y, int right, long time) {
		Smooth.surface(g, "bar", BAR, left, y, right, y + HEADER, 9);
		headerRight = right;
		headerTop = y;
		if (!intro) crown(g, left + 12, y + 10, .5f, 1000);
		boolean tiny = right - left < 458, pages = section != null;
		if (!tiny) tight(g, UiFont::brand, "BaseFinder", left + 32, y + 16, 10.5f, .34f, TEXT);
		int count = (int)modules.all().stream().filter(Module::isEnabled).count();
		String active = tiny ? "" + count : count + tr(" açık", " on");
		Component invite = UiFont.regular(ClickGuiScreen.DISCORD_LABEL);
		int inviteWidth = tiny ? 19 : width(invite, 7) + 26;
		discordLeft = right - 49 - inviteWidth;
		discordTop = y + 8;
		int from = discordLeft - 5, end = from - width(UiFont.small(active), 6) - (tiny ? 8 : 14);
		layoutTabs(left + (tiny ? 32 : 114), end, pages);
		int selected = pages ? java.util.Arrays.asList(PAGES).indexOf(section)
				: favorites || onlyEnabled || !lastQuery.isEmpty() ? -1 : category.ordinal();
		int mark = Integer.MIN_VALUE / 4;
		if (selected >= 0) {
			mark = Math.round(tabX.at(tabLefts[selected], time, 255));
			int width = Math.round(navWidth.at(tabWidths[selected], time, 255));
			Smooth.round(g, mark, y + 7, mark + width, y + 25, 5.5f, accent());
		}
		for (int i = 0; i < tabLefts.length; i++) {
			int item = i, l = tabLefts[i], width = tabWidths[i];
			// Yazı rengi geçişin hedefine değil, o anda altından geçen vurguya uyar
			boolean on = Math.abs(mark - l) * 2 < width;
			int color = on ? ink() : over(l, y, l + width, y + HEADER) ? accent() : 0xFFE4DFEE;
			Component name = bold(tabName(i, pages));
			int content = width(name, 7) + (tabIcons ? 13 : 0);
			int at = l + (width - content) / 2;
			if (tabIcons) {
				Smooth.icon(g, pages ? PAGE_ICONS[i] : Category.values()[i].name(), at, y + 12, 9, color);
				at += 13;
			}
			put(g, name, at, y + 16, 7, color);
			hit(l, y, l + width, y + HEADER, pages ? () -> section(PAGES[item]) : () -> filter(Category.values()[item], false, false));
		}
		boolean overCount = over(end, y, from, y + HEADER);
		if (!tiny) Smooth.round(g, end + 2, y + 15, end + 5, y + 18, 1.5f, accent());
		put(g, UiFont.small(active), end + (tiny ? 4 : 9), y + 16, 6, onlyEnabled || overCount ? accent() : 0xFFE4DFEE);
		hit(end, y, from, y + HEADER, () -> {
			if (pages) section(null);
			filter(category, false, !onlyEnabled);
		});
		if (pages) hit(left, y, tabLefts[0], y + HEADER, () -> section(null));
		boolean onInvite = over(discordLeft, y, discordLeft + inviteWidth, y + HEADER);
		Smooth.round(g, discordLeft, y + 8, discordLeft + inviteWidth, y + 24, 5, onInvite ? 0x33F6ECFF : 0x17F6ECFF);
		Smooth.icon(g, "chat", discordLeft + (tiny ? 5 : 7), y + 11, 9, onInvite ? accent() : 0xFFE4DFEE);
		if (!tiny) put(g, invite, discordLeft + 19, y + 16, 7, onInvite ? accent() : TEXT);
		hit(discordLeft, y, discordLeft + inviteWidth, y + HEADER, host::openDiscord);
		Smooth.icon(g, "gear", right - 39, y + 11, 10, pages || over(right - 44, y, right - 25, y + HEADER) ? accent() : 0xFFCDC8DB);
		hit(right - 44, y, right - 25, y + HEADER, () -> section(pages ? null : View.SETTINGS));
		Smooth.icon(g, "close", right - 22, y + 12, 9, over(right - 25, y, right, y + HEADER) ? accent() : 0xFFCDC8DB);
		hit(right - 25, y, right, y + HEADER, host::onClose);
	}

	private String tabName(int index, boolean pages) {
		return pages ? Lang.t(PAGE_NAMES[index]) : Category.values()[index].label();
	}

	/** Sekmeler yazıları kadar geniştir; sığmazsa önce ikonlar düşer, sonra yer eşit bölünür. */
	private void layoutTabs(int left, int end, boolean pages) {
		int text = 0;
		int[] sizes = new int[tabLefts.length];
		for (int i = 0; i < sizes.length; i++) {
			sizes[i] = width(bold(tabName(i, pages)), 7);
			text += sizes[i];
		}
		tabIcons = text + sizes.length * 30 <= end - left;
		int extra = tabIcons ? 29 : Math.min(18, (end - left - text) / sizes.length - 2);
		int at = left;
		for (int i = 0; i < sizes.length; i++) {
			tabWidths[i] = extra >= 4 ? sizes[i] + extra : (end - left) / sizes.length - 2;
			tabLefts[i] = at;
			at += tabWidths[i] + 3;
		}
	}

	private void section(View target) {
		if (section == target) return;
		if (section == null || target == null) resetTabs();
		section = target;
		sectionAt = now();
		pageScroll.reset();
		search.setFocused(false);
		host.loadGlassPage(target);
		if (section == null) cardsAt = sectionAt;
	}

	boolean beginSearch() {
		if (section != null || intro || !compact || !focused) return false;
		focused = false;
		search.visible = true;
		return true;
	}

	private void drawSection(GuiGraphicsExtractor g, int l, int t, int r, int b, long time) {
		Smooth.surface(g, "grid", LEFT, l, t, r, b, 9);
		int x = l + 11, right = r - 11, top = t + 30, bottom = b - 8;
		int shift = Theme.animations() ? Math.round(6 * (1 - ease(time - sectionAt, 210))) : 0;
		Smooth.icon(g, PAGE_ICONS[java.util.Arrays.asList(PAGES).indexOf(section)], x, t + 9, 11, accent());
		String title = Lang.t(PAGE_NAMES[java.util.Arrays.asList(PAGES).indexOf(section)]);
		put(g, bold(title), x + 17, t + 14.5f, 7, TEXT);
		String back = Lang.t("Modüller");
		int backX = right - font.width(back) - 6;
		Smooth.round(g, backX - 17, t + 6, right, t + 23, 5, over(backX - 17, t, right, t + 24) ? 0x29F6ECFF : 0x14F6ECFF);
		Smooth.icon(g, "back", backX - 12, t + 10, 8, accent());
		put(g, UiFont.regular(back), backX, t + 14.5f, 7, accent());
		hit(backX - 17, t, right, t + 24, () -> section(null));
		settingsLeft = x;
		settingsRight = right;
		int start = top + shift - (int)pageScroll.y;
		int end;
		g.enableScissor(x, top, right, bottom);
		try {
			end = host.drawGlassPage(g, section, x, start, right, top, bottom, mouseX, mouseY);
		} finally {
			g.disableScissor();
		}
		pageScroll.bar(g, r - 2, top, bottom - top, end - start);
	}

	private void drawGrid(GuiGraphicsExtractor g, int l, int t, int r, int b, long time) {
		Smooth.surface(g, "grid", LEFT, l, t, r, b, 9);
		boolean dense = b - t < 230;
		int box = t + (dense ? 7 : 9), line = box + (dense ? 28 : 33);
		Smooth.round(g, l + 10, box, r - 10, box + 19, 5, 0x4D141025);
		Smooth.ring(g, l + 10, box, r - 10, box + 19, 5, search.isFocused() && !lastQuery.isEmpty() ? accent() : 0x2BEADFFF);
		Smooth.icon(g, "search", l + 15, box + 5, 9, 0xFFCDC8DB);
		if (lastQuery.isEmpty()) {
			Smooth.ring(g, r - 24, box + 5, r - 16, box + 15, 2, 0x38FFFFFF);
			put(g, UiFont.small("/"), r - 21, box + 9.8f, 6, 0xFFCDC8DB);
		}
		if (englishHint != Lang.isEnglish()) {
			englishHint = Lang.isEnglish();
			search.setHint(Component.literal(Lang.t("Modül veya ayar ara")).withColor(0xFFCDC8DB));
		}
		search.setX(l + 29);
		search.setY(box + 5);
		search.setWidth(r - l - 58);
		String title = !lastQuery.isEmpty() ? tr("Sonuçlar", "Results") : onlyEnabled ? tr("Açık", "Enabled")
				: favorites ? Lang.t("Favoriler") : category.label();
		put(g, UiFont.small(title + " · " + visible.size()), l + 12, line, 6, 0xFFCDC8DB);
		String favoriteLabel = Lang.t("Favoriler");
		int star = r - 12 - width(UiFont.small(favoriteLabel), 6) - 11;
		int favoriteColor = favorites || over(star - 4, line - 7, r - 5, line + 7) ? accent() : 0xFFCDC8DB;
		Smooth.icon(g, "star", star, line - 4, 8, favoriteColor, favorites);
		put(g, UiFont.small(favoriteLabel), star + 11, line, 6, favoriteColor);
		hit(star - 4, line - 7, r - 5, line + 7, () -> filter(category, !favorites, false));
		int top = line + (dense ? 9 : 12), end = b - 5;
		cardRow = dense ? 42 : 58;
		gridHeight = end - top;
		gridWidth = r - l;
		gridLeft = l;
		gridTop = top;
		columns = Math.max(1, (gridWidth - 20) / 84);
		int stride = (gridWidth - 20) / columns;
		int total = (visible.size() + columns - 1) / columns * cardRow;
		grid.y = Math.min(grid.y, Math.max(0, total - gridHeight));
		int offset = top - (int)grid.y;
		float panelFade = Smooth.fade;
		g.enableScissor(l + 3, top, r - 3, end);
		try {
			if (visible.isEmpty()) put(g, UiFont.regular(Lang.t("Sonuç yok")), l + 12, top + 9, 7, DIM);
			int index = current == null ? -1 : visible.indexOf(current);
			int sx = index < 0 ? 0 : Math.round(tileX.at(index % columns * stride, time, 240));
			int sy = index < 0 ? 0 : Math.round(tileY.at(index / columns * cardRow, time, 240));
			int shiftSelected = 0;
			for (int i = ((int)grid.y / cardRow) * columns; i < visible.size(); ++i) {
				Module m = visible.get(i);
				int col = i % columns, rowIndex = i / columns;
				int y = offset + rowIndex * cardRow;
				if (y >= end) break;
				long delay = Math.min(100, rowIndex * 19 + col * 13);
				float shown = Theme.animations() ? ease(time - cardsAt - delay, 245) : 1;
				int shift = Math.round(5 * (1 - shown));
				y += shift;
				if (i == index) shiftSelected = shift;
				int x = l + 10 + col * stride, x1 = x + stride - 5, y1 = y + cardRow - 5;
				int a = Math.max(y, top), z = Math.min(end, y1);
				if (z <= a) continue;
				boolean hover = over(x, a, x1, z), chosen = m == current;
				Smooth.fade = panelFade * (.05f + .95f * shown);
				Smooth.round(g, x, y, x1, y1, 6, hover ? 0x19FAF5FF : 0x0DF5EFFF);
				if (hover && Theme.animations()) {
					// İmlecin çevresinde yumuşak ışık (taslaktaki kart üstü parlaması)
					g.enableScissor(x + 1, Math.max(a, y + 1), x1 - 1, Math.min(z, y1 - 1));
					Smooth.glow(g, mouseX, mouseY, 46, 0x1EFFF1D1);
					g.disableScissor();
				}
				if (!chosen) Smooth.ring(g, x, y, x1, y1, 6, hover ? 0x46FFFFFF : 0x1CF3E9FF);
				int color = m.isEnabled() || chosen ? accent() : 0xFFD3C6F3, lift = hover && Theme.animations() ? 1 : 0;
				int iconSize = dense ? 10 : 11;
				float pop = chosen && Theme.animations() ? pop(time - selectedAt) : 1;
				g.pose().pushMatrix();
				g.pose().translate(x + 7 + iconSize / 2f, y + (dense ? 7 : 8) - lift * .5f + iconSize / 2f);
				g.pose().scale(pop, pop);
				g.pose().translate(-iconSize / 2f, -iconSize / 2f);
				Smooth.icon(g, Smooth.hasIcon(m.id()) ? m.id() : m.category().name(), 0, 0, iconSize, color);
				g.pose().popMatrix();
				int nameX = dense ? x + 21 : x + 7;
				put(g, bold(cut(m.name(), x1 - nameX - 3)), nameX, y + (dense ? 12 : 28), 7, chosen ? accent() : TEXT);
				if (m.isFavorite() && !dense) Smooth.icon(g, "star", x1 - 14, y + 8, 8, accent(), true);
				int foot = y1 - 13;
				String tag = !lastQuery.isEmpty() || favorites || onlyEnabled ? m.category().label()
						: m.keyMapping().isUnbound() ? "" : m.keyMapping().getTranslatedKeyMessage().getString();
				while (tag.length() > 1 && width(UiFont.small(tag), 6) > stride - 36) tag = tag.substring(0, tag.length() - 1);
				if (!tag.isEmpty()) put(g, UiFont.small(tag), x + 7, foot + 4.5f, 6, 0xFFC5BDD8);
				host.drawGlassSwitch(g, m, x1 - 25, foot, m.isEnabled());
				hit(x, a, x1, z, () -> select(m, true));
				if (z > foot - 4) hit(x1 - 27, Math.max(a, foot - 4), x1, z, () -> toggle(m));
			}
			Smooth.fade = panelFade;
			if (index >= 0) {
				int x = l + 10 + sx, y = offset + sy + shiftSelected;
				Smooth.round(g, x, y, x + stride - 5, y + cardRow - 5, 6, Ui.fade(accent(), .15f), Ui.fade(accent(), .07f));
				Smooth.ring(g, x, y, x + stride - 5, y + cardRow - 5, 6, .75f, Ui.fade(accent(), .9f));
				Smooth.round(g, x, y + (cardRow - 5) / 2 - 5, x + 2, y + (cardRow - 5) / 2 + 6, 1, accent());
			}
		} finally {
			g.disableScissor();
		}
		grid.bar(g, r, top, gridHeight, total);
	}

	/** Testler için: index'inci kartın gövdesi ya da anahtarı. */
	int[] tilePoint(int index, boolean onSwitch) {
		int stride = (gridWidth - 20) / columns;
		int x = gridLeft + 10 + index % columns * stride, y = gridTop - (int) grid.y + index / columns * cardRow;
		return onSwitch ? new int[] {x + stride - 18, y + cardRow - 14} : new int[] {x + 12, y + 10};
	}

	/** Testler için: modülü kendi kategorisinde açar. */
	void show(Module module, boolean info) {
		filter(module.category(), false, false);
		refresh();
		select(module, true);
		how = info;
	}

	/** Seçilen kartın ikonu kısa bir an büyür: 0,9 → 1,13 → 1. */
	private static float pop(long age) {
		float t = Math.clamp(age / 260f, 0f, 1f);
		return t < .5f ? .9f + .46f * t : 1.13f - .26f * (t - .5f);
	}

	private void toggle(Module m) {
		modules.toggle(m);
		if (m == current && m.isEnabled()) pulseAt = now();
	}

	private void detail(GuiGraphicsExtractor g, int l, int t, int r, int b, long time) {
		Smooth.surface(g, "detail", RIGHT, l, t, r, b, 9);
		Module m = current;
		if (m == null) {
			put(g, UiFont.regular(Lang.t("Sonuç yok")), l + 14, t + 18, 7, DIM);
			return;
		}
		boolean shortPanel = b - t < 230;
		int x = l + 14, right = r - 14;
		List<FormattedCharSequence> lead = shortPanel ? List.of() : wrap(m.description(), Math.min(right - x, 166));
		int tab = t + headingHeight(shortPanel, lead.size());
		float titleIn = Theme.animations() ? ease(time - selectedAt, 195) : 1, leadIn = Theme.animations() ? ease(time - selectedAt - 30, 180) : 1;
		float bodyIn = Theme.animations() ? ease(time - Math.max(selectedAt, pageAt) - 22, 210) : 1;
		long pulse = time - Math.max(pulseAt, cardsAt);
		float panelFade = Smooth.fade;
		Smooth.terrain(g, l, t, r, tab, 9, 0x59ECC9FE);
		if (Theme.animations()) Smooth.scan(g, l, t, r, tab, 9, pulse, accent());
		int cy = t + (shortPanel ? 5 : 12);
		GlassMotion.cells(g, x, cy + 2, shortPanel ? 3 : 4, cells.at(m.isEnabled() ? 1 : 0, time, 261), accent(), 0x4FEFDDFF);
		float turn = Theme.animations() && favoriteAt != 0 ? ease(time - favoriteAt, 265) : 1;
		g.pose().pushMatrix();
		g.pose().translate(r - 95, cy + 9);
		g.pose().rotate((turn - 1) * (float)(Math.PI * .4));
		float zoom = 1 + .24f * (float)Math.sin(Math.PI * turn);
		g.pose().scale(zoom, zoom);
		Smooth.icon(g, "star", -5, -5, 10, m.isFavorite() ? accent() : 0xFFE4DFEE, m.isFavorite());
		g.pose().popMatrix();
		hit(r - 104, cy, r - 85, cy + 18, () -> {
			m.setFavorite(!m.isFavorite());
			favoriteAt = now();
			host.saveGlass();
		});
		boolean onPower = over(r - 83, cy, r - 36, cy + 18);
		Smooth.round(g, r - 83, cy, r - 36, cy + 18, 9, m.isEnabled() ? accent() : onPower ? 0x40FFFFFF : 0x2EFFFFFF);
		Component state = bold(m.isEnabled() ? tr("Açık", "On") : tr("Kapalı", "Off"));
		int stateX = r - 59 - (width(state, 7) + 11) / 2;
		Smooth.icon(g, m.isEnabled() ? "on" : "off", stateX, cy + 5, 8, m.isEnabled() ? ink() : TEXT);
		put(g, state, stateX + 12, cy + 9, 7, m.isEnabled() ? ink() : TEXT);
		hit(r - 83, cy, r - 36, cy + 18, () -> toggle(m));
		Smooth.icon(g, compact ? "back" : "expand", r - 28, cy + 4, 10, over(r - 34, t + 3, r, cy + 19) ? accent() : 0xFFCDC8DB);
		hit(r - 34, t + 3, r, cy + 19, () -> {
			if (compact) focused = false;
			else full = true;
			tileX.reset();
			tileY.reset();
		});
		float middle = t + (shortPanel ? 35 : 48.5f) + (1 - titleIn) * 3.5f * direction;
		Smooth.fade = panelFade * (.22f + .78f * titleIn);
		if (shortPanel || width(UiFont.title(m.name()), 16) > right - x) tight(g, UiFont::brand, m.name(), x, middle, 10.5f, .2f, TEXT);
		else tight(g, UiFont::title, m.name(), x, middle, 16, .4f, TEXT);
		Smooth.fade = panelFade * leadIn;
		g.pose().pushMatrix();
		g.pose().translate(0, (1 - leadIn) * 2.5f * direction);
		for (int i = 0; i < lead.size(); i++) g.text(font, lead.get(i), x, t + 63 + i * 11, 0xFFE3DFEA, false);
		g.pose().popMatrix();
		Smooth.fade = panelFade;
		Component settings = UiFont.regular(Lang.t("Ayarlar")), info = UiFont.regular(tr("Nasıl çalışır?", "How it works"));
		int next = x + width(settings, 7) + 12;
		put(g, settings, x, tab + 11.5f, 7, !how || over(l, tab, next - 6, tab + 23) ? TEXT : 0xFFCDC8DB);
		put(g, info, next, tab + 11.5f, 7, how || over(next - 6, tab, next + width(info, 7) + 6, tab + 23) ? TEXT : 0xFFCDC8DB);
		int marker = Math.round(tabLine.at(how ? next : x, time, 190));
		int line = Math.round(tabWidth.at(width(how ? info : settings, 7), time, 190));
		int top = tab + 23;
		Smooth.line(g, x, top - 1, right, 0x24F8EFFF);
		g.fill(marker, top - 1, marker + line, top, Smooth.tint(accent()));
		hit(l, tab, next - 6, top, () -> page(false));
		int infoEnd = next + width(info, 7) + 6;
		hit(next - 6, tab, infoEnd, top, () -> page(true));
		String key = host.keyText(m);
		int keyWidth = width(UiFont.small(key), 6), box = right - keyWidth - 6, word = box - width(UiFont.small(Lang.t("Tuş")), 6) - 5;
		if (box > infoEnd) {
			int from = Math.max(infoEnd, word - 12);
			boolean over = over(from, tab, right, top);
			int color = over ? accent() : 0xFFCDC8DB;
			Smooth.ring(g, box, tab + 7, right, tab + 17, 2, over ? accent() : 0x38FFFFFF);
			put(g, UiFont.small(key), box + 3, tab + 11.7f, 6, color);
			if (word > infoEnd) put(g, UiFont.small(Lang.t("Tuş")), word, tab + 11.7f, 6, color);
			if (word - 12 > infoEnd) Smooth.icon(g, "keyboard", word - 12, tab + 7, 9, color);
			host.glassBind(from, tab, right, top, m);
		}
		int end = b - 5;
		if (end <= top) return;
		settingsLeft = x - 10;
		settingsRight = right + 10;
		g.enableScissor(l + 2, top, r - 3, end);
		int start = top + (how || shortPanel ? 8 : 3) - (int)details.y, y = start;
		Smooth.fade = panelFade * (.25f + .75f * bodyIn);
		g.pose().pushMatrix();
		g.pose().translate((1 - bodyIn) * 3.5f, 0);
		try {
			String text = how ? ModuleInfo.text(m.id()) : shortPanel ? m.description() : "";
			if (text == null) text = m.description();
			for (String paragraph : text.isEmpty() ? new String[0] : text.split("\n")) {
				for (FormattedCharSequence part : wrap(paragraph, right - x)) {
					g.text(font, part, x, y, how ? TEXT : DIM, false);
					y += 11;
				}
				y += 4;
			}
			if (!how) y = host.glassSettings(g, m, settingsLeft, y, settingsRight, top, end, mouseX, mouseY);
		} finally {
			g.pose().popMatrix();
			Smooth.fade = panelFade;
			g.disableScissor();
		}
		details.bar(g, r, top, end - top, y - start + 9);
	}

	private List<FormattedCharSequence> wrap(String text, int width) {
		return font.split(UiFont.active() ? UiFont.apply(text) : Component.literal(text), width);
	}

	private void page(boolean info) {
		if (how != info) {
			how = info;
			details.reset();
			pageAt = now();
		}
	}

	void scroll(double mouseX, double amount) {
		Scroll s = section != null ? pageScroll : (compact ? focused : !full && mouseX >= split) ? details : grid;
		s.target = Math.clamp(s.target - amount * 23, 0, s.limit);
	}

	boolean key(KeyEvent e) {
		if (section != null) {
			if (e.isEscape()) section(null);
			else if (e.key() == InputConstants.KEY_UP || e.key() == InputConstants.KEY_DOWN)
				scroll(0, e.key() == InputConstants.KEY_UP ? 1 : -1);
			else return false;
			return true;
		}
		if (e.isEscape()) {
			if (compact && focused) focused = false;
			else if (!search.getValue().isEmpty()) search.setValue("");
			else if (onlyEnabled || favorites || full) filter(category, false, false);
			else return false;
			return true;
		}
		if (current == null || visible.isEmpty()) return false;
		int key = e.key();
		if (key == InputConstants.KEY_RETURN) {
			select(current, true);
			return true;
		}
		if (key == InputConstants.KEY_SPACE && !search.isFocused()) {
			toggle(current);
			return true;
		}
		if (key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN
				|| (!search.isFocused() && (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT))) {
			int step = key == InputConstants.KEY_UP ? -columns : key == InputConstants.KEY_DOWN ? columns
					: key == InputConstants.KEY_LEFT ? -1 : 1;
			int idx = Math.clamp(visible.indexOf(current) + step, 0, visible.size() - 1);
			select(visible.get(idx), false);
			int y = idx / columns * cardRow;
			grid.target = Math.max(0, Math.min(y, Math.max(grid.target, y + cardRow - gridHeight)));
			return true;
		}
		return false;
	}
}
