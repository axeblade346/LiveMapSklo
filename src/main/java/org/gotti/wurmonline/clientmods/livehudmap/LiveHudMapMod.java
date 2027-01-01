package org.gotti.wurmonline.clientmods.livehudmap;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.StringTokenizer;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.gotti.wurmonline.clientmods.livehudmap.renderer.RenderType;
import org.gotti.wurmunlimited.modloader.ReflectionUtil;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.classhooks.InvocationHandlerFactory;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.client.renderer.gui.LiveMapWindow;
import com.wurmonline.client.renderer.gui.LivemapOptionsWindow;
import com.wurmonline.client.renderer.gui.MainMenu;
import com.wurmonline.client.renderer.gui.WurmComponent;
import com.wurmonline.client.settings.SavePosManager;

public class LiveHudMapMod implements WurmClientMod, Initable, PreInitable, Configurable, ConsoleListener {

	static { Msg.initLogging(); }   // before any logger of this mod writes
	private static Logger logger = Logger.getLogger(LiveHudMapMod.class.getName());
	
	private boolean hiResMap = true;   // the full 256 x 256 area by default
	private boolean mShowDeeds = true;
	private boolean mShowPlayers = true;

	private Object liveMap;
	private LiveMapWindow mLiveMapWindow;

	public static volatile int serverSize = 0;

	/** Sklotopolis servers: name as the game shows it -> deeds.json (deeds.<name>= in livemap.properties) */
	private static final String[][] SKLO_SERVERS = {
		{ "Login",        "https://web.game.sklotopolis.com/unlimited/1/deeds.json", "1024" },
		{ "Liberty",      "https://web.game.sklotopolis.com/unlimited/2/deeds.json", "4096" },
		{ "Novus",        "https://web.game.sklotopolis.com/unlimited/3/deeds.json", "4096" },
		{ "Caza",         "https://web.game.sklotopolis.com/unlimited/4/deeds.json", "2048" },
		{ "Old Infinity", "https://web.game.sklotopolis.com/unlimited/5/deeds.json", "2048" },   // Infinity maps are always 2048
		{ "Infinity",     "https://web.game.sklotopolis.com/unlimited/6/deeds.json", "2048" },
	};

	/** the built-in deed file of a server, or null */
	static String builtIn(String server) {
		for (String[] sv : SKLO_SERVERS) if (sv[0].equals(server)) return sv[1];
		return null;
	}

	/** deeds, mapImage or mapType of the server you are on into mods/livemap.properties (empty removes the line) */
	public static boolean saveForServer(String key) {
		String v = DeedData.getForServer(key);
		return saveSetting(key + "." + DeedData.getLoadedServer().replace(' ', '_'), v.equals("auto") ? "" : v);
	}

