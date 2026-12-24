package com.emre.basefinder.gui;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.ChunkCoverage;
import com.emre.basefinder.scan.HuntPlanner;
import com.emre.basefinder.scan.HuntTarget;
import com.emre.basefinder.scan.SiteMemory;
import com.emre.basefinder.scan.SiteType;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_BORDER;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_CARD;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_CARD_BORDER;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT_DIM;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_TEXT_FAINT;
import static com.emre.basefinder.gui.ClickGuiScreen.COLOR_WINDOW;

/**
 * Base Haritası: Base Finder'ın hafızasındaki (bkz. SiteMemory) bu boyuttaki bütün yerler, kuşbakışı. Kuzey üstte.
 * Sürükleyerek kaydırılır, tekerlekle imlecin olduğu yere yakınlaşır. Bir yerin üstüne gelince ayrıntısı görünür;
 * sol tık koordinatını panoya kopyalar, Delete kaydı siler. Boşluk haritayı oyuncuya ortalar.
 *
 * Katmanlar: taranan alan (bkz. ChunkCoverage; nereden geçildiği) ve öneriler (bkz. HuntPlanner: base'lerin yoğun,
 * taramanın az olduğu bölgeler).
 *
 * Av listesi (Tab): base'ler puana göre, aynı yerin tekrarları birleştirilmiş; önerilen bölgeler en üstte. Satıra
 * tıklamak onu av hedefi yapar (Base Finder yön çizgisi çizer); G / B / Y gidildi / boş / yağmalanmış diye işaretler.
 */
public class SiteMapScreen extends Screen {
	private static final int MARGIN = 10;
	private static final int HEADER_HEIGHT = 46;
	private static final int FOOTER_HEIGHT = 14;
	/** Yakınlaştırma: blok başına piksel. */
	private static final double MIN_ZOOM = 0.01;
	private static final double MAX_ZOOM = 8.0;
	private static final double ZOOM_STEP = 1.25;
	private static final double DEFAULT_ZOOM = 0.25;
	/** Izgara çizgileri arası en az bu kadar piksel olacak şekilde blok adımı seçilir. */
	private static final int MIN_GRID_PIXELS = 48;
	private static final int[] GRID_STEPS = {16, 32, 64, 128, 256, 512, 1024, 2048, 4096, 8192, 16384, 32768};
	/** İmleç bir noktaya bu kadar piksel yakınsa o nokta seçilir. */
	private static final double HOVER_PIXELS = 7.0;
	/** Basıp bu kadar pikselden az oynatılan fare tıklama sayılır; daha çoğu kaydırmadır. */
	private static final double CLICK_SLOP = 3.0;
	/** Chunk ekranda bundan küçükse katmanlar chunk chunk değil, 32x32 chunk'lık bölge yoğunluğu olarak çizilir. */
	private static final double MIN_CHUNK_PIXELS = 1.5;
	private static final int REGION_BLOCKS = ChunkCoverage.REGION_CHUNKS * 16;
	private static final int MAX_SUGGESTIONS = 5;
	/** Av listesinde aynı yerin tekrarları: merkezleri bu kadar yakın kayıtlardan yalnızca en yüksek puanlısı kalır. */
	private static final double LIST_MERGE_DISTANCE = 96.0;
	private static final int ROW_HEIGHT = 11;
	private static final int COLOR_GRID = 0x18FFFFFF;
	private static final int COLOR_AXIS = 0x35FFFFFF;
	private static final int COLOR_PLAYER = 0xFFFFFFFF;
	private static final int COLOR_CHIP_OFF = 0xFF2B2E52;
	private static final int COLOR_COVERAGE = 0x3860A5FA;
	private static final int COLOR_SUGGESTION = 0xFF22D3EE;
	private static final long MINUTE = 60_000L;
	private static final long HOUR = 60 * MINUTE;
	private static final long DAY = 24 * HOUR;

	/** Harita gruplarının görünürlüğü; ekran kapanıp açılınca korunur. */
	private enum Group {
		BASES("Base'ler", true),
		FARMS("Farm ve makineler", true),
		TRACES("İzler (ışık, yüklü alan)", true),
		NOISE("Tekil izler", false);

		private final String label;
		private boolean shown;

		Group(String label, boolean shown) {
			this.label = label;
			this.shown = shown;
		}

		static Group of(SiteType type) {
			if (type.isPlayerBase()) {
				return BASES;
			}
			if (type == SiteType.STRAY) {
				return NOISE;
			}
			return type == SiteType.LIT_AREA || type == SiteType.LOADED_AREA ? TRACES : FARMS;
		}
	}

	/** Harita katmanları; ekran kapanıp açılınca korunur. */
	private enum Layer {
		COVERAGE("Taranan alan"),
		SUGGESTIONS("Öneriler");

		private final String label;
		private boolean shown = true;

		Layer(String label) {
			this.label = label;
		}
	}

	private record Chip(Runnable action, int left, int top, int right, int bottom) {
		boolean contains(double x, double y) {
			return x >= left && x < right && y >= top && y < bottom;
		}
	}

	/** Av listesinin bir satırı: bölüm başlığı, öneri ya da base. */
	private record Row(@Nullable String header, HuntPlanner.@Nullable Suggestion suggestion, SiteMemory.@Nullable Entry entry) {
	}

	private static double zoom = DEFAULT_ZOOM;
	private static boolean listView;

