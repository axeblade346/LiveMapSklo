package org.gotti.wurmonline.clientmods.livehudmap;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

/**
 * Deeds from the server's deeds.json (var deeds; deeds =[{...},...];), chosen by the name of the
 * server you are on. Loading runs in the background; the map redraws when it is done.
 */
public class DeedData {

	final static Logger logger = Logger.getLogger(DeedData.class.getName());

	/** one deed: inner area and perimeter, in tiles (inclusive) */
	public static final class Deed {
		public final String name;
		public final int x0, y0, x1, y1;      // deed
		public final int px0, py0, px1, py1;  // deed + perimeter
		Deed(String name, int x0, int y0, int x1, int y1, int per) {
			this.name = name;
			this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
			this.px0 = x0 - per; this.py0 = y0 - per; this.px1 = x1 + per; this.py1 = y1 + per;
		}
		boolean inDeed(int x, int y) { return x >= x0 && x <= x1 && y >= y0 && y <= y1; }
		boolean inPerimeter(int x, int y) { return x >= px0 && x <= px1 && y >= py0 && y <= py1; }
	}

	/** server name (as the game shows it) -> deeds.json address */
	private static final Map<String, String> servers = new LinkedHashMap<>();

	public static volatile boolean mShowDeeds = true;
	private static volatile List<Deed> deeds = Collections.emptyList();
	/** 0 = nothing, 1 = deed, 2 = perimeter; replaced as a whole when new data arrives */
	private static volatile byte[][] map = new byte[0][0];
	private static volatile String loadedServer = "";
	private static volatile String status = "no deed data yet";
	/** re-download the deed file this often (the server updates it up to once a day) */
	public static volatile int refreshMinutes = 30;
	private static volatile long lastLoad = 0;
	private static volatile boolean loading = false;
	/** shown once in the Event tab: first load on a server, and when the deeds on the web map change */
	private static volatile String notice = null;
	/** the Event tab warning about the web map delay (deedWarning= / console: livemap warning on|off) */
	public static volatile boolean warning = true;
	public static final String SKILL_NOTE = "Ore, tree and field information and range are updated by checking your prospecting, forestry and farming skills every 5 minutes."
			+ " To force the mod to check them between the built-in checks, open the console by pressing F1 and type in: livemap skillcheck.";
	public static final String WARNING_OFF = "To turn off this warning, press F1 to open the game console window and type in: livemap warning off";
	private static volatile String noticeServer = "";
	private static volatile String noticeDeedsKey = "";

	public static String takeNotice() {
		String n = notice;
		notice = null;
		return n;
	}
	private static volatile Runnable onChange;

	public static void setServers(Map<String, String> s) {
		synchronized (servers) { servers.clear(); servers.putAll(s); }
	}

	// ---------------------------------------------------------------- map size (ore quality) and Infinity
	/** known map sizes (Sklotopolis built in, size.<server>= in livemap.properties); the web map image checks them */
	private static final Map<String, Integer> sizes = new LinkedHashMap<>();
	/** servers whose deeds.<name>= the player set by hand: left alone by the Infinity check */
	private static final java.util.Set<String> userSet = new java.util.HashSet<>();
	/** "auto": the newest unlimited/<n>/ folder with a deeds.json is Infinity, the one before Old Infinity; or a number */
	public static volatile String infinity = "auto";
	private static volatile boolean infinityChecked = false;
	/** a server size from the console (serversize) or from the map: shown in the console on the next game tick */
	private static volatile String sizeNotice = null;

	public static void setSizes(Map<String, Integer> s, java.util.Set<String> byHand) {
		synchronized (sizes) { sizes.clear(); sizes.putAll(s); }
		synchronized (userSet) { userSet.clear(); userSet.addAll(byHand); }
	}

	public static String takeSizeNotice() {
		String n = sizeNotice;
		sizeNotice = null;
		return n;
	}

	private static void setServerSize(int size, String serverName, String from) {
		if (size <= 0 || size == LiveHudMapMod.serverSize) return;
		LiveHudMapMod.serverSize = size;
		sizeNotice = "Live map: server size set to " + size + " for " + serverName + " (" + from + "), ore quality shows on the cave map."
				+ " The console command serversize <n> still works until the next server change.";
		logger.log(Level.INFO, "server size " + size + " for " + serverName + " (" + from + ")");
	}

