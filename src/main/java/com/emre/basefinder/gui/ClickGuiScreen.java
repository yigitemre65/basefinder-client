package com.emre.basefinder.gui;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.i18n.ModuleInfo;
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
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Tek pencereli ClickGUI. Solda yuvarlak bir kenar çubuğu paneli: marka, arama kutusu, "Modüller" kategorileri
 * (adın altında kısa tarif), "Genel" sayfaları (Temalar, Configler, Tuşlar, HUD düzeni, Ayarlar) ve en altta durum
 * kutusu. Sağda büyük başlıklı içerik sütunu: kategori seçiliyken modül kartları (liste ya da ızgara), genel
 * sayfalarda o sayfanın içeriği.
 *
 * Kartta sol tık modülü açar/kapatır; sağ tık ya da "›" oku ayarlarını kartın hemen altında açar (akordeon) ve kartı
 * listenin üstüne kaydırır; orta tık tuş atar. Açık ayarlarda orta tık ayarı varsayılana döndürür. Pencere başlık
 * alanından sürüklenir.
 *
 * "Immediate mode" yaklaşımı: her karede çizim sırasında tıklanabilir alanlar (ClickRegion) listeye yazılır,
 * tıklama geldiğinde o liste taranır. Böylece çizim ve tıklama yerleşimi asla birbirinden kopmaz.
 * Yerleşim hesapları (kart, ayar satırı, kaydırıcı konumu) tek yerde yapılır ve testler de aynı hesabı okur.
 */
public class ClickGuiScreen extends Screen {
	/** Kenar çubuğu paneli pencere kenarından bu kadar içeride durur. */
	public static final int INSET = 6;
	public static final int SIDEBAR_WIDTH = 128;
	/** İçerik sütununun başlığı: büyük başlık ve altında sayaç satırı. */
	public static final int HEADER_HEIGHT = 40;
	public static final int CARD_HEIGHT = 32;
	public static final int CARD_GAP = 5;
	public static final int SETTING_HEIGHT = 26;
	/** Cam menüde modül ayarı satırı (taslakta 49 piksel). */
	private static final int GLASS_ROW = 25;
	private static final int MIN_WINDOW_WIDTH = 400;
	private static final int MAX_WINDOW_WIDTH = 620;
	private static final int MIN_WINDOW_HEIGHT = 220;
	private static final int MAX_WINDOW_HEIGHT = 380;
	private static final double WINDOW_WIDTH_RATIO = 0.76;
	private static final double WINDOW_HEIGHT_RATIO = 0.86;
	private static final int SCREEN_MARGIN = 10;
	private static final int CONTENT_GAP = 12;
	private static final int CONTENT_RIGHT_MARGIN = 12;
	/** Liste, başlığın bu kadar altından başlar. */
	private static final int LIST_OFFSET = 4;
	private static final int BRAND_HEIGHT = 30;
	/** Kenar çubuğundaki arama kutusu ve altındaki boşluk. */
	private static final int SEARCH_BLOCK = 22;
	private static final int SEARCH_HEIGHT = 16;
	private static final int SECTION_LABEL_HEIGHT = 14;
	private static final int SECTION_GAP = 6;
	/** Kategori satırı: geniş pencerede adın altında tarif de yazar. */
	private static final int CATEGORY_HEIGHT_TALL = 24;
	private static final int CATEGORY_HEIGHT_SHORT = 20;
	/** En küçük pencerede bütün satırlar (5 sekme + 5 genel sayfa) sığsın diye. */
	private static final int CATEGORY_HEIGHT_TINY = 16;
	/** Pencere bu yükseklikten büyükse kategori tarifleri gösterilir. */
	private static final int ROOMY_WINDOW_HEIGHT = 308;
	/** Bundan kısa pencerede satırlar en dar halini alır. */
	private static final int TINY_WINDOW_HEIGHT = 250;
	private static final int GENERAL_HEIGHT_TALL = 18;
	private static final int GENERAL_HEIGHT_SHORT = 16;
	private static final int GENERAL_HEIGHT_TINY = 14;
	private static final int INFO_ROW_HEIGHT = 28;
	private static final int INFO_INTRO_HEIGHT = 16;
	private static final int INFO_LINE_HEIGHT = 11;
	private static final int INFO_PARAGRAPH_GAP = 4;
	private static final int STATUS_HEIGHT = 26;
	private static final int SWITCH_WIDTH = 20;
	private static final int SWITCH_HEIGHT = 10;
	private static final int SCROLL_STEP = 20;
	private static final int CHIP_HEIGHT = 10;
	private static final int CHIP_PADDING = 3;
	/** Ayar satırının sağındaki değer kutusu (kaydırıcının sayısı). */
	private static final int VALUE_BOX_WIDTH = 30;
	private static final int MAX_TRACK_WIDTH = 110;
	private static final int ROW_PADDING = 10;
	private static final int TILE_HEIGHT = 46;
	private static final int TILE_GAP = 6;
	private static final int THEME_CARD_HEIGHT = 50;
	private static final int PROFILE_HEIGHT = 40;
	private static final int TOOLBAR_HEIGHT = 18;
	private static final int BUTTON_HEIGHT = 14;
	private static final int SECTION_TITLE_HEIGHT = 14;
	/** Anahtarın bir konumdan diğerine kayma süresi. */
	private static final float SWITCH_ANIMATION_MILLIS = 120.0F;
	private static final float NANOS_PER_MILLI = 1_000_000.0F;
	/** Arka plan karartmasının belirme süresi. Pencerenin kendisi yerinde açılır: kayan pencere tıklamayı ıskalatır. */
	private static final float OPEN_FADE_MILLIS = 160.0F;
	/**
	 * Kategori değişince kartlar sağdan kayarak, sırayla gelir. Tıklama alanları kartla birlikte kaydığı için tıklama
	 * ıskalamaz; gecikme ilk birkaç karttan sonra artmaz ki uzun listede son kart beklemesin.
	 */
	private static final int ENTRANCE_SHIFT = 14;
	private static final float ENTRANCE_MILLIS = 200.0F;
	private static final float ENTRANCE_STAGGER_MILLIS = 18.0F;
	private static final int ENTRANCE_STAGGER_CAP = 10;
	/** Seçim hapı ve tekerlek kaydırması hedefe her milisaniyede kalan yolun bu oranı kadar yaklaşır (~150 ms'de oturur). */
	private static final float GLIDE_RATE = 0.018F;
	/** Anahtar kayarken çevresinde beliren parıltının en yüksek saydamlığı. */
	private static final float SWITCH_GLOW = 0.35F;
	private static final int ICON_SIZE = 8;
	private static final int STAR_SIZE = 7;
	/** Kaydırıcı çubuğunun iki ucunda, tıklamanın hâlâ çubuğa sayıldığı pay. */
	private static final int SLIDER_GRAB_MARGIN = 4;
	private static final int COLOR_STAR = 0xFFFDE047;
	private static final int COLOR_DANGER = 0xFFE5484D;
	private static final int COLOR_ONLINE = 0xFF4ADE80;
	/** Başlığın üst kısmına vuran vurgu rengi parıltısının saydamlığı. */
	private static final int HEADER_GLOW_ALPHA = 0x26;
	private static final int HEADER_GLOW_HEIGHT = 90;
	private static final int PARTICLE_COUNT = 28;
	/** Silme düğmesi ilk tıklamada "Emin misin?" olur; bu süre içinde ikinci tıklama siler. */
	private static final long CONFIRM_MILLIS = 3000L;
	private static final String VERSION = "SÜRÜM 1.0.3";
	private static final float TITLE_SCALE = 1.25F;

	/** Discord düğmesinin rengi: temadan bağımsız, Discord'un kendi moru. */
	static final int COLOR_DISCORD = 0xFF5865F2;
	static final String DISCORD_LABEL = "Discord";
	static final int COLOR_BACKDROP = 0x8C07090F;
	static final int COLOR_BORDER = 0xFF4A4260;
	static final int COLOR_WINDOW = 0xF7201B30;
	static final int COLOR_SIDEBAR = 0xFF292340;
	static final int COLOR_CARD = 0xFF312A47;
	static final int COLOR_CARD_HOVER = 0xFF3C3456;
	static final int COLOR_CARD_BORDER = 0xFF453D5C;
	/** Bölümleri ayıran ince çizgi: dolu bir şerit yerine neredeyse görünmez bir ayrım. */
	static final int COLOR_HAIRLINE = 0x18FFFFFF;
	static final int COLOR_CHIP = 0xFF453D5C;
	static final int COLOR_TRACK = 0xFF5C566A;
	static final int COLOR_KNOB = 0xFFFFFFFF;
	static final int COLOR_TEXT = 0xFFF1F2FA;
	static final int COLOR_TEXT_DIM = 0xFFB9B1CC;
	static final int COLOR_TEXT_FAINT = 0xFF938AA9;
	static final int COLOR_HOVER = 0x14FFFFFF;

	// 26.x'te fare tuşları GLFW'deki gibi 0'dan değil 1'den başlar (sol = 1, orta = 2, sağ = 3)
	private static final int BUTTON_PRIMARY = InputConstants.MOUSE_BUTTON_LEFT;
	private static final int BUTTON_SECONDARY = InputConstants.MOUSE_BUTTON_RIGHT;
	private static final int BUTTON_MIDDLE = InputConstants.MOUSE_BUTTON_MIDDLE;

	/** İçerik sütununda ne gösterildiği. Arama kutusu doluyken bunların yerine arama sonuçları gösterilir. */
	enum View {
		CATEGORY,
		FAVORITES,
		THEMES,
		CONFIGS,
		KEYBINDS,
		SETTINGS,
		INFO
	}

	private final ModuleManager modules;
	private final KeyMapping openKey;
	private final ConfigManager config;
	private final Runnable onSettingChanged;
	private final List<ClickRegion> regions = new ArrayList<>();
	private final GlassMenu glass;
	private int glassRowsTop;
	/** Cam menünün modül ayarları çizilirken açık: satırda yalnızca ad ve kontrol. */
	private boolean plainRows;
	/** Panel arayüzü: Ayarlar sayfasındaki düğme ona geçer. */
	private @Nullable Screen alternate;

	private Category selected = Category.values()[0];
	private View view = View.CATEGORY;
	/** Ayarları kartın altında açık olan modül; null ise hiçbiri. */
	private @Nullable Module expanded;
	/** Info sayfasında açıklaması açık olan modül. */
	private @Nullable Module infoOpen;
	/** Modüller liste yerine ızgara olarak mı gösteriliyor? */
	private boolean grid;
	private EditBox searchBox;
	private String query = "";
	private int windowWidth;
	private int windowHeight;
	private double windowX;
	private double windowY;
	private boolean positioned;
	private double scroll;
	private double maxScroll;

	// İçerik alanının bu karedeki sınırları: kaydırılıp dışarıda kalan satırlar tıklanamaz olmalı
	private int viewTop;
	private int viewBottom;

