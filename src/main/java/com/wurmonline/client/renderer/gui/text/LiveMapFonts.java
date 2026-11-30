package com.wurmonline.client.renderer.gui.text;

import java.awt.Font;
import java.util.HashMap;
import java.util.Map;

import com.wurmonline.client.options.Options;

/** Fonts for the Livemap buttons, scaled with the size of the map window. */
public final class LiveMapFonts {

	private static final Map<Integer, TextFont> fonts = new HashMap<>();

	private LiveMapFonts() {
	}

	/** the game's normal text at the given scale (1 = the game's own size) */
	public static TextFont scaled(float scale) {
		int base = Options.fontSizeDefault.value();
		int size = Math.max(8, Math.round(base * scale));
		if (size == base) return TextFont.getText();
		// SimpleTextFont draws (GuiTextFont only measures): the same kind the game uses for its own text
		return fonts.computeIfAbsent(size, s -> new SimpleTextFont(new Font("SansSerif", Font.PLAIN, s), false));
	}
}
