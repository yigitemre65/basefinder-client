package com.emre.basefinder.modules;

import com.emre.basefinder.gui.GlassHud;
import com.emre.basefinder.gui.Theme;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.module.ModuleManager;
import com.emre.basefinder.render.HudLayout;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Ekranın bir köşesinde, tek bir panelin içinde açık modüllerin listesi: hangi özelliğin açık kaldığını bir bakışta gösterir. */
public class ModuleListModule extends Module {
	/** Cam birimindeki iç boşluklar ve satır yüksekliği (taslaktaki piksellerin yarısı). */
	private static final int PADDING_X = 9;
	private static final int PADDING_Y = 7;
	private static final int ROW_HEIGHT = 12;
	/** Bir satırın kayarak girme / çıkma süresi. */
	private static final float ROW_ANIMATION_MILLIS = 180.0F;

	private static final int SORT_ALPHABETICAL = 1;
	/** Listenin HUD düzenleyicideki kimliği: kullanıcının verdiği konum bu adla kaydedilir. */
	private static final String HUD_ID = "modulelist.panel";

	private final ChoiceSetting corner = addSetting(new ChoiceSetting("corner", "Konum", 1, "Sağ alt", "Sağ üst", "Sol alt", "Sol üst"));
	private final ChoiceSetting sort = addSetting(new ChoiceSetting("sort", "Sıralama", 0, "Uzundan kısaya", "Alfabetik"));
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
		List<Row> next = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (Module module : modules.all()) {
			if (module.isEnabled() && module.showInList() && module != this) {
				next.add(new Row(module.name(), GlassHud.width(module.name())));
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
		List<Row> enabled = rows;
		advance();

		// Konum seçenekleri: 0 sağ alt, 1 sağ üst, 2 sol alt, 3 sol üst
		boolean onRight = corner.get() < 2;
		boolean onTop = corner.get() % 2 == 1;
		float ratio = GlassHud.ratio();
		// Giren / çıkan satır yüksekliğinin bir kısmını kaplar: panel de birden değil, onunla birlikte büyüyüp küçülür
		float[] eased = new float[enabled.size()];
		int rowsHeight = 0;
		for (int i = 0; i < enabled.size(); i++) {
			eased[i] = ease(shown.getOrDefault(enabled.get(i).name(), 1.0F));
			rowsHeight += Math.round(eased[i] * ROW_HEIGHT);
		}
		if (enabled.isEmpty() || rowsHeight == 0) {
			return;
		}
		int widest = 0;
		for (Row row : enabled) {
			widest = Math.max(widest, row.width());
		}
		int width = widest + PADDING_X * 2;
		int height = rowsHeight + PADDING_Y * 2;
		int listWidth = Mth.ceil(width * ratio);
		int listHeight = Mth.ceil(height * ratio);
		// Kullanıcının HUD düzenleyicide verdiği kayma seçili köşenin üstüne eklenir: köşe değişince liste yine
		// o köşeye göre aynı kadar kaymış durur.
		int margin = GlassHud.margin();
		int left = onRight ? graphics.guiWidth() - margin - listWidth : margin;
		int top = onTop ? margin : graphics.guiHeight() - margin - listHeight;
		left += HudLayout.clampedX(HUD_ID, left, listWidth, graphics.guiWidth());
		top += HudLayout.clampedY(HUD_ID, top, listHeight, graphics.guiHeight());
		HudLayout.report(HUD_ID, name(), left, top, left + listWidth, top + listHeight);

		GlassHud.begin(graphics, left, top);
		if (background.get()) {
			GlassHud.box(graphics, width, height);
		}
		// Kayan satırlar panelin dışına taşmasın
		graphics.enableScissor(0, 0, width, height);
		try {
			float y = PADDING_Y;
			for (int i = 0; i < enabled.size(); i++) {
				Row row = enabled.get(i);
				float visible = eased[i];
				// Satır ekran kenarı tarafından kayarak gelir, giderken yine o tarafa çekilir
				float slide = (1.0F - visible) * (row.width() + PADDING_X);
				float x = onRight ? width - PADDING_X - row.width() + slide : PADDING_X - slide;
				if (visible > 0.05F) {
					GlassHud.text(graphics, row.name(), x, y + ROW_HEIGHT * visible / 2.0F, fade(GlassHud.textColor(), visible));
				}
				y += Math.round(visible * ROW_HEIGHT);
			}
		} finally {
			graphics.disableScissor();
			GlassHud.end(graphics);
		}
	}

	private static int fade(int color, float amount) {
		return color & 0x00FFFFFF | Math.round((color >>> 24) * amount) << 24;
	}
}
