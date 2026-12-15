package com.emre.basefinder.module;

import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.util.LagWatch;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Modülleri tutar, tuşlarını dinler ve event'leri açık olan modüllere dağıtır. */
public class ModuleManager {
	private final List<Module> modules = new ArrayList<>();
	private final ModuleTimings timings = new ModuleTimings();
	private Runnable changeListener = () -> {
	};
	/** Oyunda tek bir yönetici var; testler modüllere buradan ulaşır. */
	private static ModuleManager instance;

	public ModuleManager() {
		instance = this;
	}

	public static ModuleManager instance() {
		return instance;
	}

	public void register(Module module) {
		modules.add(module);
	}

	/** Bir modül açılıp kapandığında çağrılır (config'i kaydetmek için). */
	public void setChangeListener(Runnable changeListener) {
		this.changeListener = changeListener;
	}

	/** Modüllerin harcadığı süreler; ölçüm Profiler modülü açıkken yapılır. */
	public ModuleTimings timings() {
		return timings;
	}

	public List<Module> all() {
		return Collections.unmodifiableList(modules);
	}

	public List<Module> byCategory(Category category) {
		return modules.stream().filter(module -> module.category() == category).toList();
	}

	public void toggle(Module module) {
		module.setEnabled(!module.isEnabled());
		changeListener.run();

		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			String state = module.isEnabled() ? Lang.t("§aAÇIK") : Lang.t("§cKAPALI");
			mc.player.sendOverlayMessage(Component.literal(module.name() + ": " + state));
		}
	}

	public void onTick(Minecraft mc) {
		for (Module module : modules) {
			while (module.keyMapping().consumeClick()) {
				toggle(module);
			}
			if (!module.isEnabled()) {
				continue;
			}
			long started = System.nanoTime();
			module.onTick(mc);
			long spent = System.nanoTime() - started;
			LagWatch.moduleTime(module.id(), "tick", spent);
			if (timings.enabled()) {
				timings.addTick(module, spent);
			}
		}
		if (timings.enabled()) {
			timings.endTick();
		}
	}

	public void onWorldRender(LevelExtractionContext context) {
		for (Module module : modules) {
			if (!module.isEnabled()) {
				continue;
			}
			long started = System.nanoTime();
			module.onWorldRender(context);
			long spent = System.nanoTime() - started;
			LagWatch.moduleTime(module.id(), "çizimde", spent);
			if (timings.enabled()) {
				timings.addFrame(module, spent);
			}
		}
	}

	public void onPreMotion(Minecraft mc) {
		for (Module module : modules) {
			if (module.isEnabled()) {
				long started = System.nanoTime();
				module.onPreMotion(mc);
				LagWatch.moduleTime(module.id(), "hareket öncesi", System.nanoTime() - started);
			}
		}
	}

	public void onPostMotion(Minecraft mc) {
		for (Module module : modules) {
			if (module.isEnabled()) {
				module.onPostMotion(mc);
			}
		}
	}

	public void onAttackEntity(Minecraft mc, Entity target) {
		for (Module module : modules) {
			if (module.isEnabled()) {
				module.onAttackEntity(mc, target);
			}
		}
	}

	public void onBlockBreakingProgress(Minecraft mc, BlockPos pos, Direction direction) {
		for (Module module : modules) {
			if (module.isEnabled()) {
				module.onBlockBreakingProgress(mc, pos, direction);
			}
		}
	}

	/** Giden paketi açık modüllerden geçirir; biri null döndürürse paket gönderilmez. */
	public @Nullable Packet<?> filterOutgoing(Packet<?> packet) {
		Packet<?> current = packet;
		for (Module module : modules) {
			if (module.isEnabled()) {
				current = module.onSendPacket(current);
				if (current == null) {
					return null;
				}
			}
		}
		return current;
	}

	/** Gelen paketi açık modüllere sorar; biri isterse paket işlenmez. Ağ thread'inde çalışır. */
	public boolean blocksIncoming(Packet<?> packet) {
		for (Module module : modules) {
			if (module.isEnabled() && module.onReceivePacket(packet)) {
				return true;
			}
		}
		return false;
	}

	/** Karenin son adımı: HUD dünyadan sonra çizilir, bu yüzden kare burada sayılır. */
	public void onHud(GuiGraphicsExtractor graphics) {
		for (Module module : modules) {
			if (!module.isEnabled()) {
				continue;
			}
			if (timings.enabled()) {
				long started = System.nanoTime();
				module.onHud(graphics);
				timings.addFrame(module, System.nanoTime() - started);
			} else {
				module.onHud(graphics);
			}
		}
		if (timings.enabled()) {
			timings.endFrame();
		}
	}
}
