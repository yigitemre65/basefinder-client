package com.emre.basefinder.module;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.setting.Setting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Açılıp kapatılabilen her özelliğin temel sınıfı.
 * Alt sınıflar yalnızca ihtiyaç duydukları hook'ları (onTick, onWorldRender, ...) override eder;
 * hook'lar sadece modül açıkken çağrılır.
 */
public abstract class Module {
	/** Varsayılan tuşu olmayan modüller için. */
	protected static final int NO_KEY = InputConstants.UNKNOWN.getValue();

	private final String id;
	private final String name;
	private final String description;
	private final Category category;
	private final KeyMapping keyMapping;
	private final List<Setting<?>> settings = new ArrayList<>();
	private boolean enabled;
	/** Kullanıcının sık kullandığı modül mü; ClickGUI'nin Favoriler sekmesinde toplanır. */
	private boolean favorite;

	protected Module(String id, String name, String description, Category category, int defaultKey) {
		this.id = id;
		this.name = name;
		this.description = description;
		this.category = category;
		this.keyMapping = Keybinds.register(id, defaultKey);
	}

	protected <S extends Setting<?>> S addSetting(S setting) {
		settings.add(setting);
		return setting;
	}

	public void setEnabled(boolean enabled) {
		if (this.enabled == enabled || !enabled && alwaysOn()) {
			return;
		}
		this.enabled = enabled;
		if (enabled) {
			onEnable();
		} else {
			onDisable();
		}
	}

	/**
	 * Açık/kapalı durumu config'e kaydedilip oyun açılışında geri yüklensin mi?
	 * Sadece dünya içindeyken anlamlı olan modüller (ör. Freecam) false döner.
	 */
	public boolean persistsEnabled() {
		return true;
	}

	/** Config'de kaydı olmayan (yeni eklenmiş ya da ilk kurulum) modül açık mı başlasın? */
	public boolean enabledByDefault() {
		return false;
	}

	/** Kapatılamayan modül: menü, tuş, komut ve eski config kaydı onu kapatamaz. */
	public boolean alwaysOn() {
		return false;
	}

	/**
	 * Açıkken Modül Listesi'nde görünsün mü? Bir şey "yapmayan", sadece görünümü ayarlayan ve hep açık duran modüller
	 * (tema, ESP görünümü) listede kalıcı gürültü olur.
	 */
	public boolean showInList() {
		return true;
	}

	protected void onEnable() {
	}

	protected void onDisable() {
	}

	/** Her client tick'inde (saniyede 20 kez) çağrılır. */
	public void onTick(Minecraft mc) {
	}

	/** Her karede, dünya çizilmeden hemen önce çağrılır. Gizmos ile dünya içi çizim burada yapılır. */
	public void onWorldRender(LevelExtractionContext context) {
	}

	/** Her karede HUD çizilirken çağrılır. */
	public void onHud(GuiGraphicsExtractor graphics) {
	}

	/**
	 * Oyuncunun hareket paketi gönderilmeden hemen önce (her tick, oyuncu kendi tick'ini bitirirken). Sunucuya
	 * bildirilecek bakışı ya da konumu değiştirmek için en doğru an; burada yapılan değişiklik bu tick'in paketine girer.
	 */
	public void onPreMotion(Minecraft mc) {
	}

	/** Hareket paketi gönderildikten hemen sonra; vuruş ve tıklama gibi bakışa bağlı işler için. */
	public void onPostMotion(Minecraft mc) {
	}

	/** Oyuncu bir varlığa vurmak üzere (saldırı paketi bundan hemen sonra gider). */
	public void onAttackEntity(Minecraft mc, Entity target) {
	}

	/**
	 * Sunucuya giden her paket. Aynı paketi döndürmek değiştirmemek, null döndürmek göndermemek demektir.
	 * Paketi hangi thread gönderiyorsa orada (çoğunlukla ana, bazen ağ thread'inde) çağrılır: dünyaya ya da oyuncuya
	 * dokunan iş ana thread'e bırakılmalıdır.
	 */
	public @Nullable Packet<?> onSendPacket(Packet<?> packet) {
		return packet;
	}

	/**
	 * Sunucudan gelen her paket, işlenmeden önce. true dönerse paket hiç işlenmez. <b>Ağ thread'inde</b> çağrılır:
	 * dünyaya ya da oyuncuya burada dokunulmaz, yalnızca karar verilir veya bir alan işaretlenir.
	 */
	public boolean onReceivePacket(Packet<?> packet) {
		return false;
	}

	public String id() {
		return id;
	}

	public String name() {
		return Lang.t(name);
	}

	/** Türkçe ve İngilizce adı birlikte; ClickGUI araması hangi dilde yazılırsa yazılsın bulsun. */
	public String searchNames() {
		return name + " " + Lang.english(name) + " " + id;
	}

	public String description() {
		return Lang.t(description);
	}

	public Category category() {
		return category;
	}

	public KeyMapping keyMapping() {
		return keyMapping;
	}

	public List<Setting<?>> settings() {
		return Collections.unmodifiableList(settings);
	}

	public boolean isEnabled() {
		return enabled;
	}

	public boolean isFavorite() {
		return favorite;
	}

	public void setFavorite(boolean favorite) {
		this.favorite = favorite;
	}
}
