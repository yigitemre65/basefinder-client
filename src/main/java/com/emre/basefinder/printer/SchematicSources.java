package com.emre.basefinder.printer;

import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/** Yazıcının şema kaynağı: Litematica yüklüyse onun şema dünyası, testte elle verilen sahte kaynak. */
public final class SchematicSources {
	private static @Nullable SchematicSource override;
	private static @Nullable SchematicSource litematica;
	private static boolean probed;

	private SchematicSources() {
	}

	/** Kullanılacak kaynak; Litematica yüklü değilse ve test kaynağı da yoksa null. */
	public static @Nullable SchematicSource get() {
		if (override != null) {
			return override;
		}
		if (!probed) {
			probed = true;
			// LitematicaSource ancak burada yüklenir: Litematica yokken sınıfı hiç çözülmez
			if (FabricLoader.getInstance().isModLoaded("litematica")) {
				litematica = new LitematicaSource();
			}
		}
		return litematica;
	}

	/** Testler için: Litematica yerine bu kaynak kullanılsın (null = asıl kaynağa dön). */
	public static void override(@Nullable SchematicSource source) {
		override = source;
	}
}
