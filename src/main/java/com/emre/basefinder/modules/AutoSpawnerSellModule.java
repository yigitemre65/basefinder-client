package com.emre.basefinder.modules;

import com.emre.basefinder.donut.MenuClicker;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.market.MenuDump;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.setting.StringSetting;
import com.emre.basefinder.util.BlockClicks;
import com.emre.basefinder.util.Rotations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * DonutSMP spawner'larının biriken ganimetini satar: belirli aralıklarla menzildeki her spawner'a sağ tıklar, açılan
 * menüde satış düğmesine (adıyla bulunur) ve istenirse onaya basar, menüyü kapatıp sıradakine geçer. Düğme bulunamazsa
 * o spawner atlanır ve menü config/basefinder/menu-dump.txt dosyasına yazılır.
 *
 * Menü düzeni sunucuda doğrulanmadı; düğmenin adı ayarlardan değiştirilebilir.
 */
public class AutoSpawnerSellModule extends Module {
	private enum State { IDLE, OPEN, WAIT_MENU, SELL, CONFIRM, CLOSE }

	private static final int MENU_TIMEOUT = 40;
	private static final int FIND_TIMEOUT = 30;

	private final StringSetting button = addSetting(new StringSetting("button", "Satış düğmesinin adı", "Sell", 64));
	private final BooleanSetting confirm = addSetting(new BooleanSetting("confirm", "Onay çıkarsa bas", true));
	private final IntSetting interval = addSetting(new IntSetting("interval", "Satış aralığı (dakika)", 5, 1, 60, 1));
	private final IntSetting range = addSetting(new IntSetting("range", "Menzil (blok)", 4, 1, 6, 1));
	private final IntSetting stepDelay = addSetting(new IntSetting("delay", "Adımlar arası (tick)", 6, 2, 40, 1));

	private final Deque<BlockPos> queue = new ArrayDeque<>();
	private State state = State.IDLE;
	private long nextRunAt;
	private int wait;
	private int timer;
	private int sold;

	public AutoSpawnerSellModule() {
		super("autospawnersell", "Auto Spawner Sell", "Yakındaki spawner'ların ganimetini belirli aralıklarla menüsünden satar", Category.MISC, NO_KEY);
	}

	@Override
	protected void onEnable() {
		state = State.IDLE;
		nextRunAt = 0;
		queue.clear();
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		AbstractContainerMenu menu = player.containerMenu;
		switch (state) {
			case IDLE -> {
				if (System.currentTimeMillis() < nextRunAt || mc.gui.screen() != null) {
					return;
				}
				nextRunAt = System.currentTimeMillis() + interval.get() * 60_000L;
				collectSpawners(mc, player);
				sold = 0;
				state = queue.isEmpty() ? State.IDLE : State.OPEN;
			}
			case OPEN -> {
				BlockPos pos = queue.peekFirst();
				if (pos == null) {
					report(player);
					state = State.IDLE;
					return;
				}
				BlockHitResult target = mc.level.getBlockState(pos).is(Blocks.SPAWNER) ? BlockClicks.onBlock(pos) : null;
				if (target == null) {
					queue.pollFirst();
					return;
				}
				// Bakış bu tick'in hareket paketiyle gider, tıklama paketten hemen sonra (ayrı bakış paketi yok). Sırada
				// başka modülün bakışı varsa sonraki tick yeniden denenir
				if (!Rotations.faceThen(target.getLocation(), () -> BlockClicks.rightClick(target))) {
					return;
				}
				state = State.WAIT_MENU;
				timer = 0;
			}
			case WAIT_MENU -> {
				if (menu != player.inventoryMenu && mc.gui.screen() instanceof AbstractContainerScreen<?>) {
					state = State.SELL;
					timer = 0;
					wait = stepDelay.get();
				} else if (++timer > MENU_TIMEOUT) {
					queue.pollFirst();
					state = State.OPEN;
				}
			}
			case SELL -> {
				int slot = MenuClicker.find(player, menu, button.get());
				if (slot == MenuClicker.NOT_FOUND) {
					if (++timer > FIND_TIMEOUT) {
						MenuDump.write(mc, player, "AutoSpawnerSell: '" + button.get() + "' bulunamadı");
						state = State.CLOSE;
					}
					return;
				}
				MenuClicker.click(mc, player, menu, slot);
				sold++;
				timer = 0;
				wait = stepDelay.get();
				state = confirm.get() ? State.CONFIRM : State.CLOSE;
			}
			case CONFIRM -> {
				int slot = MenuClicker.findConfirm(player, menu);
				if (slot != MenuClicker.NOT_FOUND) {
					MenuClicker.click(mc, player, menu, slot);
					wait = stepDelay.get();
					state = State.CLOSE;
				} else if (++timer > FIND_TIMEOUT / 3) {
					// Onay istenmediyse satış zaten yapıldı
					state = State.CLOSE;
				}
			}
			case CLOSE -> {
				if (mc.gui.screen() instanceof AbstractContainerScreen<?>) {
					player.closeContainer();
				}
				queue.pollFirst();
				wait = stepDelay.get();
				state = State.OPEN;
			}
		}
	}

	private void collectSpawners(Minecraft mc, LocalPlayer player) {
		queue.clear();
		int r = range.get();
		double maxSq = player.blockInteractionRange() * player.blockInteractionRange();
		for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-r, -r, -r), player.blockPosition().offset(r, r, r))) {
			if (mc.level.getBlockState(pos).is(Blocks.SPAWNER) && BlockClicks.eyeDistanceSq(pos) <= maxSq) {
				queue.add(pos.immutable());
			}
		}
	}

	private void report(LocalPlayer player) {
		if (sold > 0) {
			player.sendSystemMessage(Component.literal("§d[" + name() + "] §f" + Lang.f("%d spawner satıldı", sold)));
		}
	}
}
