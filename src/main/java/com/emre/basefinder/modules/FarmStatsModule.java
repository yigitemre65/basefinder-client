package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * AFK farmın verimini ölçer ve HUD'da adet ve saatlik hızla gösterir. Kapatıp açınca sayaç sıfırlanır.
 *
 * Asıl ölçü öldürülen moblardır: farmlarda ganimet huniyle sandığa gider, oyuncunun envanterine hiç girmez.
 * Evoker her ölümünde tam bir totem düşürdüğü için ölen Evoker sayısı totem sayısıdır. Yalnızca oyuncunun
 * görüş (entity) menzilindeki ölümler görülür. Biten raidler de sayılır (raid çubuğu kalkınca).
 *
 * İsteğe bağlı ikinci ölçü envantere giren eşyalardır.
 *
 * Sayım envanter farkından yapılır (saniyede bir): bir eşyanın sayısı arttıysa artış "toplandı" sayılır, azalış
 * (satış, sandığa koyma) yok sayılır. Sandıktan geri alınan eşya da artış olduğu için yeniden sayılır.
 */
public class FarmStatsModule extends Module {
	private static final int TICKS_PER_SECOND = 20;
	private static final long MS_PER_HOUR = 3_600_000L;
	private static final long MS_PER_MINUTE = 60_000L;
	/** Bundan kısa sürede saatlik hız anlamsız (birkaç eşya dev bir hıza çevrilir); o zamana kadar yazılmaz. */
	private static final long MIN_RATE_MS = 60_000L;
	private static final int COLOR_LINE = 0xFFE5E7EB;
	private static final int COLOR_TOTEM = 0xFFFDE047;
	private static final int COLOR_ITEM = 0xFF9CA3AF;
	private static final int HUD_LEFT = 4;
	private static final int HUD_TOP_OFFSET = 10;

	private final BooleanSetting countKills = addSetting(new BooleanSetting("kills", "Öldürülen mobları say (totem = Evoker)", true));
	private final BooleanSetting countItems = addSetting(new BooleanSetting("items", "Envantere giren eşyaları say", false));
	private final IntSetting rows = addSetting(new IntSetting("rows", "Gösterilen eşya sayısı", 5, 1, 12, 1));
	private final BooleanSetting showRate = addSetting(new BooleanSetting("rate", "Saatlik hızı göster", true));
	private final ColorSetting titleColor = addSetting(new ColorSetting("titlecolor", "Başlık rengi", 0xFFFDE047));

	/** Modül açıldığından beri toplanan adetler. Tek modül örneği var; test de buradan okur. */
	private static final Object2IntMap<Item> GAINED = new Object2IntOpenHashMap<>();

	/** Modül açıldığından beri görülen mob ölümleri, türe göre. */
	private static final Object2IntMap<EntityType<?>> KILLED = new Object2IntOpenHashMap<>();

	/** Bir önceki tick'te ölmekte olan mobların kimlikleri: ölüm animasyonu süren mob yeniden sayılmasın. */
	private IntSet dying = new IntOpenHashSet();
	private boolean raidRunning;
	private int raids;
	private final Object2IntMap<Item> lastCounts = new Object2IntOpenHashMap<>();
	private List<HudList.Line> hudLines = List.of();
	private long startedAt;
	private int ticks;
	private boolean hasSnapshot;

	public FarmStatsModule() {
		super("farmstats", "Farm Sayacı", "AFK farmın verimi: ölen moblardan totem (Evoker) ve raid sayısı, saatlik hızla",
				Category.MISC, InputConstants.UNKNOWN.getValue());
	}

	/** Modül açıldığından beri bu eşyadan kaç tane toplandı. */
	public static int gained(Item item) {
		return GAINED.getInt(item);
	}

	/** Modül açıldığından beri bu türden kaç mobun öldüğü görüldü. */
	public static int killed(EntityType<?> type) {
		return KILLED.getInt(type);
	}