	/** when Sklotopolis opens a new Infinity it gets the next unlimited/<n>/ folder; the old one becomes Old Infinity */
	private static void checkInfinity() {
		if (infinityChecked) return;
		infinityChecked = true;
		final String base = "https://web.game.sklotopolis.com/unlimited/";
		int n = 6;
		String v = infinity == null ? "auto" : infinity.trim();
		if (!v.equalsIgnoreCase("auto")) {
			try { n = Integer.parseInt(v); } catch (NumberFormatException e) { logger.log(Level.WARNING, "infinity=" + v + " is not auto or a number"); }
		} else {
			for (int k = 7; k <= 20 && exists(base + k + "/deeds.json"); k++) n = k;
		}
		synchronized (userSet) {
			synchronized (servers) {
				if (!userSet.contains("Infinity")) servers.put("Infinity", base + n + "/deeds.json");
				if (!userSet.contains("Old Infinity")) servers.put("Old Infinity", base + (n - 1) + "/deeds.json");
			}
		}
		logger.log(Level.INFO, "Infinity is unlimited/" + n + ", Old Infinity unlimited/" + (n - 1) + " (infinity=" + v + ")");
	}

	private static java.net.HttpURLConnection open(String address, String range) throws Exception {
		java.net.HttpURLConnection c = (java.net.HttpURLConnection) new URL(address).openConnection();
		c.setConnectTimeout(10000);
		c.setReadTimeout(15000);
		c.setRequestProperty("User-Agent", "WurmUnlimited-livemap");
		c.setRequestProperty("Range", range);
		c.setUseCaches(false);
		return c;
	}

	private static boolean exists(String address) {
		try {
			java.net.HttpURLConnection c = open(address, "bytes=0-0");
			int code = c.getResponseCode();
			c.disconnect();
			return code == 200 || code == 206;
		} catch (Exception e) {
			return false;
		}
	}

	// ---------------------------------------------------------------- web map image: size and time
	/** mapImage.<server>= full links to a server's web map image (Infinity / Old Infinity if it ever moves) */
	private static final Map<String, String> images = new LinkedHashMap<>();
	/** when the server's own map image is not found: Liberty's, then Novus' (made in the same nightly run) */
	private static final String[] TIME_FALLBACK = {
		"https://web.game.sklotopolis.com/unlimited/2/mapdump-flat.png",
		"https://web.game.sklotopolis.com/unlimited/3/mapdump-flat.png" };
	/** when the web map was made (the map image's file time; deeds.json is rewritten every minute), 0 if unknown */
	private static volatile long webMapTime = 0;

	public static void setImages(Map<String, String> m) {
		synchronized (images) { images.clear(); images.putAll(m); }
	}

	private static String imageUrl(String serverName, String deedsUrl) {
		String own; synchronized (images) { own = images.get(serverName); }
		if (own != null && !own.trim().isEmpty()) return own.trim();
		return deedsUrl.substring(0, deedsUrl.lastIndexOf('/') + 1) + "mapdump-flat.png";
	}

	/** { width (0 if unknown), file time (0 if unknown) } of a web map image: only its first 32 bytes are read */
	private static long[] readImage(String png) {
		long[] out = { 0, 0 };
		try {
			java.net.HttpURLConnection c = open(png, "bytes=0-31");
			if (c.getResponseCode() != 200 && c.getResponseCode() != 206) { c.disconnect(); return out; }
			out[1] = c.getLastModified();
			byte[] b = new byte[24];
			try (java.io.InputStream in = c.getInputStream()) {
				int got = 0;
				while (got < 24) { int r = in.read(b, got, 24 - got); if (r < 0) break; got += r; }
				if (got < 24) return out;
			} finally { c.disconnect(); }
			if ((b[1] & 0xff) != 'P' || (b[2] & 0xff) != 'N' || (b[3] & 0xff) != 'G') return out;
			int w = ((b[16] & 0xff) << 24) | ((b[17] & 0xff) << 16) | ((b[18] & 0xff) << 8) | (b[19] & 0xff);
			if (w >= 256 && w <= 32768 && Integer.bitCount(w) == 1) out[0] = w;
		} catch (Exception e) {
			logger.log(Level.FINE, "map image " + png, e);
		}
		return out;
	}

