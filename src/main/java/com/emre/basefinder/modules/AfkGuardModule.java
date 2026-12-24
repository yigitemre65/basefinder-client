package com.emre.basefinder.modules;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * AFK farm başında ölmemek için: tehlike görünce sunucudan çıkar ve nedenini bağlantı kesildi ekranına yazar.
 *
 * Tehlikeler (her biri ayrı açılıp kapanır): totem patladı, hasar alıp can sınırın altına düştü, yakına başka bir
 * oyuncu geldi. Çıkmak dışında hiçbir şey yapmaz; sunucu dövüş sırasında çıkanı cezalandırıyorsa o ceza aynen geçerlidir.
 */
public class AfkGuardModule extends Module {
	private static final String TITLE = "AFK Koruması";

	private final BooleanSetting onTotemPop = addSetting(new BooleanSetting("totempop", "Totem patlayınca çık", true));
	private final IntSetting healthLimit = addSetting(new IntSetting("health", "Can sınırı (yarım kalp, 0 = kapalı)", 8, 0, 19, 1));
	private final BooleanSetting onPlayer = addSetting(new BooleanSetting("player", "Yakına oyuncu gelince çık", false));
	private final IntSetting playerRange = addSetting(new IntSetting("range", "Oyuncu mesafesi (blok)", 16, 4, 128, 4));

	/** Bir önceki tick'te ellerden birinde totem var mıydı? */
	private boolean heldTotem;
	private float lastHealth;

	public AfkGuardModule() {
		super("afkguard", TITLE, "AFK'da tehlike görünce sunucudan çıkar: totem patlaması, düşük can, yaklaşan oyuncu",
				Category.MISC, InputConstants.UNKNOWN.getValue());
	}

	/** Oyuna girer girmez (ör. düşük canla) kendini sunucudan atmasın: her oturumda elle açılır. */
	@Override
	public boolean persistsEnabled() {
		return false;
	}

	@Override
	protected void onEnable() {
		LocalPlayer player = Minecraft.getInstance().player;
		heldTotem = player != null && holdsTotem(player);
		lastHealth = player == null ? 0.0F : player.getHealth();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			return;
		}
		boolean holding = holdsTotem(player);
		// Totem elden çıktı ve totemin verdiği iki etki birden var: totem kullanıldı (elle bırakmak etki vermez)
		boolean popped = heldTotem && !holding && player.hasEffect(MobEffects.FIRE_RESISTANCE) && player.hasEffect(MobEffects.ABSORPTION);
		heldTotem = holding;
		float health = player.getHealth();
		boolean damaged = health < lastHealth;
		lastHealth = health;

		String reason = danger(onTotemPop.get() && popped, damaged, health, healthLimit.get(),
				onPlayer.get() ? nearestPlayer(mc, player, playerRange.get()) : null);
		if (reason != null) {
			setEnabled(false);
			player.connection.getConnection().disconnect(Component.literal(TITLE + ": " + reason));
		}
	}

	/**
	 * Çıkmayı gerektiren neden; yoksa null.
	 *
	 * @param damaged      bu tick can azaldı mı (modül düşük canla açıldıysa hemen çıkmasın: yeni hasar beklenir)
	 * @param nearbyPlayer menzildeki en yakın oyuncunun adı; yoksa (ya da bu kontrol kapalıysa) null
	 */
	public static @Nullable String danger(boolean totemPopped, boolean damaged, float health, int healthLimit, @Nullable String nearbyPlayer) {
		if (totemPopped) {
			return Lang.t("totem patladı");
		}
		if (damaged && health > 0.0F && health <= healthLimit) {
			return Lang.t("can ") + Math.round(health) + Lang.t(" yarım kalbe düştü");
		}
		if (nearbyPlayer != null) {
			return nearbyPlayer + Lang.t(" yaklaştı");
		}
		return null;
	}

	private static boolean holdsTotem(LocalPlayer player) {
		return player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) || player.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
	}

	private static @Nullable String nearestPlayer(Minecraft mc, LocalPlayer self, int range) {
		AbstractClientPlayer nearest = null;
		double nearestSqr = (double) range * range;
		for (AbstractClientPlayer other : mc.level.players()) {
			double distanceSqr = other.distanceToSqr(self);
			// Oyuncu listesinde olmayanlar sunucunun NPC'leridir
			if (other != self && distanceSqr <= nearestSqr && self.connection.getPlayerInfo(other.getUUID()) != null) {
				nearest = other;
				nearestSqr = distanceSqr;
			}
		}
		return nearest == null ? null : nearest.getGameProfile().name();
	}
}