	private boolean draggingWindow;
	private @Nullable IntSetting draggingSlider;
	private int sliderLeft;
	private int sliderRight;
	/** Tuş ataması bekleyen modül: bir sonraki tuş basışı bu modüle atanır. */
	private @Nullable Module bindingModule;
	/** Menü tuşu ataması bekleniyor (Ayarlar sayfası). */
	private boolean bindingMenu;
	/** Her anahtarın (modül ya da ayar) o anki konumu: 0 kapalı, 1 açık; arası kayma animasyonudur. */
	private final Map<Object, Float> switchProgress = new IdentityHashMap<>();
	/** Her kartın ve sekmenin "üzerinde fare var" geçişi: 0 yok, 1 var. */
	private final Map<Object, Float> hoverProgress = new IdentityHashMap<>();
	private long openedNanos;
	/** Orta tıkla ayarı varsayılanına döndüren alanlar; normal tıklama alanlarından ayrı tutulur ki onları kapatmasın. */
	private final List<ClickRegion> resetRegions = new ArrayList<>();
	/** Farenin üzerinde durduğu kaydırıcı: Shift + tekerlek onu bir adım oynatır. */
	private @Nullable IntSetting hoveredSlider;
	/** Tuş ataması az önce bir tuşu tüketti; aynı tuşun ardından gelen karakteri arama kutusu almamalı. */
	private boolean suppressTypedChar;
	private long lastFrameNanos;
	/** Son kareden bu yana geçen sürenin animasyon süresine oranı; her anahtar bu kadar ilerler. */
	private float animationStep;
	/** Bu karede kayan öğelerin (hap, kaydırma) kalan yolun ne kadarını alacağı: 1 ise hemen hedefte. */
	private float glideFactor;
	/** Kartların sırayla kayarak geldiği giriş animasyonunun başladığı an. */
	private long contentShownNanos;
	/** Tekerleğin istediği kaydırma; çizilen {@link #scroll} ona doğru süzülür. */
	private double scrollTarget;
	/** Son süzülme adımının bıraktığı kaydırma: farklıysa kod başka bir yerden kaydırmıştır, oraya hemen geçilir. */
	private double glidedScroll;
	/** Kenar çubuğundaki seçim hapının kenar çubuğuna göre üstü ve yüksekliği; NaN ise ilk karede yerinde başlar. */
	private float pillTop = Float.NaN;
	private float pillHeight = Float.NaN;
	/** Configler sayfasının listesi: dosyalar her karede değil, sayfa açılınca ve bir işlemden sonra okunur. */
	private List<ConfigManager.Profile> profileCache = List.of();
	/** Silinmek üzere onay bekleyen profil ve onayın son anı. */
	private @Nullable String pendingDelete;
	private long pendingDeleteUntil;
	private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.ROOT);

	@FunctionalInterface
	private interface RegionAction {
		void click(double mouseX, int button);
	}

	private record ClickRegion(int x0, int y0, int x1, int y1, RegionAction action) {
		boolean contains(double x, double y) {
			return x >= x0 && x < x1 && y >= y0 && y < y1;
		}
	}

	/**
	 * Ekran tek bir kez oluşturulup her açılışta yeniden kullanılır; böylece pencere konumu, seçili kategori ve açık
	 * ayarlar kapatıp açınca kaybolmaz.
	 *
	 * @param openKey GUI'yi açan tuş; aynı tuş GUI'yi kapatır
	 * @param config  ayarlar değişince kaydedilir; Configler sayfası profilleri buradan okur
	 */
	public ClickGuiScreen(ModuleManager modules, KeyMapping openKey, ConfigManager config) {
		super(Component.literal("BaseFinder"));
		this.modules = modules;
		this.openKey = openKey;
		this.config = config;
		this.onSettingChanged = config::save;
		this.glass = new GlassMenu(this, modules);
	}

	/** Ayarlar sayfasındaki "Panel arayüzüne geç" düğmesinin açacağı ekran. */
	public void setAlternate(Screen alternate) {
		this.alternate = alternate;
	}

	public int windowLeft() {
		return (int) windowX;
	}

	public int windowTop() {
		return (int) windowY;
	}

	// ---- Yerleşim: çizim, tıklama ve testler aynı hesabı kullanır ----

	private int contentLeft() {
		if (glass.active && glass.settingsRight > 0) return glass.settingsLeft;
		return windowLeft() + INSET + SIDEBAR_WIDTH + CONTENT_GAP;
	}

	private int contentRight() {
		if (glass.active && glass.settingsRight > 0) return glass.settingsRight;
		return windowLeft() + windowWidth - CONTENT_RIGHT_MARGIN;
	}

	private int listTop() {
		return windowTop() + HEADER_HEIGHT + LIST_OFFSET;
	}

	private int contentBottom() {
		return windowTop() + windowHeight - INSET - 4;
	}

	private boolean roomy() {
		return windowHeight >= ROOMY_WINDOW_HEIGHT;
	}

	private int categoryHeight() {
		return roomy() ? CATEGORY_HEIGHT_TALL : windowHeight < TINY_WINDOW_HEIGHT ? CATEGORY_HEIGHT_TINY : CATEGORY_HEIGHT_SHORT;
	}

	/** Bölüm başlıkları ("MODÜLLER", "GENEL") yalnızca geniş pencerede: kısa pencerede yer kategorilere kalır. */
	private int sectionLabelHeight() {
		return roomy() ? SECTION_LABEL_HEIGHT : 0;
	}

	private int generalHeight() {
		return roomy() ? GENERAL_HEIGHT_TALL : windowHeight < TINY_WINDOW_HEIGHT ? GENERAL_HEIGHT_TINY : GENERAL_HEIGHT_SHORT;
	}

	private int categoryTop() {
		return windowTop() + INSET + BRAND_HEIGHT + SEARCH_BLOCK + sectionLabelHeight();
	}

	/** "Genel" bölümünün ilk satırının üstü (Temalar, Configler, Tuşlar, Ayarlar). */
	private int generalTop() {
		return categoryTop() + (Category.values().length + 1) * categoryHeight() + SECTION_GAP + sectionLabelHeight();
	}

	/** Ayar satırındaki kaydırıcı çubuğunun sol ve sağ ucu. */
	private int[] sliderTrack() {
		int valueLeft = contentRight() - ROW_PADDING - VALUE_BOX_WIDTH;
		int trackRight = valueLeft - 8;
		int trackLeft = trackRight - Math.min(MAX_TRACK_WIDTH, (contentRight() - contentLeft()) / 4);
		return new int[] {trackLeft, trackRight};
	}

	/** Ayarları açık kartın ekrandaki üst kenarı (açılınca kart listenin üstüne kaydırılır). */
	private int expandedCardTop() {
		int index = expanded == null ? 0 : Math.max(0, visibleModules().indexOf(expanded));
		return listTop() + index * (CARD_HEIGHT + CARD_GAP) - (int) scroll;
	}

	/** Açık kartın altındaki ayar panelinin üstü; ilk satır tuş satırıdır, ayarlar ondan sonra gelir. */
	private int expandedRowsTop() {
		return expandedCardTop() + CARD_HEIGHT + LIST_OFFSET;
	}

	/** Testler için: listede (kaydırma yokken) index'inci kartın üzerinde, düğmelere denk gelmeyen bir nokta. */
	public int[] cardPoint(int index) {
		return new int[] {contentLeft() + 30, listTop() + index * (CARD_HEIGHT + CARD_GAP) + CARD_HEIGHT / 2};
	}

	/** Testler için: index'inci kategori sekmesi. */
	public int[] categoryPoint(int index) {
		return new int[] {windowLeft() + INSET + 24, categoryTop() + index * categoryHeight() + categoryHeight() / 2};
	}

	/** Testler için: "Genel" bölümünün index'inci satırı (0 Temalar, 1 Configler, 2 Tuşlar, 3 Ayarlar). */
	public int[] generalPoint(int index) {
		return new int[] {windowLeft() + INSET + 24, generalTop() + index * generalHeight() + generalHeight() / 2};
	}

	/** Testler için: Temalar sayfasında index'inci tema kartı. */
	public int[] themeCardPoint(int index) {
		int columns = themeColumns();
		int cardWidth = (contentRight() - contentLeft() - TILE_GAP * (columns - 1)) / columns;
		return new int[] {contentLeft() + (index % columns) * (cardWidth + TILE_GAP) + 20,
				listTop() + (index / columns) * (THEME_CARD_HEIGHT + TILE_GAP) + 20};
	}

	/** Testler için: Info sayfasının ilk satırı. */
	public int[] firstInfoPoint() {
		return new int[] {contentLeft() + 60, listTop() + INFO_INTRO_HEIGHT + SECTION_TITLE_HEIGHT + INFO_ROW_HEIGHT / 2 - (int) scroll};
	}

	/** Testler için: Configler sayfasındaki "+ Yeni profil" düğmesi. */
	public int[] newProfilePoint() {
		return toGui(contentLeft() + 20, (glass.active ? viewTop : listTop()) + BUTTON_HEIGHT / 2);
	}

	/** Başlığın sağındaki Discord düğmesinin sol kenarı; modül sayfalarında liste/ızgara simgelerinin soluna kayar. */
	private int discordLeft(int right) {
		return (isModuleView() ? right - 38 : right) - buttonWidth(DISCORD_LABEL);
	}

	/** Testler için: başlıktaki Discord düğmesi. */
	public int[] discordPoint() {
		return new int[] {discordLeft(contentRight()) + 10, windowTop() + 9 + BUTTON_HEIGHT / 2};
	}

	/** Testler için: başlıktaki liste (false) ya da ızgara (true) düğmesi. */
	public int[] viewTogglePoint(boolean gridIcon) {
		int gridLeft = contentRight() - 12;
		return new int[] {(gridIcon ? gridLeft : gridLeft - 16) + 4, windowTop() + 16};
	}

	/** Testler için: Ayarlar sayfasındaki "Panel arayüzüne geç" düğmesi. */
	public int[] panelSwitchPoint() {
		return new int[] {contentLeft() + 20, listTop() + SECTION_TITLE_HEIGHT + 3 * SETTING_HEIGHT + 6 + BUTTON_HEIGHT / 2};
	}

	/** Testler için: ayarları açık kartın oku (ayarları kapatır). */
	public int[] backPoint() {
		return new int[] {contentRight() - 12 - SWITCH_WIDTH - 14, expandedCardTop() + CARD_HEIGHT / 2};
	}

	/** Testler için: ayarları açık kartın gövdesi (sol tık modülü açar/kapatır). */
	public int[] detailCardPoint() {
		return new int[] {contentLeft() + 30, expandedCardTop() + CARD_HEIGHT / 2};
	}

	/** Testler için: açık kartın altındaki index'inci ayarın satırı (adının üstü). */
	public int[] settingPoint(int index) {
		return new int[] {contentLeft() + 30, expandedRowsTop() + (index + 1) * SETTING_HEIGHT + SETTING_HEIGHT / 2};
	}

	/** Testler için: açık kartın altındaki index'inci ayarın kaydırıcısında, verilen orandaki nokta. */
	public int[] sliderPoint(int index, double fraction) {
		int[] track = sliderTrack();
		return new int[] {track[0] + (int) Math.round(fraction * (track[1] - track[0])), settingPoint(index)[1]};
	}

	@Override
	protected void init() {
		// Pencere ekranla orantılı büyür ama okunabilir bir aralıkta kalır; çok küçük ekranda ekrana sığar
		windowWidth = Math.min(Mth.clamp((int) (width * WINDOW_WIDTH_RATIO), MIN_WINDOW_WIDTH, MAX_WINDOW_WIDTH), width - SCREEN_MARGIN * 2);
		windowHeight = Math.min(Mth.clamp((int) (height * WINDOW_HEIGHT_RATIO), MIN_WINDOW_HEIGHT, MAX_WINDOW_HEIGHT), height - SCREEN_MARGIN * 2);
		if (!positioned) {
			windowX = (width - windowWidth) / 2.0;
			windowY = (height - windowHeight) / 2.0;
			positioned = true;
		}
		clampWindow();
		draggingWindow = false;
		draggingSlider = null;
		bindingModule = null;
		bindingMenu = false;
		openedNanos = System.nanoTime();
		lastFrameNanos = 0;
		// Pencere yerinde açılır: kartlar da kaymadan, hap da yerinde başlar
		contentShownNanos = 0;
		pillTop = Float.NaN;
		pillHeight = Float.NaN;
		scrollTarget = scroll;
		glidedScroll = scroll;
		resetAnimations();
		if (view == View.CONFIGS || glass.section == View.CONFIGS) {
			profileCache = config.listProfiles();
		}

		searchBox = new EditBox(font, 0, 0, SIDEBAR_WIDTH - 34, 10, Component.literal(Lang.t("Ara")));
		searchBox.setBordered(false);
		searchBox.setMaxLength(32);
		searchBox.setTextShadow(false);
		// Kutunun kendi çizimi UiFont kancalarından geçmez: yazılan harflere yazı tipi burada verilir
		searchBox.addFormatter((text, offset) -> UiFont.active() ? UiFont.apply(text).getVisualOrderText() : null);
		searchBox.setHint(Component.literal(Lang.t(glass.active ? "Modül veya ayar ara" : "Özellik ara...")).withColor(glass.active ? 0xFFCDC8DB : COLOR_TEXT_FAINT));
		searchBox.setValue(query);
		searchBox.setResponder(text -> {
			query = text;
			scroll = 0;
			if (!text.isBlank()) {
				// Arama bütün modüllerde yapılır: açık ayarlar sonuçların önünü kesmesin
				expanded = null;
			}
			resetAnimations();
		});
		addRenderableWidget(searchBox);
		// Arama kutusu hep odakta: GUI açılır açılmaz yazmaya başlanabilir
		setInitialFocus(searchBox);
		if (glass.active) glass.open(searchBox);
	}

	private void clampWindow() {
		windowX = Mth.clamp(windowX, 0, Math.max(0, width - windowWidth));
		windowY = Mth.clamp(windowY, 0, Math.max(0, height - windowHeight));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		if (glass.active) {
			extractBlurredBackground(graphics);
			// Taslaktaki hafif karartma: camın ardında dünya seçilsin
			graphics.fill(0, 0, width, height, Ui.fade(Theme.backdrop(), 0.5F));
			return;
		}
		// Varsayılan bulanıklık yerine hafif karartma: arkadaki dünya (ve ESP) görünür kalsın. Karartma açılışta belirir
		float opened = Mth.clamp((System.nanoTime() - openedNanos) / NANOS_PER_MILLI / OPEN_FADE_MILLIS, 0.0F, 1.0F);
		graphics.fill(0, 0, width, height, Ui.fade(Theme.backdrop(), opened));
	}

	/**
	 * Cam menü GUI ölçeğine bağlı değildir: bir birim, taslaktaki iki panelin sığdığı en büyük tam piksel sayısıdır.
	 * Büyük GUI ölçeğinde menü bu sayede tek panele düşmez.
	 */
	private static int glassScale() {
		return Smooth.glassScale();
	}

	/** Cam menü biriminin GUI birimine oranı; klasik sayfalarda 1. */
	private float glassRatio() {
		return glass.active ? (float) glassScale() / minecraft.getWindow().getGuiScale() : 1;
	}

	private int glassWidth() {
		return Mth.ceil(minecraft.getWindow().getWidth() / (float) glassScale());
	}

	private MouseButtonEvent toGlass(MouseButtonEvent event) {
		float ratio = glassRatio();
		return ratio == 1 ? event : new MouseButtonEvent(event.x() / ratio, event.y() / ratio, event.buttonInfo());
	}

	/** Testler için: cam menü noktasını GUI koordinatına çevirir. */
	private int[] toGui(int... point) {
		float ratio = glassRatio();
		return new int[] {(int) ((point[0] + 0.5F) * ratio), (int) ((point[1] + 0.5F) * ratio)};
	}

	private void extractGlass(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		float ratio = glassRatio();
		int scale = glassScale(), x = Mth.floor(mouseX / ratio), y = Mth.floor(mouseY / ratio);
		Smooth.override = scale;
		UiFont.beginGlass(scale);
		graphics.pose().pushMatrix();
		graphics.pose().scale(ratio, ratio);
		try {
			extractScreen(graphics, x, y, partialTick);
		} finally {
			graphics.pose().popMatrix();
			UiFont.endGlass();
			Smooth.override = 0;
			Smooth.fade = 1;
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		if (glass.active) {
			extractGlass(graphics, mouseX, mouseY, partialTick);
			return;
		}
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
		resetRegions.clear();
		hoveredSlider = null;
		long now = System.nanoTime();
		// Animasyonlar kapalıysa ya da ilk karede her geçiş tek adımda biter
		boolean instant = lastFrameNanos == 0 || !Theme.animations();
		animationStep = instant ? 1.0F : (now - lastFrameNanos) / NANOS_PER_MILLI / SWITCH_ANIMATION_MILLIS;
		glideFactor = instant ? 1.0F : 1.0F - (float) Math.exp(-(now - lastFrameNanos) / NANOS_PER_MILLI * GLIDE_RATE);
		lastFrameNanos = now;
		if (glass.active) {
			glass.draw(graphics, font, mouseX, mouseY, glassWidth(), Mth.ceil(minecraft.getWindow().getHeight() / (float) glassScale()));
			Smooth.fade = glass.gridFade;
			super.extractRenderState(graphics, mouseX, mouseY, partialTick);
			Smooth.fade = 1;
			return;
		}
		if (scroll != glidedScroll) {
			scrollTarget = scroll;
		} else {
			scroll = glide(scroll, scrollTarget);
		}
		glidedScroll = scroll;

		int left = windowLeft();
		int top = windowTop();
		int right = left + windowWidth;
		int bottom = top + windowHeight;

		Ui.shadow(graphics, left, top, right, bottom);
		Ui.panel(graphics, left - 1, top - 1, right + 1, bottom + 1, COLOR_BORDER);
		Ui.panel(graphics, left, top, right, bottom, COLOR_WINDOW);
		// Üstten vuran hafif vurgu ışığı: düz siyah yerine derinliği olan bir yüzey
		graphics.fillGradient(left + 2, top + 2, right - 2, top + HEADER_GLOW_HEIGHT, Theme.accent() & 0x00FFFFFF | HEADER_GLOW_ALPHA << 24, 0);
		if (Theme.particles()) {
			Ui.particles(graphics, left + 2, top + 2, right - 2, bottom - 2, PARTICLE_COUNT, now, Theme.accent());
		}

		// Sürükleme alanı en önce eklenir: üstüne binen her düğme ondan önceliklidir
		regions.add(new ClickRegion(left, top, right, top + HEADER_HEIGHT, (clickX, button) -> draggingWindow = button == BUTTON_PRIMARY));

		drawSidebar(graphics, left + INSET, top + INSET, left + INSET + SIDEBAR_WIDTH, bottom - INSET, mouseX, mouseY);
		drawHeader(graphics, contentLeft(), top, contentRight(), mouseX, mouseY);
		drawContent(graphics, contentLeft(), listTop(), contentRight(), contentBottom(), mouseX, mouseY);

		// Widget'lar (arama kutusu) pencerenin üstüne çizilsin diye en sonda
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	// ---- Kenar çubuğu ----

	private void drawSidebar(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int mouseX, int mouseY) {
		Ui.bordered(graphics, left, top, right, bottom, COLOR_CARD_BORDER, COLOR_SIDEBAR);
		graphics.enableScissor(left, top, right, bottom);

		// Seçim hapı satırlardan önce çizilir: başka sekmeye geçince eski yerinden yenisine kayar
		int[] activeRow = activeRow();
		if (activeRow != null) {
			pillTop = glide(pillTop, activeRow[0] - top);
			pillHeight = glide(pillHeight, activeRow[1]);
			int pillTopY = top + Math.round(pillTop);
			int pillBottom = pillTopY + Math.round(pillHeight);
			Ui.bordered(graphics, left + 5, pillTopY + 1, right - 5, pillBottom - 1, Ui.blend(COLOR_CARD_BORDER, Theme.accent(), 0.35F), Theme.selected());
			graphics.fillGradient(left + 5, pillTopY + 4, left + 7, pillBottom - 4, Theme.accent(), Theme.accent2());
		} else {
			// Arama sırasında seçili satır yok; arama bitince hap yeni yerinde belirir
			pillTop = Float.NaN;
			pillHeight = Float.NaN;
		}

		// Marka: taç simgesi, iki renkli ad ve sürüm
		Ui.crown(graphics, left + 10, top + 9, Theme.accent());
		Component brand = Component.literal("Base").withStyle(ChatFormatting.BOLD)
				.append(Component.literal("Finder").withStyle(ChatFormatting.BOLD).withColor(Theme.accent() & 0xFFFFFF));
		graphics.text(font, brand, left + 24, top + 8, COLOR_TEXT, false);
		Ui.small(graphics, font, Lang.isEnglish() ? "< Glass menu" : "< Cam menü", left + 24, top + 19, Theme.accent());
		glassHit(left, top, right, top + BRAND_HEIGHT, this::showGlass);

		// Arama kutusu: kenar çubuğunda, kategorilerin üstünde
		int searchTop = top + BRAND_HEIGHT;
		boolean focused = searchBox.isFocused() && !query.isEmpty();
		Ui.bordered(graphics, left + 6, searchTop, right - 6, searchTop + SEARCH_HEIGHT,
				focused ? Ui.blend(COLOR_CARD_BORDER, Theme.accent(), 0.5F) : COLOR_CARD_BORDER, COLOR_CARD);
		Ui.magnifier(graphics, left + 11, searchTop + 4, COLOR_TEXT_DIM);
		searchBox.setX(left + 23);
		searchBox.setY(searchTop + 4);
		searchBox.setWidth(right - 6 - 4 - (left + 23));

		boolean searching = !query.isBlank();
		int y = searchTop + SEARCH_BLOCK;
		if (roomy()) {
			Ui.small(graphics, font, Lang.t("MODÜLLER"), left + 10, y + 4, COLOR_TEXT_FAINT);
		}
		y += sectionLabelHeight();
		int rowHeight = categoryHeight();
		for (Category category : Category.values()) {
			boolean active = !searching && view == View.CATEGORY && category == selected;
			int rowTop = y;
			drawSidebarRow(graphics, category, left, rowTop, right, rowHeight, active, mouseX, mouseY, category.label(),
					roomy() ? subtitle(category) : "", Integer.toString(modules.byCategory(category).size()),
					color -> Ui.icon(graphics, category, left + 12, rowTop + (rowHeight - ICON_SIZE) / 2, color),
					() -> openView(View.CATEGORY, category));
			y += rowHeight;
		}
		long favoriteCount = modules.all().stream().filter(Module::isFavorite).count();
		int favoritesTop = y;
		drawSidebarRow(graphics, View.FAVORITES, left, favoritesTop, right, rowHeight, !searching && view == View.FAVORITES, mouseX, mouseY,
				Lang.t("Favoriler"), roomy() ? Lang.t("Sık kullandıkların") : "", favoriteCount > 0 ? Long.toString(favoriteCount) : "",
				color -> Ui.star(graphics, left + 12, favoritesTop + (rowHeight - STAR_SIZE) / 2, true,
						view == View.FAVORITES && !searching ? COLOR_STAR : color),
				() -> openView(View.FAVORITES, selected));
		y += rowHeight + SECTION_GAP;

		graphics.fill(left + 10, y - SECTION_GAP / 2, right - 10, y - SECTION_GAP / 2 + 1, COLOR_HAIRLINE);
		if (roomy()) {
			Ui.small(graphics, font, Lang.t("GENEL"), left + 10, y + 4, COLOR_TEXT_FAINT);
		}
		y += sectionLabelHeight();
		y = drawGeneralRow(graphics, View.THEMES, Ui.General.THEME, Lang.t("Temalar"), left, y, right, searching, mouseX, mouseY);
		y = drawGeneralRow(graphics, View.CONFIGS, Ui.General.CONFIGS, Lang.t("Configler"), left, y, right, searching, mouseX, mouseY);
		y = drawGeneralRow(graphics, View.KEYBINDS, Ui.General.KEYBINDS, Lang.t("Tuşlar"), left, y, right, searching, mouseX, mouseY);
		y = drawGeneralRow(graphics, View.SETTINGS, Ui.General.SETTINGS, Lang.t("Ayarlar"), left, y, right, searching, mouseX, mouseY);
		y = drawGeneralRow(graphics, View.INFO, Ui.General.INFO, "Info", left, y, right, searching, mouseX, mouseY);

		// Durum kutusu: yer varsa kenar çubuğunun dibinde; açık modül sayısı
		int statusTop = bottom - 6 - STATUS_HEIGHT;
		if (statusTop >= y + 4) {
			Ui.bordered(graphics, left + 6, statusTop, right - 6, bottom - 6, COLOR_CARD_BORDER, COLOR_CARD);
			Ui.round(graphics, left + 12, statusTop + 8, left + 16, statusTop + 12, COLOR_ONLINE);
			graphics.text(font, Component.literal("BaseFinder").withStyle(ChatFormatting.BOLD), left + 21, statusTop + 5, COLOR_TEXT, false);
			long enabled = modules.all().stream().filter(Module::isEnabled).count();
			Ui.small(graphics, font, enabled + " / " + Lang.count(modules.all().size(), " modül açık"), left + 21, statusTop + 16, COLOR_TEXT_DIM);
		}
		graphics.disableScissor();
	}

	/** Kenar çubuğunda seçili satırın ekrandaki üstü ve yüksekliği; arama sürerken hiçbiri seçili değildir. */
	private int @Nullable [] activeRow() {
		if (!query.isBlank()) {
			return null;
		}
		return switch (view) {
			case CATEGORY -> new int[] {categoryTop() + selected.ordinal() * categoryHeight(), categoryHeight()};
			case FAVORITES -> new int[] {categoryTop() + Category.values().length * categoryHeight(), categoryHeight()};
			// Genel satırları Temalar, Configler, Tuşlar, Ayarlar, Info sırasıyla çizilir
			default -> new int[] {generalTop() + (view.ordinal() - View.THEMES.ordinal()) * generalHeight(), generalHeight()};
		};
	}

	/** Kayan bir değeri bu kare için hedefe yaklaştırır; yarım pikselden yakınsa hedefe oturtur. */
	private float glide(float current, float target) {
		if (Float.isNaN(current)) {
			return target;
		}
		float next = current + (target - current) * glideFactor;
		return Math.abs(target - next) < 0.5F ? target : next;
	}

	private double glide(double current, double target) {
		double next = current + (target - current) * glideFactor;
		return Math.abs(target - next) < 0.5 ? target : next;
	}

	/** index'inci kartın giriş animasyonundaki sağa kayması; animasyon bitince 0. */
	private int entranceShift(int index) {
		if (contentShownNanos == 0 || !Theme.animations()) {
			return 0;
		}
		float elapsed = (System.nanoTime() - contentShownNanos) / NANOS_PER_MILLI - Math.min(index, ENTRANCE_STAGGER_CAP) * ENTRANCE_STAGGER_MILLIS;
		float t = Mth.clamp(elapsed / ENTRANCE_MILLIS, 0.0F, 1.0F);
		float remaining = 1.0F - t;
		// Yavaşlayarak oturur (ease-out cubic)
		return Math.round(remaining * remaining * remaining * ENTRANCE_SHIFT);
	}

	private int drawGeneralRow(GuiGraphicsExtractor graphics, View target, Ui.General icon, String label, int left, int top, int right,
			boolean searching, int mouseX, int mouseY) {
		int height = generalHeight();
		drawSidebarRow(graphics, target, left, top, right, height, !searching && view == target, mouseX, mouseY, label, "", "",
				color -> Ui.icon(graphics, icon, left + 12, top + (height - ICON_SIZE) / 2, color),
				() -> openView(target, selected));
		return top + height;
	}

	private static String subtitle(Category category) {
		return switch (category) {
			case FINDER -> Lang.t("Base, depo ve iz bulma");
			case RENDER -> Lang.t("Daha çok gör, daha az kas");
			case COMBAT -> Lang.t("Kristal PvP ve savaş");
			case MISC -> Lang.t("Kolaylıklar ve otomasyon");
		};
	}

	@FunctionalInterface
	private interface IconPainter {
		void paint(int color);
	}

	/**
	 * Kenar çubuğundaki tek satır: simge, ad (varsa altında soluk tarif) ve sağda soluk sayı. Seçiliyse yuvarlak dolgulu
	 * hap ve vurgu renkli simge; değilse sadece fare üzerindeyken hafifçe aydınlanır.
	 */
	private void drawSidebarRow(GuiGraphicsExtractor graphics, Object key, int left, int top, int right, int height, boolean active,
			int mouseX, int mouseY, String label, String subtitle, String count, IconPainter icon, Runnable onClick) {
		int bottom = top + height;
		float hover = animate(hoverProgress, key, isHovered(mouseX, mouseY, left, top, right, bottom));
		// Seçiliyse hap zaten altında (bkz. drawSidebar)
		if (!active && hover > 0.0F) {
			Ui.round(graphics, left + 5, top + 1, right - 5, bottom - 1, Ui.fade(COLOR_CARD_HOVER, hover));
		}
		int textColor = active ? COLOR_TEXT : Ui.blend(COLOR_TEXT_DIM, COLOR_TEXT, hover);
		icon.paint(active ? Theme.accent() : textColor);
		if (subtitle.isEmpty()) {
			graphics.text(font, label, left + 26, top + (height - 8) / 2, textColor, false);
		} else {
			graphics.text(font, label, left + 26, top + 3, textColor, false);
			Ui.small(graphics, font, subtitle, left + 26, top + 14, active ? COLOR_TEXT_DIM : COLOR_TEXT_FAINT);
		}
		if (!count.isEmpty()) {
			Ui.small(graphics, font, count, right - 11 - Ui.smallWidth(font, count), top + (height - 6) / 2, active ? COLOR_TEXT_DIM : COLOR_TEXT_FAINT);
		}
		regions.add(new ClickRegion(left, top, right, bottom, (clickX, button) -> {
			if (button == BUTTON_PRIMARY) {
				onClick.run();
			}
		}));
	}

	private void openView(View target, Category category) {
		if (target != view || category != selected) {
			contentShownNanos = System.nanoTime();
		}
		view = target;
		selected = category;
		expanded = null;
		scroll = 0;
		resetAnimations();
		searchBox.setValue("");
		if (target == View.CONFIGS) {
			profileCache = config.listProfiles();
		}
	}

	/** Kartın ayarlarını açar ya da kapatır; açılan kart listenin üstüne kaydırılır ki ayarlar görünür alanda başlasın. */
	private void toggleExpanded(Module module) {
		if (expanded == module) {
			expanded = null;
			return;
		}
		expanded = module;
		grid = false;
		int index = visibleModules().indexOf(module);
		scroll = Math.max(0, index) * (CARD_HEIGHT + CARD_GAP);
		resetAnimations();
	}

	private @Nullable ThemeModule themeModule() {
		for (Module module : modules.all()) {
			if (module instanceof ThemeModule theme) {
				return theme;
			}
		}
		return null;
	}

	// ---- İçerik başlığı ----

	/** Büyük başlık (vurgulu ilk kelime + düz ikinci kelime), altında sayaç; modül sayfalarında sağda liste/ızgara seçimi. */
	private void drawHeader(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		String[] title = title();
		Component heading = Component.literal(title[0]).withStyle(ChatFormatting.BOLD).withColor(Theme.accent() & 0xFFFFFF)
				.append(Component.literal(" " + title[1]).withStyle(ChatFormatting.BOLD).withColor(COLOR_TEXT & 0xFFFFFF));
		boolean moduleView = isModuleView();
		int discordLeft = discordLeft(right);
		int titleRight = discordLeft;
		// Başlık büyük yazılır ama sağdaki düğmelere taşmaz: sığmazsa küçülür
		float scale = Math.min(TITLE_SCALE, (float) (titleRight - 8 - left) / Math.max(1, font.width(heading)));
		graphics.pose().pushMatrix();
		graphics.pose().translate(left, top + 9);
		graphics.pose().scale(scale, scale);
		graphics.text(font, heading, 0, 0, COLOR_TEXT, false);
		graphics.pose().popMatrix();

		String subtitle;
		int subtitleColor = COLOR_TEXT_DIM;
		if (bindingModule != null || bindingMenu) {
			subtitle = (bindingMenu ? Lang.t("Menü") : bindingModule.name()) + Lang.t(" için bir tuşa bas  ·  Esc: tuşu kaldır");
			subtitleColor = Theme.accent();
		} else {
			subtitle = subtitle();
		}
		Ui.small(graphics, font, subtitle, left, top + 26, subtitleColor);

		int discordTop = top + 9;
		int discordRight = discordLeft + buttonWidth(DISCORD_LABEL);
		boolean discordHovered = isHovered(mouseX, mouseY, discordLeft, discordTop, discordRight, discordTop + BUTTON_HEIGHT);
		Ui.bordered(graphics, discordLeft, discordTop, discordRight, discordTop + BUTTON_HEIGHT, COLOR_DISCORD,
				discordHovered ? Ui.blend(COLOR_DISCORD, COLOR_KNOB, 0.15F) : COLOR_DISCORD);
		graphics.text(font, DISCORD_LABEL, discordLeft + 7, discordTop + 3, COLOR_KNOB, false);
		regions.add(new ClickRegion(discordLeft, discordTop, discordRight, discordTop + BUTTON_HEIGHT, (clickX, button) -> {
			if (button == BUTTON_PRIMARY) {
				DiscordInvite.open(this);
			}
		}));

		if (moduleView) {
			// Liste / ızgara seçimi: seçili olan vurgu renginde
			int gridLeft = right - 12;
			int listLeft = gridLeft - 16;
			int iconTop = top + 12;
			Ui.viewIcon(graphics, false, listLeft, iconTop, grid ? COLOR_TEXT_FAINT : Theme.accent());
			Ui.viewIcon(graphics, true, gridLeft, iconTop, grid ? Theme.accent() : COLOR_TEXT_FAINT);
			regions.add(new ClickRegion(listLeft - 3, iconTop - 3, listLeft + 11, iconTop + 11, (clickX, button) -> grid = false));
			regions.add(new ClickRegion(gridLeft - 3, iconTop - 3, gridLeft + 11, iconTop + 11, (clickX, button) -> {
				grid = true;
				expanded = null;
				scroll = 0;
			}));
		}
	}

	private boolean isModuleView() {
		return !query.isBlank() || view == View.CATEGORY || view == View.FAVORITES;
	}

	/** Başlığın iki parçası: vurgulu kısım ve düz kısım ("Bulucu" + "Modülleri"). */
	private String[] title() {
		if (!query.isBlank()) {
			return new String[] {Lang.t("Arama"), Lang.t("Sonuçları")};
		}
		return switch (view) {
			case CATEGORY -> new String[] {selected.label(), Lang.t("Modülleri")};
			case FAVORITES -> new String[] {Lang.t("Favori"), Lang.t("Modüller")};
			case THEMES -> new String[] {Lang.t("Renk"), Lang.t("Temaları")};
			case CONFIGS -> new String[] {"Config", Lang.t("Profilleri")};
			case KEYBINDS -> new String[] {Lang.t("Tuş"), Lang.t("Atamaları")};
			case SETTINGS -> new String[] {Lang.t("Arayüz"), Lang.t("Ayarları")};
			case INFO -> new String[] {Lang.t("Nasıl"), Lang.t("Çalışır?")};
		};
	}

	private String subtitle() {
		if (!isModuleView()) {
			return switch (view) {
				case THEMES -> Lang.t("Bir renk hikâyesi seç  ·  ") + (ThemePresets.COUNT - 1) + Lang.t(" hazır tema");
				case CONFIGS -> Lang.t("Ayar setlerini kaydet ve tek tıkla yükle  ·  ") + Lang.count(profileCache.size(), " profil");
				case KEYBINDS -> modules.all().stream().filter(module -> !module.keyMapping().isUnbound()).count() + Lang.t(" tuş atanmış");
				case INFO -> modules.all().size() + Lang.t(" modülün ayrıntılı açıklaması");
				default -> Lang.t("Menü, görünüm ve bilgiler");
			};
		}
		List<Module> shown = visibleModules();
		long enabled = shown.stream().filter(Module::isEnabled).count();
		return Lang.count(shown.size(), " modül  ·  ") + enabled + Lang.t(" açık");
	}

	private List<Module> visibleModules() {
		if (!query.isBlank()) {
			String needle = fold(query.trim());
			return modules.all().stream().filter(module -> matches(module, needle)).toList();
		}
		return switch (view) {
			case FAVORITES -> modules.all().stream().filter(Module::isFavorite).toList();
			case KEYBINDS -> modules.all();
			default -> modules.byCategory(selected);
		};
	}

	/**
	 * Arama sadece modül adına değil açıklamasına ve ayar adlarına da bakar: "menzil" ya da "renk" yazınca o ayarı
	 * taşıyan modüller çıkar; ayarın hangi modülde olduğunu hatırlamak gerekmez.
	 */
	/** Testler için: arama kutusuna bu metin yazılınca modül listede çıkar mı? */
	public static boolean searchMatches(Module module, String query) {
		return matches(module, fold(query.trim()));
	}

	private static boolean matches(Module module, String needle) {
		if (fold(module.name()).contains(needle) || fold(module.description()).contains(needle)) {
			return true;
		}
		// Öbür dildeki ad ve kimlik de sayılır: "auto totem" yazan Türkçe arayüzde Otomatik Totem'i bulsun
		String names = fold(module.searchNames());
		if (names.contains(needle) || names.replace(" ", "").contains(needle.replace(" ", ""))) {
			return true;
		}
		for (Setting<?> setting : module.settings()) {
			if (fold(setting.name()).contains(needle)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Aramada karşılaştırılacak hale getirir: küçük harfe çevirir ve Türkçe'nin dört i'sini (I, İ, ı, i) tek harfe indirir.
	 * Dilden bağımsız küçültme "I"yı "i", "İ"yi ise "i" + nokta işareti yapar; "ışık" yazan kullanıcı "Işık"ı bulamazdı.
	 */
	private static String fold(String text) {
		return text.replace('İ', 'i').replace('I', 'i').replace('ı', 'i').toLowerCase(Locale.ROOT);
	}

	// ---- İçerik ----

	private void drawContent(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int mouseX, int mouseY) {
		viewTop = top;
		viewBottom = bottom;
		graphics.enableScissor(left - 1, top, right + 1, bottom);

		int y = top - (int) scroll;
		int end;
		if (isModuleView()) {
			end = grid ? drawGrid(graphics, left, y, right, mouseX, mouseY) : drawList(graphics, left, y, right, mouseX, mouseY);
		} else {
			end = switch (view) {
				case THEMES -> drawThemes(graphics, left, y, right, mouseX, mouseY);
				case CONFIGS -> drawConfigs(graphics, left, y, right, mouseX, mouseY);
				case KEYBINDS -> drawKeybinds(graphics, left, y, right, mouseX, mouseY);
				case INFO -> drawInfo(graphics, left, y, right, mouseX, mouseY);
				default -> drawSettingsPage(graphics, left, y, right, mouseX, mouseY);
			};
		}

		graphics.disableScissor();

		int contentHeight = Math.max(0, end - (top - (int) scroll));
		maxScroll = Math.max(0, contentHeight - (bottom - top));
		scroll = Mth.clamp(scroll, 0, maxScroll);
		if (maxScroll > 0) {
			// Kaydırma çubuğu: içerik/görünen alan oranı kadar uzunlukta
			int trackHeight = bottom - top;
			int thumbHeight = Math.max(12, trackHeight * trackHeight / contentHeight);
			int thumbTop = top + (int) ((trackHeight - thumbHeight) * (scroll / maxScroll));
			graphics.fill(right + 4, thumbTop + 1, right + 6, thumbTop + thumbHeight - 1, Theme.scrollbar());
		}
	}

	/** Modül kartları alt alta; ayarları açık kartın altında ayar paneli. @return içeriğin alt kenarı */
	private int drawList(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		List<Module> visible = visibleModules();
		if (visible.isEmpty()) {
			String empty = view == View.FAVORITES && query.isBlank() ? Lang.t("Henüz favori yok: bir kartın yıldızına tıkla") : Lang.t("Sonuç yok");
			graphics.text(font, empty, left + 4, top + 6, COLOR_TEXT_DIM, false);
			return top;
		}
		int y = top;
		for (int i = 0; i < visible.size(); i++) {
			Module module = visible.get(i);
			int shift = entranceShift(i);
			y = drawCard(graphics, module, left + shift, y, right + shift, mouseX, mouseY);
			if (module == expanded) {
				y = drawSettingsPanel(graphics, module, left, y + LIST_OFFSET, right, mouseX, mouseY);
			}
			y += CARD_GAP;
		}
		return y - CARD_GAP;
	}

	/**
	 * Izgara görünümü: modüller iki ya da üç sütunlu kutucuklar. Sol tık açar/kapatır; sağ tık listeye geçip
	 * modülün ayarlarını açar.
	 */
	private int drawGrid(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		List<Module> visible = visibleModules();
		int columns = right - left >= 420 ? 3 : 2;
		int tileWidth = (right - left - TILE_GAP * (columns - 1)) / columns;
		for (int i = 0; i < visible.size(); i++) {
			Module module = visible.get(i);
			int tileLeft = left + (i % columns) * (tileWidth + TILE_GAP) + entranceShift(i);
			int tileTop = top + (i / columns) * (TILE_HEIGHT + TILE_GAP);
			int tileRight = tileLeft + tileWidth;
			int tileBottom = tileTop + TILE_HEIGHT;
			boolean hovered = isHoveredInView(mouseX, mouseY, tileLeft, tileTop, tileRight, tileBottom);
			float hover = animate(hoverProgress, module, hovered);
			Ui.bordered(graphics, tileLeft, tileTop, tileRight, tileBottom, Ui.blend(COLOR_CARD_BORDER, COLOR_TRACK, hover),
					Ui.blend(COLOR_CARD, COLOR_CARD_HOVER, hover));
			if (module.isEnabled()) {
				graphics.fillGradient(tileLeft + 1, tileTop + 1, tileRight - 1, tileBottom - 1, Theme.glowTop(), Theme.glowBottom());
				graphics.fillGradient(tileLeft + 1, tileTop + 6, tileLeft + 3, tileBottom - 6, Theme.accent(), Theme.accent2());
			}
			Component name = Component.literal(fit(module.name(), tileWidth - 20)).withStyle(ChatFormatting.BOLD);
			graphics.text(font, name, tileLeft + 9, tileTop + 7, COLOR_TEXT, false);
			Ui.small(graphics, font, fitSmall(module.description(), tileWidth - 18), tileLeft + 9, tileTop + 19, COLOR_TEXT_DIM);
			if (!module.keyMapping().isUnbound()) {
				String key = module.keyMapping().getTranslatedKeyMessage().getString();
				Ui.round(graphics, tileLeft + 8, tileBottom - 13, tileLeft + 14 + Ui.smallWidth(font, key), tileBottom - 4, COLOR_CHIP);
				Ui.small(graphics, font, key, tileLeft + 11, tileBottom - 11, COLOR_TEXT_DIM);
			}
			drawSwitch(graphics, module, tileRight - 8 - SWITCH_WIDTH, tileBottom - 7 - SWITCH_HEIGHT, module.isEnabled());
			addContentRegion(tileLeft, tileTop, tileRight, tileBottom, (clickX, button) -> {
				if (button == BUTTON_PRIMARY) {
					modules.toggle(module);
				} else if (button == BUTTON_SECONDARY) {
					toggleExpanded(module);
				} else if (button == BUTTON_MIDDLE) {
					bindingModule = module;
				}
			});
		}
		int rows = (visible.size() + columns - 1) / columns;
		return top + Math.max(0, rows * (TILE_HEIGHT + TILE_GAP) - TILE_GAP);
	}

	/**
	 * Modül kartı: kalın ad (ve varsa tuş rozeti), altında soluk açıklama, sağda "›" oku ve anahtar.
	 * Açık modülün kartının solunda vurgu şeridi durur; ayarları açıksa ok aşağı bakar.
	 *
	 * @return kartın alt kenarının y'si
	 */
	private int drawCard(GuiGraphicsExtractor graphics, Module module, int left, int top, int right, int mouseX, int mouseY) {
		int bottom = top + CARD_HEIGHT;
		boolean open = module == expanded;
		boolean hovered = isHoveredInView(mouseX, mouseY, left, top, right, bottom);
		// Üzerine gelince kart aniden değil, kısa bir geçişle aydınlanır
		float hover = animate(hoverProgress, module, hovered || open);
		Ui.bordered(graphics, left, top, right, bottom, open ? Ui.blend(COLOR_CARD_BORDER, Theme.accent(), 0.4F) : Ui.blend(COLOR_CARD_BORDER, COLOR_TRACK, hover),
				Ui.blend(COLOR_CARD, COLOR_CARD_HOVER, hover));
		if (module.isEnabled()) {
			graphics.fillGradient(left + 1, top + 1, right - 1, bottom - 1, Theme.glowTop(), Theme.glowBottom());
			graphics.fillGradient(left + 1, top + 5, left + 3, bottom - 5, Theme.accent(), Theme.accent2());
		}

		Component name = Component.literal(module.name()).withStyle(ChatFormatting.BOLD);
		graphics.text(font, name, left + 12, top + 7, COLOR_TEXT, false);
		// Tuş rozeti: atanmış tuş küçük bir etiket içinde durur; tuşu olmayan modülde hiçbir şey çizilmez
		boolean binding = module == bindingModule;
		if (binding || !module.keyMapping().isUnbound()) {
			String key = binding ? Lang.t("tuşa bas") : module.keyMapping().getTranslatedKeyMessage().getString();
			int chipLeft = left + 17 + font.width(name);
			int chipRight = chipLeft + Ui.smallWidth(font, key) + CHIP_PADDING * 2;
			Ui.round(graphics, chipLeft, top + 6, chipRight, top + 6 + CHIP_HEIGHT, binding ? Theme.accent() : COLOR_CHIP);
			Ui.small(graphics, font, key, chipLeft + CHIP_PADDING, top + 8, binding ? Theme.onAccent() : COLOR_TEXT_DIM);
		}

		int switchLeft = right - 12 - SWITCH_WIDTH;
		int chevronLeft = switchLeft - 16;
		Ui.small(graphics, font, fitSmall(module.description(), chevronLeft - left - 30), left + 12, top + 19, COLOR_TEXT_DIM);

		drawSwitch(graphics, module, switchLeft, top + (CARD_HEIGHT - SWITCH_HEIGHT) / 2, module.isEnabled());
		Ui.chevron(graphics, chevronLeft, top + (CARD_HEIGHT - 5) / 2, open, open ? Theme.accent() : hovered ? COLOR_TEXT : COLOR_TEXT_DIM);

		RegionAction cardAction = (clickX, button) -> {
			if (button == BUTTON_PRIMARY) {
				modules.toggle(module);
			} else if (button == BUTTON_SECONDARY) {
				toggleExpanded(module);
			} else if (button == BUTTON_MIDDLE) {
				bindingModule = module;
			}
		};
		addContentRegion(left, top, right, bottom, cardAction);
		// Ok, kartın içinde ayrı bir düğme: sol tık ayarları açar/kapatır (kartın geri kalanı modülü açar/kapatır)
		addContentRegion(chevronLeft - 5, top, switchLeft - 2, bottom, (clickX, button) -> {
			if (button == BUTTON_PRIMARY) {
				toggleExpanded(module);
			} else {
				cardAction.click(clickX, button);
			}
		});

		// Favori yıldızı: favoriyse hep dolu görünür, değilse sadece kartın üzerindeyken boş olarak belirir.
		// Alanı karttan sonra eklenir: üst üste binen alanlardan sonuncusu geçerlidir, yıldıza tıklamak modülü açmaz
		int starLeft = chevronLeft - 16;
		int starTop = top + (CARD_HEIGHT - STAR_SIZE) / 2;
		if (module.isFavorite() || hovered) {
			Ui.star(graphics, starLeft, starTop, module.isFavorite(), module.isFavorite() ? COLOR_STAR : COLOR_TEXT_FAINT);
		}
		addContentRegion(starLeft - 2, starTop - 2, starLeft + STAR_SIZE + 2, starTop + STAR_SIZE + 2, (clickX, button) -> {
			if (button == BUTTON_PRIMARY) {
				module.setFavorite(!module.isFavorite());
				onSettingChanged.run();
			} else {
				cardAction.click(clickX, button);
			}
		});
		return bottom;
	}

	/** Kartın altındaki ayar paneli: önce tuş satırı, sonra her ayar için açıklamalı bir satır. @return panelin alt kenarı */
	private int drawSettingsPanel(GuiGraphicsExtractor graphics, Module module, int left, int top, int right, int mouseX, int mouseY) {
		int rowCount = 1 + module.settings().size();
		int bottom = top + rowCount * SETTING_HEIGHT;
		Ui.bordered(graphics, left, top, right, bottom, COLOR_CARD_BORDER, COLOR_CARD);
		// Panelin solunda vurgu şeridi: panelin üstteki karta ait olduğu görülsün
		graphics.fillGradient(left + 1, top + 4, left + 2, bottom - 4, Theme.accent(), Theme.accent2());
		drawBindRow(graphics, module, left, top, right, mouseX, mouseY);
		int y = top + SETTING_HEIGHT;
		for (Setting<?> setting : module.settings()) {
			graphics.fill(left + ROW_PADDING, y, right - ROW_PADDING, y + 1, COLOR_HAIRLINE);
			drawSetting(graphics, setting, left, y, right, mouseX, mouseY);
			y += SETTING_HEIGHT;
		}
		return bottom;
	}

	/** Tuş satırı: sağdaki kutuda atanmış tuş; tıklayınca bir sonraki tuş basışı atanır. */
	private void drawBindRow(GuiGraphicsExtractor graphics, Module module, int left, int top, int right, int mouseX, int mouseY) {
		int bottom = top + SETTING_HEIGHT;
		if (isHoveredInView(mouseX, mouseY, left, top, right, bottom)) {
			graphics.fill(left + 1, top + 1, right - 1, bottom, COLOR_HOVER);
		}
		graphics.text(font, Lang.t("Tuş"), left + ROW_PADDING, top + 5, COLOR_TEXT, false);
		boolean binding = module == bindingModule;
		String key = binding ? Lang.t("tuşa bas...") : module.keyMapping().isUnbound() ? Lang.t("Yok") : module.keyMapping().getTranslatedKeyMessage().getString();
		int boxLeft = drawKeyBox(graphics, key, binding, module.keyMapping().isUnbound(), right - ROW_PADDING, top);
		Ui.small(graphics, font, fitSmall(Lang.t("Açma/kapama tuşu  ·  orta tık: kaldır"), boxLeft - 8 - left - ROW_PADDING),
				left + ROW_PADDING, top + 16, COLOR_TEXT_DIM);
		addContentRegion(left, top, right, bottom, (clickX, button) -> {
			if (button == BUTTON_PRIMARY) {
				bindingModule = module;
			} else if (button == BUTTON_MIDDLE) {
				bindKey(module.keyMapping(), InputConstants.UNKNOWN);
			}
		});
	}

	/**
	 * Sağ kenarı verilen x'te duran tuş kutusu.
	 *
	 * @return kutunun sol kenarı
	 */
	private int drawKeyBox(GuiGraphicsExtractor graphics, String key, boolean binding, boolean unbound, int right, int rowTop) {
		int boxWidth = Math.max(40, font.width(key) + 14);
		int boxTop = rowTop + (SETTING_HEIGHT - 14) / 2;
		Ui.bordered(graphics, right - boxWidth, boxTop, right, boxTop + 14, binding ? Theme.accent() : COLOR_CARD_BORDER, binding ? Theme.selected() : COLOR_SIDEBAR);
		graphics.text(font, key, right - boxWidth + (boxWidth - font.width(key)) / 2, boxTop + 3,
				binding ? Theme.accent() : unbound ? COLOR_TEXT_FAINT : COLOR_TEXT, false);
		return right - boxWidth;
	}

	// ---- Genel sayfalar ----

	private int themeColumns() {
		int width = contentRight() - contentLeft();
		return glass.active ? glassWidth() >= 550 ? 4 : 3 : width >= 420 ? 3 : 2;
	}

	/** Temalar: hazır tema kartları (ad, tarif, renk noktaları) ve altında özel renkler ile görünüm ayarları. */
	private int drawThemes(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		ThemeModule theme = themeModule();
		int columns = themeColumns();
		int cardWidth = (right - left - TILE_GAP * (columns - 1)) / columns;
		int count = ThemePresets.COUNT;
		for (int i = 0; i < count; i++) {
			// Kart sırası kayıtlı tema numarasından bağımsızdır.
			int index = glass.active ? (i == 0 ? ThemePresets.GOLD : i == 1 ? ThemePresets.CUSTOM : i - 2) : i;
			boolean custom = index == ThemePresets.CUSTOM;
			ThemePresets.Preset preset = custom ? null : ThemePresets.preset(index);
			int accent = custom ? (theme == null ? Theme.DEFAULT_ACCENT : theme.customAccent()) : preset.accent();
			int accent2 = custom ? (theme == null ? Theme.DEFAULT_ACCENT_2 : theme.customAccent2()) : preset.accent2();
			int cardLeft = left + (i % columns) * (cardWidth + TILE_GAP);
			int cardTop = top + (i / columns) * (THEME_CARD_HEIGHT + TILE_GAP);
			int cardRight = cardLeft + cardWidth;
			int cardBottom = cardTop + THEME_CARD_HEIGHT;
			boolean active = theme != null && theme.isEnabled() && theme.presetIndex() == index;
			boolean hovered = isHoveredInView(mouseX, mouseY, cardLeft, cardTop, cardRight, cardBottom);
			// Kartın zemini temanın kendi renginden çok hafif bir geçiş: tema seçmeden önce havası görülür
			Ui.bordered(graphics, cardLeft, cardTop, cardRight, cardBottom, active ? accent : hovered ? COLOR_TRACK : COLOR_CARD_BORDER, COLOR_CARD);
			Smooth.round(graphics, cardLeft, cardTop, cardRight, cardBottom, 4,
					accent & 0x00FFFFFF | 0x22000000, accent2 & 0x00FFFFFF | 0x08000000);
			graphics.text(font, Component.literal(custom ? Lang.t("Özel") : Lang.t(preset.name())).withStyle(ChatFormatting.BOLD), cardLeft + 9, cardTop + 7, COLOR_TEXT, false);
			Ui.small(graphics, font, fitSmall(custom ? Lang.t("Kendi renklerin (aşağıda)") : Lang.t(preset.subtitle()), cardWidth - 18), cardLeft + 9, cardTop + 19, COLOR_TEXT_DIM);
			Ui.round(graphics, cardLeft + 9, cardBottom - 13, cardLeft + 15, cardBottom - 7, accent);
			Ui.round(graphics, cardLeft + 18, cardBottom - 13, cardLeft + 24, cardBottom - 7, COLOR_SIDEBAR);
			Ui.round(graphics, cardLeft + 27, cardBottom - 13, cardLeft + 33, cardBottom - 7, accent2);
			if (active) {
				String label = Lang.t("Aktif");
				int chipRight = cardRight - 7;
				int chipLeft = chipRight - Ui.smallWidth(font, label) - CHIP_PADDING * 2;
				Ui.round(graphics, chipLeft, cardTop + 6, chipRight, cardTop + 6 + CHIP_HEIGHT, accent);
				Ui.small(graphics, font, label, chipLeft + CHIP_PADDING, cardTop + 8, Theme.onAccent());
			}
			addContentRegion(cardLeft, cardTop, cardRight, cardBottom, (clickX, button) -> {
				if (button == BUTTON_PRIMARY && theme != null) {
					theme.selectPreset(index);
					if (!theme.isEnabled()) {
						modules.toggle(theme);
					}
					onSettingChanged.run();
				}
			});
		}
		int y = top + ((count + columns - 1) / columns) * (THEME_CARD_HEIGHT + TILE_GAP) + 4;
		if (theme == null) {
			return y;
		}
		y = drawSectionTitle(graphics, Lang.t("Özelleştir"), left, y);
		return drawSettingBlock(graphics, theme, List.of("accent", "accent2", "backdrop", "animations", "particles", "smoothfont"), left, y, right, mouseX, mouseY);
	}

	/** Configler: üstte "Yeni profil" ve "Klasörü aç", altında kayıtlı profil kartları (Uygula, Kaydet, Sil). */
	private int drawConfigs(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		int x = drawButton(graphics, Lang.t("+ Yeni profil"), left, top, true, false, mouseX, mouseY, this::createProfile);
		drawButton(graphics, Lang.t("Klasörü aç"), x + 6, top, false, false, mouseX, mouseY,
				() -> Blaze3D.openPath(config.profileDirectory().toFile().exists() ? config.profileDirectory() : config.profileDirectory().getParent()));
		int y = top + TOOLBAR_HEIGHT + 6;
		if (profileCache.isEmpty()) {
			graphics.text(font, Lang.t("Henüz profil yok"), left + 4, y + 4, COLOR_TEXT_DIM, false);
			Ui.small(graphics, font, Lang.t("\"+ Yeni profil\" şu anki modülleri ve ayarları bir adla kaydeder."), left + 4, y + 16, COLOR_TEXT_FAINT);
			return y + 26;
		}
		long now = System.currentTimeMillis();
		for (ConfigManager.Profile profile : profileCache) {
			int bottom = y + PROFILE_HEIGHT;
			boolean hovered = isHoveredInView(mouseX, mouseY, left, y, right, bottom);
			Ui.bordered(graphics, left, y, right, bottom, hovered ? COLOR_TRACK : COLOR_CARD_BORDER, hovered ? COLOR_CARD_HOVER : COLOR_CARD);
			boolean confirming = profile.name().equals(pendingDelete) && now < pendingDeleteUntil;
			int buttonTop = y + (PROFILE_HEIGHT - BUTTON_HEIGHT) / 2;
			int deleteLeft = right - 10 - buttonWidth(confirming ? Lang.t("Emin misin?") : Lang.t("Sil"));
			drawButton(graphics, confirming ? Lang.t("Emin misin?") : Lang.t("Sil"), deleteLeft, buttonTop, false, true, mouseX, mouseY, () -> deleteProfile(profile));
			int saveLeft = deleteLeft - 6 - buttonWidth(Lang.t("Kaydet"));
			drawButton(graphics, Lang.t("Kaydet"), saveLeft, buttonTop, false, false, mouseX, mouseY, () -> {
				config.saveProfile(profile.name());
				Toasts.show("Config", profile.name() + Lang.t(" güncellendi"), Theme.accent());
				profileCache = config.listProfiles();
			});
			int applyLeft = saveLeft - 6 - buttonWidth(Lang.t("Uygula"));
			// Ad ve bilgi satırı düğmelerin soluna kadar: dar pencerede kısaltılır, düğmelerin altına girmez
			int textWidth = applyLeft - 8 - left - 10;
			graphics.text(font, Component.literal(fit(profile.name(), textWidth)).withStyle(ChatFormatting.BOLD), left + 10, y + 8, COLOR_TEXT, false);
			Ui.small(graphics, font, fitSmall(Lang.count(profile.enabledModules(), " açık modül  ·  ") + dateFormat.format(new Date(profile.modifiedMillis())), textWidth),
					left + 10, y + 22, COLOR_TEXT_DIM);
			drawButton(graphics, Lang.t("Uygula"), applyLeft, buttonTop, true, false, mouseX, mouseY, () -> {
				if (config.applyProfile(profile)) {
					Toasts.show("Config", profile.name() + Lang.t(" yüklendi"), Theme.accent());
					resetAnimations();
				}
			});
			y = bottom + CARD_GAP;
		}
		return y - CARD_GAP;
	}

	private void createProfile() {
		StringSetting name = new StringSetting("name", "Profil adı", "", 32);
		minecraft.gui.setScreen(new TextInputScreen(this, name, () -> {
			if (config.saveProfile(name.get())) {
				Toasts.show("Config", name.get().trim() + Lang.t(" kaydedildi"), Theme.accent());
			}
			profileCache = config.listProfiles();
		}));
	}

	/** Silme iki adımlıdır: ilk tıklama "Emin misin?" der, birkaç saniye içinde ikinci tıklama siler. */
	private void deleteProfile(ConfigManager.Profile profile) {
		long now = System.currentTimeMillis();
		if (profile.name().equals(pendingDelete) && now < pendingDeleteUntil) {
			config.deleteProfile(profile);
			pendingDelete = null;
			profileCache = config.listProfiles();
			return;
		}
		pendingDelete = profile.name();
		pendingDeleteUntil = now + CONFIRM_MILLIS;
	}

	/** Ayarlar: menü tuşu ve tercih edilen arayüz, görünüm ayarları, bilgi. */
	private int drawSettingsPage(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		ThemeModule theme = themeModule();
		int y = drawSectionTitle(graphics, Lang.t("Genel"), left, top);
		int rowsTop = y;
		int rows = theme == null ? 1 : 3;
		Ui.bordered(graphics, left, rowsTop, right, rowsTop + rows * SETTING_HEIGHT, COLOR_CARD_BORDER, COLOR_CARD);
		// Menü tuşu satırı: bu ekranı açan tuş
		int bottom = rowsTop + SETTING_HEIGHT;
		if (isHoveredInView(mouseX, mouseY, left, rowsTop, right, bottom)) {
			graphics.fill(left + 1, rowsTop + 1, right - 1, bottom, COLOR_HOVER);
		}
		graphics.text(font, Lang.t("Menü tuşu"), left + ROW_PADDING, rowsTop + 5, COLOR_TEXT, false);
		String key = bindingMenu ? Lang.t("tuşa bas...") : openKey.getTranslatedKeyMessage().getString();
		int boxLeft = drawKeyBox(graphics, key, bindingMenu, openKey.isUnbound(), right - ROW_PADDING, rowsTop);
		Ui.small(graphics, font, fitSmall(Lang.t("Bu menüyü açan ve kapatan tuş"), boxLeft - 8 - left - ROW_PADDING), left + ROW_PADDING, rowsTop + 16, COLOR_TEXT_DIM);
		addContentRegion(left, rowsTop, right, bottom, (clickX, button) -> {
			if (button == BUTTON_PRIMARY) {
				bindingMenu = true;
			}
		});
		y = bottom;
		if (theme != null) {
			graphics.fill(left + ROW_PADDING, y, right - ROW_PADDING, y + 1, COLOR_HAIRLINE);
			drawSetting(graphics, findSetting(theme, "preferpanels"), left, y, right, mouseX, mouseY);
			y += SETTING_HEIGHT;
			graphics.fill(left + ROW_PADDING, y, right - ROW_PADDING, y + 1, COLOR_HAIRLINE);
			drawSetting(graphics, findSetting(theme, "language"), left, y, right, mouseX, mouseY);
			y += SETTING_HEIGHT;
		}
		y += 6;
		int buttonRight = left;
		if (alternate != null) {
			buttonRight = drawButton(graphics, Lang.t("Panel arayüzüne geç"), left, y, true, false, mouseX, mouseY, () -> minecraft.gui.setScreen(alternate)) + 6;
		}
		String hudLabel = Lang.t("HUD düzenleyiciyi aç");
		// Dar pencerede (ya da geniş yazı tipinde) yan yana sığmazsa ikinci düğme alt satıra iner
		if (buttonRight + buttonWidth(hudLabel) > right) {
			buttonRight = left;
			y += TOOLBAR_HEIGHT;
		}
		drawButton(graphics, hudLabel, buttonRight, y, false, false, mouseX, mouseY, () -> minecraft.gui.setScreen(new HudEditorScreen(this)));
		y += TOOLBAR_HEIGHT + 4;

		if (theme != null) {
			y = drawSectionTitle(graphics, Lang.t("Görünüm"), left, y + 4);
			y = drawSettingBlock(graphics, theme, List.of("backdrop", "animations", "particles", "smoothfont"), left, y, right, mouseX, mouseY);
		}

		y = drawSectionTitle(graphics, Lang.t("Bilgi"), left, y + 10);
		long enabled = modules.all().stream().filter(Module::isEnabled).count();
		Ui.small(graphics, font, "BaseFinder 1.0.3  ·  " + modules.all().size() + Lang.t(" modül, ") + enabled + Lang.t(" açık"), left + 4, y + 2, COLOR_TEXT_DIM);
		Ui.small(graphics, font, Lang.t("Ayarlar config/basefinder.properties, profiller config/basefinder/profiles içinde."), left + 4, y + 12, COLOR_TEXT_FAINT);
		return y + 22;
	}

	/** Bölüm başlığı: solunda vurgu çizgisi olan küçük büyük harfli yazı. @return başlığın altındaki y */
	private int drawSectionTitle(GuiGraphicsExtractor graphics, String title, int left, int top) {
		graphics.fill(left, top + 1, left + 2, top + 9, Theme.accent());
		Ui.small(graphics, font, title.toUpperCase(Locale.forLanguageTag("tr")), left + 6, top + 2, COLOR_TEXT_DIM);
		return top + SECTION_TITLE_HEIGHT;
	}

	/** Bir modülün seçili ayarlarını tek panelde alt alta çizer. @return panelin alt kenarı */
	private int drawSettingBlock(GuiGraphicsExtractor graphics, Module module, List<String> ids, int left, int top, int right, int mouseX, int mouseY) {
		List<Setting<?>> settings = new ArrayList<>();
		for (String id : ids) {
			Setting<?> setting = findSetting(module, id);
			if (setting != null) {
				settings.add(setting);
			}
		}
		int bottom = top + settings.size() * SETTING_HEIGHT;
		Ui.bordered(graphics, left, top, right, bottom, COLOR_CARD_BORDER, COLOR_CARD);
		int y = top;
		for (Setting<?> setting : settings) {
			if (y > top) {
				graphics.fill(left + ROW_PADDING, y, right - ROW_PADDING, y + 1, COLOR_HAIRLINE);
			}
			drawSetting(graphics, setting, left, y, right, mouseX, mouseY);
			y += SETTING_HEIGHT;
		}
		return bottom;
	}

	private static Setting<?> findSetting(Module module, String id) {
		for (Setting<?> setting : module.settings()) {
			if (setting.id().equals(id)) {
				return setting;
			}
		}
		return null;
	}

	private int buttonWidth(String label) {
		return font.width(label) + 14;
	}

	/**
	 * Küçük düğme: vurgulu (dolu) ya da sade (kenarlıklı); tehlikeli düğmeler kırmızı.
	 *
	 * @return düğmenin sağ kenarı
	 */
	private int drawButton(GuiGraphicsExtractor graphics, String label, int left, int top, boolean primary, boolean danger,
			int mouseX, int mouseY, Runnable onClick) {
		int right = left + buttonWidth(label);
		int bottom = top + BUTTON_HEIGHT;
		boolean hovered = isHoveredInView(mouseX, mouseY, left, top, right, bottom);
		int fill = primary ? (hovered ? Ui.blend(Theme.accent(), COLOR_KNOB, 0.15F) : Theme.accent())
				: danger ? (hovered ? Ui.fade(COLOR_DANGER, 0.35F) : COLOR_CARD) : (hovered ? COLOR_CARD_HOVER : COLOR_SIDEBAR);
		Ui.bordered(graphics, left, top, right, bottom, danger ? COLOR_DANGER : primary ? Theme.accent() : COLOR_CARD_BORDER, fill);
		graphics.text(font, label, left + 7, top + 3, primary ? Theme.onAccent() : danger ? COLOR_DANGER : COLOR_TEXT, false);
		addContentRegion(left, top, right, bottom, (clickX, button) -> {
			if (button == BUTTON_PRIMARY) {
				onClick.run();
			}
		});
		return right;
	}

	/** Info sayfası: modüller kategorileriyle alt alta; tıklanan satırın altında nasıl çalıştığı ve ayarları yazar. */
	private int drawInfo(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		Ui.small(graphics, font, fitSmall(Lang.t("Bir modüle tıkla: ne yaptığını, nasıl çalıştığını ve sınırlarını oku."), right - left - 8),
				left + 4, top + 3, COLOR_TEXT_DIM);
		int y = top + INFO_INTRO_HEIGHT;
		for (Category category : Category.values()) {
			y = drawSectionTitle(graphics, category.label(), left, y);
			for (Module module : modules.byCategory(category)) {
				y = drawInfoRow(graphics, module, left, y, right, mouseX, mouseY) + 3;
			}
			y += 7;
		}
		return y;
	}

	private int drawInfoRow(GuiGraphicsExtractor graphics, Module module, int left, int top, int right, int mouseX, int mouseY) {
		boolean open = module == infoOpen;
		int rowBottom = top + INFO_ROW_HEIGHT;
		int textLeft = left + ROW_PADDING;
		int textWidth = right - ROW_PADDING - textLeft;
		int bottom = rowBottom;
		String[] paragraphs = new String[0];
		if (open) {
			paragraphs = infoText(module).split("\n");
			for (String paragraph : paragraphs) {
				bottom += font.split(UiFont.apply(paragraph), textWidth).size() * INFO_LINE_HEIGHT + INFO_PARAGRAPH_GAP;
			}
			bottom += 2;
		}
		boolean hovered = isHoveredInView(mouseX, mouseY, left, top, right, rowBottom);
		Ui.bordered(graphics, left, top, right, bottom, open ? Ui.blend(COLOR_CARD_BORDER, Theme.accent(), 0.4F) : COLOR_CARD_BORDER,
				hovered ? COLOR_CARD_HOVER : COLOR_CARD);
		graphics.text(font, Component.literal(module.name()).withStyle(ChatFormatting.BOLD), textLeft, top + 6, open ? Theme.accent() : COLOR_TEXT, false);
		int chevronLeft = right - ROW_PADDING - 8;
		Ui.small(graphics, font, fitSmall(module.description(), chevronLeft - 8 - textLeft), textLeft, top + 17, COLOR_TEXT_DIM);
		Ui.chevron(graphics, chevronLeft, top + (INFO_ROW_HEIGHT - 5) / 2, open, open ? Theme.accent() : COLOR_TEXT_DIM);
		int y = rowBottom;
		for (String paragraph : paragraphs) {
			for (FormattedCharSequence line : font.split(UiFont.apply(paragraph), textWidth)) {
				graphics.text(font, line, textLeft, y, COLOR_TEXT, false);
				y += INFO_LINE_HEIGHT;
			}
			y += INFO_PARAGRAPH_GAP;
		}
		addContentRegion(left, top, right, rowBottom, (clickX, button) -> {
			if (button == BUTTON_PRIMARY) {
				infoOpen = open ? null : module;
			}
		});
		return bottom;
	}

	/** Uzun açıklama ve altında modülün ayar adları; açıklaması yazılmamış modülde kısa tarif gösterilir. */
	private static String infoText(Module module) {
		String text = ModuleInfo.text(module.id());
		StringJoiner names = new StringJoiner(", ", Lang.t("Ayarlar") + ": ", "");
		names.setEmptyValue("");
		module.settings().forEach(setting -> names.add(setting.name()));
		return ((text == null ? module.description() : text) + "\n" + names).trim();
	}

	/** Tuş atamaları sayfası: bütün modüller tek panelde, her satırın sağında tuşu. */
	private int drawKeybinds(GuiGraphicsExtractor graphics, int left, int top, int right, int mouseX, int mouseY) {
		List<Module> all = modules.all();
		int bottom = top + all.size() * SETTING_HEIGHT;
		Ui.bordered(graphics, left, top, right, bottom, COLOR_CARD_BORDER, COLOR_CARD);
		int y = top;
		for (Module module : all) {
			if (y >= viewBottom || y + SETTING_HEIGHT <= viewTop) {
				y += SETTING_HEIGHT;
				continue;
			}
			if (y > top) {
				graphics.fill(left + ROW_PADDING, y, right - ROW_PADDING, y + 1, COLOR_HAIRLINE);
			}
			int rowBottom = y + SETTING_HEIGHT;
			if (isHoveredInView(mouseX, mouseY, left, y, right, rowBottom)) {
				graphics.fill(left + 1, y + 1, right - 1, rowBottom, COLOR_HOVER);
			}
			graphics.text(font, module.name(), left + ROW_PADDING, y + 5, module.isEnabled() ? COLOR_TEXT : COLOR_TEXT_DIM, false);
			Ui.small(graphics, font, module.category().label(), left + ROW_PADDING, y + 16, COLOR_TEXT_FAINT);
			boolean binding = module == bindingModule;
			String key = binding ? Lang.t("tuşa bas...") : module.keyMapping().isUnbound() ? Lang.t("Yok") : module.keyMapping().getTranslatedKeyMessage().getString();
			drawKeyBox(graphics, key, binding, module.keyMapping().isUnbound(), right - ROW_PADDING, y);
			addContentRegion(left, y, right, rowBottom, (clickX, button) -> {
				if (button == BUTTON_PRIMARY) {
					bindingModule = module;
				} else if (button == BUTTON_MIDDLE) {
					bindKey(module.keyMapping(), InputConstants.UNKNOWN);
				}
			});
			y = rowBottom;
		}
		return bottom;
	}

	// ---- Ayar satırları ----

	/** Ayar satırının sağındaki kontrolün genişliği (drawSetting'in çizdiğiyle aynı). */
	private int controlWidth(Setting<?> setting) {
		return switch (setting) {
			case BooleanSetting toggle -> SWITCH_WIDTH;
			case IntSetting slider -> contentRight() - ROW_PADDING - sliderTrack()[0];
			case ColorSetting color -> SWITCH_WIDTH + 6 + font.width(color.display());
			case ChoiceSetting choice -> font.width(choice.display()) + 24;
			case BlockListSetting list -> font.width(list.display() + Lang.t("  Düzenle")) + 16;
			case StringSetting text -> (contentRight() - contentLeft()) / 2;
			default -> font.width(setting.display());
		};
	}

	/** Ayarın alt yazısı: değerin ne olduğu ya da nasıl değiştirildiği. */
	private static String hint(Setting<?> setting) {
		String hint = switch (setting) {
			case BooleanSetting toggle -> Lang.t("Varsayılan: ") + (toggle.defaultValue() ? Lang.t("açık") : Lang.t("kapalı"));
			case IntSetting slider -> slider.min() + " – " + slider.max() + Lang.t("  ·  varsayılan ") + slider.defaultValue();
			case ColorSetting color -> Lang.t("Sol tık: sonraki renk  ·  sağ tık: önceki");
			case ChoiceSetting choice -> Lang.t("Sol tık: sonraki seçenek  ·  sağ tık: önceki");
			case BlockListSetting list -> Lang.t("Blok listesini açıp düzenle");
			case StringSetting text -> Lang.t("Düzenlemek için tıkla");
			default -> "";
		};
		return setting.isDefault() ? hint : hint + Lang.t("  ·  orta tık: sıfırla");
	}

	/** Seçim ve düzenleme kutusu: cam satırda yarı saydam, klasik sayfada koyu. */
	private void controlBox(GuiGraphicsExtractor graphics, int left, int middle, int right) {
		if (plainRows) {
			Smooth.round(graphics, left, middle - 8, right, middle + 8, 5, 0x14FFFFFF);
			Smooth.ring(graphics, left, middle - 8, right, middle + 8, 5, 0x1DF8EFFF);
		} else {
			Ui.bordered(graphics, left, middle - 7, right, middle + 7, COLOR_CARD_BORDER, COLOR_SIDEBAR);
		}
	}

	private void drawSetting(GuiGraphicsExtractor graphics, Setting<?> setting, int left, int top, int right, int mouseX, int mouseY) {
		int bottom = top + (plainRows ? GLASS_ROW : SETTING_HEIGHT);
		boolean hovered = isHoveredInView(mouseX, mouseY, left, top, right, bottom);
		if (hovered && !plainRows) {
			graphics.fill(left + 1, top + 1, right - 1, bottom, COLOR_HOVER);
		}
		// Varsayılandan farklı ayarın adının solunda vurgu çizgisi durur; orta tık onu varsayılana döndürür
		if (!setting.isDefault() && !plainRows) {
			graphics.fill(left + 3, top + 6, left + 5, bottom - 6, Theme.accent());
		}
		// Ad ve alt yazı, sağdaki kontrolün soluna kadar uzanır; kaydırıcı en geniş kontroldür
		int controlsLeft = right - ROW_PADDING - controlWidth(setting) - 10;
		int nameRoom = controlsLeft - left - ROW_PADDING;
		if (plainRows) {
			// Cam menü: taslaktaki gibi tek satır, açıklamasız
			String name = setting.name();
			if (font.width(name) > nameRoom) {
				Ui.small(graphics, font, fitSmall(name, nameRoom), left + ROW_PADDING, top + 10, hovered ? Theme.accent() : COLOR_TEXT);
			} else {
				graphics.text(font, name, left + ROW_PADDING, top + 8, hovered ? Theme.accent() : COLOR_TEXT, false);
			}
		} else {
			graphics.text(font, fit(setting.name(), nameRoom), left + ROW_PADDING, top + 5, COLOR_TEXT, false);
			Ui.small(graphics, font, fitSmall(hint(setting), nameRoom), left + ROW_PADDING, top + 16, COLOR_TEXT_DIM);
		}

		int clippedTop = Math.max(top, viewTop);
		int clippedBottom = Math.min(bottom, viewBottom);
		if (clippedTop < clippedBottom) {
			resetRegions.add(new ClickRegion(left, clippedTop, right, clippedBottom, (clickX, button) -> {
				setting.reset();
				onSettingChanged.run();
			}));
		}

		int controlRight = right - ROW_PADDING;
		int middle = (top + bottom) / 2;
		switch (setting) {
			case BooleanSetting toggle -> {
				drawSwitch(graphics, toggle, controlRight - SWITCH_WIDTH, middle - SWITCH_HEIGHT / 2 + (plainRows ? 1 : 0), toggle.get());
				addContentRegion(left, top, right, bottom, (clickX, button) -> {
					if (button == BUTTON_PRIMARY) {
						toggle.toggle();
						onSettingChanged.run();
					}
				});
			}
			case IntSetting slider -> {
				if (hovered) {
					hoveredSlider = slider;
				}
				// Değer kutusu: kaydırıcının sağında, değeri okunur tutan küçük sayı kutusu
				int boxLeft = controlRight - VALUE_BOX_WIDTH;
				String value = slider.display();
				if (plainRows) {
					graphics.text(font, value, controlRight - font.width(value), middle - 4, Theme.accent(), false);
				} else {
					Ui.bordered(graphics, boxLeft, middle - 7, controlRight, middle + 7, COLOR_CARD_BORDER, COLOR_SIDEBAR);
					graphics.text(font, value, boxLeft + (VALUE_BOX_WIDTH - font.width(value)) / 2, middle - (glass.active ? 4 : 3), COLOR_TEXT, false);
				}

				int[] track = sliderTrack();
				int trackLeft = track[0];
				int trackRight = track[1];
				int knobX = trackLeft + (int) Math.round(slider.fraction() * (trackRight - trackLeft));
				Ui.round(graphics, trackLeft, middle - 2, trackRight, middle + 2, COLOR_TRACK);
				if (knobX > trackLeft + 1) {
					Ui.round(graphics, trackLeft, middle - 2, Math.max(knobX, trackLeft + 4), middle + 2, Theme.accent());
				}
				// Topuz: beyaz yuvarlak, kenarı vurgu renginde
				int knob = plainRows ? 4 : 5;
				Smooth.round(graphics, knobX - knob, middle - knob, knobX + knob, middle + knob, knob, Theme.accent());
				if (!plainRows) Smooth.round(graphics, knobX - 3, middle - 3, knobX + 3, middle + 3, 3, COLOR_KNOB);

				addContentRegion(left, top, right, bottom, (clickX, button) -> {
					// Satırın tamamı değil sadece çubuk: ayarın adına tıklamak değeri en aza atmamalı
					if (button == BUTTON_PRIMARY && clickX >= trackLeft - SLIDER_GRAB_MARGIN && clickX <= trackRight + SLIDER_GRAB_MARGIN) {
						draggingSlider = slider;
						sliderLeft = trackLeft;
						sliderRight = trackRight;
						applySlider(clickX);
					}
				});
			}
			case ColorSetting color -> {
				// Renk kutucuğu ve adı; sol tık sıradaki renge, sağ tık bir öncekine geçer
				int swatchLeft = controlRight - SWITCH_WIDTH;
				Ui.bordered(graphics, swatchLeft, middle - 5, controlRight, middle + 5, COLOR_CARD_BORDER, color.get());
				String value = color.display();
				graphics.text(font, value, swatchLeft - 6 - font.width(value), middle - 4, COLOR_TEXT, false);
				addContentRegion(left, top, right, bottom, (clickX, button) -> {
					if (button == BUTTON_PRIMARY || button == BUTTON_SECONDARY) {
						color.cycle(button == BUTTON_PRIMARY);
						onSettingChanged.run();
					}
				});
			}
			case ChoiceSetting choice -> {
				String value = choice.display();
				int boxWidth = font.width(value) + 24;
				controlBox(graphics, controlRight - boxWidth, middle, controlRight);
				Ui.chevron(graphics, controlRight - 9, middle - 2, false, Theme.accent());
				graphics.text(font, value, controlRight - boxWidth + 6, middle - (glass.active ? 4 : 3), COLOR_TEXT, false);
				addContentRegion(left, top, right, bottom, (clickX, button) -> {
					if (button == BUTTON_PRIMARY || button == BUTTON_SECONDARY) {
						choice.cycle(button == BUTTON_PRIMARY);
						onSettingChanged.run();
					}
				});
			}
			case BlockListSetting list -> {
				String value = list.display() + Lang.t("  Düzenle");
				if (plainRows) {
					value = list.display() + " · " + Lang.t("  Düzenle").trim();
					controlBox(graphics, controlRight - font.width(value) - 12, middle, controlRight);
					graphics.text(font, value, controlRight - 6 - font.width(value), middle - 4, hovered ? Theme.accent() : COLOR_TEXT, false);
				} else {
					graphics.text(font, value, controlRight - 8 - font.width(value), middle - 4, Theme.accent(), false);
					Ui.chevron(graphics, controlRight - 4, middle - 2, false, Theme.accent());
				}
				addContentRegion(left, top, right, bottom, (clickX, button) -> {
					if (button == BUTTON_PRIMARY) {
						minecraft.gui.setScreen(new BlockPickerScreen(this, list, onSettingChanged));
					}
				});
			}
			case StringSetting text -> {
				String value = fit(text.display(), controlRight - controlsLeft - 14);
				if (plainRows) {
					controlBox(graphics, controlRight - font.width(value) - 12, middle, controlRight);
					graphics.text(font, value, controlRight - 6 - font.width(value), middle - 4, hovered ? Theme.accent() : COLOR_TEXT, false);
				} else {
					graphics.text(font, value, controlRight - font.width(value), middle - 4, Theme.accent(), false);
				}
				addContentRegion(left, top, right, bottom, (clickX, button) -> {
					if (button == BUTTON_PRIMARY) {
						minecraft.gui.setScreen(new TextInputScreen(this, text, onSettingChanged));
					}
				});
			}
			default -> {
				// Salt okunur ayarlar: sadece değeri göster
				String value = setting.display();
				graphics.text(font, value, controlRight - font.width(value), middle - 4, COLOR_TEXT, false);
			}
		}
	}

	/**
	 * Açma/kapama anahtarı. Durum değişince topuz yerine atlamaz, kısa sürede kayar ve zemin rengi onunla birlikte
	 * geçer: tıklamanın neyi değiştirdiği gözle takip edilir.
	 *
	 * @param owner anahtarın ait olduğu modül ya da ayar; animasyon durumu buna göre tutulur
	 */
	private void drawSwitch(GuiGraphicsExtractor graphics, Object owner, int left, int top, boolean on) {
		if (glass.active) {
			drawGlassSwitch(graphics, owner, left, top, on);
			return;
		}
		float progress = animate(switchProgress, owner, on);
		if (progress > 0.0F && progress < 1.0F) {
			// Kayarken çevresinde kısa bir parıltı: ortada en parlak, iki uçta yok
			float glow = (float) Math.sin(progress * Math.PI) * SWITCH_GLOW;
			Ui.round(graphics, left - 2, top - 2, left + SWITCH_WIDTH + 2, top + SWITCH_HEIGHT + 2, Ui.fade(Theme.accent(), glow));
		}
		Ui.round(graphics, left, top, left + SWITCH_WIDTH, top + SWITCH_HEIGHT, Ui.blend(COLOR_TRACK, Theme.accent(), progress));
		int knobLeft = left + 1 + Math.round(progress * (SWITCH_WIDTH - SWITCH_HEIGHT));
		// Topuz kapalıyken beyazdır; açıldıkça vurgu renginin üstünde okunan renge geçer (açık vurguda koyu)
		Ui.round(graphics, knobLeft, top + 1, knobLeft + SWITCH_HEIGHT - 2, top + SWITCH_HEIGHT - 1, Ui.blend(COLOR_KNOB, Theme.onAccent(), progress));
	}

	/**
	 * Bir açık/kapalı durumunun geçiş değerini (0-1) bu kare için ilerletir ve döner.
	 * İlk görüldüğünde doğrudan hedefte başlar: GUI açılırken bütün anahtarlar birden kaymasın.
	 */
	private float animate(Map<Object, Float> states, Object key, boolean on) {
		float target = on ? 1.0F : 0.0F;
		float progress = states.getOrDefault(key, target);
		progress = progress < target ? Math.min(target, progress + animationStep) : Math.max(target, progress - animationStep);
		states.put(key, progress);
		return progress;
	}

	/**
	 * Geçiş durumlarını unutur. Sadece çizilen öğelerin durumu ilerler; görünmezken değişen bir anahtar (tuşla açılan
	 * modül, başka sekmedeki kart) listeye dönüldüğünde eski yerinden kayarak gelirdi. Unutulan durum hedefinde başlar.
	 */
	private void resetAnimations() {
		switchProgress.clear();
		hoverProgress.clear();
	}

	/** Köşeleri birer piksel kırpılmış dikdörtgen (bkz. Ui.round); diğer ekranlar buradan kullanır. */
	static void roundRect(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
		Ui.round(graphics, left, top, right, bottom, color);
	}

	private void applySlider(double mouseX) {
		if (draggingSlider != null) {
			draggingSlider.setFraction((mouseX - sliderLeft) / (sliderRight - sliderLeft));
		}
	}

	/** İçerik alanındaki bir satırı, görünen kısmıyla sınırlı olarak tıklanabilir yapar. */
	private void addContentRegion(int left, int top, int right, int bottom, RegionAction action) {
		int clippedTop = Math.max(top, viewTop);
		int clippedBottom = Math.min(bottom, viewBottom);
		if (clippedTop < clippedBottom) {
			regions.add(new ClickRegion(left, clippedTop, right, clippedBottom, action));
		}
	}

	private static boolean isHovered(int mouseX, int mouseY, int left, int top, int right, int bottom) {
		return mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
	}

	private boolean isHoveredInView(int mouseX, int mouseY, int left, int top, int right, int bottom) {
		return mouseY >= viewTop && mouseY < viewBottom && isHovered(mouseX, mouseY, left, top, right, bottom);
	}

	/** Metni verilen genişliğe sığacak şekilde kısaltır. */
	private String fit(String text, int maxWidth) {
		if (font.width(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "...";
		String cut = text;
		while (!cut.isEmpty() && font.width(cut + ellipsis) > maxWidth) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut + ellipsis;
	}

	/** fit'in küçük yazı (Ui.small) için olanı. */
	private String fitSmall(String text, int maxWidth) {
		if (Ui.smallWidth(font, text) <= maxWidth) {
			return text;
		}
		String ellipsis = "...";
		String cut = text;
		while (!cut.isEmpty() && Ui.smallWidth(font, cut + ellipsis) > maxWidth) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut + ellipsis;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent guiEvent, boolean doubleClick) {
		if (glass.active && glass.skip()) return true;
		MouseButtonEvent event = toGlass(guiEvent);
		// Başka bir yere tıklamak bekleyen tuş atamasını iptal eder
		bindingModule = null;
		bindingMenu = false;

		// Arama kutusu kenar çubuğunun içinde: diğer alanlardan önce ona bak
		if (searchBox.visible && searchBox.isMouseOver(event.x(), event.y())) {
			searchBox.setFocused(true);
			return super.mouseClicked(event, doubleClick);
		}

		// Orta tık bir ayar satırındaysa ayarı sıfırlar; kartın üzerindeyse aşağıda tuş atamaya düşer
		if (event.button() == BUTTON_MIDDLE) {
			for (ClickRegion region : resetRegions) {
				if (region.contains(event.x(), event.y())) {
					region.action().click(event.x(), event.button());
					return true;
				}
			}
		}

		// Sondan başa: sonradan çizilen (üstte kalan) alan önceliklidir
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
	public boolean mouseDragged(MouseButtonEvent guiEvent, double deltaX, double deltaY) {
		MouseButtonEvent event = toGlass(guiEvent);
		if (draggingSlider != null) {
			applySlider(event.x());
			return true;
		}
		if (draggingWindow) {
			windowX += deltaX;
			windowY += deltaY;
			clampWindow();
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent guiEvent) {
		MouseButtonEvent event = toGlass(guiEvent);
		if (draggingSlider != null) {
			// Sürükleme boyunca her karede değil, bırakınca bir kez kaydet
			onSettingChanged.run();
		}
		draggingSlider = null;
		draggingWindow = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		// Shift basılıyken tekerlek listeyi değil, üzerinde durulan kaydırıcıyı bir adım oynatır (sürüklemeden daha hassas)
		if (hoveredSlider != null && scrollY != 0 && minecraft.hasShiftDown()) {
			hoveredSlider.nudge(scrollY > 0 ? 1 : -1);
			onSettingChanged.run();
			return true;
		}
		if (glass.active) {
			glass.scroll(mouseX / glassRatio(), scrollY);
			return true;
		}
		// Liste hemen atlamaz, sonraki karelerde hedefe süzülür; art arda çevirmeler hedefi biriktirir
		scrollTarget = Mth.clamp(scrollTarget - scrollY * SCROLL_STEP, 0, maxScroll);
		if (!Theme.animations()) {
			scroll = scrollTarget;
			glidedScroll = scroll;
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (glass.active && event.isEscape() && glass.skip()) return true;
		if (bindingModule != null || bindingMenu) {
			InputConstants.Key key = event.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(event);
			// Menü tuşu kaldırılamaz: menüye geri dönmenin yolu kalmazdı
			if (bindingMenu && !event.isEscape()) {
				bindKey(openKey, key);
			} else if (bindingModule != null) {
				bindKey(bindingModule.keyMapping(), key);
			}
			bindingModule = null;
			bindingMenu = false;
			// Oyun, tuş basışından ayrı olarak aynı tuşun karakterini de gönderir; o karakter aramaya düşmemeli
			suppressTypedChar = true;
			return true;
		}
		if (openKey.matches(event)) {
			onClose();
			return true;
		}
		if (glass.active && glass.key(event)) {
			if (event.key() == InputConstants.KEY_SPACE) suppressTypedChar = true;
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (suppressTypedChar) {
			suppressTypedChar = false;
			return true;
		}
		if (glass.active && !searchBox.visible && !glass.beginSearch()) return false;
		if (glass.active) searchBox.setFocused(true);
		// Taslaktaki kısayol: "/" yalnızca aramayı seçer
		if (glass.active && event.codepoint() == '/' && searchBox.getValue().isEmpty()) return true;
		return super.charTyped(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		// Karakter üretmeyen tuşlarda (F tuşları, oklar) bastırma bayrağı asılı kalmasın: bir sonraki harfi yutardı
		suppressTypedChar = false;
		return super.keyReleased(event);
	}

	private void bindKey(KeyMapping mapping, InputConstants.Key key) {
		mapping.setKey(key);
		// Oyunun tuş -> eylem tablosunu yenile ve options.txt'ye yaz (Kontroller ekranının yaptığıyla aynı)
		KeyMapping.resetMapping();
		minecraft.options.save();
	}

	void glassHit(int l, int t, int r, int b, Runnable click) {
		regions.add(new ClickRegion(l, t, r, b, (x, button) -> {
			if (button == BUTTON_PRIMARY) click.run();
		}));
	}

	void openDiscord() {
		DiscordInvite.open(this);
	}

	void saveGlass() {
		onSettingChanged.run();
	}

	/** Testler için: cam menü (true) ya da klasik sayfalar (false). */
	public void useGlass(boolean value) {
		glass.active = value;
		searchBox.visible = true;
		if (value) glass.open(searchBox);
	}

	public int[] glassTilePoint(int index, boolean onSwitch) {
		return toGui(glass.tilePoint(index, onSwitch));
	}

	public int[] glassGearPoint() {
		return toGui(glass.headerRight - 34, glass.headerTop + 16);
	}

	public int[] glassSettingPoint(int index) {
		return toGui(contentRight() - ROW_PADDING - SWITCH_WIDTH / 2, glassRowsTop + index * GLASS_ROW + GLASS_ROW / 2);
	}

	public int[] glassSliderPoint(int index, double fraction) {
		int[] track = sliderTrack();
		return toGui(track[0] + (int) ((track[1] - track[0]) * fraction), glassRowsTop + index * GLASS_ROW + GLASS_ROW / 2);
	}

	public void glassShow(Module module, boolean info) {
		glass.show(module, info);
	}

	public String searchText() {
		return searchBox.getValue();
	}

	void loadGlassPage(View page) {
		bindingModule = null;
		bindingMenu = false;
		pendingDelete = null;
		if (page == View.CONFIGS) profileCache = config.listProfiles();
	}

	int drawGlassPage(GuiGraphicsExtractor g, View page, int left, int y, int right, int top, int bottom, int mx, int my) {
		viewTop = top;
		viewBottom = bottom;
		return switch (page) {
			case THEMES -> drawThemes(g, left, y, right, mx, my);
			case CONFIGS -> drawConfigs(g, left, y, right, mx, my);
			case KEYBINDS -> drawKeybinds(g, left, y, right, mx, my);
			case SETTINGS -> drawSettingsPage(g, left, y, right, mx, my);
			default -> throw new IllegalArgumentException(page.name());
		};
	}

	public int[] glassTabPoint(int index) {
		return toGui(glass.tabLefts[index] + glass.tabWidths[index] / 2, glass.headerTop + 15);
	}

	public int[] glassDiscordPoint() {
		return toGui(glass.discordLeft + 10, glass.discordTop + 8);
	}

	public int[] glassKeyPoint(int row) {
		return toGui(contentRight() - 25, viewTop + row * SETTING_HEIGHT + SETTING_HEIGHT / 2);
	}

	public int[] glassThemePoint(int slot) {
		return toGui(glass.settingsLeft + slot * ((glass.settingsRight - glass.settingsLeft + TILE_GAP) / themeColumns()) + 20, viewTop + 22);
	}

	public String glassPageName() {
		return glass.section == null ? "" : glass.section.name();
	}

	private void showGlass() {
		glass.active = true;
		searchBox.setValue("");
		glass.open(searchBox);
		resetAnimations();
	}

	/** 16x9 birimlik anahtar (taslakta 32x18). */
	void drawGlassSwitch(GuiGraphicsExtractor g, Object owner, int left, int top, boolean on) {
		float t = animate(switchProgress, owner, on);
		float p = t * t * (3 - 2 * t);
		float bounce = (on ? 1 : -1) * (float) Math.sin(p * Math.PI) * .08f;
		Smooth.toggle(g, left + SWITCH_WIDTH - 16, top, 16, 9, p + bounce, Ui.blend(0x38FFFFFF, GlassMotion.accent(), p),
				Ui.blend(0xFFE1E7E6, GlassMotion.ink(), p));
	}

	int glassSettings(GuiGraphicsExtractor g, Module module, int l, int y, int r, int top, int end, int mx, int my) {
		viewTop = top;
		viewBottom = end;
		glassRowsTop = y;
		plainRows = true;
		for (Setting<?> setting : module.settings()) {
			if (y < end && y + GLASS_ROW > top) {
				// İlk satırın üstünde sekme çizgisi zaten var
				if (y > glassRowsTop || y > top + 4) Smooth.line(g, l + ROW_PADDING, y, r - ROW_PADDING, 0x2EF6ECFF);
				drawSetting(g, setting, l, y, r, mx, my);
			}
			y += GLASS_ROW;
		}
		plainRows = false;
		return y;
	}

	/** Cam menüde sekme satırındaki tuş kutusu: sol tık atar, orta tık kaldırır. */
	void glassBind(int l, int t, int r, int b, Module module) {
		regions.add(new ClickRegion(l, t, r, b, (x, button) -> {
			if (button == BUTTON_PRIMARY) {
				bindingModule = module;
			} else if (button == BUTTON_MIDDLE) {
				bindKey(module.keyMapping(), InputConstants.UNKNOWN);
			}
		}));
	}

	String keyText(Module module) {
		return module == bindingModule ? Lang.t("tuşa bas...") : module.keyMapping().isUnbound() ? Lang.t("Yok")
				: module.keyMapping().getTranslatedKeyMessage().getString();
	}

	@Override
	public boolean isPauseScreen() {
		// Tek oyunculuda oyun durmasın; modül değişikliklerinin etkisi anında görülsün
		return false;
	}
}