	/** " (web map made 02:55, 4 h ago)" in the player's own time, or "" if unknown */
	public static String madeText() {
		long t = webMapTime;
		if (t <= 0) return "";
		long min = Math.max(0, (System.currentTimeMillis() - t) / 60000L);
		String when = new java.text.SimpleDateFormat(min < 20 * 60 ? "HH:mm" : "d MMM HH:mm").format(new java.util.Date(t));
		return " (web map made " + when + ", " + (min < 120 ? min + " min" : (min / 60) + " h") + " ago)";
	}

	public static void setOnChange(Runnable r) { onChange = r; }

	/** 0 = none, 1 = deed, 2 = perimeter */
	public static byte get(int x, int y) {
		byte[][] m = map;
		if (x < 0 || y < 0 || x >= m.length || y >= m[x].length) return 0;
		return m[x][y];
	}

	/** deed name for the hover text, or null */
	public static String describe(int x, int y) {
		for (Deed d : deeds) if (d.inDeed(x, y)) return d.name;
		for (Deed d : deeds) if (d.inPerimeter(x, y)) return d.name + " (perimeter)";
		return null;
	}

	public static String getStatus() { return status; }
	public static String getLoadedServer() { return loadedServer; }

	/** called every frame with the server name; loads the right file when the server changes */
	public static void checkServer(String serverName) {
		if (serverName == null || serverName.isEmpty()) return;
		if (!serverName.equals(loadedServer)) {
			// moved to another server in the same session (portal, sailing over a border): drop the old
			// server's deeds at once so they never show on the new map while its deeds.json downloads
			boolean had = !loadedServer.isEmpty();
			loadedServer = serverName;
			Skills.reset();   // skills are sent again by the new server
			if (had) { deeds = Collections.emptyList(); map = new byte[0][0]; status = "loading deeds for " + serverName; changed(); }
			Integer known; synchronized (sizes) { known = sizes.get(serverName); }
			if (known != null) setServerSize(known, serverName, "known map size");
			load(serverName);
		} else if (refreshMinutes > 0 && !loading && lastLoad > 0
				&& System.currentTimeMillis() - lastLoad > refreshMinutes * 60000L) {
			load(serverName);   // pick up deeds added, grown, shrunk or disbanded since the last file
		}
	}

	/** names and borders of all deeds, in a fixed order: the same text means the same deeds. The web map rewrites
	 *  deeds.json every minute and the file has no date of its own, so a change is found by comparing the deeds. */
	private static String keyOf(List<Deed> list) {
		List<String> parts = new java.util.ArrayList<>();
		for (Deed d : list) parts.add(d.name + "|" + d.x0 + "," + d.y0 + "," + d.x1 + "," + d.y1 + "," + d.px0 + "," + d.py0);
		Collections.sort(parts);
		return parts.size() + ":" + String.join(";", parts).hashCode();
	}

	/** (re)load the deeds of the current server */
	public static void reload() {
		if (!loadedServer.isEmpty()) load(loadedServer);
	}

