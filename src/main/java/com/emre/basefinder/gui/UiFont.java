package com.emre.basefinder.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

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

	/**
	 * Cam menünün yazıları (tarayıcı yazıyı daha koyu bastığı için oyunda bir kademe kalın kesim kullanılır); her biri 2, 3 ve 4 kat çözünürlükte hazır durur ki harfler ekran pikseline birebir otursun.
	 */
	private static final FontDescription[] CAM_REGULAR = cam("regular"), CAM_BOLD = cam("bold"), CAM_SMALL = cam("small"),
			CAM_TITLE = cam("title"), CAM_BRAND = cam("brand"), CAM_WORD = cam("word");

	private static boolean enabled = true;
	/** Cam menü çizilirken kullanılan kesimin sırası; -1 ise klasik Poppins. */
	private static int cam = -1;
	/** İç içe çizimlerde (ekran içinde ekran) en dıştaki end() kapatsın diye sayaç. */
	private static int depth;

	private UiFont() {
	}

	/** Arayüz Teması modülü yazar: kapalıysa menüler Minecraft'ın piksel yazısıyla çizilir. */
	public static void setEnabled(boolean value) {
		enabled = value;
	}

	private static FontDescription[] cam(String kind) {
		FontDescription[] fonts = new FontDescription[3];
		for (int i = 0; i < fonts.length; i++) {
			fonts[i] = new FontDescription.Resource(Identifier.fromNamespaceAndPath("basefinder", "cam_" + kind + "_" + (i + 2)));
		}
		return fonts;
	}

	/** Segoe UI dağıtılamaz; Windows'ta zaten kurulu olan kopyası okunur, yoksa jar'daki Poppins kullanılır. */
	public static InputStream open(ResourceManager resources, Identifier id) throws IOException {
		if (!id.getNamespace().equals("basefinder") || !id.getPath().startsWith("font/cam-")) {
			return resources.open(id);
		}
		boolean regular = id.getPath().contains("regular");
		String windows = System.getenv("WINDIR");
		if (windows != null) {
			Path file = Path.of(windows, "Fonts", regular ? "segoeui.ttf" : id.getPath().contains("semibold") ? "seguisb.ttf" : "segoeuib.ttf");
			if (Files.isReadable(file)) {
				return Files.newInputStream(file);
			}
		}
		return resources.open(Identifier.fromNamespaceAndPath("basefinder", regular ? "font/poppins-medium.ttf" : "font/poppins-semibold.ttf"));
	}

	/** begin() gibi, ama cam menünün yazısıyla. @param scale bir GUI biriminin kaç ekran pikseli olduğu */
	public static void beginGlass(int scale) {
		cam = Math.clamp(scale, 2, 4) - 2;
		begin();
	}

	public static void endGlass() {
		end();
		cam = -1;
	}

	static boolean glass() {
		return enabled && cam >= 0;
	}

	private static Component styled(String text, FontDescription[] fonts) {
		return glass() ? Component.literal(text).withStyle(style -> style.withFont(fonts[cam])) : Component.literal(text);
	}

	static Component regular(String text) {
		return styled(text, CAM_REGULAR);
	}

	static Component bold(String text) {
		return styled(text, CAM_BOLD);
	}

	static Component small(String text) {
		return styled(text, CAM_SMALL);
	}

	static Component title(String text) {
		return styled(text, CAM_TITLE);
	}

	static Component word(String text) {
		return styled(text, CAM_WORD);
	}

	static Component brand(String text) {
		return styled(text, CAM_BRAND);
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
		if (cam >= 0) {
			return style.isBold() ? style.withFont(CAM_BOLD[cam]).withBold(false) : style.withFont(CAM_REGULAR[cam]);
		}
		return style.isBold() ? style.withFont(BOLD).withBold(false) : style.withFont(REGULAR);
	}
}