	@Override
	public void configure(Properties properties) {
		hiResMap = Boolean.valueOf(properties.getProperty("hiResMap", String.valueOf(hiResMap)));
		mShowDeeds = Boolean.valueOf(properties.getProperty("showDeeds", String.valueOf(mShowDeeds)));
		mShowPlayers = Boolean.valueOf(properties.getProperty("showPlayers", String.valueOf(mShowPlayers)));

		// deeds.<server name with _ for spaces>=address; the built-in Sklotopolis list unless set
		Map<String, String> servers = new LinkedHashMap<>();
		for (String[] sv : SKLO_SERVERS) servers.put(sv[0], sv[1]);
		for (String key : properties.stringPropertyNames()) {
			if (key.startsWith("deeds.") && !properties.getProperty(key).trim().isEmpty()) {
				servers.put(key.substring(6).replace('_', ' '), properties.getProperty(key).trim());
			}
		}
		DeedData.setServers(servers);
		// map sizes for the ore quality on the cave map (what the console command serversize sets)
		Map<String, Integer> sizes = new LinkedHashMap<>();
		for (String[] sv : SKLO_SERVERS) sizes.put(sv[0], Integer.valueOf(sv[2]));
		java.util.Set<String> byHand = new java.util.HashSet<>(), handSizes = new java.util.HashSet<>();
		for (String key : properties.stringPropertyNames()) {
			if (key.startsWith("deeds.") && !properties.getProperty(key).trim().isEmpty()) byHand.add(key.substring(6).replace('_', ' '));
			if (key.startsWith("size.")) {
				handSizes.add(key.substring(5).replace('_', ' '));
				try { sizes.put(key.substring(5).replace('_', ' '), Integer.valueOf(properties.getProperty(key).trim())); }
				catch (NumberFormatException e) { logger.log(Level.WARNING, key + " is not a number"); }
			}
		}
		DeedData.setSizes(sizes, byHand);
		DeedData.setHandSizes(handSizes);
		Map<String, String> types = new LinkedHashMap<>();
		for (String key : properties.stringPropertyNames())
			if (key.startsWith("mapType.")) types.put(key.substring(8).replace('_', ' '), properties.getProperty(key).trim().toLowerCase(java.util.Locale.ROOT));
		DeedData.setTypes(types);
		Map<String, String> images = new LinkedHashMap<>();
		for (String key : properties.stringPropertyNames())
			if (key.startsWith("mapImage.")) images.put(key.substring(9).replace('_', ' '), properties.getProperty(key).trim());
		DeedData.setImages(images);
		loadDeedMapping();
		DeedData.infinity = properties.getProperty("infinity", "auto").trim();
		try {
			DeedData.refreshMinutes = Integer.parseInt(properties.getProperty("deedRefreshMinutes", "360").trim());
		} catch (NumberFormatException e) {
			DeedData.refreshMinutes = 360;
		}

		float[] mine = PlayerColors.parse(colourProp(properties, "myColour", ""));
		PlayerColors.myColor = mine != null ? mine : new float[] { 1f, 0f, 0f };
		PlayerColors.neutralColor = PlayerColors.parse(colourProp(properties, "playerColour", ""));
		PlayerColors.allyColor = PlayerColors.parse(colourProp(properties, "allyColour", ""));
		PlayerColors.friendColor = PlayerColors.parse(colourProp(properties, "friendColour", ""));
		PlayerColors.hostileColor = PlayerColors.parse(colourProp(properties, "hostileColour", ""));
		PlayerColors.gmColor = PlayerColors.parse(colourProp(properties, "gmColour", ""));
		PlayerColors.devColor = PlayerColors.parse(colourProp(properties, "devColour", ""));
		PlayerColors.useServerNameColors = Boolean.valueOf(colourProp(properties, "useServerNameColours", "true").trim());
		LiveMap.myBorder = properties.getProperty("myBorder", "always").trim();
		LiveMap.playerBorder = properties.getProperty("playerBorder", "zoomedout").trim();
		LiveMap.myBorderColor = borderColour(colourProp(properties, "myBorderColour", "inverse"));
		LiveMap.playerBorderColor = borderColour(colourProp(properties, "playerBorderColour", "inverse"));
		DeedData.mShowDeeds = mShowDeeds;
		DeedData.warning = Boolean.valueOf(properties.getProperty("deedWarning", "true").trim());
		LiveMap.showPlayers = mShowPlayers;
		LiveMap.showFields = Boolean.valueOf(properties.getProperty("showFields", "true").trim());
		CaveHeights.enabled = Boolean.valueOf(properties.getProperty("caveHeights", "true").trim());
		CaveRefresh.auto = Boolean.valueOf(properties.getProperty("autoCaveRefresh", "true").trim());
		try {
			CaveRefresh.autoSeconds = Math.max(CaveRefresh.MIN_SECONDS, Integer.parseInt(properties.getProperty("autoCaveRefreshSeconds", "120").trim()));
		} catch (NumberFormatException e) {
			CaveRefresh.autoSeconds = 120;
		}
		// never touch a window class here: it would load the game's classes before the other mods can change them
		DeedData.iconButtons = Boolean.valueOf(properties.getProperty("iconButtons", "true").trim());
		float[] fc;
		if ((fc = colourSetting(properties, "fieldRipeColour")) != null) LiveMap.fieldRipeColor = fc;
		if ((fc = colourSetting(properties, "fieldTendColour")) != null) LiveMap.fieldTendColor = fc;
		if ((fc = colourSetting(properties, "fieldWeedsColour")) != null) LiveMap.fieldWeedsColor = fc;

		logger.log(Level.INFO, "hiResMap: " + hiResMap);
		logger.log(Level.INFO, "showDeeds: " + mShowDeeds + ", showPlayers: " + mShowPlayers);
		logger.log(Level.INFO, "deed files: " + servers);

		RenderType.highRes = hiResMap;
	}