	private static void load(final String serverName) {
		lastLoad = System.currentTimeMillis();
		if (!infinityChecked && serverName.contains("Infinity")) {
			// which folder is Infinity now: checked once, in the background, then the deeds load
			Thread t = new Thread(() -> { checkInfinity(); if (serverName.equals(loadedServer)) load(serverName); }, "livemap-infinity");
			t.setDaemon(true);
			t.start();
			return;
		}
		final String url;
		synchronized (servers) { url = servers.get(serverName); }
		if (url == null || url.trim().isEmpty()) {
			deeds = Collections.emptyList(); map = new byte[0][0];
			status = "no deeds.json known for server '" + serverName + "' (add deeds." + serverName.replace(' ', '_') + "= to livemap.properties)";
			logger.log(Level.INFO, status);
			changed();
			return;
		}
		loading = true;
		Thread t = new Thread(() -> {
			try {
				List<Deed> list = parse(download(url.trim()));
				if (serverName.equals(loadedServer)) {
					long[] img = readImage(imageUrl(serverName, url.trim()));
					long made = img[1];
					for (int i = 0; made <= 0 && i < TIME_FALLBACK.length; i++) made = readImage(TIME_FALLBACK[i])[1];
					webMapTime = made;
					int w = (int) img[0];   // the size only from the server's own image, never from a fallback
					Integer known; synchronized (sizes) { known = sizes.get(serverName); }
					if (w > 0) {
						if (known != null && known != w) logger.log(Level.WARNING, serverName + ": web map image is " + w + " wide, known size " + known + "; using " + w);
						setServerSize(w, serverName, "web map image");
					}
				}
				int size = 4096;
				for (Deed d : list) size = Math.max(size, Math.max(d.px1, d.py1) + 1);
				byte[][] m = new byte[size + 1][size + 1];
				for (Deed d : list) {
					for (int x = Math.max(0, d.px0); x <= Math.min(size, d.px1); x++)
						for (int y = Math.max(0, d.py0); y <= Math.min(size, d.py1); y++)
							if (m[x][y] != 1) m[x][y] = d.inDeed(x, y) ? (byte) 1 : (byte) 2;
				}
				if (!serverName.equals(loadedServer)) return;   // moved to another server meanwhile
				deeds = list; map = m;
				String key = keyOf(list);
				status = list.size() + " deeds loaded for " + serverName + madeText();
				if (!warning) {
					// switched off by the player
				} else if (!serverName.equals(noticeServer)) {
					notice = "Live map: " + list.size() + " deeds on " + serverName + " from the Sklotopolis web map" + madeText() + "."
							+ " The web map is updated once a day, so new, resized or disbanded deeds can be up to 24 hours behind."
							+ " Examine a tile in game to be sure. " + SKILL_NOTE + " " + WARNING_OFF;
				} else if (!key.equals(noticeDeedsKey)) {
					notice = "Live map: the deeds on the web map changed for " + serverName + " (" + list.size() + " deeds)" + madeText() + ". " + WARNING_OFF;
				}
				noticeServer = serverName;
				noticeDeedsKey = key;
				logger.log(Level.INFO, status + " from " + url);
			} catch (Exception e) {
				status = "could not load deeds for " + serverName + ": " + e;
				logger.log(Level.WARNING, status, e);
			} finally {
				loading = false;
			}
			changed();
		}, "livemap-deeds");
		t.setDaemon(true);
		t.start();
	}

	/** redraw the map (e.g. after the skills changed) */
	public static void redraw() { changed(); }

	private static void changed() {
		Runnable r = onChange;
		if (r != null) r.run();
	}

