package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Canlı Sayacı: çevredeki canlıları sayar. HUD'da toplam, grup başına sayı (oyuncu, düşman, hayvan, köylü, su
 * canlısı, diğer) ve en kalabalık türler görünür.
 *
 * Kaynak, client'ın bildiği entity'ler: sunucu yalnızca kendi izleme mesafesindeki canlıları gönderir (hayvanlar
 * genelde ~80 blok, oyuncular daha uzak), o yüzden "0 = hepsi" bu mesafeyle sınırlıdır.
 *
 * Kalabalık uyarısı: bir türden menzil içinde `crowd` kadar canlı varsa (hayvan çiftliği, köylü salonu, mob
 * çiftliği = büyük ihtimalle oyuncu yapımı) toast + `[Canlı Sayacı]` log, ortalama konumuyla. Aynı tür aynı
 * 64 bloklık hücrede bir kez bildirilir.
 */
public class LiveCountModule extends Module {
	private static final String TITLE = "Canlı Sayacı";
	private static final int REFRESH_INTERVAL_TICKS = 10;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP = 135;
	private static final int ALERT_CELL_SHIFT = 6;
	private static final int COLOR_TYPE = 0xFFB0B8C4;

	public enum Group {
		PLAYER("Oyuncu", 0xFFFF5555),
		HOSTILE("Düşman", 0xFFFF9944),
		ANIMAL("Hayvan", 0xFF55FF55),
		VILLAGER("Köylü", 0xFF55CCFF),
		WATER("Su canlısı", 0xFF4488FF),
		OTHER("Diğer", 0xFFCCCCCC);

		final String label;
		final int color;

		Group(String label, int color) {
			this.label = label;
			this.color = color;
		}
	}

	/** Son sayımın özeti (testler ve HUD için). */
	public record Snapshot(int total, Map<Group, Integer> groups, Map<EntityType<?>, Integer> types) {
		static final Snapshot EMPTY = new Snapshot(0, Map.of(), Map.of());
	}

	private final IntSetting range = addSetting(new IntSetting("range", "Menzil (0 = client'ın bildiği hepsi)", 64, 0, 256, 8));
	private final IntSetting typeLines = addSetting(new IntSetting("types", "HUD'da gösterilecek tür sayısı", 6, 0, 20, 1));
	private final BooleanSetting players = addSetting(new BooleanSetting("players", "Oyuncuları say", true));
	private final BooleanSetting alert = addSetting(new BooleanSetting("alert", "Kalabalık uyarısı (çiftlik / base izi)", true));
	private final IntSetting crowd = addSetting(new IntSetting("crowd", "Uyarı için bir türden en az", 25, 3, 200, 1));
	private final BooleanSetting alertHostile = addSetting(new BooleanSetting("alerthostile", "Düşman mob kalabalığında da uyar", false));

	private static Snapshot snapshot = Snapshot.EMPTY;
	private static String lastAlert = "";
	private List<HudList.Line> hudLines = List.of();
	private final Set<String> alerted = new HashSet<>();
	private @Nullable ClientLevel alertedLevel;
	private int ticksSinceRefresh = REFRESH_INTERVAL_TICKS;

	public LiveCountModule() {
		super("livecount", TITLE, "Çevrendeki canlıları sayar: toplam, gruplar ve en kalabalık türler; büyük hayvan / köylü kalabalığında haber verir",
				Category.RENDER, NO_KEY);
	}

	public static Snapshot snapshot() {
		return snapshot;
	}

	/** Testler için: son kalabalık uyarısının metni. */
	public static String lastAlert() {
		return lastAlert;
	}

	@Override
	protected void onEnable() {
		ticksSinceRefresh = REFRESH_INTERVAL_TICKS;
	}

