package com.emre.basefinder.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/**
 * Menülerin yumuşak yazı tipi (Poppins, SIL Open Font License; bkz. LICENSE-Poppins-OFL.txt (jar kökünde)).
 * Ekranlar metinlerini tek tek değiştirmez: çizim sırasında {@link #begin()} ile {@link #end()} arası açık kalır ve
 * GuiGraphicsExtractor.text / Font.width kancaları (bkz. GuiGraphicsTextMixin, FontMixin) kendi yazı tipi
 * seçilmemiş her metne bunu verir. Böylece çizilen ve ölçülen genişlik hep aynı yazı tipinden gelir.
 * Kalın metin, sahte kalınlık (bir piksel kaydırıp iki kez çizme) yerine kalın kesimle yazılır.
 */
public final class UiFont {
	private static final FontDescription REGULAR = new FontDescription.Resource(Identifier.fromNamespaceAndPath("basefinder", "ui"));
	private static final FontDescription BOLD = new FontDescription.Resource(Identifier.fromNamespaceAndPath("basefinder", "ui_bold"));

	private static boolean enabled = true;
	/** İç içe çizimlerde (ekran içinde ekran) en dıştaki end() kapatsın diye sayaç. */
	private static int depth;

	private UiFont() {
	}

	/** Arayüz Teması modülü yazar: kapalıysa menüler Minecraft'ın piksel yazısıyla çizilir. */
	public static void setEnabled(boolean value) {
		enabled = value;
	}

	public static void begin() {
		depth++;
	}

	public static void end() {
		depth = Math.max(0, depth - 1);
	}

	/** Şu an yazılan / ölçülen metin menü yazı tipini almalı mı? Yalnızca render thread'inde, menü çizilirken. */
	public static boolean active() {
		return enabled && depth > 0;
	}

	public static Component apply(String text) {
		return Component.literal(text).withStyle(UiFont::restyle);
	}

	/** Yazı tipi seçilmemiş bileşene menü yazı tipini verir; alt parçalar bunu kökten miras alır. */
	public static Component apply(Component text) {
		if (text.getStyle().getFont() != FontDescription.DEFAULT) {
			return text;
		}
		MutableComponent copy = text.copy();
		return copy.withStyle(UiFont::restyle);
	}

	public static FormattedText apply(FormattedText text) {
		return text instanceof Component component ? apply(component) : text;
	}

	private static Style restyle(Style style) {
		if (style.getFont() != FontDescription.DEFAULT) {
			return style;
		}
		return style.isBold() ? style.withFont(BOLD).withBold(false) : style.withFont(REGULAR);
	}
}
