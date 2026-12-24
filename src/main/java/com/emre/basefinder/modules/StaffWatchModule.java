package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Admin Uyarısı: yakında bir yetkili seni izliyor olabilirse haber verir. Client'ın görebildiği izler:
 * <ul>
 * <li>Tab listesinde yetkili: rütbe öneki / takım öneki / tab adı anahtar kelimelerden birini içeriyor (admin, mod...),
 * ya da isim elle yazılan listede.</li>
 * <li>Tab listesinde izleyici (spectator) moduna geçen oyuncu.</li>
 * <li>Bağlı ama tab listesinde gizlenmiş oyuncu (bazı vanish eklentileri böyle saklar).</li>
 * <li>Menzil içinde: yetkili, görünmez, izleyici modunda ya da tab listesinde hiç olmayan oyuncu entity'si.</li>
 * <li>Bu şüpheli oyunculardan biri sana 1,5 sn boyunca bakarsa: "seni izliyor".</li>
 * </ul>
 * Sınır: tam vanish (sunucu entity'yi hiç göndermez) client'tan görülemez; bu modül sunucunun sızdırdığı izleri yakalar.
 */
public class StaffWatchModule extends Module {
	private static final String TITLE = "Admin Uyarısı";
	private static final int COLOR_INFO = 0xFFFFCC55;
	private static final int COLOR_DANGER = 0xFFFF4444;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP = 200;
	private static final int TAB_INTERVAL_TICKS = 20;
	private static final long REPEAT_MILLIS = 60_000L;
	private static final long HIDDEN_CONFIRM_MILLIS = 3_000L;
	/** Bakış açısı bu kadar derecenin altındaysa sana bakıyor sayılır. */
	private static final double LOOK_DEGREES = 10.0;
	private static final int LOOK_TICKS = 30;
	private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
	private static final Pattern FORMATTING = Pattern.compile("§.");

	private final IntSetting range = addSetting(new IntSetting("range", "Yakın menzili", 48, 8, 160, 8));
	private final StringSetting keywords = addSetting(new StringSetting("keywords", "Yetkili rütbe kelimeleri (virgülle)",
			"admin,mod,helper,owner,staff,yetkili,manager,support,dev", 200));
	private final StringSetting names = addSetting(new StringSetting("names", "Bilinen yetkili isimleri (virgülle)", "", 300));
	private final BooleanSetting spectator = addSetting(new BooleanSetting("spectator", "İzleyici moduna geçeni uyar", true));
	private final BooleanSetting invisible = addSetting(new BooleanSetting("invisible", "Yakındaki görünmez oyuncuyu uyar", true));
	private final BooleanSetting hidden = addSetting(new BooleanSetting("hidden", "Tab listesinde gizli oyuncuyu uyar", true));
	private final BooleanSetting look = addSetting(new BooleanSetting("look", "Şüpheli oyuncu sana bakarsa uyar", true));
	private final BooleanSetting sound = addSetting(new BooleanSetting("sound", "Sesli uyarı", true));

	private static String lastAlert = "";
	private final Map<String, Long> alertedAt = new HashMap<>();
	private final Set<UUID> staffOnline = new HashSet<>();
	private final Set<UUID> spectators = new HashSet<>();
	private final Map<UUID, Long> hiddenSince = new HashMap<>();
	private final Map<UUID, Integer> lookTicks = new HashMap<>();
	private List<HudList.Line> hudLines = List.of();
	private @Nullable ClientLevel lastLevel;
	private boolean firstScan = true;
	private int ticks;

	public StaffWatchModule() {
		super("staffwatch", TITLE, "Yakında bir yetkili (admin, mod) varsa, görünmez / izleyici modunda biri varsa ya da biri seni izliyorsa uyarır",
				Category.MISC, NO_KEY);
	}

	/** Testler için: son uyarının metni. */
	public static String lastAlert() {
		return lastAlert;
	}

	@Override
	protected void onEnable() {
		reset();
	}

	@Override
	protected void onDisable() {
		reset();
	}

	private void reset() {
		alertedAt.clear();
		staffOnline.clear();
		spectators.clear();
		hiddenSince.clear();
		lookTicks.clear();
		hudLines = List.of();
		firstScan = true;
		ticks = 0;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer self = mc.player;
		ClientLevel level = mc.level;
		ClientPacketListener connection = mc.getConnection();
		if (self == null || level == null || connection == null) {
			return;
		}
		if (level != lastLevel) {
			lastLevel = level;
			lookTicks.clear();
		}
		if (ticks++ % TAB_INTERVAL_TICKS == 0) {
			scanTab(self, connection);
		}
		scanNearby(self, level, connection);
	}

	/** Tab listesi: yetkili girişleri, izleyici moduna geçenler, tab'da gizlenmiş bağlı oyuncular. */
	private void scanTab(LocalPlayer self, ClientPacketListener connection) {
		Set<String> keywordList = split(keywords.get());
		Set<String> nameList = split(names.get());
		Set<UUID> listed = new HashSet<>();
		for (PlayerInfo info : connection.getListedOnlinePlayers()) {
			listed.add(info.getProfile().id());
		}
		Set<UUID> online = new HashSet<>();
		List<String> newStaff = new ArrayList<>();
		long now = System.currentTimeMillis();
		for (PlayerInfo info : connection.getOnlinePlayers()) {
			UUID id = info.getProfile().id();
			String name = info.getProfile().name();
			if (id.equals(self.getUUID())) {
				continue;
			}
			online.add(id);
			if (isStaff(info, keywordList, nameList) && staffOnline.add(id)) {
				newStaff.add(rankOf(info) + name);
			}
			if (info.getGameMode() == GameType.SPECTATOR) {
				if (spectators.add(id) && spectator.get() && !firstScan) {
					alert("spec:" + name, Lang.t("İzleyici moduna geçti") + ": " + name, COLOR_DANGER, true);
				}
			} else {
				spectators.remove(id);
			}
			if (!listed.contains(id) && isRealPlayer(id, name)) {
				long since = hiddenSince.computeIfAbsent(id, k -> now);
				if (hidden.get() && now - since >= HIDDEN_CONFIRM_MILLIS) {
					alert("hidden:" + name, Lang.t("Tab listesinde gizli bağlı oyuncu") + ": " + name, COLOR_DANGER, true);
				}
			} else {
				hiddenSince.remove(id);
			}
		}
		staffOnline.retainAll(online);
		spectators.retainAll(online);
		hiddenSince.keySet().retainAll(online);
		if (!newStaff.isEmpty()) {
			alert("staff:" + String.join(",", newStaff), Lang.t("Oyunda yetkili") + ": " + String.join(", ", newStaff), COLOR_INFO, false);
		}
		firstScan = false;
	}

	/** Menzil içindeki şüpheli oyuncular ve sana bakanlar. */
	private void scanNearby(LocalPlayer self, ClientLevel level, ClientPacketListener connection) {
		Set<String> keywordList = split(keywords.get());
		Set<String> nameList = split(names.get());
		double limit = (double) range.get() * range.get();
		List<HudList.Line> lines = new ArrayList<>();
		Set<UUID> present = new HashSet<>();
		for (Player other : level.players()) {
			if (other == self || other.distanceToSqr(self) > limit) {
				continue;
			}
			String name = other.getGameProfile().name();
			PlayerInfo info = connection.getPlayerInfo(other.getUUID());
			List<String> reasons = new ArrayList<>();
			if (info != null && isStaff(info, keywordList, nameList)) {
				reasons.add(Lang.t("yetkili"));
			}
			if (other.isSpectator() || info != null && info.getGameMode() == GameType.SPECTATOR) {
				reasons.add(Lang.t("izleyici modu"));
			}
			if (invisible.get() && other.isInvisible()) {
				reasons.add(Lang.t("görünmez"));
			}
			if (hidden.get() && info == null && isRealPlayer(other.getUUID(), name)) {
				reasons.add(Lang.t("tab'da yok"));
			}
			if (reasons.isEmpty()) {
				continue;
			}
			present.add(other.getUUID());
			int distance = (int) Math.round(Math.sqrt(other.distanceToSqr(self)));
			String why = String.join(", ", reasons);
			alert("near:" + name, Lang.t("Yakında") + " " + name + " (" + why + ", " + distance + " m)", COLOR_DANGER, true);

			boolean watching = false;
			if (look.get() && isLookingAt(other, self)) {
				int seen = lookTicks.merge(other.getUUID(), 1, Integer::sum);
				if (seen >= LOOK_TICKS) {
					watching = true;
					alert("look:" + name, name + " " + Lang.t("seni izliyor!") + " (" + distance + " m)", COLOR_DANGER, true);
				}
			} else {
				lookTicks.computeIfPresent(other.getUUID(), (k, v) -> v > 1 ? v - 1 : null);
			}
			lines.add(new HudList.Line(name + " · " + distance + " m · " + why + (watching ? " · " + Lang.t("bakıyor") : ""),
					watching ? COLOR_DANGER : COLOR_INFO));
		}
		lookTicks.keySet().retainAll(present);
		if (!staffOnline.isEmpty()) {
			lines.add(new HudList.Line(Lang.t("Oyunda yetkili") + ": " + staffOnline.size(), COLOR_INFO));
		}
		hudLines = lines;
	}

	/** Diğer oyuncunun bakışı senin gövdene LOOK_DEGREES içinde mi. */
	private static boolean isLookingAt(Player viewer, LocalPlayer target) {
		Vec3 eye = viewer.getEyePosition();
		Vec3 view = viewer.getViewVector(1.0F);
		double best = -1;
		for (double y : new double[] {target.getY() + 0.3, target.getY() + target.getBbHeight() * 0.6, target.getEyeY()}) {
			Vec3 to = new Vec3(target.getX(), y, target.getZ()).subtract(eye);
			double length = to.length();
			if (length < 1.0E-3) {
				return true;
			}
			best = Math.max(best, view.dot(to) / length);
		}
		return best >= Math.cos(Math.toRadians(LOOK_DEGREES));
	}

	private static boolean isStaff(PlayerInfo info, Set<String> keywordList, Set<String> nameList) {
		String name = info.getProfile().name();
		if (nameList.contains(name.toLowerCase(Locale.ROOT))) {
			return true;
		}
		return isStaffText(decoration(info), keywordList);
	}

	/**
	 * Rütbe yazısı yetkili kelimesi içeriyor mu. Kelime, bir harf dizisinin başında aranır: "mod" "Moderatör"ü yakalar
	 * ama "Ammo" gibi bir şeyin ortasını değil.
	 */
	public static boolean isStaffText(String decoration, Set<String> keywordList) {
		String text = FORMATTING.matcher(decoration).replaceAll("").toLowerCase(Locale.ROOT);
		for (String keyword : keywordList) {
			int index = text.indexOf(keyword);
			while (index >= 0) {
				if (index == 0 || !Character.isLetter(text.charAt(index - 1))) {
					return true;
				}
				index = text.indexOf(keyword, index + 1);
			}
		}
		return false;
	}

	/** İsmin dışındaki tab süsü: takım öneki/soneki ve tab adındaki isim olmayan kısım. */
	private static String decoration(PlayerInfo info) {
		String name = info.getProfile().name();
		StringBuilder text = new StringBuilder();
		PlayerTeam team = info.getTeam();
		if (team != null) {
			text.append(team.getPlayerPrefix().getString()).append(' ').append(team.getPlayerSuffix().getString()).append(' ');
		}
		Component display = info.getTabListDisplayName();
		if (display != null) {
			text.append(display.getString().replace(name, " "));
		}
		return text.toString();
	}

	private static String rankOf(PlayerInfo info) {
		String rank = FORMATTING.matcher(decoration(info)).replaceAll("").trim().replaceAll("\\s+", " ");
		return rank.isEmpty() || rank.length() > 24 ? "" : "[" + rank + "] ";
	}

	/** NPC değil gerçek oyuncu gibi mi: geçerli isim ve Mojang (sürüm 4) UUID'si. Citizens NPC'leri sürüm 2 kullanır. */
	private static boolean isRealPlayer(UUID id, String name) {
		return id.version() == 4 && PLAYER_NAME.matcher(name).matches();
	}

	public static Set<String> split(String raw) {
		Set<String> out = new HashSet<>();
		for (String part : raw.split(",")) {
			String trimmed = part.trim().toLowerCase(Locale.ROOT);
			if (!trimmed.isEmpty()) {
				out.add(trimmed);
			}
		}
		return out;
	}

	private void alert(String key, String text, int color, boolean loud) {
		long now = System.currentTimeMillis();
		Long last = alertedAt.get(key);
		if (last != null && now - last < REPEAT_MILLIS) {
			return;
		}
		alertedAt.put(key, now);
		lastAlert = text;
		BaseFinderClient.LOGGER.info("[Admin Uyarısı] {}", text);
		Toasts.show(TITLE, text, color);
		LocalPlayer player = Minecraft.getInstance().player;
		if (loud && sound.get() && player != null) {
			player.playSound(SoundEvents.ANVIL_LAND, 0.4F, 1.8F);
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "staffwatch.list", Lang.t(TITLE), HUD_LEFT, HUD_TOP, false);
		}
	}
}
