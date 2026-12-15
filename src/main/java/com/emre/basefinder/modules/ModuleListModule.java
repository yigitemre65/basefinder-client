package com.emre.basefinder.modules;

import com.emre.basefinder.gui.Theme;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.render.HudDraw;
import com.emre.basefinder.render.HudLayout;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Ekranın bir köşesinde, tek bir panelin içinde açık modüllerin listesi: hangi özelliğin açık kaldığını bir bakışta gösterir. */
public class ModuleListModule extends Module {
	private static final int MARGIN = 4;
	private static final int PADDING = 3;
	private static final float TEXT_SCALE = HudDraw.SMALL;
	private static final int PANEL_PADDING = 3;
	/** Satırın ekran kenarı tarafındaki küçük okun kapladığı yer. */
	private static final int MARKER_SPACE = 6;
	private static final int COLOR_ACCENT = 0xFF8B5CF6;
	private static final int COLOR_TEXT = 0xFFF2F2F7;
	/** Bir satırın kayarak girme / çıkma süresi. */
	private static final float ROW_ANIMATION_MILLIS = 180.0F;

	private static final int SORT_ALPHABETICAL = 1;
	/** Listenin HUD düzenleyicideki kimliği: kullanıcının verdiği konum bu adla kaydedilir. */
	private static final String HUD_ID = "modulelist.panel";

	private final ChoiceSetting corner = addSetting(new ChoiceSetting("corner", "Konum", 1, "Sağ alt", "Sağ üst", "Sol alt", "Sol üst"));
	private final ChoiceSetting sort = addSetting(new ChoiceSetting("sort", "Sıralama", 0, "Uzundan kısaya", "Alfabetik"));
	private final ColorSetting accent = addSetting(new ColorSetting("color", "Vurgu rengi", COLOR_ACCENT));
	private final BooleanSetting background = addSetting(new BooleanSetting("background", "Arka plan", true));

	private final ModuleManager modules;

