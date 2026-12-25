package org.gotti.wurmonline.clientmods.livehudmap;

import java.net.URL;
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
	/** picture buttons (Ago's icons, plus game icons for Deed, Ply, Fld); false = the text buttons. iconButtons= in livemap.properties.
	 *  Kept here, not in LiveMapWindow: the settings are read before the game's window classes may be loaded. */
	public static volatile boolean iconButtons = true;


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
	public static volatile int refreshMinutes = 360;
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

	/** servers whose size.<name>= the player set: a web map picture of lower quality does not change it */
	private static final java.util.Set<String> handSizes = new java.util.HashSet<>();

	public static void setHandSizes(java.util.Set<String> s) { synchronized (handSizes) { handSizes.clear(); handSizes.addAll(s); } }

	public static String takeSizeNotice() {
		String n = sizeNotice;
		sizeNotice = null;
		return n;
	}

	private static void setServerSize(int size, String serverName, String from) {
		if (size <= 0 || size == LiveHudMapMod.serverSize) return;
		LiveHudMapMod.serverSize = size;
		sizeNotice = "serversize : " + size + " for " + serverName + " (" + from + "), ore quality shows on the cave map."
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
			java.nio.file.Path known = WebStore.folder.resolve("infinity.txt");   // for when the web map is offline
			int last = 0;
			try { last = Integer.parseInt(new String(java.nio.file.Files.readAllBytes(known), StandardCharsets.UTF_8).trim()); } catch (Exception ignored) { }
			for (int k = 7; k <= 20 && exists(base + k + "/deeds.json"); k++) n = k;
			if (WebStore.offline(base)) { if (last >= 6 && last <= 20) n = Math.max(n, last); }
			else WebStore.save(known, String.valueOf(n).getBytes(StandardCharsets.UTF_8));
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

	private static boolean exists(String address) { return isFile(address) ? file(address).isFile() : WebStore.exists(address); }

	// ---------------------------------------------------------------- where a server's files are
	private static boolean isFile(String address) {
		String a = address.toLowerCase(java.util.Locale.ROOT);
		return !a.startsWith("http://") && !a.startsWith("https://");
	}

	/** a path on this computer; a name alone is in mods/livemap */
	private static java.io.File file(String address) {
		if (address.toLowerCase(java.util.Locale.ROOT).startsWith("file:")) {
			try { return new java.io.File(new java.net.URI(address)); }
			catch (Exception e) { return new java.io.File(address.substring(5).replaceFirst("^/+(?=[A-Za-z]:)", "")); }
		}
		java.io.File f = new java.io.File(address);
		return f.isAbsolute() ? f : new java.io.File("mods/livemap", address);
	}

	private static byte[] bytes(String address, WebStore.Check check) throws Exception {
		return isFile(address) ? java.nio.file.Files.readAllBytes(file(address).toPath()) : WebStore.bytes(address, check);
	}

	/** deed files of other web maps, looked for in this order when only the map's page or folder is given */
	private static final String[] DEED_FILES = { "deeds.json", "deeds.js", "data/deeds.json", "data/villages.json", "villages.json", "config.json", "deeds.txt" };
	private static final java.util.regex.Pattern BASE_URL = java.util.regex.Pattern.compile("baseUrl[\\\\\"']*\\s*[:=]\\s*[\\\\\"']+([^\\\\\"'<>\\s]+)");

	/** a deeds.<server>= address as a deed file: the file itself, or the first one found for a web map's page or folder */
	static String deedFile(String address) {
		String a = address.trim();
		String last = a.replaceFirst("[?#].*$", "").replaceFirst("^.*/", "").toLowerCase(java.util.Locale.ROOT);
		if (last.matches(".+\\.(json|js|txt|geojson)") || a.contains("?") || (isFile(a) && file(a).isFile())) return a;
		String f = a.replaceFirst("(?i)index\\.html?$", "");
		if (!f.endsWith("/")) f += "/";
		if (!isFile(f)) {
			// the page may say that its files are somewhere else (bdew's maps: "baseUrl":"/map-data/walden/")
			try {
				String page = f.substring(0, f.length() - 1);
				boolean told = false;
				try { told = BASE_URL.matcher(new String(java.nio.file.Files.readAllBytes(WebStore.copy(page)), StandardCharsets.UTF_8)).find(); } catch (java.io.IOException ignored) { }
				final boolean must = told;
				String text = new String(bytes(page, b -> !must || BASE_URL.matcher(new String(b, StandardCharsets.UTF_8)).find()), StandardCharsets.UTF_8);
				java.util.regex.Matcher m = BASE_URL.matcher(text);
				if (m.find()) { f = new URL(new URL(f), m.group(1)).toString(); if (!f.endsWith("/")) f += "/"; }
			} catch (Exception e) {
				logger.log(Level.INFO, "web map page " + f + " : " + e);
			}
		}
		for (String n : DEED_FILES) if (exists(f + n)) return f + n;
		return f + DEED_FILES[0];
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

	/** mapType.<server>= : full (one picture), tiles (the address is the first tile, 0.0.png) or auto (by its name) */
	private static final Map<String, String> types = new LinkedHashMap<>();

	public static void setTypes(Map<String, String> m) {
		synchronized (types) { types.clear(); types.putAll(m); }
	}

	private static final java.util.regex.Pattern FIRST_TILE = java.util.regex.Pattern.compile("^(.*?)(?<![0-9])0([^0-9A-Za-z{}]+)0(?![0-9])(\\.[A-Za-z]+(?:\\?.*)?)$");

	/** { the map's width in pixels, file time } ; tiles: the first tile's width times the number of tiles across */
	private static long[] mapImage(String address, String type) {
		String t = address;
		if (!t.contains("{x}") && !"full".equals(type)) {
			java.util.regex.Matcher m = FIRST_TILE.matcher(t);
			if (m.matches()) t = m.group(1) + "{x}" + m.group(2) + "{y}" + m.group(3);
		}
		if (!t.contains("{x}")) return readImage(t);
		long[] one = readImage(t.replace("{x}", "0").replace("{y}", "0"));
		if (one[0] <= 0) return one;
		int n = 1;
		while (n < 64 && readImage(t.replace("{x}", String.valueOf(n)).replace("{y}", "0"))[0] > 0) n++;
		long w = one[0] * n;
		return new long[] { w >= 256 && w <= 32768 && Long.bitCount(w) == 1 ? w : 0, one[1] };
	}

	/** the pictures other web maps have, next to their deed file or (WurmMapGen) one folder up */
	private static final String[] MAP_FILES = { "mapdump-flat.png", "sections-flat/0.0.png", "images/map_full.png", "../images/map_full.png", "map.png" };

	/** { map size (0 if unknown), file time (0 if unknown) } for a server */
	private static long[] mapInfo(String serverName, String deedsUrl) {
		String own, type;
		synchronized (images) { own = images.get(serverName); }
		synchronized (types) { type = types.get(serverName); }
		if (own != null && !own.trim().isEmpty()) return mapImage(own.trim(), type);
		String f = deedsUrl.substring(0, deedsUrl.lastIndexOf('/') + 1);
		if (f.startsWith("https://web.game.sklotopolis.com/")) return readImage(f + "mapdump-flat.png");
		for (String n : MAP_FILES) {
			String at = f + n;
			if (n.startsWith("../")) {
				if (!f.matches(".*[^/]/[^/]+/")) continue;
				at = f.replaceFirst("[^/]+/$", "") + n.substring(3);
			}
			long[] i = mapImage(at, "auto");
			if (i[0] > 0) return i;
		}
		return new long[] { 0, 0 };
	}

	/** { width (0 if unknown), file time (0 if unknown) } of a web map image: only its first 32 bytes are read */
	private static long[] readImage(String png) {
		long[] out = { 0, 0 };
		try {
			byte[] b = new byte[24];
			if (isFile(png)) {
				java.io.File f = file(png);
				if (!f.isFile()) return out;
				out[1] = f.lastModified();
				try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(f))) { in.readFully(b); }
			} else {
				if (WebStore.offline(png)) return out;
				java.net.HttpURLConnection c = open(png, "bytes=0-31");
				if (c.getResponseCode() != 200 && c.getResponseCode() != 206) { c.disconnect(); return out; }
				out[1] = c.getLastModified();
				try (java.io.InputStream in = c.getInputStream()) {
					int got = 0;
					while (got < 24) { int r = in.read(b, got, 24 - got); if (r < 0) break; got += r; }
					if (got < 24) return out;
				} finally { c.disconnect(); }
			}
			if ((b[1] & 0xff) != 'P' || (b[2] & 0xff) != 'N' || (b[3] & 0xff) != 'G') return out;
			int w = ((b[16] & 0xff) << 24) | ((b[17] & 0xff) << 16) | ((b[18] & 0xff) << 8) | (b[19] & 0xff);
			if (w >= 64 && w <= 32768 && Integer.bitCount(w) == 1) out[0] = w;
		} catch (Exception e) {
			logger.log(Level.FINE, "map image " + png, e);
		}
		return out;
	}

	/** the size and time of a server's web map as last seen, for when it is offline (mods/livemap/webmaps/<server>.txt) */
	private static long[] remembered(String serverName, long[] now) {
		java.nio.file.Path p = WebStore.folder.resolve(serverName.replaceAll("[^A-Za-z0-9._-]", "_") + ".size.txt");
		if (now[0] > 0) { WebStore.save(p, (now[0] + " " + now[1]).getBytes(StandardCharsets.UTF_8)); return now; }
		try {
			String[] v = new String(java.nio.file.Files.readAllBytes(p), StandardCharsets.UTF_8).trim().split(" ");
			return new long[] { Long.parseLong(v[0]), Long.parseLong(v[1]) };
		} catch (Exception e) {
			return now;
		}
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
		} else if (refreshMinutes > 0 && !loading && lastLoad > 0 && WebStore.due()) {
			again(false);       // pick up deeds added, grown, shrunk or disbanded since the last file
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

	/** download the web map's files of the current server again now */
	public static void reload() {
		if (!loadedServer.isEmpty()) again(true);
	}

	private static void again(boolean force) {
		WebStore.again(force);
		infinityChecked = false;
		load(loadedServer);
	}

	/**
	 * a web map setting of the server you are on, from the console or the options window: deeds (its page, folder or
	 * deed file), mapImage (the full picture or tile 0.0) or mapType (auto, full or tiles); empty = as built in.
	 * Returns null when accepted, or what is wrong.
	 */
	public static String setForServer(String key, String value) {
		String server = loadedServer, v = value == null ? "" : value.trim().replace('\\', '/');
		if (server.isEmpty()) return key + " : not in a server yet";
		if (key.equals("mapType")) {
			v = v.toLowerCase(java.util.Locale.ROOT);
			if (v.equals("auto")) v = "";
			if (!v.isEmpty() && !v.equals("full") && !v.equals("tiles")) return "mapType : not known (auto, full or tiles)";
			synchronized (types) { if (v.isEmpty()) types.remove(server); else types.put(server, v); }
		} else if (key.equals("mapImage")) {
			synchronized (images) { if (v.isEmpty()) images.remove(server); else images.put(server, v); }
		} else if (key.equals("deeds")) {
			synchronized (userSet) { if (v.isEmpty()) userSet.remove(server); else userSet.add(server); }
			synchronized (servers) {
				if (!v.isEmpty()) servers.put(server, v);
				else if (LiveHudMapMod.builtIn(server) != null) servers.put(server, LiveHudMapMod.builtIn(server));
				else servers.remove(server);
			}
		} else return key + " : not known (deeds, mapImage or mapType)";
		infinityChecked = false;
		load(server);
		return null;
	}

	/** what the player set for the server they are on, "" if nothing */
	public static String getForServer(String key) {
		String server = loadedServer, v = null;
		if (key.equals("mapType")) { synchronized (types) { v = types.get(server); } return v == null ? "auto" : v; }
		if (key.equals("mapImage")) synchronized (images) { v = images.get(server); }
		if (key.equals("deeds")) { boolean set; synchronized (userSet) { set = userSet.contains(server); } if (set) synchronized (servers) { v = servers.get(server); } }
		return v == null ? "" : v;
	}

	/** where the web map's data in use comes from: "web map : from 14:05, checked again every 360 minutes" */
	public static String webStatus() { return WebStore.status(); }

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
			status = "no web map known for server '" + serverName + "' (console: livemap set deeds <address>, or deeds." + serverName.replace(' ', '_') + "= in livemap.properties)";
			logger.log(Level.INFO, status);
			changed();
			return;
		}
		loading = true;
		Thread t = new Thread(() -> {
			try {
				String from = deedFile(url.trim());
				boolean sklo = from.startsWith("https://web.game.sklotopolis.com/");
				List<Deed> list = parse(new String(bytes(from, b -> hasDeeds(new String(b, StandardCharsets.UTF_8))), StandardCharsets.UTF_8));
				if (serverName.equals(loadedServer)) {
					long[] img = remembered(serverName, mapInfo(serverName, from));
					long made = img[1];
					for (int i = 0; sklo && made <= 0 && i < TIME_FALLBACK.length; i++) made = readImage(TIME_FALLBACK[i])[1];
					webMapTime = made;
					int w = (int) img[0];   // the size only from the server's own image, never from a fallback
					Integer known; synchronized (sizes) { known = sizes.get(serverName); }
					boolean byHand; synchronized (handSizes) { byHand = handSizes.contains(serverName); }
					if (w > 0 && !(byHand && !sklo)) {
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
					notice = list.size() + " deeds on " + serverName + (sklo ? " from the Sklotopolis web map" : " from the server's web map") + madeText() + "."
							+ (sklo ? " The web map is updated once a day, so new, resized or disbanded deeds can be up to 24 hours behind." : " The web map is updated now and then, so new, resized or disbanded deeds can show later.")
							+ " Examine a tile in game to be sure. " + SKILL_NOTE + " " + WARNING_OFF;
				} else if (!key.equals(noticeDeedsKey)) {
					notice = "The deeds on the web map changed for " + serverName + " (" + list.size() + " deeds)" + madeText() + ". " + WARNING_OFF;
				}
				noticeServer = serverName;
				noticeDeedsKey = key;
				logger.log(Level.INFO, status + " from " + from + ". " + WebStore.status());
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
	private static boolean hasDeeds(String text) {
		try { return !parse(text).isEmpty(); } catch (Exception e) { return false; }
	}

	/** web maps of other makers (bdew's config.json, WurmMapGen's villages.json ...): fields by what they usually are called */
	private static List<Deed> parseOther(String text) {
		List<Deed> list = new ArrayList<>();
		for (Tolerant.DeedPlace d : Tolerant.deedPlaces(text)) list.add(new Deed(d.name, d.box[0], d.box[1], d.box[2], d.box[3], d.box[4]));
		return list;
	}

	static List<Deed> parse(String text) throws Exception {
		String t = text.trim(), pre = map("prefix"), suf = map("suffix");
		if (!pre.isEmpty() && t.startsWith(pre)) t = t.substring(pre.length()).trim();
		if (!suf.isEmpty() && t.endsWith(suf)) t = t.substring(0, t.length() - suf.length()).trim();
		try {
			int a = t.indexOf('['), b = t.lastIndexOf(']');
			if (a < 0 || b <= a) throw new IllegalArgumentException("no [ ... ] deed list");
			JSONArray arr = (JSONArray) new JSONParser().parse(t.substring(a, b + 1));
			boolean known = arr.isEmpty();
			for (Object o : arr) if (o instanceof JSONObject && ((JSONObject) o).containsKey(field("north"))) known = true;
			if (!known) throw new IllegalArgumentException("no " + field("north") + " in it");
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
			List<Deed> list = parseOther(text);
			if (!list.isEmpty()) return list;
			logger.log(Level.INFO, "deeds.json is not JSON as expected (" + e.getMessage() + "), trying the text reader from " + MAPPING_FILE);
			list = parseText(t);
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
