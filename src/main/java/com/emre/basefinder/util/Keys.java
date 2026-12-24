package com.emre.basefinder.util;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Oyunun tuşlarını modüllerin "basılı tutması". Bir modül tuşu {@link KeyMapping#setDown} ile bastırdığında oyunun
 * aklındaki durum fiziksel tuştan ayrılır; modül bırakırken {@link #reset} tuşu yeniden gerçek klavye durumuna eşitler.
 */
public final class Keys {
	private Keys() {
	}

	/** Tuş klavyede ya da farede gerçekten basılı mı? (Sol / sağ / orta dışındaki fare tuşlarında oyunun bildiği durum.) */
	public static boolean isPhysicallyDown(KeyMapping key) {
		InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(key);
		if (bound.getType() == InputConstants.Type.KEYBOARD) {
			return InputConstants.isKeyDown(bound.getValue());
		}
		if (bound.getType() == InputConstants.Type.MOUSE) {
			// Fare tuşu: oyunun bildiği durum modülün bastırdığı durumdur (setDown); gerçek durum MouseHandler'dan okunur. Yoksa
			// sağ tıkı basılı tutan modül (yeme) bıraktığında sağ tık basılı kalıyordu
			var mouse = Minecraft.getInstance().mouseHandler;
			switch (bound.getValue()) {
				case 0: return mouse.isLeftPressed();
				case 1: return mouse.isRightPressed();
				case 2: return mouse.isMiddlePressed();
				default: return key.isDown();
			}
		}
		return key.isDown();
	}

	/** Tuşun durumunu klavyedeki gerçek durumuna döndürür. */
	public static void reset(KeyMapping key) {
		key.setDown(isPhysicallyDown(key));
	}
}