	/** mods/livemap.config: how deeds.json is read; made with today's values when it is missing */
	private static void loadDeedMapping() {
		java.nio.file.Path p = java.nio.file.Paths.get("mods", DeedData.MAPPING_FILE);
		try {
			if (!java.nio.file.Files.exists(p)) {
				StringBuilder sb = new StringBuilder();
				sb.append("# " + Msg.NAME + " : how the Sklotopolis web map's deeds.json is read\r\n");
				sb.append("# Do NOT edit this unless you are VERY sure, and please keep a backup of the original.\r\n");
				sb.append("# Only needed if the web map ever changes its deeds.json. A missing or empty line uses the value below.\r\n");
				sb.append("#\r\n");
				sb.append("# The file is read as JSON first, so commas and braces inside deed names and mottos can't break it.\r\n");
				sb.append("# entryStart, entryEnd and separator are only used if the file ever stops being JSON.\r\n");
				sb.append("# Values are used exactly as written after the = (no quotes around the whole value).\r\n\r\n");
				String[][] notes = {
					{ "prefix", "Text before the deed list, removed first" },
					{ "suffix", "Text after the deed list, removed first" },
					{ "entryStart", "The start of each deed entry" },
					{ "entryEnd", "The end of each deed entry" },
					{ "separator", "The separator between the parts of a deed entry" },
					{ "name", "Mapping for the deed name (shown on hover)" },
					{ "x", "Mapping for the deed token X location" },
					{ "y", "Mapping for the deed token Y location" },
					{ "north", "Mapping for the tiles from the token to the north border" },
					{ "south", "Mapping for the tiles from the token to the south border" },
					{ "east", "Mapping for the tiles from the token to the east border" },
					{ "west", "Mapping for the tiles from the token to the west border" },
					{ "perimeter", "Mapping for the perimeter width in tiles" } };
				for (int i = 0; i < notes.length; i++) {
					sb.append("# ").append(notes[i][1]).append("\r\n");
					sb.append(DeedData.MAPPING_DEFAULTS[i][0]).append('=').append(DeedData.MAPPING_DEFAULTS[i][1]).append("\r\n");
				}
				java.nio.file.Files.write(p, sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
				logger.log(Level.INFO, "made " + p + " with today's deeds.json layout");
			}
			// read line by line: Properties would treat : and \\ in the values as special
			Map<String, String> m = new LinkedHashMap<>();
			for (String line : java.nio.file.Files.readAllLines(p, java.nio.charset.StandardCharsets.UTF_8)) {
				String l = line.startsWith("\uFEFF") ? line.substring(1) : line;
				if (l.trim().isEmpty() || l.trim().startsWith("#")) continue;
				int eq = l.indexOf('=');
				if (eq <= 0) continue;
				m.put(l.substring(0, eq).trim(), l.substring(eq + 1));
			}
			DeedData.setMapping(m);
		} catch (Exception e) {
			logger.log(Level.WARNING, "could not read " + p + ", using the built-in deeds.json layout", e);
		}
	}

	/** writes key=value into mods/livemap.properties (replaces the line, or adds it), keeping the rest */
	private static boolean saveSetting(String key, String value) {
		try {
			java.nio.file.Path p = java.nio.file.Paths.get("mods", "livemap.properties");
			java.util.List<String> lines = new java.util.ArrayList<>(java.nio.file.Files.readAllLines(p, java.nio.charset.StandardCharsets.UTF_8));
			boolean found = false;
			for (int i = 0; i < lines.size(); i++) {
				if (lines.get(i).trim().matches(java.util.regex.Pattern.quote(key) + "\\s*=.*")) {
					lines.set(i, key + "=" + value);
					found = true;
					if (value.isEmpty() && key.indexOf('.') > 0) lines.remove(i--);   // a server's setting taken off
				}
			}
			if (!found && !(value.isEmpty() && key.indexOf('.') > 0)) lines.add(key + "=" + value);
			java.nio.file.Files.write(p, String.join("\r\n", lines).concat("\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
			return true;
		} catch (Exception e) {
			logger.log(Level.WARNING, "could not save " + key, e);
			return false;
		}
	}

	/** a colour setting (same formats as myColour), or null if missing or not understood */
	private static float[] colourSetting(Properties p, String key) {
		String v = colourProp(p, key, "");
		return v.trim().isEmpty() ? null : PlayerColors.parse(v);
	}

	/** a ...Colour setting; files from before 2.0.4 used the American ...Color names, which are still read */
	private static String colourProp(Properties p, String key, String def) {
		String v = p.getProperty(key);
		if (v == null) v = p.getProperty(key.replace("Colour", "Color"));
		return v == null ? def : v;
	}

	/** "inverse" or empty = the negative of the dot's colour (null), otherwise a colour */
	private static float[] borderColour(String v) {
		if (v == null || v.trim().isEmpty() || v.trim().equalsIgnoreCase("inverse")) return null;
		return PlayerColors.parse(v);
	}

	/** shown by the mod loader */
	public String getVersion() {
		return Msg.VERSION;
	}

	@Override
	public void preInit() {
		// the mouse-over text over the map follows the map window's size (LiveMapTooltip); every other tooltip is unchanged
		try {
			javassist.ClassPool pool = HookManager.getInstance().getClassPool();
			javassist.CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
			hud.getDeclaredMethod("pick").insertBefore("com.wurmonline.client.renderer.gui.LiveMapTooltip.clear();");
			javassist.CtClass renderer = pool.get("com.wurmonline.client.renderer.gui.Renderer");
			javassist.expr.ExprEditor useMapFont = new javassist.expr.ExprEditor() {
				@Override
				public void edit(javassist.expr.FieldAccess f) throws javassist.CannotCompileException {
					if (f.isReader() && "text".equals(f.getFieldName())
							&& "com.wurmonline.client.renderer.gui.Renderer".equals(f.getClassName())) {
						f.replace("$_ = com.wurmonline.client.renderer.gui.LiveMapTooltip.font($proceed($$));");
					}
				}
			};
			for (javassist.CtMethod m : renderer.getDeclaredMethods()) {
				if ("renderPickData".equals(m.getName()) || "subdivide".equals(m.getName())) m.instrument(useMapFont);
			}
		} catch (Throwable t) {
			logger.log(Level.WARNING, "the map's mouse-over text keeps the game's size: " + t, t);
		}
		// "The wall breaks!" starts an automatic cave refresh (CaveRefresh)
		try {
			javassist.CtClass hud = HookManager.getInstance().getClassPool().get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
			String call = "org.gotti.wurmonline.clientmods.livehudmap.CaveRefresh.message(";
			hud.getMethod("textMessage", "(Ljava/lang/String;FFFLjava/lang/String;)V").insertBefore(call + "$1, $5);");
			hud.getMethod("textMessage", "(Ljava/lang/String;Ljava/util/List;)V").insertBefore(call + "$1, $2);");
		} catch (Throwable t) {
			logger.log(Level.WARNING, "no cave refresh when a wall breaks: " + t, t);
		}
		// how much ore is left, behind the prospecting line (VeinAmount)
		try {
			javassist.CtClass hud = HookManager.getInstance().getClassPool().get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
			String call = "org.gotti.wurmonline.clientmods.livehudmap.VeinAmount.add(";
			hud.getMethod("textMessage", "(Ljava/lang/String;FFFLjava/lang/String;)V").insertBefore("$5 = " + call + "$1, $5);");
			hud.getMethod("textMessage", "(Ljava/lang/String;Ljava/util/List;)V").insertBefore("$2 = " + call + "$1, $2);");
		} catch (Throwable t) {
			logger.log(Level.WARNING, "no amounts behind the prospecting lines: " + t, t);
		}
		// cave ceiling heights in the ceiling's mouse-over (CaveHeights)
		try {
			javassist.CtClass picker = HookManager.getInstance().getClassPool().get("com.wurmonline.client.renderer.cave.CaveWallPicker");
			picker.getDeclaredMethod("getHoverDescription").insertAfter(
					"org.gotti.wurmonline.clientmods.livehudmap.CaveHeights.describe($1, world, x, y, wallSide);");
		} catch (Throwable t) {
			logger.log(Level.WARNING, "cave ceiling heights are not shown: " + t, t);
		}
	}

	@Override
	public void init() {
		// com.wurmonline.client.renderer.gui.HeadsUpDisplay.init(int, int)
		HookManager.getInstance().registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "init", "(II)V",
				new InvocationHandlerFactory() {

					@Override
					public InvocationHandler createInvocationHandler() {
						return new InvocationHandler() {

							@Override
							public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
								method.invoke(proxy, args);

								initLiveMap((HeadsUpDisplay) proxy);

								return null;
							}
						};
					}
				});

		// colours the server gives names in the chat member lists (helpers, CAs...): used for the player dots
		HookManager.getInstance().registerHook("com.wurmonline.client.renderer.gui.ChatPanelComponent", "changeMemberColor",
				"(Ljava/lang/String;Ljava/lang/String;FFF)Z", new InvocationHandlerFactory() {

					@Override
					public InvocationHandler createInvocationHandler() {
						return new InvocationHandler() {

							@Override
							public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
								Object result = method.invoke(proxy, args);
								try {
									PlayerColors.memberColor((String) args[0], (String) args[1], (Float) args[2], (Float) args[3], (Float) args[4]);
								} catch (Exception e) {
									logger.log(Level.FINE, "member colour", e);
								}
								return result;
							}
						};
					}
				});

		// every game tick: notice a login or a change of server (portal, sailing over a border) even while the
		// map window is closed, load that server's deeds.json and put the deed message in the Event tab
		HookManager.getInstance().registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "gameTick", "()V",
				new InvocationHandlerFactory() {

					@Override
					public InvocationHandler createInvocationHandler() {
						return new InvocationHandler() {

							@Override
							public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
								Object result = method.invoke(proxy, args);
								serverTick((HeadsUpDisplay) proxy);
								return result;
							}
						};
					}
				});

		ModConsole.addConsoleListener(this);
	}

	/**
	 * One form for every setting the console changes, the same as the Live map options window:
	 * "showFields : on (until you log out)", "caveHeights : off (saved in mods/livemap.properties)".
	 * saved: true = written to the file, false = could not be written, null = this command doesn't save it.
	 */
	static String setting(String key, boolean on, Boolean saved) {
		String tail = saved == null ? " (until you log out; set " + key + " in mods/livemap.properties to keep it)"
				: saved ? " (saved in mods/livemap.properties)" : " (could not save it; set " + key + " in mods/livemap.properties)";
		return key + " : " + (on ? "on" : "off") + tail;
	}

	private static volatile World gameWorld;
	private static volatile boolean caveNoticeShown = false;
	/** not a bug: left over in the PvE client from when Wurm Online had PvP */
	static final String CAVE_NOTICE = "In caves the game's local range is shorter than outside (left over in the PvE client from"
			+ " when Wurm Online had PvP), so other players' dots and names show only from a shorter distance there. This is the game, not the map.";

	private static void serverTick(HeadsUpDisplay hud) {
		try {
			World w = gameWorld;
			if (w == null || w.getPlayer() == null) return;
			DeedData.checkServer(w.getServerName());
			String notice = DeedData.takeNotice();
			if (notice != null) hud.textMessage(":Event", 0.6f, 0.85f, 1.0f, Msg.text(notice));
			String skills = Skills.tick(w);
			if (skills != null) hud.consoleOutput(Msg.text(skills));
			String cave = CaveRefresh.tick(w);
			if (cave != null) hud.textMessage(":Event", 0.6f, 0.85f, 1.0f, Msg.text(cave));
			String size = DeedData.takeSizeNotice();
			if (size != null) hud.consoleOutput(Msg.text(size));
			// the first time in a cave each session: the shorter local range there is the game, not the map
			if (!caveNoticeShown && DeedData.warning && LiveMap.showPlayers && w.getPlayerLayer() < 0) {
				caveNoticeShown = true;
				hud.textMessage(":Event", 0.6f, 0.85f, 1.0f, Msg.text(CAVE_NOTICE + " " + DeedData.WARNING_OFF));
			}
		} catch (Exception e) {
			logger.log(Level.FINE, "server check", e);
		}
	}
	
	private void initLiveMap(HeadsUpDisplay hud) {
		
		new Runnable() {
			
			@Override
			public void run() {
				try {
					World world = ReflectionUtil.getPrivateField(hud, ReflectionUtil.getField(hud.getClass(), "world"));
		
					gameWorld = world;
					CaveRefresh.reset();
					mLiveMapWindow = new LiveMapWindow(world);
					liveMap = mLiveMapWindow;
		
					MainMenu mainMenu = ReflectionUtil.getPrivateField(hud, ReflectionUtil.getField(hud.getClass(), "mainMenu"));
					mainMenu.registerComponent("Live map", mLiveMapWindow);
		
					List<WurmComponent> components = ReflectionUtil.getPrivateField(hud, ReflectionUtil.getField(hud.getClass(), "components"));
					components.add(mLiveMapWindow);
					
					SavePosManager savePosManager = ReflectionUtil.getPrivateField(hud, ReflectionUtil.getField(hud.getClass(), "savePosManager"));
					savePosManager.registerAndRefresh(mLiveMapWindow, "livemapwindow");
					try {
						LivemapOptionsWindow.attach(hud);
					} catch (Exception e) {
						logger.log(Level.WARNING, "Could not add the Live map options window", e);
					}
				}
				catch (IllegalArgumentException | IllegalAccessException | ClassCastException | NoSuchFieldException e) {
					throw new RuntimeException(e);
				}
			}
		}.run();
	}
	
	private static String own(String key) { String v = DeedData.getForServer(key); return v.isEmpty() ? "as built in" : v; }

	@Override
	public boolean handleInput(String string, Boolean silent) {
		if (string != null && string.startsWith("toggle livemap") && liveMap instanceof LiveMapWindow) {
			((LiveMapWindow)liveMap).toggle();
			return true;
		} else if (string != null && string.trim().startsWith("livemap") && liveMap instanceof LiveMapWindow) {
			// livemap deeds | livemap players on|off
			String[] a = string.trim().toLowerCase().split("\\s+");
			HeadsUpDisplay hud = ((LiveMapWindow) liveMap).getHud();
			if (a.length >= 2 && a[1].equals("deeds")) {
				DeedData.reload();
				hud.consoleOutput(Msg.text("reloading deeds for " + DeedData.getLoadedServer() + " (" + DeedData.getStatus() + ")"));
			} else if (a.length >= 3 && a[1].equals("autorefresh")) {
				CaveRefresh.auto = a[2].equals("on");
				boolean saved = saveSetting("autoCaveRefresh", String.valueOf(CaveRefresh.auto));
				hud.consoleOutput(Msg.text(setting("autoCaveRefresh", CaveRefresh.auto, saved)));
			} else if (a.length >= 2 && a[1].equals("refresh")) {
				((LiveMapWindow) liveMap).getLiveMap().refreshCaves();
			} else if (a.length >= 2 && a[1].equals("set")) {
				// livemap set deeds|mapImage|mapType [address]: for the server you are on, kept in the file
				String[] w = string.trim().split("\\s+", 4);
				String key = w.length < 3 ? "" : w[2].equalsIgnoreCase("deeds") ? "deeds" : w[2].equalsIgnoreCase("mapImage") ? "mapImage" : w[2].equalsIgnoreCase("mapType") ? "mapType" : "";
				if (key.isEmpty()) {
					hud.consoleOutput(Msg.text("for " + DeedData.getLoadedServer() + " : deeds : " + own("deeds") + ", mapImage : " + own("mapImage") + ", mapType : " + own("mapType")
							+ ". Change one with livemap set deeds|mapImage|mapType <address> (nothing after it = as built in)"));
				} else {
					String bad = DeedData.setForServer(key, w.length > 3 ? w[3] : "");
					hud.consoleOutput(Msg.text(bad != null ? bad : key + " : " + own(key) + " for " + DeedData.getLoadedServer()
							+ (saveForServer(key) ? " (saved in mods/livemap.properties)" : " (could not save it)")));
				}
			} else if (a.length >= 3 && a[1].equals("warning")) {
				DeedData.warning = a[2].equals("on");
				boolean saved = saveSetting("deedWarning", String.valueOf(DeedData.warning));
				hud.consoleOutput(Msg.text(setting("deedWarning", DeedData.warning, saved)));
			} else if (a.length >= 2 && a[1].equals("skillcheck")) {
				Skills.force();
				hud.consoleOutput(Msg.text("checking your prospecting and forestry now"));
			} else if (a.length >= 3 && a[1].equals("fields")) {
				LiveMap.showFields = a[2].equals("on");
				((LiveMapWindow) liveMap).updateButtonColors();
				hud.consoleOutput(Msg.text(setting("showFields", LiveMap.showFields, null)));
			} else if (a.length >= 3 && a[1].equals("caveheights")) {
				CaveHeights.enabled = a[2].equals("on");
				boolean saved = saveSetting("caveHeights", String.valueOf(CaveHeights.enabled));
				hud.consoleOutput(Msg.text(setting("caveHeights", CaveHeights.enabled, saved)));
			} else if (a.length >= 3 && a[1].equals("players")) {
				LiveMap.showPlayers = a[2].equals("on");
				((LiveMapWindow) liveMap).updateButtonColors();
				hud.consoleOutput(Msg.text(setting("showPlayers", LiveMap.showPlayers, null)));
			} else {
				hud.consoleOutput(Msg.text("server " + DeedData.getLoadedServer() + ", " + DeedData.getStatus()
						+ ", " + DeedData.webStatus() + ". Commands: livemap deeds (download the web map again), livemap set deeds|mapImage|mapType <address>, livemap skillcheck, livemap refresh (the cave around you), livemap autorefresh on|off, livemap players on|off, livemap fields on|off, livemap warning on|off, livemap caveheights on|off, toggle livemap"));
			}
			return true;
		} else if (string != null && string.startsWith("serversize")) {
			final StringTokenizer tokens = new StringTokenizer(string);
			tokens.nextToken();
			if (tokens.hasMoreTokens()) {
				serverSize = Integer.parseInt(tokens.nextToken(), 10);
				((LiveMapWindow)liveMap).getHud().consoleOutput(Msg.text("serversize : " + serverSize + " (set by hand, until the next server change)"));
			} else {
				((LiveMapWindow)liveMap).getHud().consoleOutput(Msg.text("serversize : a size is needed, for example serversize 2048"));
			}
			return true;
		} 
		return false;
	}
	
}
