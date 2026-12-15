package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.config.WorldFiles;
import com.emre.basefinder.donut.DonutLedger;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DonutSMP'ye özel yardımcı. Sunucunun sohbete yazdığı mesajlardan çalışır:
 *
 * - Alışveriş defteri: açık artırma satışları, alımlar ve teslimler toplanır; HUD'da gelir, gider, kâr ve saatlik
 *   kazanç görünür (bkz. DonutLedger). Ayrıntı ve eşya fiyatları için /donut.
 * - Işınlanma uyarısı: "buraya ışınlan" (tpahere) isteği kabul edilirse oyuncu isteği gönderenin yanına gider;
 *   bu, tuzağa çekmenin bilinen yoludur. Normal ışınlanma isteğinden tek kelimeyle ayrıldığı için gözden kaçar.
 * - Reklam filtresi: "şu sitede bedava para" diye site adresi gönderen fısıltılar gizlenir.
 *
 * Varsayılan olarak sadece adresi "donutsmp" içeren sunucuda çalışır: başka sunucularda aynı cümleler başka anlama
 * gelebilir ve defter yanlış dolar.
 */
public class DonutModule extends Module {
	private static final String CHAT_PREFIX = "§6[Donut] §f";
	private static final String SERVER_MARKER = "donutsmp";
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("basefinder").resolve("donut.txt");
	private static final Pattern TELEPORT_HERE = Pattern.compile("^(\\S+) sent you a teleport here request$");
	private static final Pattern WHISPER = Pattern.compile("^(\\S+) whispers to you: (.*)$");
	/**
	 * Site adresi: alan adı + bilinen bir uzantı. Nokta parantez içinde ("site(.)im") ya da boşlukla ayrılmış da olabilir;
	 * reklamcılar sunucunun kendi filtresini böyle aşar.
	 */
	private static final Pattern WEB_ADDRESS = Pattern.compile(
			"[a-z0-9-]{3,}\\s*\\(?\\.\\)?\\s*(com|net|org|cc|store|site|uno|im|gg|xyz|shop|io|me|co|fun|online|pro)\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern FORMATTING = Pattern.compile("§.");
	/** Defter en geç bu kadar sürede bir diske yazılır (30 sn). */
	private static final int AUTOSAVE_INTERVAL_TICKS = 600;
	private static final int HUD_INTERVAL_TICKS = 20;
	private static final double MILLIS_PER_HOUR = 3_600_000.0;
	/** İlk dakikalarda saatlik hız anlamsız büyük çıkar (tek satış koca bir saate yayılır); bu süreden önce yazılmaz. */
	private static final long MIN_RATE_MILLIS = 120_000L;
	private static final int HUD_MARGIN = 4;
	private static final int HUD_TOP = 64;
	private static final int COLOR_DEFAULT = 0xFFFDE047;
	private static final int COLOR_DIM = 0xFFB8B8C8;
	private static final int COLOR_LOSS = 0xFFFF5C5C;
	private static final int COLOR_GAIN = 0xFF4ADE80;

	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD (gelir / kâr)", true));
	private final BooleanSetting shardLine = addSetting(new BooleanSetting("shards", "Shard sayacı", true));
	private final BooleanSetting saleNotice = addSetting(new BooleanSetting("salenotice", "Satışta ses çal", true));
	private final BooleanSetting teleportWarning = addSetting(new BooleanSetting("tpawarning", "\"Buraya ışınlan\" uyarısı", true));
	private final BooleanSetting advertFilter = addSetting(new BooleanSetting("advertfilter", "Reklam fısıltılarını gizle", true));
	private final BooleanSetting advertNotice = addSetting(new BooleanSetting("advertnotice", "Gizlenince haber ver", true));
	private final BooleanSetting anyServer = addSetting(new BooleanSetting("anyserver", "Her sunucuda çalış", false));
	private final ColorSetting color = addSetting(new ColorSetting("color", "Renk", COLOR_DEFAULT));

	private final DonutLedger ledger = new DonutLedger();
	private List<HudList.Line> hudLines = List.of();
	private long sessionStart;
	private int ticksSinceSave;
	private int ticksSinceHud;

	public DonutModule() {
		super("donut", "Donut Asistanı", "DonutSMP: alışveriş defteri, ışınlanma tuzağı uyarısı ve reklam filtresi",
				Category.MISC, InputConstants.UNKNOWN.getValue());
		ledger.deserialize(WorldFiles.readLines(FILE));
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || allow(message.getString()));
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) {
				onMessage(message.getString());
			}
		});
		// Oyun kapatılırken modül "kapanmaz": son hali burada yazılır
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> save());
	}

	/** Defter; /donut komutu okur. */
	public DonutLedger ledger() {
		return ledger;
	}

	/** @return silindi mi; modül kapalıysa false */
	public boolean reset() {
		if (!isEnabled()) {
			return false;
		}
		ledger.clear();
		sessionStart = System.currentTimeMillis();
		save();
		return true;
	}

	@Override
	protected void onEnable() {
		ledger.startSession();
		sessionStart = System.currentTimeMillis();
	}

	@Override
	protected void onDisable() {
		save();
		hudLines = List.of();
	}

	private void save() {
		if (ledger.consumeDirty()) {
			WorldFiles.writeLines(FILE, ledger.serialize());
		}
	}

	private boolean active() {
		if (!isEnabled()) {
			return false;
		}
		if (anyServer.get()) {
			return true;
		}
		ServerData server = Minecraft.getInstance().getCurrentServer();
		return server != null && server.ip.toLowerCase(Locale.ROOT).contains(SERVER_MARKER);
	}

	/** Mesaj sohbette gösterilsin mi? Reklam fısıltıları gösterilmez. */
	private boolean allow(String rawMessage) {
		if (!active() || !advertFilter.get()) {
			return true;
		}
		Matcher whisper = WHISPER.matcher(FORMATTING.matcher(rawMessage).replaceAll(""));
		if (!whisper.matches() || !isAdvert(whisper.group(2))) {
			return true;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (advertNotice.get() && player != null) {
			player.sendSystemMessage(Component.literal("§8[Donut] " + whisper.group(1) + Lang.t(" adlı oyuncunun reklam fısıltısı gizlendi")));
		}
		return false;
	}

	/** Metin bir site adresi içeriyor mu? Fısıltıyla site adresi gönderen, pratikte her zaman reklam ya da dolandırıcıdır. */
	public static boolean isAdvert(String text) {
		return WEB_ADDRESS.matcher(text).find();
	}

	private void onMessage(String rawMessage) {
		if (!active()) {
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		DonutLedger.Kind kind = ledger.accept(rawMessage);
		if (kind == DonutLedger.Kind.SOLD && saleNotice.get() && player != null) {
			player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7F, 1.4F);
		}
		if (kind != DonutLedger.Kind.NONE || !teleportWarning.get() || player == null) {
			return;
		}
		Matcher request = TELEPORT_HERE.matcher(FORMATTING.matcher(rawMessage).replaceAll("").trim());
		if (request.matches()) {
			player.sendSystemMessage(Component.literal(CHAT_PREFIX + Lang.t("§cDİKKAT: §e") + request.group(1) + Lang.t("§c seni KENDİ YANINA çağırıyor.")
					+ Lang.t(" §fKabul edersen onun olduğu yere ışınlanırsın; tanımıyorsan tuzak olabilir.")));
			player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F, 0.6F);
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		if (++ticksSinceSave >= AUTOSAVE_INTERVAL_TICKS) {
			ticksSinceSave = 0;
			save();
		}
		if (++ticksSinceHud >= HUD_INTERVAL_TICKS) {
			ticksSinceHud = 0;
			hudLines = hud.get() && active() ? buildHudLines() : List.of();
		}
	}

	private List<HudList.Line> buildHudLines() {
		List<HudList.Line> lines = new ArrayList<>(3);
		long income = ledger.salesTotal() + ledger.deliveredTotal();
		lines.add(new HudList.Line(Lang.t("Donut: gelir ") + DonutLedger.formatMoney(income) + " §7(" + ledger.salesCount() + Lang.t(" satış)  alım ")
				+ DonutLedger.formatMoney(ledger.spentTotal()), color.get()));

		long net = ledger.net();
		String netLine = Lang.t("Kâr ") + (net > 0 ? "+" : "") + DonutLedger.formatMoney(net);
		long elapsed = System.currentTimeMillis() - sessionStart;
		if (elapsed >= MIN_RATE_MILLIS) {
			netLine += Lang.t(" §7bu oturum ") + DonutLedger.formatMoney(Math.round(ledger.sessionNet() * MILLIS_PER_HOUR / elapsed)) + Lang.t("/sa");
		}
		lines.add(new HudList.Line(netLine, net < 0 ? COLOR_LOSS : COLOR_GAIN));

		if (shardLine.get() && ledger.shards() > 0) {
			String shardText = "Shard +" + ledger.shards();
			if (elapsed >= MIN_RATE_MILLIS) {
				shardText += Lang.t(" §7bu oturum ") + Math.round(ledger.sessionShards() * MILLIS_PER_HOUR / elapsed) + Lang.t("/sa");
			}
			lines.add(new HudList.Line(shardText, COLOR_DIM));
		}
		return lines;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "donut.list", Lang.t("Donut Asistanı"),
					graphics.guiWidth() - HUD_MARGIN, HUD_TOP, true);
		}
	}
}
