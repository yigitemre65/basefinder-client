package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.VillagerDataHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Canlıları duvar arkasından kutuyla işaretler. Yedi grup ayrı ayrı açılıp kapatılır ve ayrı renkte çizilir:
 * oyuncular, köylüler (gezgin tüccar dahil), zombi köylüler, Wither, Wither iskeletleri, düşman moblar ve hayvanlar.
 * Tarama gerekmez: client zaten görüş mesafesindeki entity'leri bilir, her karede onların üzerinden geçilir.
 */
public class EntityEspModule extends Module {
	private static final int MAX_BOXES_PER_FRAME = 300;
	private static final int COLOR_HEALTH_FULL = 0xFF4ADE80;
	private static final int COLOR_HEALTH_HALF = 0xFFFACC15;
	private static final int COLOR_HEALTH_LOW = 0xFFFF4D4D;
	private static final int COLOR_HEALTH_EMPTY = 0xFF3A3A4A;
	private static final float HEALTH_BAR_WIDTH = 3.0F;
	/** Can çubuğunun kutunun köşesinden dışarı taşma payı; kutunun kendi çizgisiyle üst üste binmesin. */
	private static final double HEALTH_BAR_OFFSET = 0.12;
	/** Kutu ekran dışındayken üstündeki yazının hâlâ görünebileceği pay (blok). */
	private static final double LABEL_MARGIN = 1.5;

	private enum Group {
		PLAYER(0xFFFF4D6D),
		VILLAGER(0xFF38BDF8),
		ZOMBIE_VILLAGER(0xFFC084FC),
		WITHER(0xFFE2E8F0),
		WITHER_SKELETON(0xFF2DD4BF),
		HOSTILE(0xFFFF9F1A),
		PASSIVE(0xFF4ADE80);

		private final int color;

		Group(int color) {
			this.color = color;
		}
	}

	private final BooleanSetting players = addSetting(new BooleanSetting("players", "Oyuncular", true));
	private final BooleanSetting villagers = addSetting(new BooleanSetting("villagers", "Köylüler", true));
	private final BooleanSetting zombieVillagers = addSetting(new BooleanSetting("zombievillagers", "Zombi köylüler", true));
	private final BooleanSetting hostiles = addSetting(new BooleanSetting("hostiles", "Düşman moblar", true));
	private final BooleanSetting passives = addSetting(new BooleanSetting("passives", "Hayvanlar", true));
	private final BooleanSetting names = addSetting(new BooleanSetting("names", "İsim ve mesafe", true));
	private final BooleanSetting details = addSetting(new BooleanSetting("details", "Eldeki eşya / meslek", true));
	private final BooleanSetting healthBar = addSetting(new BooleanSetting("healthbar", "Can çubuğu", true));
	private final BooleanSetting tracers = addSetting(new BooleanSetting("tracers", "Yön çizgileri", false));
	private final BooleanSetting playerTracers = addSetting(new BooleanSetting("playertracers", "Oyunculara çizgi", true));
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil", 64, 16, 256, 16));
	private final BooleanSetting withers = addSetting(new BooleanSetting("withers", "Wither", true));
	private final BooleanSetting witherTracers = addSetting(new BooleanSetting("withertracers", "Wither'a çizgi", true));
	private final BooleanSetting witherSkeletons = addSetting(new BooleanSetting("witherskeletons", "Wither iskeletleri", true));

	public EntityEspModule() {
		super("entityesp", "Canlı ESP", "Oyuncuları, köylüleri, zombi köylüleri, Wither'ı, Wither iskeletlerini, düşman mobları ve hayvanları duvar arkasından işaretler",
				Category.FINDER, InputConstants.KEY_H);
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		Vec3 cameraPos = context.camera().position();
		Vec3 tracerStart = EspDraw.tracerStart(context.camera());
		float partialTick = context.deltaTracker().getGameTimeDeltaPartialTick(false);
		double maxDistanceSqr = (double) range.get() * range.get();
		Entity self = Minecraft.getInstance().player;
		int drawn = 0;

		for (Entity entity : context.level().entitiesForRendering()) {
			if (entity == self || !(entity instanceof LivingEntity living) || !living.isAlive()) {
				continue;
			}
			Group group = groupOf(living);
			// Wither menzil ayarına takılmaz: nadirdir ve uzaktan da haberdar olmak istenir
			if (group == null || group != Group.WITHER && living.distanceToSqr(cameraPos) > maxDistanceSqr) {
				continue;
			}

			AABB box = EspDraw.interpolatedBox(living, partialTick);
			boolean boxDrawn = EspDraw.target(box, group.color, cameraPos);
			boolean tracer = tracers.get() || group == Group.PLAYER && playerTracers.get() || group == Group.WITHER && witherTracers.get();
			if (tracer) {
				EspDraw.tracer(tracerStart, box.getCenter(), group.color, 1.0F, cameraPos);
			}
			// Ekran dışındaki canlının yazısı ve can çubuğu üretilmez (yazı kutudan biraz taşar, ona pay bırakılır);
			// sınıra da sayılmaz ki bakılan yöndekiler başka yöndekiler yüzünden kesilmesin
			if (!boxDrawn && !EspDraw.isVisible(box, LABEL_MARGIN)) {
				if (tracer && ++drawn >= MAX_BOXES_PER_FRAME) {
					return;
				}
				continue;
			}
			// İsimler açıkken can etiketin altındaki çubukta, kapalıyken kutunun yanında görünür
			if (healthBar.get() && !names.get()) {
				drawHealthBar(living, box, cameraPos);
			}
			if (names.get()) {
				float health = healthBar.get() && living.getMaxHealth() > 0.0F ? Mth.clamp(living.getHealth() / living.getMaxHealth(), 0.0F, 1.0F) : -1.0F;
				EspDraw.label(living.getName().getString(), infoOf(living, group, box.getCenter().distanceTo(cameraPos)), box, cameraPos, group.color, health);
			}
			if (++drawn >= MAX_BOXES_PER_FRAME) {
				return;
			}
		}
	}