	@Override
	protected void onDisable() {
		snapshot = Snapshot.EMPTY;
		hudLines = List.of();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer self = mc.player;
		ClientLevel level = mc.level;
		if (self == null || level == null || ++ticksSinceRefresh < REFRESH_INTERVAL_TICKS) {
			return;
		}
		ticksSinceRefresh = 0;
		if (level != alertedLevel) {
			alertedLevel = level;
			alerted.clear();
		}

		int radius = range.get();
		double limit = radius == 0 ? Double.MAX_VALUE : (double) radius * radius;
		Map<Group, Integer> groups = new EnumMap<>(Group.class);
		Object2IntOpenHashMap<EntityType<?>> types = new Object2IntOpenHashMap<>();
		Map<EntityType<?>, double[]> sums = new HashMap<>();
		Map<EntityType<?>, Group> groupOfType = new HashMap<>();
		int total = 0;
		for (Entity entity : level.entitiesForRendering()) {
			if (entity == self || !(entity instanceof LivingEntity living) || !living.isAlive() || entity.distanceToSqr(self) > limit) {
				continue;
			}
			Group group = groupOf(living);
			if (group == null) {
				continue;
			}
			total++;
			groups.merge(group, 1, Integer::sum);
			EntityType<?> type = entity.getType();
			types.addTo(type, 1);
			groupOfType.putIfAbsent(type, group);
			double[] sum = sums.computeIfAbsent(type, t -> new double[3]);
			sum[0] += entity.getX();
			sum[1] += entity.getY();
			sum[2] += entity.getZ();
		}

		List<Object2IntMap.Entry<EntityType<?>>> sorted = new ArrayList<>(types.object2IntEntrySet());
		sorted.sort((a, b) -> Integer.compare(b.getIntValue(), a.getIntValue()));
		Map<EntityType<?>, Integer> typeCounts = new java.util.LinkedHashMap<>();
		for (Object2IntMap.Entry<EntityType<?>> entry : sorted) {
			typeCounts.put(entry.getKey(), entry.getIntValue());
		}
		snapshot = new Snapshot(total, groups, typeCounts);
		hudLines = buildHud(total, groups, sorted);

		if (alert.get()) {
			for (Object2IntMap.Entry<EntityType<?>> entry : sorted) {
				int count = entry.getIntValue();
				if (count < crowd.get()) {
					break;
				}
				Group group = groupOfType.get(entry.getKey());
				if (group == Group.PLAYER || (group == Group.HOSTILE && !alertHostile.get())) {
					continue;
				}
				double[] sum = sums.get(entry.getKey());
				int x = (int) Math.floor(sum[0] / count);
				int y = (int) Math.floor(sum[1] / count);
				int z = (int) Math.floor(sum[2] / count);
				String key = entry.getKey().getDescriptionId() + "@" + (x >> ALERT_CELL_SHIFT) + "," + (z >> ALERT_CELL_SHIFT);
				if (!alerted.add(key)) {
					continue;
				}
				int distance = (int) Math.round(Math.sqrt(self.distanceToSqr(x + 0.5, y, z + 0.5)));
				String text = count + "x " + entry.getKey().getDescription().getString() + ": §e" + x + " " + y + " " + z + "§r, " + distance + " m";
				BaseFinderClient.LOGGER.info("[Canlı Sayacı] kalabalık: {}", text);
				lastAlert = text;
				Toasts.show(TITLE, text, group.color);
			}
		}
	}

	/** Canlının grubu; sayılmayacaksa null (zırh askısı, kapalıysa oyuncular). */
	private @Nullable Group groupOf(LivingEntity living) {
		if (living instanceof Player) {
			return players.get() ? Group.PLAYER : null;
		}
		// Zırh askısı teknik olarak LivingEntity'dir ama canlı değil
		if (living instanceof ArmorStand) {
			return null;
		}
		if (living instanceof AbstractVillager) {
			return Group.VILLAGER;
		}
		MobCategory category = living.getType().getCategory();
		if (living instanceof Enemy || category == MobCategory.MONSTER) {
			return Group.HOSTILE;
		}
		return switch (category) {
			case CREATURE -> Group.ANIMAL;
			case WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTLS -> Group.WATER;
			default -> Group.OTHER;
		};
	}

	private List<HudList.Line> buildHud(int total, Map<Group, Integer> groups, List<Object2IntMap.Entry<EntityType<?>>> sorted) {
		List<HudList.Line> lines = new ArrayList<>();
		lines.add(new HudList.Line(Lang.t("Toplam") + " " + total, 0xFFFFFFFF));
		for (Group group : Group.values()) {
			Integer count = groups.get(group);
			if (count != null) {
				lines.add(new HudList.Line(Lang.t(group.label) + " " + count, group.color));
			}
		}
		int shown = Math.min(typeLines.get(), sorted.size());
		for (int i = 0; i < shown; i++) {
			Object2IntMap.Entry<EntityType<?>> entry = sorted.get(i);
			lines.add(new HudList.Line("  " + entry.getKey().getDescription().getString() + " " + entry.getIntValue(), COLOR_TYPE));
		}
		return lines;
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "livecount.list", Lang.t(TITLE), HUD_LEFT, HUD_TOP, false);
	}
}