	public ModuleListModule(ModuleManager modules) {
		super("modulelist", "Modül Listesi", "Açık modülleri ekranın bir köşesinde listeler",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
		this.modules = modules;
	}

	/** Listedeki modül ve yazısının ölçülmüş genişliği; tick'te hazırlanır, her karede sadece çizilir. */
	private record Row(String name, int width) {
	}

	private List<Row> rows = List.of();
	/** Açık modüller; kapanıp kayarak çıkmakta olan satırlar {@link #rows}'ta kalır ama burada yoktur. */
	private Set<String> enabledNames = Set.of();
	/** Her satırın görünürlüğü: 0 gizli, 1 tam yerinde; arası ekran kenarından kayarak girip çıkmasıdır. */
	private final Map<String, Float> shown = new HashMap<>();
	private long lastFrameNanos;

	/** Açık modüller saniyede 20 kez süzülüp sıralanır; her karede yapmak gereksiz (liste ancak tuşla değişir). */
	@Override
	public void onTick(Minecraft mc) {
		Font font = mc.font;
		List<Row> next = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (Module module : modules.all()) {
			if (module.isEnabled() && module.showInList() && module != this) {
				next.add(new Row(module.name(), Math.round(font.width(module.name()) * TEXT_SCALE)));
				names.add(module.name());
			}
		}
		// Kapanan modül çıkış animasyonu bitene kadar listede kalır
		for (Row row : rows) {
			if (!names.contains(row.name()) && shown.getOrDefault(row.name(), 0.0F) > 0.0F) {
				next.add(row);
			}
		}
		shown.keySet().removeIf(name -> !names.contains(name) && shown.get(name) <= 0.0F);
		// Varsayılan sıra uzun isim üstte: liste kenara yaslı düzgün bir merdiven oluşturur
		next.sort(sort.get() == SORT_ALPHABETICAL
				? Comparator.comparing(Row::name)
				: Comparator.comparingInt(Row::width).reversed());
		rows = next;
		enabledNames = names;
	}

	@Override
	protected void onDisable() {
		rows = List.of();
		enabledNames = Set.of();
		shown.clear();
	}

	/** Satırların görünürlüğünü bu kare için ilerletir; animasyonlar kapalıysa hepsi hemen hedefinde. */
	private void advance() {
		long now = System.nanoTime();
		float step = lastFrameNanos == 0 || !Theme.animations() ? 1.0F : (now - lastFrameNanos) / 1_000_000.0F / ROW_ANIMATION_MILLIS;
		lastFrameNanos = now;
		for (Row row : rows) {
			float target = enabledNames.contains(row.name()) ? 1.0F : 0.0F;
			// Yeni açılan modülün satırı 0'dan başlayıp kayarak gelir (ilk karede adım 1 olduğundan açılışta liste yerinde başlar)
			float progress = shown.getOrDefault(row.name(), 0.0F);
			progress = progress < target ? Math.min(target, progress + step) : Math.max(target, progress - step);
			shown.put(row.name(), progress);
		}
	}

	/** Yavaşlayarak oturan geçiş (ease-out cubic). */
	private static float ease(float t) {
		float remaining = 1.0F - t;
		return 1.0F - remaining * remaining * remaining;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		Font font = Minecraft.getInstance().font;
		List<Row> enabled = rows;
		advance();

		// Konum seçenekleri: 0 sağ alt, 1 sağ üst, 2 sol alt, 3 sol üst
		boolean onRight = corner.get() < 2;
		boolean onTop = corner.get() % 2 == 1;
		int rowHeight = Math.round(font.lineHeight * TEXT_SCALE) + PADDING + 1;
		// Giren / çıkan satır yüksekliğinin bir kısmını kaplar: panel de birden değil, onunla birlikte büyüyüp küçülür
		float[] eased = new float[enabled.size()];
		int rowsHeight = 0;
		for (int i = 0; i < enabled.size(); i++) {
			eased[i] = ease(shown.getOrDefault(enabled.get(i).name(), 1.0F));
			rowsHeight += Math.round(eased[i] * rowHeight);
		}
		int y = onTop ? MARGIN : graphics.guiHeight() - MARGIN - rowsHeight - PANEL_PADDING * 2;

		if (enabled.isEmpty() || rowsHeight == 0) {
			return;
		}
		// Kullanıcının HUD düzenleyicide verdiği kayma seçili köşenin üstüne eklenir: köşe değişince liste yine
		// o köşeye göre aynı kadar kaymış durur. Liste, en geniş satıra göre ölçülen tek bir panelin içindedir.
		int listWidth = 0;
		for (Row row : enabled) {
			listWidth = Math.max(listWidth, row.width() + PADDING * 2 + MARKER_SPACE);
		}
		int listHeight = rowsHeight + PANEL_PADDING * 2;
		int listLeft = onRight ? graphics.guiWidth() - MARGIN - listWidth : MARGIN;
		int offsetX = HudLayout.clampedX(HUD_ID, listLeft, listWidth, graphics.guiWidth());
		listLeft += offsetX;
		y += HudLayout.clampedY(HUD_ID, y, listHeight, graphics.guiHeight());
		HudLayout.report(HUD_ID, name(), listLeft, y, listLeft + listWidth, y + listHeight);
		if (background.get()) {
			HudDraw.panel(graphics, listLeft, y, listLeft + listWidth, y + listHeight);
		}

		int panelTop = y;
		y += PANEL_PADDING;
		int listRight = listLeft + listWidth;
		// Kayan satırlar panelin dışına taşmasın
		graphics.enableScissor(listLeft, panelTop, listRight, panelTop + listHeight);
		for (int i = 0; i < enabled.size(); i++) {
			Row row = enabled.get(i);
			float visible = eased[i];
			int textWidth = row.width();
			// Satır ekran kenarı tarafından kayarak gelir, giderken yine o tarafa çekilir
			int slide = Math.round((1.0F - visible) * (textWidth + PADDING * 2 + MARKER_SPACE));
			int dx = onRight ? slide : -slide;
			// Yazı ekran kenarına yaslı; kenar tarafında vurgu renginde küçük bir ok durur
			int textLeft = (onRight ? listRight - PADDING - MARKER_SPACE - textWidth : listLeft + PADDING + MARKER_SPACE) + dx;
			if (visible > 0.05F) {
				HudDraw.small(graphics, font, row.name(), textLeft, y + 2, fade(COLOR_TEXT, visible));
				int markerX = (onRight ? listRight - PADDING - 3 : listLeft + PADDING) + dx;
				int marker = fade(accent.get(), visible);
				graphics.fill(markerX, y + 3, markerX + 1, y + 6, marker);
				graphics.fill(markerX + 1, y + 4, markerX + 2, y + 5, marker);
			}
			y += Math.round(visible * rowHeight);
		}
		graphics.disableScissor();
	}

	private static int fade(int color, float amount) {
		return color & 0x00FFFFFF | Math.round((color >>> 24) * amount) << 24;
	}
}
