package org.gotti.wurmonline.clientmods.livehudmap;

import java.util.logging.Level;
import java.util.logging.Logger;

import com.wurmonline.client.game.CaveDataBuffer;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.PickData;

/**
 * Cave ceiling heights: adds the four corner heights, the height above the floor and the border slopes of a cave
 * ceiling to its mouse-over text. The game keeps these heights for drawing the cave but never shows them, and a
 * ceiling has no corners or borders to pick. Read-only: nothing is sent to the server.
 */
public final class CaveHeights {

	private static final Logger logger = Logger.getLogger(CaveHeights.class.getName());
	/** CaveWallPicker wall side of a ceiling */
	private static final int CEILING = 1;
	/** CaveDataBuffer returns this outside the area it has data for */
	private static final int NO_DATA = -100;

	/** caveHeights in livemap.properties, livemap caveheights on|off */
	public static boolean enabled = true;
	private static boolean errorLogged = false;

	private CaveHeights() {
	}

	/** called from CaveWallPicker.getHoverDescription after the game's own text */
	public static void describe(PickData pd, World world, int x, int y, int side) {
		if (!enabled || side != CEILING || pd == null || world == null) return;
		try {
			CaveDataBuffer cb = world.getCaveBuffer();
			if (cb == null) return;
			// corners: NW = (x,y), NE = (x+1,y), SW = (x,y+1), SE = (x+1,y+1)
			int[] f = { cb.getRawFloor(x, y), cb.getRawFloor(x + 1, y), cb.getRawFloor(x, y + 1), cb.getRawFloor(x + 1, y + 1) };
			int[] c = { cb.getRawCeiling(x, y), cb.getRawCeiling(x + 1, y), cb.getRawCeiling(x, y + 1), cb.getRawCeiling(x + 1, y + 1) };
			for (int i = 0; i < 4; i++) if (f[i] == NO_DATA || c[i] == NO_DATA) return;
			pd.addText("Ceiling corners : NW " + c[0] + "   NE " + c[1]);
			pd.addText("Ceiling corners : SW " + c[2] + "   SE " + c[3]);
			pd.addText("From floor : NW " + (c[0] - f[0]) + "   NE " + (c[1] - f[1]));
			pd.addText("From floor : SW " + (c[2] - f[2]) + "   SE " + (c[3] - f[3]));
			pd.addText("Ceiling slopes : " + slopes(c));
		} catch (Throwable t) {
			if (!errorLogged) {
				errorLogged = true;
				logger.log(Level.WARNING, Msg.text("cave ceiling heights stopped working: " + t), t);
			}
		}
	}

	/** border slopes N, E, S, W as the height difference between the border's two corners */
	private static String slopes(int[] h) {
		int n = Math.abs(h[1] - h[0]), e = Math.abs(h[3] - h[1]), s = Math.abs(h[3] - h[2]), w = Math.abs(h[2] - h[0]);
		if (n == 0 && e == 0 && s == 0 && w == 0) return "flat";
		return "N " + n + "   E " + e + "   S " + s + "   W " + w;
	}
}