	@Override
	protected void onEnable() {
		GAINED.clear();
		KILLED.clear();
		dying = new IntOpenHashSet();
		raidRunning = false;
		raids = 0;
		lastCounts.clear();
		hasSnapshot = false;
		hudLines = List.of();
		startedAt = System.currentTimeMillis();
		ticks = 0;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) {
			// Sunucu değişirken envanter bir an boş görünür; dönüşte hepsi "toplanmış" sayılmasın
			hasSnapshot = false;
			return;
		}
		if (countKills.get() && mc.level != null) {
			countDeaths(mc.level);
			boolean running = AutoRaidModule.isRaidRunning(mc);
			if (raidRunning && !running) {
				raids++;
			}
			raidRunning = running;
		}
		if (ticks++ % TICKS_PER_SECOND != 0) {
			return;
		}
		Object2IntMap<Item> counts = count(player.getInventory());
		if (hasSnapshot && countItems.get()) {
			for (Object2IntMap.Entry<Item> entry : counts.object2IntEntrySet()) {
				int increase = entry.getIntValue() - lastCounts.getInt(entry.getKey());
				if (increase > 0) {
					GAINED.mergeInt(entry.getKey(), increase, Integer::sum);
				}
			}
		}
		lastCounts.clear();
		lastCounts.putAll(counts);
		hasSnapshot = true;
		hudLines = buildHud(System.currentTimeMillis() - startedAt);
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (!hudLines.isEmpty()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "farmstats.list", Lang.t("Farm Sayacı"),
					HUD_LEFT, graphics.guiHeight() / 2 + HUD_TOP_OFFSET, false);
		}
	}

	/** Bu tick ölmeye başlayan mobları sayar (ölen mob, animasyonu bitene kadar dünyada kalır). */
	private void countDeaths(ClientLevel level) {
		IntSet dyingNow = new IntOpenHashSet();
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof Mob mob && mob.isDeadOrDying()) {
				dyingNow.add(mob.getId());
				if (!dying.contains(mob.getId())) {
					KILLED.mergeInt(mob.getType(), 1, Integer::sum);
				}
			}
		}
		dying = dyingNow;
	}

	private static Object2IntMap<Item> count(Inventory inventory) {
		Object2IntMap<Item> counts = new Object2IntOpenHashMap<>();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!stack.isEmpty()) {
				counts.mergeInt(stack.getItem(), stack.getCount(), Integer::sum);
			}
		}
		return counts;
	}

	private List<HudList.Line> buildHud(long elapsedMs) {
		List<HudList.Line> lines = new ArrayList<>();
		lines.add(new HudList.Line("Farm " + duration(elapsedMs), titleColor.get()));
		if (countKills.get()) {
			// Totem satırı hep en üstte: farmın asıl ürünü, başka moblar daha çok ölse de gözden kaçmasın
			lines.add(new HudList.Line(withRate("Totem " + KILLED.getInt(EntityTypes.EVOKER), KILLED.getInt(EntityTypes.EVOKER), elapsedMs), COLOR_TOTEM));
			if (raids > 0) {
				lines.add(new HudList.Line(withRate("Raid " + raids, raids, elapsedMs), COLOR_LINE));
			}
			List<Object2IntMap.Entry<EntityType<?>>> mobs = new ArrayList<>(KILLED.object2IntEntrySet());
			mobs.sort((a, b) -> Integer.compare(b.getIntValue(), a.getIntValue()));
			for (Object2IntMap.Entry<EntityType<?>> entry : mobs.subList(0, Math.min(mobs.size(), rows.get()))) {
				lines.add(new HudList.Line(withRate(entry.getKey().getDescription().getString() + " " + entry.getIntValue(), entry.getIntValue(), elapsedMs), COLOR_LINE));
			}
		}
		if (!countItems.get()) {
			return lines;
		}
		List<Object2IntMap.Entry<Item>> top = new ArrayList<>(GAINED.object2IntEntrySet());
		top.sort((a, b) -> Integer.compare(b.getIntValue(), a.getIntValue()));
		for (Object2IntMap.Entry<Item> entry : top.subList(0, Math.min(top.size(), rows.get()))) {
			lines.add(new HudList.Line(withRate("+" + entry.getIntValue() + " " + new ItemStack(entry.getKey()).getHoverName().getString(), entry.getIntValue(), elapsedMs), COLOR_ITEM));
		}
		return lines;
	}

	/** Satırın sonuna saatlik hızı ekler (ayar açıksa ve yeterince süre geçtiyse). */
	private String withRate(String line, int count, long elapsedMs) {
		if (!showRate.get() || elapsedMs < MIN_RATE_MS || count == 0) {
			return line;
		}
		return line + " §7(" + Math.round((double) count * MS_PER_HOUR / elapsedMs) + Lang.t("/sa)");
	}

	/** 4_500_000 -> "1sa 15dk", 300_000 -> "5dk". */
	private static String duration(long elapsedMs) {
		long hours = elapsedMs / MS_PER_HOUR;
		long minutes = elapsedMs % MS_PER_HOUR / MS_PER_MINUTE;
		return hours > 0 ? Lang.f("%dsa %ddk", hours, minutes) : Lang.f("%ddk", minutes);
	}
}