	/** Canlının grubu; o grup ayarlardan kapalıysa (ya da canlı sayılmıyorsa) null. */
	private @Nullable Group groupOf(LivingEntity living) {
		if (living instanceof Player) {
			return players.get() ? Group.PLAYER : null;
		}
		// Zırh askısı teknik olarak LivingEntity'dir ama canlı değil
		if (living instanceof ArmorStand) {
			return null;
		}
		if (living instanceof AbstractVillager) {
			return villagers.get() ? Group.VILLAGER : null;
		}
		// Zombi köylü de düşman mobdur; kendi grubunda kalsın diye düşman kontrolünden önce ayrılır
		if (living instanceof ZombieVillager) {
			return zombieVillagers.get() ? Group.ZOMBIE_VILLAGER : null;
		}
		// Wither de düşman mobdur; kendi grubunda kalsın diye düşman kontrolünden önce ayrılır
		if (living instanceof WitherBoss) {
			return withers.get() ? Group.WITHER : null;
		}
		// Kale (fortress) ararken diğer düşmanlar kapatılıp sadece bunlar izlenebilsin diye ayrı grup
		if (living instanceof WitherSkeleton) {
			return witherSkeletons.get() ? Group.WITHER_SKELETON : null;
		}
		if (living instanceof Enemy || living.getType().getCategory() == MobCategory.MONSTER) {
			return hostiles.get() ? Group.HOSTILE : null;
		}
		return passives.get() ? Group.PASSIVE : null;
	}

	/** "Elmas Kılıç · 20 can · 14 m" */
	private String infoOf(LivingEntity living, Group group, double distance) {
		String detail = details.get() ? detailOf(living, group) : "";
		// Emilim (altın elma) kalpleri de sayılır: gerçekte kaç vuruş dayanacağını o gösterir
		int health = Mth.ceil(living.getHealth() + living.getAbsorptionAmount());
		return (detail.isEmpty() ? "" : detail + " · ") + health + Lang.t(" can") + " · " + Math.round(distance) + " m";
	}

	/** Oyuncuda elindeki eşya, köylüde ve zombi köylüde mesleği (iyileşiyorsa o da); gösterilecek bir şey yoksa boş metin. */
	private static String detailOf(LivingEntity living, Group group) {
		if (group == Group.PLAYER) {
			ItemStack held = living.getMainHandItem();
			return held.isEmpty() ? "" : held.getHoverName().getString();
		}
		if (living instanceof VillagerDataHolder holder) {
			String profession = holder.getVillagerData().profession().value().name().getString();
			return living instanceof ZombieVillager zombie && zombie.isConverting() ? profession + Lang.t(", iyileşiyor") : profession;
		}
		return "";
	}

	/** Kutunun bir köşesinde dikey çubuk: dolu kısım kalan canla orantılı ve can azaldıkça yeşilden kırmızıya döner. */
	private static void drawHealthBar(LivingEntity living, AABB box, Vec3 cameraPos) {
		float maxHealth = living.getMaxHealth();
		if (maxHealth <= 0.0F) {
			return;
		}
		float fraction = Mth.clamp(living.getHealth() / maxHealth, 0.0F, 1.0F);
		double x = box.maxX + HEALTH_BAR_OFFSET;
		double z = box.maxZ + HEALTH_BAR_OFFSET;
		double filledTop = Mth.lerp(fraction, box.minY, box.maxY);

		int color = fraction > 0.66F ? COLOR_HEALTH_FULL : fraction > 0.33F ? COLOR_HEALTH_HALF : COLOR_HEALTH_LOW;
		EspDraw.line(new Vec3(x, box.minY, z), new Vec3(x, filledTop, z), color, HEALTH_BAR_WIDTH, cameraPos);
		if (fraction < 1.0F) {
			EspDraw.line(new Vec3(x, filledTop, z), new Vec3(x, box.maxY, z), COLOR_HEALTH_EMPTY, HEALTH_BAR_WIDTH, cameraPos);
		}
	}
}