	private static String download(String address) throws Exception {
		URLConnection c = new URL(address).openConnection();
		c.setConnectTimeout(15000);
		c.setReadTimeout(30000);
		c.setRequestProperty("User-Agent", "WurmUnlimited-livemap");
		c.setUseCaches(false);
		StringBuilder sb = new StringBuilder();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
			char[] buf = new char[8192];
			int n;
			while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
		}
		return sb.toString();
	}

	// ---------------------------------------------------------------- reading deeds.json (mods/livemap.config)
	public static final String MAPPING_FILE = "livemap.config";
	/** what the mapping file holds when it is made; also used for any setting missing from it */
	public static final String[][] MAPPING_DEFAULTS = {
		{ "prefix", "var deeds; deeds =" },
		{ "suffix", ";" },
		{ "entryStart", "{" },
		{ "entryEnd", "}" },
		{ "separator", "," },
		{ "name", "\"name\":" },
		{ "x", "\"x\":" },
		{ "y", "\"y\":" },
		{ "north", "\"tilesNorth\":" },
		{ "south", "\"tilesSouth\":" },
		{ "east", "\"tilesEast\":" },
		{ "west", "\"tilesWest\":" },
		{ "perimeter", "\"tilesPerimeter\":" },
	};
	private static final java.util.Set<String> LAYOUT_KEYS = new java.util.HashSet<>(java.util.Arrays.asList("prefix", "suffix", "entryStart", "entryEnd", "separator"));
	private static final Map<String, String> mapping = new LinkedHashMap<>();
	static { for (String[] kv : MAPPING_DEFAULTS) mapping.put(kv[0], kv[1]); }

	public static void setMapping(Map<String, String> m) {
		synchronized (mapping) {
			for (String[] kv : MAPPING_DEFAULTS) {
				String v = m.get(kv[0]);
				v = v == null ? "" : v.trim();   // a stray space can't break a value
				mapping.put(kv[0], v.isEmpty() ? kv[1] : v);
			}
		}
	}

	private static String map(String key) { synchronized (mapping) { return mapping.get(key); } }

	/** "\"tilesNorth\":" -> tilesNorth (the JSON name of a field) */
	private static String field(String key) {
		String t = map(key).trim();
		if (t.endsWith(":")) t = t.substring(0, t.length() - 1).trim();
		if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length() - 1);
		return t;
	}

	/** the file is a JavaScript line: <prefix>[ ... ]<suffix> - the [ ... ] part is read as JSON (so commas or
	 *  braces inside names and mottos can't break it); only if that fails, the entry start / end / separator text
	 *  reader is used */
	static List<Deed> parse(String text) throws Exception {
		String t = text.trim(), pre = map("prefix"), suf = map("suffix");
		if (!pre.isEmpty() && t.startsWith(pre)) t = t.substring(pre.length()).trim();
		if (!suf.isEmpty() && t.endsWith(suf)) t = t.substring(0, t.length() - suf.length()).trim();
		try {
			int a = t.indexOf('['), b = t.lastIndexOf(']');
			if (a < 0 || b <= a) throw new IllegalArgumentException("no [ ... ] deed list");
			JSONArray arr = (JSONArray) new JSONParser().parse(t.substring(a, b + 1));
			List<Deed> list = new ArrayList<>(arr.size());
			for (Object o : arr) {
				if (!(o instanceof JSONObject)) continue;
				JSONObject d = (JSONObject) o;
				int x = num(d, field("x")), y = num(d, field("y"));
				Object nm = d.get(field("name"));
				String name = nm == null ? "?" : String.valueOf(nm).trim();
				list.add(new Deed(name, x - num(d, field("west")), y - num(d, field("north")),
						x + num(d, field("east")), y + num(d, field("south")), num(d, field("perimeter"))));
			}
			return list;
		} catch (Exception e) {
			logger.log(Level.INFO, "deeds.json is not JSON as expected (" + e.getMessage() + "), trying the text reader from " + MAPPING_FILE);
			List<Deed> list = parseText(t);
			if (list.isEmpty()) throw new IllegalArgumentException("no deeds found with " + MAPPING_FILE, e);
			return list;
		}
	}

	/** backup reader: entries between entryStart and entryEnd, parts split on separator, quotes respected */
	private static List<Deed> parseText(String t) {
		String start = map("entryStart"), end = map("entryEnd"), sep = map("separator");
		List<Deed> list = new ArrayList<>();
		int i = 0;
		while (true) {
			int a = t.indexOf(start, i); if (a < 0) break;
			int b = findOutsideQuotes(t, end, a + start.length()); if (b < 0) break;
			String entry = t.substring(a + start.length(), b);
			i = b + end.length();
			Map<String, String> parts = new java.util.HashMap<>();
			int p = 0;
			while (p <= entry.length()) {
				int q = findOutsideQuotes(entry, sep, p); if (q < 0) q = entry.length();
				String part = entry.substring(p, q).trim();
				for (String[] kv : MAPPING_DEFAULTS) {
					String k = map(kv[0]);
					if (!LAYOUT_KEYS.contains(kv[0]) && part.startsWith(k))
						parts.put(kv[0], unquote(part.substring(k.length()).trim()));
				}
				p = q + sep.length();
			}
			if (!parts.containsKey("x") || !parts.containsKey("y")) continue;
			int x = toInt(parts.get("x")), y = toInt(parts.get("y"));
			list.add(new Deed(parts.containsKey("name") ? parts.get("name") : "?", x - toInt(parts.get("west")), y - toInt(parts.get("north")),
					x + toInt(parts.get("east")), y + toInt(parts.get("south")), toInt(parts.get("perimeter"))));
		}
		return list;
	}

	private static int findOutsideQuotes(String s, String what, int from) {
		boolean q = false;
		for (int i = from; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '\\' && q) { i++; continue; }
			if (c == '"') q = !q;
			else if (!q && s.startsWith(what, i)) return i;
		}
		return -1;
	}

	private static String unquote(String v) {
		return v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"") ? v.substring(1, v.length() - 1) : v;
	}

	private static int toInt(String v) {
		if (v == null) return 0;
		try { return (int) Math.round(Double.parseDouble(v.trim())); } catch (NumberFormatException e) { return 0; }
	}

	private static int num(JSONObject o, String key) {
		Object v = o.get(key);
		return v instanceof Number ? ((Number) v).intValue() : 0;
	}
}
