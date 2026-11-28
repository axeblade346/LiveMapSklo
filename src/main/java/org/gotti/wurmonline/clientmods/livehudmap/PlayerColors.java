package org.gotti.wurmonline.clientmods.livehudmap;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.wurmonline.client.renderer.Color;
import com.wurmonline.client.renderer.OutlineColors;
import com.wurmonline.client.renderer.cell.CreatureCellRenderable;

/**
 * Player dot colours, the same as the names in the Local tab:
 * 1. a colour the server set for that name (changeMemberColor, e.g. helpers/CAs), Local tab first;
 * 2. otherwise the attitude colour the game uses: ally (citizens, alliance), friend, hostile, GM, dev;
 * 3. otherwise white.
 */
public final class PlayerColors {

	private static final Map<String, float[]> local = new ConcurrentHashMap<>();
	private static final Map<String, float[]> other = new ConcurrentHashMap<>();
	private static Field attitudeField;

	/** settings (null = use the game's colour) */
	public static float[] myColor = { 1f, 0f, 0f };
	public static float[] neutralColor = null, allyColor = null, friendColor = null, hostileColor = null, gmColor = null, devColor = null;
	public static boolean useServerNameColors = true;

	/** "#FF8800", "FF8800" or "255,136,0"; empty or "game" = null (use the game's colour) */
	public static float[] parse(String v) {
		if (v == null) return null;
		v = v.trim();
		if (v.isEmpty() || v.equalsIgnoreCase("game") || v.equalsIgnoreCase("default")) return null;
		try {
			if (v.contains(",")) {
				String[] p = v.split(",");
				return new float[] { Integer.parseInt(p[0].trim()) / 255f, Integer.parseInt(p[1].trim()) / 255f, Integer.parseInt(p[2].trim()) / 255f };
			}
			if (v.startsWith("#")) v = v.substring(1);
			int rgb = Integer.parseInt(v, 16);
			return new float[] { ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f };
		} catch (Exception e) {
			return null;
		}
	}

	private PlayerColors() {}

	/** called from the hook on ChatPanelComponent.changeMemberColor(tab, name, r, g, b) */
	public static void memberColor(String tab, String name, float r, float g, float b) {
		if (name == null) return;
		String key = name.trim().toLowerCase();
		float[] c = { r, g, b };
		if (tab != null && tab.trim().equalsIgnoreCase("local")) local.put(key, c);
		else other.put(key, c);
	}

	public static float[] get(CreatureCellRenderable c, String firstName) {
		if (useServerNameColors) {
			String key = firstName == null ? "" : firstName.toLowerCase();
			float[] set = local.get(key);
			if (set == null) set = other.get(key);
			if (set != null) return set;
		}
		return attitudeColor(attitude(c));
	}

	/** the same groups as the Local tab (ChatPanelComponent.getAttitudeColor); your settings win */
	private static float[] attitudeColor(int attitude) {
		switch (attitude) {
		case 1: case 5: return pick(allyColor, OutlineColors.ALLY);
		case 7: return pick(friendColor, OutlineColors.FRIEND);
		case 4: return pick(hostileColor, OutlineColors.HOSTILE);
		case 3: return pick(gmColor, OutlineColors.GM);
		case 6: return pick(devColor, OutlineColors.DEV);
		default: return neutralColor != null ? neutralColor : new float[] { 1f, 1f, 1f };
		}
	}

	private static float[] pick(float[] mine, Color game) {
		if (mine != null) return mine;
		return game == null ? new float[] { 1f, 1f, 1f } : new float[] { game.r, game.g, game.b };
	}

	private static int attitude(CreatureCellRenderable c) {
		try {
			if (attitudeField == null) {
				Field f = CreatureCellRenderable.class.getDeclaredField("attitude");
				f.setAccessible(true);
				attitudeField = f;
			}
			return attitudeField.getInt(c);
		} catch (Exception e) {
			return 0;
		}
	}
}
