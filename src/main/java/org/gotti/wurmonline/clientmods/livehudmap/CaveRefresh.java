package org.gotti.wurmonline.clientmods.livehudmap;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.gotti.wurmonline.clientmods.livehudmap.renderer.MapRendererCave;
import org.gotti.wurmunlimited.modcomm.Channel;

import com.wurmonline.client.game.World;
import com.wurmonline.shared.util.MulticolorLineSegment;

/**
 * The Cave refresh button and "livemap refresh".
 *
 * Why it is needed: with SkloGraphics' longer cave view the server sends cave tiles while they are still far away, and
 * then ores that don't touch an open tile are sent as plain rock. Walking closer or opening a tile does not send
 * them again (an opened tile sends only the 3 x 3 tiles around it), entering the cave does.
 *
 * What it does: asks the server for the same cave view again over SkloGraphics' own channel. That is the same message
 * SkloGraphics sends at login, and the server answers it by sending the cave around you again. The server decides what it sends,
 * and the map still shows ores only within your prospecting range. Without SkloGraphics on both sides only the
 * picture is drawn again.
 *
 * The automatic refresh does the same by itself: when the Event tab says "The wall breaks!" (only you get that line for your own
 * mining), and every autoSeconds while you are in a cave. Walls broken quickly after each other share one refresh per COOLDOWN,
 * with one more after the last wall. All calls come from the game's own thread.
 */
public final class CaveRefresh {

	private static final Logger logger = Logger.getLogger(CaveRefresh.class.getName());
	private static final String FAR_CAVES = "com.sklotopolis.mod.client.graphics.cave.FarCaves";
	/** the server sends up to 192 x 192 tiles for one request */
	static final long COOLDOWN = 10000L;
	/** done when nothing more came for this long ... */
	static final long QUIET = 1500L;
	/** ... after at least this long, and in any case after TIMEOUT */
	static final long MIN_WAIT = 3000L;
	static final long TIMEOUT = 20000L;
	/** the map's largest cave view */
	private static final int AREA = 64;

	/** autoCaveRefresh and autoCaveRefreshSeconds in livemap.properties */
	public static volatile boolean auto = true;
	public static volatile int autoSeconds = 120;
	public static final int MIN_SECONDS = 30;
	static final String WALL_BREAKS = "The wall breaks!";
	/** the message can be a moment ahead of the opened tile */
	static final long SETTLE = 1000L;

	private static boolean manual = false;
	private static boolean underground = false;
	private static volatile boolean wallBroke = false;
	private static volatile long brokeAt;

	private static volatile long lastData = 0;
	private static long lastAuto = now();
	private static long lastAsked = now() - COOLDOWN;
	private static boolean waiting = false;
	private static boolean gotData = false;
	private static long started;
	private static int cx, cy;
	private static Set<Long> before;

	private CaveRefresh() {}

	/** cave tiles came in from the server */
	static void dataReceived() {
		lastData = now();
		if (waiting) gotData = true;
	}

	/** every line for a chat tab, called from HeadsUpDisplay.textMessage */
	public static void message(String tab, String text) {
		if (!auto || text == null || tab == null || !tab.endsWith("Event") || !text.trim().equals(WALL_BREAKS)) return;
		if (!wallBroke) brokeAt = now();   // the first wall counts, or fast mining would put it off for ever
		wallBroke = true;
	}

	/** the same for a line in several colours */
	public static void message(String tab, java.util.List<?> segments) {
		if (!auto || segments == null) return;
		StringBuilder sb = new StringBuilder();
		for (Object o : segments) if (o instanceof MulticolorLineSegment) sb.append(((MulticolorLineSegment) o).getText());
		message(tab, sb.toString());
	}

	/** a new login or another server */
	static void reset() {
		waiting = false;
		before = null;
		underground = false;
		wallBroke = false;
	}

