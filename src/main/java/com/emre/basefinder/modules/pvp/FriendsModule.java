package com.emre.basefinder.modules.pvp;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.util.Friends;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Arkadaşlar: açıkken savaş modülleri (TriggerBot, Auto Mace, Shield Breaker...) listedeki oyunculara vurmaz. Bir
 * oyuncuya bakıp orta tıklayınca listeye eklenir / çıkarılır (bkz. MinecraftMixin.pickBlockOrEntity). Liste
 * {@code config/basefinder/friends.txt} dosyasında durur.
 */
public class FriendsModule extends Module {
	private static FriendsModule instance;

	private final BooleanSetting middleClick = addSetting(new BooleanSetting("middleclick", "Orta tıkla ekle / çıkar", true));

	public FriendsModule() {
		super("friends", "Friends", "Arkadaş listesindekilere savaş modülleri vurmaz; orta tıkla ekle", Category.COMBAT, NO_KEY);
		instance = this;
	}

	@Override
	public boolean enabledByDefault() {
		return true;
	}

	@Override
	public boolean showInList() {
		return false;
	}

	@Override
	protected void onEnable() {
		Friends.setFriendProtection(true);
	}

	@Override
	protected void onDisable() {
		Friends.setFriendProtection(false);
	}

	/** Orta tık: nişangahtaki oyuncuyu arkadaş listesine ekler ya da çıkarır. true ise oyunun blok seçmesi atlanır. */
	public static boolean onMiddleClick(Minecraft mc) {
		if (instance == null || !instance.isEnabled() || !instance.middleClick.get()) {
			return false;
		}
		if (!(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player player)) {
			return false;
		}
		String name = player.getGameProfile().name();
		boolean added = Friends.toggle(name);
		mc.player.sendOverlayMessage(Component.literal(added ? Lang.t("§aArkadaş eklendi: ") + name : Lang.t("§eArkadaş çıkarıldı: ") + name));
		return true;
	}

	/** Takım arkadaşlarına (skor tablosu takımı) vurmaz. */
	public static class TeamsModule extends Module {
		public TeamsModule() {
			super("teams", "Teams", "Aynı takımdaki oyunculara savaş modülleri vurmaz", Category.COMBAT, NO_KEY);
		}

		@Override
		public boolean showInList() {
			return false;
		}

		@Override
		protected void onEnable() {
			Friends.setTeamProtection(true);
		}

		@Override
		protected void onDisable() {
			Friends.setTeamProtection(false);
		}
	}
}
