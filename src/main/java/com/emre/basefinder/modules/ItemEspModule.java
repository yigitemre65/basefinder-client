package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ChoiceSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Yere düşmüş eşyaları duvar arkasından kutuyla işaretler; renk eşyanın nadirliğine göre seçilir.
 * Kalabalık yerlerde (farm, dövüş sonrası) yalnızca aranan eşyalar kalsın diye nadirliğe ve ada göre süzülebilir.
 */
public class ItemEspModule extends Module {
	private static final int MAX_BOXES_PER_FRAME = 300;
	private static final int MAX_FILTER_LENGTH = 96;
	// Eşya küçük olduğu için yazı, canlılardakinden küçük tutulur; yoksa eşyayı kapatır
	private static final float LABEL_MIN_SCALE = 0.12F;
	private static final double LABEL_GAP = 0.12;

	private final BooleanSetting names = addSetting(new BooleanSetting("names", "İsim ve adet", true));
	private final BooleanSetting tracers = addSetting(new BooleanSetting("tracers", "Yön çizgileri", false));
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 64, 16, 256, 16));
	private final ChoiceSetting minRarity = addSetting(new ChoiceSetting("minrarity", "En düşük nadirlik", 0, "Hepsi", "Sıra dışı", "Nadir", "Destansı"));
	private final StringSetting nameFilter = addSetting(new StringSetting("filter", "Sadece adı şunu içerenler (virgülle)", "", MAX_FILTER_LENGTH));
	private final ColorSetting commonColor = addSetting(new ColorSetting("commoncolor", "Sıradan eşya rengi", 0xFFFFFFFF));
	private final IntSetting lineWidth = addSetting(new IntSetting("linewidth", "Çizgi kalınlığı", 1, 1, 4, 1));

	/** Ad süzgecinin çözülmüş hali; ayar metni değişince yeniden çözülür (her karede bölmek gereksiz). */
	private String parsedFilter = "";
	private List<String> filterTerms = List.of();

	public ItemEspModule() {
		super("itemesp", "Item ESP", "Yere düşmüş eşyaları duvar arkasından işaretler",
				Category.FINDER, InputConstants.KEY_J);
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		Vec3 tracerStart = EspDraw.tracerStart(context.camera());
		float partialTick = context.deltaTracker().getGameTimeDeltaPartialTick(false);
		double maxDistanceSqr = (double) range.get() * range.get();
		int drawn = 0;
		int rarityFloor = minRarity.get();
		List<String> terms = filterTerms();

		for (Entity entity : context.level().entitiesForRendering()) {
			if (!(entity instanceof ItemEntity item) || item.distanceToSqr(cameraPos) > maxDistanceSqr) {
				continue;
			}
			ItemStack stack = item.getItem();
			if (stack.isEmpty() || stack.getRarity().ordinal() < rarityFloor || !matches(stack, terms)) {
				continue;
			}

			int color = stack.getRarity() == Rarity.COMMON ? commonColor.get() : colorOf(stack.getRarity());
			AABB box = EspDraw.interpolatedBox(item, partialTick);
			boolean boxDrawn = EspDraw.box(box, color, lineWidth.get(), cameraPos);
			if (tracers.get()) {
				EspDraw.tracer(tracerStart, box.getCenter(), color, 1.0F, cameraPos);
			} else if (!boxDrawn) {
				// Ekran dışındaki eşya sınıra sayılmaz ve adı hiç kurulmaz
				continue;
			}
			if (names.get() && boxDrawn) {
				String name = stack.getHoverName().getString();
				EspDraw.label(stack.getCount() > 1 ? name + " x" + stack.getCount() : name, box, cameraPos, color,
						LABEL_MIN_SCALE, LABEL_GAP);
			}
			if (++drawn >= MAX_BOXES_PER_FRAME) {
				return;
			}
		}
	}

	private List<String> filterTerms() {
		String raw = nameFilter.get();
		if (!raw.equals(parsedFilter)) {
			parsedFilter = raw;
			List<String> terms = new ArrayList<>();
			for (String term : raw.toLowerCase(Locale.ROOT).split(",")) {
				if (!term.isBlank()) {
					terms.add(term.trim());
				}
			}
			filterTerms = terms;
		}
		return filterTerms;
	}

	/** Süzgeç boşsa her eşya geçer; değilse görünen adı ya da kimliği (ör. "totem_of_undying") terimlerden birini içermeli. */
	private static boolean matches(ItemStack stack, List<String> terms) {
		if (terms.isEmpty()) {
			return true;
		}
		String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		for (String term : terms) {
			if (name.contains(term) || id.contains(term)) {
				return true;
			}
		}
		return false;
	}

	private static int colorOf(Rarity rarity) {
		return switch (rarity) {
			case COMMON -> 0xFFFFFFFF;
			case UNCOMMON -> 0xFFFFFF55;
			case RARE -> 0xFF55FFFF;
			case EPIC -> 0xFFFF55FF;
		};
	}
}