	private final @Nullable Screen parent;
	private final SiteMemory memory;
	private final @Nullable ChunkCoverage coverage;
	private double centerX;
	private double centerZ;
	private SiteMemory.@Nullable Entry hovered;
	private HuntPlanner.@Nullable Suggestion hoveredSuggestion;
	private final List<Chip> chips = new ArrayList<>();
	private boolean pressed;
	private double pressX;
	private double pressY;
	private boolean panning;
	private List<HuntPlanner.Suggestion> suggestions = List.of();
	private List<Row> rows = List.of();
	private int scroll;

	public SiteMapScreen(@Nullable Screen parent, SiteMemory memory) {
		super(Component.literal(Lang.t("Base Haritası")));
		this.parent = parent;
		this.memory = memory;
		this.coverage = ChunkCoverage.instance();
	}

	@Override
	protected void init() {
		centerOnPlayer();
		if (coverage != null) {
			coverage.ensureOpen();
		}
		rebuildPlan();
	}

	/** Öneriler ve Av listesi: açılışta ve bir kayıt değişince yeniden hesaplanır (her karede değil). */
	private void rebuildPlan() {
		suggestions = coverage == null ? List.of() : HuntPlanner.suggest(memory.entries(), coverage, MAX_SUGGESTIONS);
		List<SiteMemory.Entry> bases = new ArrayList<>();
		for (SiteMemory.Entry entry : memory.entries()) {
			if (entry.type().isPlayerBase()) {
				bases.add(entry);
			}
		}
		bases.sort(Comparator.comparingInt(SiteMemory.Entry::score).reversed());
		List<SiteMemory.Entry> unique = new ArrayList<>();
		for (SiteMemory.Entry entry : bases) {
			boolean duplicate = false;
			for (SiteMemory.Entry kept : unique) {
				if (kept.horizontalDistanceSq(entry.x() + 0.5, entry.z() + 0.5) <= LIST_MERGE_DISTANCE * LIST_MERGE_DISTANCE) {
					duplicate = true;
					break;
				}
			}
			if (!duplicate) {
				unique.add(entry);
			}
		}
		// Karar verilmemiş olanlar önce: gidilen / boş / yağmalanmış listenin sonuna iner
		unique.sort(Comparator.comparing((SiteMemory.Entry entry) -> memory.status(entry) != SiteMemory.Status.NONE)
				.thenComparing(Comparator.comparingInt(SiteMemory.Entry::score).reversed()));

		List<Row> built = new ArrayList<>();
		if (!suggestions.isEmpty()) {
			built.add(new Row(Lang.t("Önerilen bölgeler: çevresinde base çok, az taranmış (tık: hedef yap)"), null, null));
			for (HuntPlanner.Suggestion suggestion : suggestions) {
				built.add(new Row(null, suggestion, null));
			}
		}
		built.add(new Row(Lang.t("Base'ler, puana göre (tık: hedef yap ve kopyala · G gidildi · B boş · Y yağmalanmış · N temizle)"), null, null));
		for (SiteMemory.Entry entry : unique) {
			built.add(new Row(null, null, entry));
		}
		rows = built;
		scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - visibleRows()));
	}

	private void centerOnPlayer() {
		LocalPlayer player = minecraft.player;
		if (player != null) {
			centerX = player.getX();
			centerZ = player.getZ();
		}
	}

	// ---- Harita alanı ve dönüşümler ----

	private int mapLeft() {
		return MARGIN;
	}

	private int mapTop() {
		return MARGIN + HEADER_HEIGHT;
	}

	private int mapRight() {
		return width - MARGIN;
	}

	private int mapBottom() {
		return height - MARGIN - FOOTER_HEIGHT;
	}

	private double screenX(double worldX) {
		return (mapLeft() + mapRight()) / 2.0 + (worldX - centerX) * zoom;
	}

	private double screenY(double worldZ) {
		return (mapTop() + mapBottom()) / 2.0 + (worldZ - centerZ) * zoom;
	}

	private double worldX(double screenX) {
		return centerX + (screenX - (mapLeft() + mapRight()) / 2.0) / zoom;
	}

	private double worldZ(double screenY) {
		return centerZ + (screenY - (mapTop() + mapBottom()) / 2.0) / zoom;
	}

	private boolean inMap(double x, double y) {
		return x >= mapLeft() && x < mapRight() && y >= mapTop() && y < mapBottom();
	}

	private String dimension() {
		return minecraft.level == null ? "" : minecraft.level.dimension().identifier().toString();
	}

	// ---- Çizim ----

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		UiFont.begin();
		try {
			extractScreen(graphics, mouseX, mouseY, partialTick);
		} finally {
			UiFont.end();
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// Varsayılan bulanıklık yerine ClickGUI'deki gibi hafif karartma
		graphics.fill(0, 0, width, height, Theme.backdrop());
	}

	private void extractScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		Ui.shadow(graphics, MARGIN, MARGIN, width - MARGIN, height - MARGIN);
		Ui.panel(graphics, MARGIN - 1, MARGIN - 1, width - MARGIN + 1, height - MARGIN + 1, COLOR_BORDER);
		Ui.panel(graphics, MARGIN, MARGIN, width - MARGIN, height - MARGIN, COLOR_WINDOW);
		drawHeader(graphics, mouseX, mouseY);
		if (listView) {
			drawList(graphics, mouseX, mouseY);
		} else {
			drawMap(graphics, mouseX, mouseY);
		}
		drawFooter(graphics);
		if (hovered != null) {
			drawTooltip(graphics, hovered, mouseX, mouseY);
		} else if (hoveredSuggestion != null) {
			drawSuggestionTooltip(graphics, hoveredSuggestion, mouseX, mouseY);
		}
	}

	private void drawMap(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		graphics.enableScissor(mapLeft(), mapTop(), mapRight(), mapBottom());
		drawGrid(graphics);
		if (coverage != null && Layer.COVERAGE.shown) {
			drawBitLayer(graphics, coverage, ChunkCoverage.LAYER_SEEN, COLOR_COVERAGE);
		}
		hovered = null;
		hoveredSuggestion = null;
		double best = HOVER_PIXELS * HOVER_PIXELS;
		List<SiteMemory.Entry> shown = new ArrayList<>();
		for (SiteMemory.Entry entry : memory.entries()) {
			if (!Group.of(entry.type()).shown) {
				continue;
			}
			double x = screenX(entry.x() + 0.5);
			double y = screenY(entry.z() + 0.5);
			if (x < mapLeft() - 20 || x > mapRight() + 20 || y < mapTop() - 20 || y > mapBottom() + 20) {
				continue;
			}
			shown.add(entry);
			double distance = (x - mouseX) * (x - mouseX) + (y - mouseY) * (y - mouseY);
			if (inMap(mouseX, mouseY) && distance < best) {
				best = distance;
				hovered = entry;
			}
		}
		if (Layer.SUGGESTIONS.shown) {
			for (int i = 0; i < suggestions.size(); i++) {
				HuntPlanner.Suggestion suggestion = suggestions.get(i);
				boolean hover = hovered == null && inMap(mouseX, mouseY) && suggestion.contains(worldX(mouseX), worldZ(mouseY));
				if (hover) {
					hoveredSuggestion = suggestion;
				}
				drawSuggestion(graphics, suggestion, i + 1, hover);
			}
		}
		// Önce küçükler, sonra büyükler: büyük base kampın altında kalmasın
		shown.sort((a, b) -> Integer.compare(dotSize(a.type()), dotSize(b.type())));
		for (SiteMemory.Entry entry : shown) {
			drawDot(graphics, entry, entry == hovered);
		}
		drawTargetLine(graphics);
		drawPlayer(graphics);
		graphics.disableScissor();
	}

	private void drawHeader(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int left = MARGIN + 10;
		int top = MARGIN + 6;
		Ui.crown(graphics, left, top + 2, Theme.accent());
		graphics.text(font, Component.literal(Lang.t("Base Haritası")).withStyle(net.minecraft.ChatFormatting.BOLD), left + 14, top + 1, COLOR_TEXT, false);
		String count = Lang.count(memory.entries().size(), " kayıtlı yer");
		if (coverage != null) {
			count += "  ·  " + Lang.count(coverage.seenTotal(), " chunk tarandı");
		}
		Ui.small(graphics, font, count, left + 14, top + 12, COLOR_TEXT_DIM);

		chips.clear();
		// Üst satır, sağa yaslı: yer grupları (tıklayınca gizlenir / gösterilir)
		int right = width - MARGIN - 10;
		Group[] groups = Group.values();
		for (int i = groups.length - 1; i >= 0; i--) {
			Group group = groups[i];
			right = chip(graphics, Lang.t(group.label), group.shown, right, top, mouseX, mouseY, () -> group.shown = !group.shown) - 5;
		}
		// Alt satır: solda görünüm (harita / liste), sağda harita katmanları
		int rowTop = top + 22;
		int x = left;
		x = chipLeftAligned(graphics, Lang.t("Harita"), !listView, x, rowTop, mouseX, mouseY, () -> listView = false) + 5;
		chipLeftAligned(graphics, Lang.t("Av listesi (Tab)"), listView, x, rowTop, mouseX, mouseY, () -> listView = true);
		if (!listView) {
			right = width - MARGIN - 10;
			Layer[] layers = Layer.values();
			for (int i = layers.length - 1; i >= 0; i--) {
				Layer layer = layers[i];
				right = chip(graphics, Lang.t(layer.label), layer.shown, right, rowTop, mouseX, mouseY, () -> layer.shown = !layer.shown) - 5;
			}
		}
	}

	/** Sağdan sola dizilen seçim düğmesi; sol kenarını döndürür. */
	private int chip(GuiGraphicsExtractor graphics, String label, boolean on, int right, int top, int mouseX, int mouseY, Runnable action) {
		int chipLeft = right - (Ui.smallWidth(font, label) + 14);
		drawChip(graphics, label, on, chipLeft, right, top, mouseX, mouseY, action);
		return chipLeft;
	}

	/** Soldan sağa dizilen seçim düğmesi; sağ kenarını döndürür. */
	private int chipLeftAligned(GuiGraphicsExtractor graphics, String label, boolean on, int left, int top, int mouseX, int mouseY, Runnable action) {
		int chipRight = left + Ui.smallWidth(font, label) + 14;
		drawChip(graphics, label, on, left, chipRight, top, mouseX, mouseY, action);
		return chipRight;
	}

	private void drawChip(GuiGraphicsExtractor graphics, String label, boolean on, int left, int right, int top, int mouseX, int mouseY, Runnable action) {
		boolean hover = mouseX >= left && mouseX < right && mouseY >= top && mouseY < top + 14;
		int fill = on ? Ui.blend(COLOR_CARD, Theme.accent(), hover ? 0.55F : 0.4F) : hover ? COLOR_CARD_BORDER : COLOR_CARD;
		Ui.bordered(graphics, left, top, right, top + 14, on ? Theme.accent() : COLOR_CHIP_OFF, fill);
		Ui.small(graphics, font, label, left + 7, top + 4, on ? COLOR_TEXT : COLOR_TEXT_FAINT);
		chips.add(new Chip(action, left, top, right, top + 14));
	}

	private void drawGrid(GuiGraphicsExtractor graphics) {
		int step = GRID_STEPS[GRID_STEPS.length - 1];
		for (int candidate : GRID_STEPS) {
			if (candidate * zoom >= MIN_GRID_PIXELS) {
				step = candidate;
				break;
			}
		}
		double firstX = Math.floor(worldX(mapLeft()) / step) * step;
		for (double x = firstX; screenX(x) < mapRight(); x += step) {
			int sx = (int) Math.round(screenX(x));
			graphics.fill(sx, mapTop(), sx + 1, mapBottom(), x == 0 ? COLOR_AXIS : COLOR_GRID);
		}
		double firstZ = Math.floor(worldZ(mapTop()) / step) * step;
		for (double z = firstZ; screenY(z) < mapBottom(); z += step) {
			int sy = (int) Math.round(screenY(z));
			graphics.fill(mapLeft(), sy, mapRight(), sy + 1, z == 0 ? COLOR_AXIS : COLOR_GRID);
		}
		Ui.small(graphics, font, Lang.t("Izgara: ") + Lang.count(step, " blok"), mapLeft() + 6, mapBottom() - 10, COLOR_TEXT_FAINT);
	}

	/**
	 * Kapsama haritasının bir katmanı. Yakında chunk chunk (yan yana chunk'lar tek dikdörtgen: binlerce fill yerine
	 * birkaç yüz), uzakta 32x32 chunk'lık bölge başına bir dikdörtgen, opaklığı bölgenin dolu oranıyla.
	 */
	private void drawBitLayer(GuiGraphicsExtractor graphics, ChunkCoverage coverage, int layer, int color) {
		int regionX0 = Math.floorDiv((int) Math.floor(worldX(mapLeft())), REGION_BLOCKS);
		int regionX1 = Math.floorDiv((int) Math.floor(worldX(mapRight())), REGION_BLOCKS);
		int regionZ0 = Math.floorDiv((int) Math.floor(worldZ(mapTop())), REGION_BLOCKS);
		int regionZ1 = Math.floorDiv((int) Math.floor(worldZ(mapBottom())), REGION_BLOCKS);
		boolean perChunk = 16 * zoom >= MIN_CHUNK_PIXELS;
		int alpha = color >>> 24;
		for (int rz = regionZ0; rz <= regionZ1; rz++) {
			for (int rx = regionX0; rx <= regionX1; rx++) {
				long[] bits = coverage.region(rx, rz);
				if (bits == null) {
					continue;
				}
				if (!perChunk) {
					int count = coverage.count(rx, rz, layer);
					if (count == 0) {
						continue;
					}
					float share = count / (float) (ChunkCoverage.REGION_CHUNKS * ChunkCoverage.REGION_CHUNKS);
					int shaded = (int) (alpha * (0.35F + 0.65F * share)) << 24 | color & 0x00FFFFFF;
					fillWorld(graphics, rx * REGION_BLOCKS, rz * REGION_BLOCKS, (rx + 1) * REGION_BLOCKS, (rz + 1) * REGION_BLOCKS, shaded);
					continue;
				}
				for (int localZ = 0; localZ < ChunkCoverage.REGION_CHUNKS; localZ++) {
					int blockZ = (rz * ChunkCoverage.REGION_CHUNKS + localZ) * 16;
					int start = -1;
					for (int localX = 0; localX <= ChunkCoverage.REGION_CHUNKS; localX++) {
						boolean on = localX < ChunkCoverage.REGION_CHUNKS && ChunkCoverage.bit(bits, layer, localX, localZ);
						if (on && start < 0) {
							start = localX;
						} else if (!on && start >= 0) {
							int blockX = rx * ChunkCoverage.REGION_CHUNKS * 16;
							fillWorld(graphics, blockX + start * 16, blockZ, blockX + localX * 16, blockZ + 16, color);
							start = -1;
						}
					}
				}
			}
		}
	}

	private void fillWorld(GuiGraphicsExtractor graphics, double x0, double z0, double x1, double z1, int color) {
		int left = (int) Math.floor(screenX(x0));
		int top = (int) Math.floor(screenY(z0));
		int right = Math.max(left + 1, (int) Math.floor(screenX(x1)));
		int bottom = Math.max(top + 1, (int) Math.floor(screenY(z1)));
		if (right < mapLeft() || left > mapRight() || bottom < mapTop() || top > mapBottom()) {
			return;
		}
		graphics.fill(left, top, right, bottom, color);
	}

	/** Önerilen bölge: çerçeve ve sıra numarası; hedefse kalın. */
	private void drawSuggestion(GuiGraphicsExtractor graphics, HuntPlanner.Suggestion suggestion, int rank, boolean hover) {
		int left = (int) Math.round(screenX((double) suggestion.cellX() * HuntPlanner.CELL_BLOCKS));
		int top = (int) Math.round(screenY((double) suggestion.cellZ() * HuntPlanner.CELL_BLOCKS));
		int right = (int) Math.round(screenX((double) (suggestion.cellX() + 1) * HuntPlanner.CELL_BLOCKS));
		int bottom = (int) Math.round(screenY((double) (suggestion.cellZ() + 1) * HuntPlanner.CELL_BLOCKS));
		if (right - left < 4) {
			int cx = (left + right) / 2;
			int cy = (top + bottom) / 2;
			left = cx - 2;
			right = cx + 2;
			top = cy - 2;
			bottom = cy + 2;
		}
		HuntTarget.Target target = HuntTarget.get();
		boolean isTarget = target != null && target.kind() == HuntTarget.Kind.REGION && target.cellX() == suggestion.cellX()
				&& target.cellZ() == suggestion.cellZ();
		int thickness = isTarget ? 2 : 1;
		if (hover) {
			graphics.fill(left, top, right, bottom, 0x2022D3EE);
		}
		graphics.fill(left, top, right, top + thickness, COLOR_SUGGESTION);
		graphics.fill(left, bottom - thickness, right, bottom, COLOR_SUGGESTION);
		graphics.fill(left, top, left + thickness, bottom, COLOR_SUGGESTION);
		graphics.fill(right - thickness, top, right, bottom, COLOR_SUGGESTION);
		Ui.small(graphics, font, "#" + rank, left + 3, top + 3, COLOR_SUGGESTION);
	}

	private static int dotSize(SiteType type) {
		return switch (type) {
			case LARGE_BASE -> 7;
			case BASE -> 6;
			case CAMP -> 5;
			case STRAY -> 3;
			default -> 4;
		};
	}

	private void drawDot(GuiGraphicsExtractor graphics, SiteMemory.Entry entry, boolean hover) {
		int size = dotSize(entry.type()) + (hover ? 2 : 0);
		int x = (int) Math.round(screenX(entry.x() + 0.5));
		int y = (int) Math.round(screenY(entry.z() + 0.5));
		int half = size / 2;
		SiteMemory.Status status = entry.type().isPlayerBase() ? memory.status(entry) : SiteMemory.Status.NONE;
		// Karar verilmiş yer: halkası durum renginde, içi soluk
		int ring = hover ? COLOR_TEXT : status != SiteMemory.Status.NONE ? status.color() : 0xC0000000;
		int fill = status != SiteMemory.Status.NONE ? Ui.blend(entry.type().color(), COLOR_CARD, 0.65F) : entry.type().color();
		Ui.round(graphics, x - half - 1, y - half - 1, x - half + size + 1, y - half + size + 1, ring);
		Ui.round(graphics, x - half, y - half, x - half + size, y - half + size, fill);
		// Yeterince yakınken base'lerin puanı yanında yazar
		if (entry.type().isPlayerBase() && zoom >= 0.5) {
			Ui.small(graphics, font, entry.score() + "p", x + half + 3, y - 3, COLOR_TEXT_DIM);
		}
	}

	/** Av hedefine noktalı çizgi (bu boyuttaysa). */
	private void drawTargetLine(GuiGraphicsExtractor graphics) {
		HuntTarget.Target target = HuntTarget.get();
		LocalPlayer player = minecraft.player;
		if (target == null || player == null || !target.dimension().equals(dimension())) {
			return;
		}
		double x0 = screenX(player.getX());
		double y0 = screenY(player.getZ());
		double x1 = screenX(target.x() + 0.5);
		double y1 = screenY(target.z() + 0.5);
		double length = Math.hypot(x1 - x0, y1 - y0);
		int steps = (int) Math.min(4000, length / 3);
		for (int i = 0; i <= steps; i++) {
			double t = steps == 0 ? 0 : (double) i / steps;
			int px = (int) Math.round(x0 + (x1 - x0) * t);
			int py = (int) Math.round(y0 + (y1 - y0) * t);
			graphics.fill(px, py, px + 1, py + 1, target.color());
		}
		Ui.round(graphics, (int) x1 - 3, (int) y1 - 3, (int) x1 + 3, (int) y1 + 3, target.color());
	}

	/** Oyuncu: beyaz nokta ve baktığı yöne kısa bir çizgi. */
	private void drawPlayer(GuiGraphicsExtractor graphics) {
		LocalPlayer player = minecraft.player;
		if (player == null) {
			return;
		}
		double x = screenX(player.getX());
		double y = screenY(player.getZ());
		// Minecraft yaw'ı: 0 = güney (+Z, ekranda aşağı), saat yönünde artar
		double yaw = Math.toRadians(player.getYRot());
		double dx = -Math.sin(yaw);
		double dy = Math.cos(yaw);
		for (int i = 3; i <= 9; i++) {
			int px = (int) Math.round(x + dx * i);
			int py = (int) Math.round(y + dy * i);
			graphics.fill(px, py, px + 1, py + 1, Theme.accent());
		}
		Ui.round(graphics, (int) x - 3, (int) y - 3, (int) x + 3, (int) y + 3, COLOR_PLAYER);
	}

	// ---- Av listesi ----

	private int visibleRows() {
		return Math.max(1, (mapBottom() - mapTop() - 8) / ROW_HEIGHT);
	}

	private void drawList(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		hovered = null;
		hoveredSuggestion = null;
		LocalPlayer player = minecraft.player;
		int left = mapLeft() + 10;
		int right = mapRight() - 10;
		int y = mapTop() + 4;
		int visible = visibleRows();
		int rank = 0;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			if (row.suggestion() != null) {
				rank++;
			}
			if (i < scroll || i >= scroll + visible) {
				continue;
			}
			boolean hover = row.header() == null && mouseX >= left - 4 && mouseX < right + 4 && mouseY >= y - 1 && mouseY < y + ROW_HEIGHT - 1;
			if (hover) {
				graphics.fill(left - 4, y - 1, right + 4, y + ROW_HEIGHT - 1, COLOR_CARD_BORDER);
			}
			if (row.header() != null) {
				Ui.small(graphics, font, row.header(), left, y + 2, Theme.accent());
			} else if (row.suggestion() != null) {
				HuntPlanner.Suggestion suggestion = row.suggestion();
				if (hover) {
					hoveredSuggestion = suggestion;
				}
				String distance = player == null ? "" : formatDistance(Math.hypot(suggestion.centerX() - player.getX(), suggestion.centerZ() - player.getZ()));
				Ui.small(graphics, font, "#" + rank, left, y + 2, COLOR_SUGGESTION);
				Ui.small(graphics, font, Lang.count(suggestion.bases(), " base (") + suggestion.large() + Lang.t(" büyük)"), left + 22, y + 2, COLOR_TEXT);
				Ui.small(graphics, font, "%" + Math.round(suggestion.coverage() * 100) + Lang.t(" taranmış"), left + 120, y + 2, COLOR_TEXT_DIM);
				Ui.small(graphics, font, distance, left + 190, y + 2, COLOR_TEXT_DIM);
				Ui.small(graphics, font, "X " + suggestion.centerX() + "  Z " + suggestion.centerZ(), left + 240, y + 2, COLOR_TEXT_FAINT);
			} else if (row.entry() != null) {
				SiteMemory.Entry entry = row.entry();
				if (hover) {
					hovered = entry;
				}
				SiteMemory.Status status = memory.status(entry);
				boolean decided = status != SiteMemory.Status.NONE;
				int dim = decided ? COLOR_TEXT_FAINT : COLOR_TEXT_DIM;
				String distance = player == null ? "" : formatDistance(Math.sqrt(entry.horizontalDistanceSq(player.getX(), player.getZ())));
				Ui.small(graphics, font, entry.type().label(), left, y + 2, decided ? Ui.blend(entry.type().color(), COLOR_CARD, 0.5F) : entry.type().color());
				Ui.small(graphics, font, entry.score() + "p", left + 70, y + 2, decided ? COLOR_TEXT_FAINT : COLOR_TEXT);
				Ui.small(graphics, font, distance, left + 100, y + 2, dim);
				Ui.small(graphics, font, "Y " + entry.y(), left + 150, y + 2, dim);
				Ui.small(graphics, font, entry.x() + " " + entry.z(), left + 185, y + 2, COLOR_TEXT_FAINT);
				int statusLeft = right - 70;
				String tail = decided ? status.label() : ago(System.currentTimeMillis() - entry.lastSeen());
				Ui.small(graphics, font, tail, statusLeft, y + 2, decided ? status.color() : COLOR_TEXT_FAINT);
				String summary = clip(entry.summary(), statusLeft - (left + 265) - 6);
				Ui.small(graphics, font, summary, left + 265, y + 2, dim);
			}
			y += ROW_HEIGHT;
		}
		if (rows.size() > visible) {
			// Kaydırma çubuğu
			int trackTop = mapTop() + 4;
			int trackBottom = mapTop() + 4 + visible * ROW_HEIGHT;
			int thumbHeight = Math.max(8, (trackBottom - trackTop) * visible / rows.size());
			int thumbTop = trackTop + (trackBottom - trackTop - thumbHeight) * scroll / Math.max(1, rows.size() - visible);
			graphics.fill(mapRight() - 4, trackTop, mapRight() - 2, trackBottom, COLOR_CARD);
			graphics.fill(mapRight() - 4, thumbTop, mapRight() - 2, thumbTop + thumbHeight, Theme.accent());
		}
	}

	private String clip(String text, int maxWidth) {
		if (maxWidth <= 0) {
			return "";
		}
		if (Ui.smallWidth(font, text) <= maxWidth) {
			return text;
		}
		String clipped = text;
		while (!clipped.isEmpty() && Ui.smallWidth(font, clipped + "…") > maxWidth) {
			clipped = clipped.substring(0, clipped.length() - 1);
		}
		return clipped + "…";
	}

	private static String formatDistance(double blocks) {
		return blocks >= 1000 ? String.format(java.util.Locale.ROOT, "%.1f km", blocks / 1000.0) : Math.round(blocks) + " m";
	}

	private void drawFooter(GuiGraphicsExtractor graphics) {
		String hint;
		if (listView) {
			hint = Lang.t("Tık: hedef yap  ·  Sağ tık: haritada göster  ·  G/B/Y/N: durum  ·  C: hedefi kaldır  ·  Tab: harita");
		} else if (memory.entries().isEmpty()) {
			hint = Lang.t("Henüz kayıt yok: Base Finder açıkken bulunan yerler buraya kaydedilir");
		} else {
			hint = Lang.t("Sürükle: kaydır  ·  Tekerlek: yakınlaş  ·  Sol tık: kopyala  ·  H: hedef yap  ·  G/B/Y/N: durum  ·  Delete: sil  ·  Boşluk: bana ortala");
		}
		Ui.small(graphics, font, hint, MARGIN + 10, height - MARGIN - FOOTER_HEIGHT + 3, COLOR_TEXT_DIM);
		LocalPlayer player = minecraft.player;
		String here = player == null ? "" : "X " + Mth.floor(player.getX()) + "  Z " + Mth.floor(player.getZ());
		// Konum yalnızca ipucuyla çakışmıyorsa yazılır (dar pencerede ipucu tüm satırı kaplar)
		if (player != null && !listView && MARGIN + 10 + Ui.smallWidth(font, hint) + 12 + Ui.smallWidth(font, here) <= width - MARGIN - 10) {
			Ui.small(graphics, font, here, width - MARGIN - 10 - Ui.smallWidth(font, here), height - MARGIN - FOOTER_HEIGHT + 3, COLOR_TEXT_FAINT);
		}
	}

	private void drawTooltip(GuiGraphicsExtractor graphics, SiteMemory.Entry entry, int mouseX, int mouseY) {
		List<String> lines = new ArrayList<>();
		lines.add("X " + entry.x() + "  Y " + entry.y() + "  Z " + entry.z());
		LocalPlayer player = minecraft.player;
		if (player != null) {
			lines.add(Math.round(Math.sqrt(entry.horizontalDistanceSq(player.getX(), player.getZ()))) + Lang.t(" blok uzakta"));
		}
		if (!entry.summary().isEmpty()) {
			lines.add(entry.summary());
		}
		long now = System.currentTimeMillis();
		lines.add(Lang.t("İlk görülme: ") + ago(now - entry.firstSeen()) + "  ·  " + Lang.t("son: ") + ago(now - entry.lastSeen()));
		SiteMemory.Status status = memory.status(entry);
		if (status != SiteMemory.Status.NONE) {
			lines.add(Lang.t("Durum: ") + status.label());
		}
		String title = entry.type().isPlayerBase() ? entry.type().label() + "  " + entry.score() + "p" : entry.type().label();
		drawBox(graphics, title, entry.type().color(), lines, mouseX, mouseY);
	}

	private void drawSuggestionTooltip(GuiGraphicsExtractor graphics, HuntPlanner.Suggestion suggestion, int mouseX, int mouseY) {
		List<String> lines = new ArrayList<>();
		lines.add(Lang.t("Çevrede ") + Lang.count(suggestion.bases(), " base (") + suggestion.large() + Lang.t(" büyük)"));
		lines.add("%" + Math.round(suggestion.coverage() * 100) + Lang.t(" taranmış"));
		lines.add(Lang.t("Merkez: ") + "X " + suggestion.centerX() + "  Z " + suggestion.centerZ());
		LocalPlayer player = minecraft.player;
		if (player != null) {
			lines.add(formatDistance(Math.hypot(suggestion.centerX() - player.getX(), suggestion.centerZ() - player.getZ())) + Lang.t(" uzakta"));
		}
		lines.add(Lang.t("Tık: hedef yap (bölgede taranmamış yere yön gösterir)"));
		drawBox(graphics, Lang.t("Önerilen bölge"), COLOR_SUGGESTION, lines, mouseX, mouseY);
	}

	private void drawBox(GuiGraphicsExtractor graphics, String title, int color, List<String> lines, int mouseX, int mouseY) {
		int textWidth = font.width(title);
		for (String line : lines) {
			textWidth = Math.max(textWidth, Ui.smallWidth(font, line));
		}
		int boxWidth = Math.min(textWidth + 16, width - 2 * MARGIN);
		int boxHeight = 16 + lines.size() * 9 + 4;
		int left = Math.min(mouseX + 12, width - MARGIN - boxWidth);
		int top = Math.min(mouseY + 12, height - MARGIN - boxHeight);
		Ui.shadow(graphics, left, top, left + boxWidth, top + boxHeight);
		Ui.bordered(graphics, left, top, left + boxWidth, top + boxHeight, color, COLOR_CARD);
		graphics.text(font, Component.literal(title).withStyle(net.minecraft.ChatFormatting.BOLD), left + 8, top + 5, color, false);
		int y = top + 17;
		for (String line : lines) {
			Ui.small(graphics, font, line, left + 8, y, COLOR_TEXT_DIM);
			y += 9;
		}
	}

	/** "az önce", "12 dk önce", "3 sa önce", "5 gün önce". */
	public static String ago(long millis) {
		if (millis < MINUTE) {
			return Lang.t("az önce");
		}
		if (millis < HOUR) {
			return millis / MINUTE + Lang.t(" dk önce");
		}
		if (millis < DAY) {
			return millis / HOUR + Lang.t(" sa önce");
		}
		return millis / DAY + Lang.t(" gün önce");
	}

	// ---- Hedef ----

	private void target(SiteMemory.Entry entry) {
		String label = entry.type().isPlayerBase() ? entry.type().label() + " " + entry.score() + "p" : entry.type().label();
		HuntTarget.set(new HuntTarget.Target(HuntTarget.Kind.SITE, label, entry.x(), entry.y(), entry.z(), entry.type().color(), dimension(), 0, 0));
		String coords = entry.x() + " " + entry.y() + " " + entry.z();
		minecraft.keyboardHandler.setClipboard(coords);
		Toasts.show(Lang.t("Base Haritası"), Lang.t("Hedef: ") + label + " (" + coords + ")", entry.type().color());
	}

	private void target(HuntPlanner.Suggestion suggestion) {
		int rank = suggestions.indexOf(suggestion) + 1;
		String label = Lang.t("Öneri #") + rank;
		HuntTarget.set(new HuntTarget.Target(HuntTarget.Kind.REGION, label, suggestion.centerX(), 0, suggestion.centerZ(), COLOR_SUGGESTION,
				dimension(), suggestion.cellX(), suggestion.cellZ()));
		Toasts.show(Lang.t("Base Haritası"), Lang.t("Hedef: ") + label + " (X " + suggestion.centerX() + " Z " + suggestion.centerZ() + ")", COLOR_SUGGESTION);
	}

	private void setStatus(SiteMemory.Entry entry, SiteMemory.Status status) {
		memory.setStatus(entry, status);
		String text = status == SiteMemory.Status.NONE ? Lang.t("Durum temizlendi") : status.label();
		Toasts.show(Lang.t("Base Haritası"), text + ": " + entry.x() + " " + entry.z(), status == SiteMemory.Status.NONE ? entry.type().color() : status.color());
		rebuildPlan();
	}

	// ---- Girdi ----

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (Chip chip : chips) {
			if (chip.contains(event.x(), event.y()) && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
				chip.action().run();
				return true;
			}
		}
		if (listView && inMap(event.x(), event.y())) {
			if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
				if (hovered != null) {
					target(hovered);
				} else if (hoveredSuggestion != null) {
					target(hoveredSuggestion);
				}
				return true;
			}
			if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
				if (hovered != null) {
					showOnMap(hovered.x(), hovered.z());
				} else if (hoveredSuggestion != null) {
					showOnMap(hoveredSuggestion.centerX(), hoveredSuggestion.centerZ());
				}
				return true;
			}
		}
		if (!listView && event.button() == InputConstants.MOUSE_BUTTON_LEFT && inMap(event.x(), event.y())) {
			pressed = true;
			panning = false;
			pressX = event.x();
			pressY = event.y();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	private void showOnMap(double x, double z) {
		listView = false;
		centerX = x;
		centerZ = z;
		zoom = Math.max(zoom, 0.05);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (!pressed) {
			return super.mouseDragged(event, deltaX, deltaY);
		}
		if (!panning && Math.hypot(event.x() - pressX, event.y() - pressY) >= CLICK_SLOP) {
			panning = true;
		}
		if (panning) {
			centerX -= deltaX / zoom;
			centerZ -= deltaY / zoom;
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (pressed && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			pressed = false;
			if (!panning && hovered != null) {
				String coords = hovered.x() + " " + hovered.y() + " " + hovered.z();
				minecraft.keyboardHandler.setClipboard(coords);
				Toasts.show(Lang.t("Base Haritası"), Lang.t("Koordinat kopyalandı: ") + coords, hovered.type().color());
			} else if (!panning && hoveredSuggestion != null) {
				target(hoveredSuggestion);
			}
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY == 0) {
			return false;
		}
		if (listView) {
			scroll = Mth.clamp(scroll - (int) Math.signum(scrollY) * 3, 0, Math.max(0, rows.size() - visibleRows()));
			return true;
		}
		// İmlecin altındaki dünya noktası yakınlaşmadan sonra da imlecin altında kalsın
		double anchorX = inMap(mouseX, mouseY) ? mouseX : (mapLeft() + mapRight()) / 2.0;
		double anchorY = inMap(mouseX, mouseY) ? mouseY : (mapTop() + mapBottom()) / 2.0;
		double worldX = worldX(anchorX);
		double worldZ = worldZ(anchorY);
		zoom = Mth.clamp(zoom * (scrollY > 0 ? ZOOM_STEP : 1.0 / ZOOM_STEP), MIN_ZOOM, MAX_ZOOM);
		centerX = worldX - (anchorX - (mapLeft() + mapRight()) / 2.0) / zoom;
		centerZ = worldZ - (anchorY - (mapTop() + mapBottom()) / 2.0) / zoom;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == InputConstants.KEY_TAB) {
			listView = !listView;
			return true;
		}
		if (key == InputConstants.KEY_C) {
			HuntTarget.clear();
			Toasts.show(Lang.t("Base Haritası"), Lang.t("Hedef kaldırıldı"), Theme.accent());
			return true;
		}
		if (hovered != null) {
			SiteMemory.Status status = switch (key) {
				case InputConstants.KEY_G -> SiteMemory.Status.VISITED;
				case InputConstants.KEY_B -> SiteMemory.Status.EMPTY;
				case InputConstants.KEY_Y -> SiteMemory.Status.RAIDED;
				case InputConstants.KEY_N -> SiteMemory.Status.NONE;
				default -> null;
			};
			if (status != null) {
				setStatus(hovered, status);
				return true;
			}
			if (key == InputConstants.KEY_H) {
				target(hovered);
				return true;
			}
			if (key == InputConstants.KEY_DELETE) {
				memory.forget(hovered);
				memory.save();
				hovered = null;
				rebuildPlan();
				return true;
			}
		}
		if (hoveredSuggestion != null && key == InputConstants.KEY_H) {
			target(hoveredSuggestion);
			return true;
		}
		if (key == InputConstants.KEY_SPACE && !listView) {
			centerOnPlayer();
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
