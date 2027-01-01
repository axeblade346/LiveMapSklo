package org.gotti.wurmonline.clientmods.livehudmap;

import java.util.ArrayList;
import java.util.List;

import com.wurmonline.shared.util.MulticolorLineSegment;

/**
 * Prospecting a vein only says roughly how much ore is left. This puts the number of times it can still be mined behind
 * the line. The ranges are those of wurmpedia.com, Prospecting, "Vein depletion" (version of 24 Nov 2018).
 */
public class VeinAmount {
	private static final String[][] RANGES = {
			{"There is plenty of ore left.", "more than 10000"},
			{"Only a few weeks mining remain here.", "between 5000 and 10000"},
			{"The ore is starting to deplete.", "between 3000 and 5000"},
			{"You should start to prospect for another vein of this ore.", "between 1000 and 3000"},
			{"The ore will run out soon.", "between 100 and 1000"},
			{"The ore will run out any hour.", "1-100"}};

	private VeinAmount() {}

	private static String range(String tab, String text) {
		if (tab == null || text == null || !tab.endsWith("Event")) return null;
		String t = text.trim();
		for (String[] r : RANGES) if (r[0].equals(t)) return " (" + r[1] + ")";
		return null;
	}

	/** called from HeadsUpDisplay.textMessage: the line to show */
	public static String add(String tab, String text) {
		String r = range(tab, text);
		return r == null ? text : text.trim() + r;
	}

	/** the same for a line in several colours; the range gets the colour of the last part */
	public static List add(String tab, List segments) {
		if (segments == null || segments.isEmpty()) return segments;
		StringBuilder sb = new StringBuilder();
		for (Object o : segments) {
			if (!(o instanceof MulticolorLineSegment)) return segments;
			sb.append(((MulticolorLineSegment) o).getText());
		}
		String r = range(tab, sb.toString());
		if (r == null) return segments;
		MulticolorLineSegment last = (MulticolorLineSegment) segments.get(segments.size() - 1);
		List<Object> out = new ArrayList<Object>(segments);
		out.add(new MulticolorLineSegment(r, last.getColor()));
		return out;
	}
}