	/** the button or the command; returns the line for the Event tab */
	static String start(World world) {
		DeedData.redraw();
		if (world.getPlayerLayer() >= 0) return "the map was drawn again. Cave tiles can only be refreshed while you are inside the cave";
		if (waiting) {
			if (manual) return "the cave is already being refreshed";
			manual = true;   // an automatic one is running: report it like a pressed button
			return "refreshing the cave...";
		}
		long now = now();
		if (now - lastAsked < COOLDOWN) return "the cave was refreshed just now, try again in " + ((COOLDOWN - (now - lastAsked) + 999) / 1000) + " seconds";
		if (!begin(world, now)) {
			return "the cave map was drawn again, but this server can't send the cave again on request. To see new veins, leave the cave and come back";
		}
		manual = true;
		return "refreshing the cave...";
	}

	/** asks the server and starts waiting for the answer; false when it can't be asked */
	private static boolean begin(World world, long now) {
		cx = world.getPlayer().getPos().getTileX();
		cy = world.getPlayer().getPos().getTileY();
		before = shown(world);
		lastAsked = now;
		wallBroke = false;
		if (!askServer()) {
			before = null;
			lastAsked = now - COOLDOWN;   // the button may try again at once
			return false;
		}
		started = now;
		gotData = false;
		manual = false;
		waiting = true;
		return true;
	}

	/** every game tick: starts an automatic refresh after a broken wall or when the time is up */
	private static void autoTick(World world) {
		boolean below = world.getPlayerLayer() < 0;
		long now = now();
		if (below != underground) {
			// going in: the server sends the whole cave around you by itself
			underground = below;
			wallBroke = false;
			lastAuto = now;
			return;
		}
		if (!below || !auto || waiting) return;
		boolean wall = wallBroke && now - brokeAt >= SETTLE && now - lastAsked >= COOLDOWN;
		if (!wall && now - Math.max(lastAuto, lastAsked) < Math.max(MIN_SECONDS, autoSeconds) * 1000L) return;
		lastAuto = now;
		begin(world, now);
	}

	/** every game tick; returns the result line once, or null */
	static String tick(World world) {
		autoTick(world);
		if (!waiting) return null;
		long now = now(), age = now - started;
		if (age < MIN_WAIT || (age < TIMEOUT && (!gotData || now - lastData < QUIET))) return null;
		waiting = false;
		Set<Long> old = before;
		before = null;
		if (!gotData) return !manual ? null : "the server sent no cave tiles. Try again, or leave the cave and come back";
		Set<Long> after = shown(world);
		int total = after.size();
		after.removeAll(old);
		DeedData.redraw();
		if (!manual && after.isEmpty()) return null;   // the automatic one only speaks when it found something
		return (manual ? "cave refreshed, " : "automatic cave refresh, ") + after.size() + " new vein " + (after.size() == 1 ? "tile" : "tiles") + " found, " + total + " shown around you";
	}

	/** the vein tiles the map shows around where the refresh was started */
	private static Set<Long> shown(World world) {
		return new HashSet<>(new MapRendererCave(world.getCaveBuffer()).shownVeins(cx - AREA / 2, cy - AREA / 2, AREA));
	}

	/** false when SkloGraphics is not there, or the server gave it no cave view */
	private static boolean askServer() {
		try {
			Class<?> far = Class.forName(FAR_CAVES, true, CaveRefresh.class.getClassLoader());
			if (((Integer) far.getMethod("radius").invoke(null)) <= 0) return false;
			int radius = (Integer) far.getMethod("requestedRadius").invoke(null);
			Field f = far.getDeclaredField("channel");
			f.setAccessible(true);
			Channel channel = (Channel) f.get(null);
			if (channel == null || !channel.isActive()) return false;
			channel.sendMessage(request(radius));
			return true;
		} catch (ClassNotFoundException e) {
			return false;
		} catch (Exception | LinkageError e) {
			logger.log(Level.WARNING, "could not ask the server for the cave: " + e, e);
			return false;
		}
	}

	/** SkloGraphics' cave view request: 1 = request, 1 = protocol version, distance in tiles */
	static ByteBuffer request(int radius) {
		ByteBuffer bb = ByteBuffer.allocate(4);
		bb.put((byte) 1).put((byte) 1).putShort((short) radius);
		bb.flip();
		return bb;
	}

	private static long now() {
		return System.nanoTime() / 1000000L;
	}
}
