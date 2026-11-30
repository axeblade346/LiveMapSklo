package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.renderer.gui.text.TextFont;

/**
 * The mouse-over text over the Livemap, scaled with the map window.
 * The game's tooltip code (Renderer.renderPickData) asks font() for its font; the mod changes those reads at start-up.
 * Only while the mouse is over the map: every other tooltip keeps the game's own font.
 */
public final class LiveMapTooltip {

	private static volatile TextFont active = null;

	private LiveMapTooltip() {
	}

	/** called at the start of every pick (HeadsUpDisplay.pick): not over the map until the map says so */
	public static void clear() {
		active = null;
	}

	/** the map was picked this frame, with the font for its size (null = the game's own) */
	static void over(TextFont font) {
		active = font;
	}

	public static TextFont font(TextFont gameFont) {
		TextFont f = active;
		return f != null ? f : gameFont;
	}
}
