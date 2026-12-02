package org.gotti.wurmonline.clientmods.livehudmap;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Every Event tab, console and log line of this mod starts with the mod's name and has a space before and after
 * each colon, e.g. "Livemap HUD for Sklotopolis ( SkillHax V#: 2.0.2 ) : INFO : server size 2048 for Infinity".
 * Web addresses (https://) and clock times (10:32) keep their colons.
 */
public final class Msg {
	/** the one place for the mod's version and name */
	public static final String VERSION = "2.0.3";
	public static final String NAME = "Livemap HUD for Sklotopolis ( SkillHax V#: " + VERSION + " )";
	public static final String PREFIX = NAME + " : ";

	private Msg() {}

	/** a space before and after every colon that is not part of :// or between two digits */
	public static String spaced(String s) {
		if (s == null) return "";
		// the digit check looks at the character right before the colon, so "27.56 :" and "10:32" both come out right
		return s.replaceAll("\\s*(?<!\\d):(?!//)(?![\\\\/])(?!\\d)\\s*", " : ").replaceAll("^ : ", ": ");
	}

	/** the text to show in the Event tab or console: prefix, then the message with spaced colons */
	public static String text(String s) {
		if (s == null) return PREFIX;
		String m = s.startsWith("Live map: ") ? s.substring(10) : s;
		return PREFIX + spaced(m);
	}

	// ---------------------------------------------------------------- log lines
	/** kept here: the logging system only holds loggers weakly */
	private static Logger root;

	/** this mod's log lines go out as "<name> : LEVEL : message" instead of the loader's "LEVEL: message" */
	public static synchronized void initLogging() {
		if (root != null) return;
		root = Logger.getLogger("org.gotti.wurmonline.clientmods.livehudmap");
		root.setUseParentHandlers(false);
		Handler h = new Handler() {
			@Override
			public void publish(LogRecord r) {
				if (r == null || !isLoggable(r)) return;
				StringBuilder sb = new StringBuilder(PREFIX).append(r.getLevel().getName()).append(" : ").append(spaced(formatMessage(r)));
				if (r.getThrown() != null) {
					StringWriter w = new StringWriter();
					r.getThrown().printStackTrace(new PrintWriter(w));
					sb.append(System.lineSeparator()).append(w);
				}
				System.out.println(sb);
			}

			private String formatMessage(LogRecord r) {
				String m = r.getMessage();
				Object[] p = r.getParameters();
				if (m != null && p != null && p.length > 0) {
					try { m = java.text.MessageFormat.format(m, p); } catch (IllegalArgumentException e) { /* keep as is */ }
				}
				return m == null ? "" : m;
			}

			@Override
			public void flush() { System.out.flush(); }

			@Override
			public void close() {}
		};
		h.setLevel(Level.INFO);
		root.addHandler(h);
	}
}
