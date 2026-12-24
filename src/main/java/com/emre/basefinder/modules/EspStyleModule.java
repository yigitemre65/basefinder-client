package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspStyle;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/**
 * Bütün ESP'lerin (kutular, çerçeveler, yön çizgileri) görünümünü tek yerden yumuşatır: daha saydam, daha ince,
 * daha az dolgulu ve daha soluk renkli. Uzaktaki ve nişangahtan uzaktaki çizimler ayrıca soluklaşır; böylece
 * ekran kalabalıkken bile bakılan yer öne çıkar, gerisi arka planda kalır.
 *
 * Varsayılan olarak açıktır. Kapatılınca çizimler eski, tam parlak haline döner.
 */
public class EspStyleModule extends Module {
	private static final float PERCENT = 100.0F;

	private final IntSetting opacity = addSetting(new IntSetting("opacity", "Çizgi opaklığı (%)", 65, 20, 100, 5));
	private final IntSetting fill = addSetting(new IntSetting("fill", "Kutu dolgusu (%)", 30, 0, 100, 10));
	private final IntSetting thickness = addSetting(new IntSetting("thickness", "Çizgi kalınlığı (%)", 60, 40, 100, 10));
	private final IntSetting saturation = addSetting(new IntSetting("saturation", "Renk canlılığı (%)", 70, 30, 100, 10));
	private final BooleanSetting distanceFade = addSetting(new BooleanSetting("distancefade", "Uzaktakileri soluklaştır", true));
	private final BooleanSetting focus = addSetting(new BooleanSetting("focus", "Baktığın yeri öne çıkar", true));

	public EspStyleModule() {
		super("espstyle", "ESP Görünümü", "Kutuları ve çizgileri göz yormayacak şekilde yumuşatır",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
	}

	@Override
	public boolean enabledByDefault() {
		return true;
	}

	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	protected void onEnable() {
		push();
	}

	@Override
	protected void onDisable() {
		EspStyle.reset();
	}

	@Override
	public void onTick(Minecraft mc) {
		// Ayarlar ClickGUI'den değişir; her tick yeniden yazmak, değişikliği dinlemekten basit ve yeterince ucuzdur
		push();
	}

	private void push() {
		EspStyle.apply(opacity.get() / PERCENT, fill.get() / PERCENT, thickness.get() / PERCENT, saturation.get() / PERCENT,
				distanceFade.get(), focus.get());
	}
}
