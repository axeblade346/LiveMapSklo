package org.gotti.wurmonline.clientmods.livehudmap;

import com.wurmonline.client.game.World;

/**
 * What the map shows of ores and trees follows the player's own skills, with the same limits the server uses,
 * so the map never shows more than the player could find out in game:
 *  - range (in tiles): 1 up to 20 skill, +1 per 5 skill above 20 (13 at 80), +1 per 2 skill above 80 (23 at 100)
 *  - ores, sandstone, rock salt, marble and slate: only within the prospecting range of an open (mined) cave tile,
 *    which itself counts as 0; further away they show as plain rock
 *  - quality: none below 20 prospecting, the band name (Poor ... Utmost) from 20, the actual quality from 80
 *  - trees and bushes: type, age, sprouting and harvestable only within the forestry range of the player
 * The skills are read at login, on a server change, every 5 minutes, and on "livemap skillcheck".
 */
public final class Skills {

	public static volatile float prospecting = 0f;
	public static volatile float forestry = 0f;
	public static volatile float farming = 0f;
	/** fieldSkillLimits=false in livemap.properties: every field the client has, whatever your farming (for testing) */
	public static volatile boolean fieldLimits = true;

	private static volatile long nextCheck = 0;
	private static volatile boolean forced = false;
	private static volatile boolean announced = false;

	private Skills() {}

	/** the range in tiles for a skill value */
	public static int range(float s) {
		if (s <= 80f) return 1 + Math.max(0, (int) Math.floor((s - 20f) / 5f));
		return 13 + (int) Math.floor((Math.min(s, 100f) - 80f) / 2f);
	}

	public static int oreRange() { return range(prospecting); }

	/** fields: 5 tiles at 0 farming, +2 per 10 farming up to 90 (23 tiles), then +2 per 2 farming (33 at 100) */
	public static int fieldRange() {
		float s = Math.max(0f, Math.min(farming, 100f));
		if (s <= 90f) return 5 + 2 * (int) Math.floor(s / 10f);
		return 23 + 2 * (int) Math.floor((s - 90f) / 2f);
	}

	/** a field whose type, tending and growth you can't see from where you are (px, py) */
	public static boolean fieldHidden(int x, int y, int px, int py) {
		return fieldLimits && Math.max(Math.abs(x - px), Math.abs(y - py)) > fieldRange();
	}

	public static int treeRange() { return range(forestry); }

	/** a tree or bush beyond the forestry range of the player (px, py): its type, age and fruit are not shown */
	public static boolean treeHidden(com.wurmonline.mesh.Tiles.Tile t, int x, int y, int px, int py) {
		return t != null && (t.isTree() || t.isBush()) && Math.max(Math.abs(x - px), Math.abs(y - py)) > treeRange();
	}

	/** the tile drawn: beyond the forestry range every tree looks like a plain tree and every bush like a plain bush */
	public static com.wurmonline.mesh.Tiles.Tile shown(com.wurmonline.mesh.Tiles.Tile t, int x, int y, int px, int py) {
		if (!treeHidden(t, x, y, px, py)) return t;
		return t.isBush() ? com.wurmonline.mesh.Tiles.Tile.TILE_BUSH : com.wurmonline.mesh.Tiles.Tile.TILE_TREE;
	}

	/** what is shown after an ore or rock name for a quality, by prospecting: "", " (Good)" or " (73 QL)" */
	public static String qualityText(int ql) {
		float p = prospecting;
		if (p < 20f) return "";
		if (p >= 80f) return " (" + ql + " QL)";
		return " (" + band(ql) + " " + bandRange(ql) + ")";
	}

	/** the names used in the Event tab when prospecting or analysing */
	public static String band(int ql) {
		if (ql < 30) return "Poor";
		if (ql < 40) return "Acceptable";
		if (ql < 60) return "Normal";
		if (ql < 80) return "Good";
		if (ql < 95) return "Very good";
		return "Utmost";
	}

	/** the quality range of a band, as on the wiki: "40-59" */
	public static String bandRange(int ql) {
		if (ql < 30) return "20-29";
		if (ql < 40) return "30-39";
		if (ql < 60) return "40-59";
		if (ql < 80) return "60-79";
		if (ql < 95) return "80-94";
		return "95-99";
	}

	/** check again soon (server change) */
	public static void reset() { nextCheck = 0; announced = false; }

	/** check on the next game tick and say the result in the console */
	public static void force() { forced = true; }

	/**
	 * Called every game tick: reads the skills when it is time. Returns a console line when the skills were read and
	 * something changed, on the first read, or when a check was asked for; otherwise null.
	 */
	public static String tick(World w) {
		long now = System.currentTimeMillis();
		boolean f = forced;
		if (!f && now < nextCheck) return null;
		forced = false;
		float p = 0f, fo = 0f, fa = 0f;
		try {
			p = w.getPlayer().getSkillSet().getSkillValue("Prospecting");
			fo = w.getPlayer().getSkillSet().getSkillValue("Forestry");
			fa = w.getPlayer().getSkillSet().getSkillValue("Farming");
		} catch (Exception e) {
			// not logged in yet
		}
		if (p <= 0f && fo <= 0f && fa <= 0f) {
			// the server has not sent the skills yet (login): try again in 10 seconds, keep the smallest limits meanwhile
			nextCheck = now + 10000L;
			return f ? "your skills have not been received from the server yet, the smallest limits apply until then" : null;
		}
		nextCheck = now + 5 * 60000L;
		boolean changed = p != prospecting || fo != forestry || fa != farming;
		prospecting = p;
		forestry = fo;
		farming = fa;
		if (changed) DeedData.redraw();
		if (!f && !changed && announced) return null;
		announced = true;
		String q = p < 20f ? "no ore quality shown (from 20 prospecting)" : p < 80f ? "ore quality shown as Poor ... Utmost (actual quality from 80 prospecting)" : "actual ore quality shown";
		int or = oreRange(), tr = treeRange(), fr = fieldRange();
		String fields = fieldLimits ? String.format(java.util.Locale.ROOT, "fields up to %d tiles from you", fr)
				: "fields everywhere (fieldSkillLimits=false, for testing)";
		return String.format(java.util.Locale.ROOT, "prospecting %.2f, forestry %.2f, farming %.2f : ores up to %d %s from an open cave tile, %s; tree details up to %d %s from you; %s",
				p, fo, fa, or, or == 1 ? "tile" : "tiles", q, tr, tr == 1 ? "tile" : "tiles", fields);
	}
}
