package com.emre.basefinder.module;

import com.emre.basefinder.i18n.Lang;
/** ClickGUI'nin sol menüsündeki sekmeler. */
public enum Category {
	FINDER("Bulucu"),
	RENDER("Görüntü"),
	COMBAT("Savaş"),
	MISC("Diğer");

	private final String label;

	Category(String label) {
		this.label = label;
	}

	public String label() {
		return Lang.t(label);
	}
}
