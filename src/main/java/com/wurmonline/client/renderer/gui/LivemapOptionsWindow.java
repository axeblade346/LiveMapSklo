package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;
import com.wurmonline.client.settings.SavePosManager;
import org.gotti.wurmonline.clientmods.livehudmap.CaveHeights;
import org.gotti.wurmonline.clientmods.livehudmap.CaveRefresh;
import org.gotti.wurmonline.clientmods.livehudmap.DeedData;
import org.gotti.wurmonline.clientmods.livehudmap.LiveMap;
import org.gotti.wurmonline.clientmods.livehudmap.PlayerColors;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * "Livemap options" window (Options menu): every setting of mods/livemap.properties that players change,
 * in two columns. On/Off buttons and drop-downs change the map straight away; text boxes on Enter or Apply;
 * Save writes them to livemap.properties (only those lines change, comments stay); Reset goes back to the file.
 * Lives in the game's gui package because the game's window parts are only visible from there.
 * Optional add-on for the Livemap HUD for Sklotopolis, by Axeblade.
 */
public final class LivemapOptionsWindow extends WWindow {

    private static final String TITLE = "Live map options";
    private static final Path FILE = Paths.get("mods", "livemap.properties");
    private static final String[] BORDERS = {"always", "zoomedout", "never"};
    private static final float[] GOLD = {0.85f, 0.71f, 0.42f};
    private static final float[] GREY = {0.66f, 0.6f, 0.49f};

    /** The value of each setting as text, as it is (or will be) in livemap.properties. */
    private final Map<String, String> vals = new LinkedHashMap<>();
    private final HeadsUpDisplay hud;
    private final Grid grid;
    private final List<Runnable> syncs = new ArrayList<>();   // put vals back into the controls (after Reset)
    private final List<String[]> fieldKeys = new ArrayList<>();
    private final List<WurmInputField> fieldBoxes = new ArrayList<>();
    private static final float[] OK = {0f, 1f, 0f}, BAD = {1f, 0f, 0f};   // green #00FF00, red #FF0000
    private String message = "Changes show on the map straight away. Save keeps them for next login.";
    private float[] messageColour = GREY;

    /** the line at the bottom: green when a change was accepted, red when something is wrong, grey for notes */
    private void say(String text, float[] colour) { message = text; messageColour = colour; }
    private boolean ready, enforcing;

    public static LivemapOptionsWindow attach(HeadsUpDisplay h) throws Exception {
        MainMenu mainMenu = (MainMenu) field(h, "mainMenu");
        @SuppressWarnings("unchecked") List<WurmComponent> list = (List<WurmComponent>) field(h, "components");
        SavePosManager savePos = (SavePosManager) field(h, "savePosManager");
        for (java.util.Map.Entry<WButton, WurmComponent> e : mainMenu.getMenuSet()) if (e.getValue() instanceof LivemapOptionsWindow) return (LivemapOptionsWindow) e.getValue();
        LivemapOptionsWindow w = new LivemapOptionsWindow(h);
        mainMenu.registerComponent(TITLE, w);
        // not opened here: the game opens it at login only if it was open when you last logged out (saved with its position)
        savePos.registerAndRefresh(w, "livemapoptions");
        w.enforceMinimum();
        return w;
    }

    private static Object field(Object o, String name) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); }
            catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }

    private LivemapOptionsWindow(HeadsUpDisplay hud) {
        super(TITLE, true);
        this.hud = hud;
        setTitle(TITLE);
        resizable = true;
        closeable = true;
        load();
        grid = new Grid(hud);
        build();
        grid.done();
        setInitialSize(grid.minWidth() + 16, grid.neededHeight(grid.minWidth()) + 37, false);
        setComponent(grid);
        ready = true;
        enforceMinimum();
        layout();
    }

    public void toggle() { hud.toggleComponent(this); }

    private void enforceMinimum() {
        if (!ready || enforcing) return;
        int w = Math.max(width, Math.min(SCREEN_WIDTH, grid.minWidth() + 8));
        int h = minimized ? height : Math.min(SCREEN_HEIGHT, grid.neededHeight(w - 16) + 37);
        if (w != width || h != height) {
            enforcing = true;
            try { setLocation(x, y, w, h); } finally { enforcing = false; }
        }
    }

    /** the window is always as tall as its text needs: more lines when narrow, fewer when wide */
    private void fitHeight() {
        if (ready && !minimized && grid.width >= 20 && grid.neededHeight(grid.width) + 37 != height) enforceMinimum();
    }

    @Override
    void componentResized() { enforceMinimum(); super.componentResized(); }

    @Override
    public void closePressed() { grid.cancelEditing(); hud.toggleComponent(this); }

    // =========================================================================== the controls
    private void build() {
        Grid g = grid;
        g.col(0).header("Map");
        onOff("High-res map (after relog)", "hiResMap", "true: 256x256 map (default); false: 128x128. Used from the next login.");
        onOff("Picture buttons (after relog)", "iconButtons", "Pictures on the map's buttons; Off = words. Used from the next login.");
        g.header("Deeds");
        onOff("Show deeds", "showDeeds", "Deeds green, perimeters red, from the server's deeds.json (Deed button)");
        g.row().label("Check web map every").field("deedRefreshMinutes", 5, "Minutes between downloads of the web map's files (360 = 6 hours); 0 = only at login and Refresh. The last good copies are used when it is offline").label("min");
        onOff("Daily-update warning", "deedWarning", "Tell me in the Event tab that the web map's deeds are updated once a day");
        g.row().button("Refresh web map now", "livemap deeds: download the web map's files again", () -> { DeedData.reload(); say("Downloading the web map again...", GREY); });
        g.row().label("Web map or deed file").field("deeds", 16, "This server's web map page, its folder or its deed file (deeds.json, config.json, villages.json). Empty = as built in");
        g.row().label("Map picture").field("mapImage", 16, "Only when it is not found by itself : the full flat map, or its first tile (.../0.0.png), for the map's size and age");
        g.row().label("Picture is").dropdown("mapType", new String[]{"auto", "full", "tiles"}, "auto", "auto : an address that ends in two zeros is the first tile. full : one picture. tiles : the address is tile 0.0");
        g.row().label("Infinity is unlimited/").field("infinity", 5, "Sklotopolis only : the number at the end of Infinity's web map address. auto = found by itself. Old Infinity is one lower");
        g.row().live(() -> {
            String s = DeedData.getLoadedServer();
            String web = DeedData.webStatus();
            return (s == null || s.isEmpty() ? "" : s + ": ") + DeedData.getStatus() + (web.isEmpty() ? "" : ". " + web);
        }, GREY);
        g.header("Farm fields");
        onOff("Show fields", "showFields", "Borders around fields that need you: ripe, needs tending, only weeds (Fld button)");
        colour("Ripe", "fieldRipeColour", "#FFD900", "Fields that can be harvested");
        colour("Needs tending", "fieldTendColour", "#FF7300", "Fields not tended at their current growth stage");
        colour("Only weeds", "fieldWeedsColour", "#73400D", "Fields with only weeds");
        g.header("Caves");
        onOff("Ceiling heights on hover", "caveHeights", "Hovering a cave ceiling shows its corner heights and slopes");
        onOff("Find new veins by itself", "autoCaveRefresh", "Refreshes the cave when you break a wall, and every so often while you are in a cave. Needs SkloGraphics, also on the server");
        g.row().label("Also every").field("autoCaveRefreshSeconds", 5, "Seconds between the timed cave refreshes, 30 or more (120 = 2 minutes). A broken wall does not wait for it").label("sec");

        g.col(1).header("Players");
        onOff("Show players", "showPlayers", "Other players in local range, one tile big; name on hover (Ply button)");
        onOff("Server name colours", "useServerNameColours", "Use the colours the server gives names in the chat lists (helpers, CAs...) first");
        g.header("Dot colours (empty = game's colour)");
        colour("You", "myColour", "#FF0000", "Your own dot (empty = red)");
        colour("Everyone else", "playerColour", "", "Other players not in a group below");
        colour("Citizens / alliance", "allyColour", "", "Your settlement's citizens and alliance members");
        colour("Friends", "friendColour", "", "Players on your friends list");
        colour("Enemies", "hostileColour", "", "Players of a kingdom or village at war with yours");
        colour("GM / Arch GM", "gmColour", "", "GM avatars (GMs and Arch GMs look the same)");
        colour("Dev", "devColour", "", "The server's owner and developer accounts");
        g.header("Dot borders");
        border("Your border", "myBorder", "always", "always, zoomedout (only the 2 most zoomed-out levels) or never");
        border("Players' border", "playerBorder", "zoomedout", "always, zoomedout (only the 2 most zoomed-out levels) or never");
        borderColour("Your border colour", "myBorderColour");
        borderColour("Players' border colour", "playerBorderColour");

        g.footer().button("Apply", "Use what is typed in the text boxes", () -> { if (applyFields()) say("Text boxes applied (not saved yet)", OK); })
                .button("Save to livemap.properties", "Apply, then keep these settings for next login", this::save)
                .button("Reset", "Go back to what is saved in livemap.properties", this::reset);
        g.footer().liveColour(() -> message, () -> messageColour);
    }

    private void onOff(String label, String key, String hover) {
        grid.row().label(label).radio(hover, () -> {
            Boolean live = liveBool(key);   // the map's own buttons and console commands change these too
            if (live != null) vals.put(key, String.valueOf(live));
            return Boolean.parseBoolean(vals.get(key));
        }, (v) -> {
            vals.put(key, String.valueOf(v));
            apply(key);
            say(key + " : " + (v ? "on" : "off") + " (not saved yet)", OK);
        });
    }

    private void colour(String label, String key, String def, String hover) {
        grid.row().colourLabel(label, () -> {
            float[] c = PlayerColors.parse(vals.get(key).isEmpty() ? (def.isEmpty() ? "#FFFFFF" : def) : vals.get(key));
            return c != null ? c : new float[]{1f, 1f, 1f};
        }).field(key, 9, hover + ". #HEX_Colour, HEX_Colour or R,G,B" + (def.isEmpty() ? "; empty = the game's colour" : ""));
    }

    private void border(String label, String key, String def, String hover) {
        grid.row().label(label).dropdown(key, BORDERS, def, hover);
    }

    private void borderColour(String label, String key) {
        grid.row().colourLabel(label, () -> {
            String v = vals.get(key);
            float[] c = v.isEmpty() || v.equalsIgnoreCase("inverse") ? null : PlayerColors.parse(v);
            return c != null ? c : new float[]{1f, 1f, 1f};
        }).field(key, 9, "inverse (the negative of the dot's colour) or a colour : #HEX_Colour, HEX_Colour or R,G,B");
    }

    /** the Livemap's current on/off state for a setting, or null for ones only read at start-up */
    private static Boolean liveBool(String key) {
        switch (key) {
            case "showDeeds": return DeedData.mShowDeeds;
            case "deedWarning": return DeedData.warning;
            case "showPlayers": return LiveMap.showPlayers;
            case "useServerNameColours": return PlayerColors.useServerNameColors;
            case "showFields": return LiveMap.showFields;
            case "caveHeights": return CaveHeights.enabled;
            case "autoCaveRefresh": return CaveRefresh.auto;
            default: return null;
        }
    }

    // =========================================================================== settings
    private static final String[][] DEFAULTS = {
            {"hiResMap", "true"}, {"showDeeds", "true"}, {"deedRefreshMinutes", "360"}, {"deedWarning", "true"},
            {"showPlayers", "true"}, {"useServerNameColours", "true"}, {"myColour", "#FF0000"}, {"playerColour", ""},
            {"allyColour", ""}, {"friendColour", ""}, {"hostileColour", ""}, {"iconButtons", "true"}, {"infinity", "auto"}, {"gmColour", ""}, {"devColour", ""},
            {"myBorder", "always"}, {"playerBorder", "zoomedout"}, {"myBorderColour", "inverse"}, {"playerBorderColour", "inverse"},
            {"showFields", "true"}, {"fieldRipeColour", "#FFD900"}, {"fieldTendColour", "#FF7300"}, {"fieldWeedsColour", "#73400D"},
            {"caveHeights", "true"}, {"autoCaveRefresh", "true"}, {"autoCaveRefreshSeconds", "120"}};

    /** these belong to the server you are on: deeds.<server>= and so on in the file */
    private static final String[] SERVER_KEYS = {"deeds", "mapImage", "mapType"};
    private String serverShown = "";

    private static boolean forServer(String key) { return java.util.Arrays.asList(SERVER_KEYS).contains(key); }

    /** on another server: its own web map settings in the boxes */
    private void followServer() {
        String now = DeedData.getLoadedServer();
        if (now == null || now.equals(serverShown)) return;
        serverShown = now;
        for (String k : SERVER_KEYS) { vals.put(k, DeedData.getForServer(k)); Runnable r = serverSyncs.get(k); if (r != null) r.run(); }
    }
    private final Map<String, Runnable> serverSyncs = new LinkedHashMap<>();

    /** reads livemap.properties line by line (Properties would treat the # in colours and \ specially) */
    private void load() {
        for (String[] d : DEFAULTS) vals.put(d[0], d[1]);
        for (String k : SERVER_KEYS) vals.put(k, DeedData.getForServer(k));
        java.util.Set<String> seen = new java.util.HashSet<>();
        try {
            for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
                String l = line.startsWith("﻿") ? line.substring(1) : line;
                if (l.trim().startsWith("#")) continue;
                int eq = l.indexOf('=');
                if (eq <= 0) continue;
                String k = l.substring(0, eq).trim();
                String uk = k.replace("Color", "Colour");   // older files: myColor ... (still read)
                if (vals.containsKey(k)) vals.put(k, l.substring(eq + 1).trim());
                else if (!uk.equals(k) && vals.containsKey(uk) && !seen.contains(uk)) vals.put(uk, l.substring(eq + 1).trim());
                seen.add(k);
            }
        } catch (Exception e) {
            say("Could not read mods/livemap.properties : " + e.getMessage(), BAD);
        }
    }

    /** puts one setting into the Livemap mod; false (with a message) if the text isn't understood */
    private boolean apply(String key) {
        String v = vals.get(key);
        if (forServer(key)) {
            if (v.equals(DeedData.getForServer(key))) return true;
            String wrong = DeedData.setForServer(key, v);
            if (wrong != null) { say(wrong, BAD); return false; }
            vals.put(key, DeedData.getForServer(key));
            return true;
        }
        boolean b = Boolean.parseBoolean(v);
        float[] c = v.isEmpty() ? null : PlayerColors.parse(v);
        boolean bad = !v.isEmpty() && c == null;
        switch (key) {
            case "hiResMap": return true;   // only read at start-up
            case "iconButtons": DeedData.iconButtons = b; return true;   // the map makes its buttons at login
            case "infinity": {
                String n = v.isEmpty() || v.equalsIgnoreCase("auto") ? "auto" : v;
                if (!n.matches("auto|[1-9][0-9]{0,2}")) { say(key + " : auto or a number from 1 to 999", BAD); return false; }
                vals.put(key, n);
                if (n.equals(DeedData.infinity)) return true;
                DeedData.infinity = n;
                DeedData.reload();
                break;
            }
            case "showDeeds": DeedData.mShowDeeds = b; break;
            case "deedRefreshMinutes":
                try { DeedData.refreshMinutes = Math.max(0, Integer.parseInt(v)); }
                catch (NumberFormatException e) { say(key + " : not a number of minutes", BAD); return false; }
                break;
            case "deedWarning": DeedData.warning = b; break;
            case "showPlayers": LiveMap.showPlayers = b; break;
            case "useServerNameColours": PlayerColors.useServerNameColors = b; break;
            case "myColour": if (bad) return badColour(key); PlayerColors.myColor = c != null ? c : new float[]{1f, 0f, 0f}; break;
            case "playerColour": if (bad) return badColour(key); PlayerColors.neutralColor = c; break;
            case "allyColour": if (bad) return badColour(key); PlayerColors.allyColor = c; break;
            case "friendColour": if (bad) return badColour(key); PlayerColors.friendColor = c; break;
            case "hostileColour": if (bad) return badColour(key); PlayerColors.hostileColor = c; break;
            case "gmColour": if (bad) return badColour(key); PlayerColors.gmColor = c; break;
            case "devColour": if (bad) return badColour(key); PlayerColors.devColor = c; break;
            case "myBorder": LiveMap.myBorder = v; break;
            case "playerBorder": LiveMap.playerBorder = v; break;
            case "myBorderColour":
            case "playerBorderColour": {
                float[] bc = null;
                if (!v.isEmpty() && !v.equalsIgnoreCase("inverse")) { bc = PlayerColors.parse(v); if (bc == null) return badColour(key); }
                if (key.equals("myBorderColour")) LiveMap.myBorderColor = bc; else LiveMap.playerBorderColor = bc;
                break;
            }
            case "showFields": LiveMap.showFields = b; break;
            case "fieldRipeColour": if (bad) return badColour(key); LiveMap.fieldRipeColor = c != null ? c : new float[]{1f, 0.85f, 0f}; break;
            case "fieldTendColour": if (bad) return badColour(key); LiveMap.fieldTendColor = c != null ? c : new float[]{1f, 0.45f, 0f}; break;
            case "fieldWeedsColour": if (bad) return badColour(key); LiveMap.fieldWeedsColor = c != null ? c : new float[]{0.45f, 0.25f, 0.05f}; break;
            case "caveHeights": CaveHeights.enabled = b; break;
            case "autoCaveRefresh": CaveRefresh.auto = b; break;
            case "autoCaveRefreshSeconds":
                try {
                    int n = Integer.parseInt(v);
                    if (n < CaveRefresh.MIN_SECONDS) throw new NumberFormatException();
                    CaveRefresh.autoSeconds = n;
                } catch (NumberFormatException e) { say(key + " : a number of seconds, " + CaveRefresh.MIN_SECONDS + " or more", BAD); return false; }
                break;
            default: return true;
        }
        redraw();
        return true;
    }

    private boolean badColour(String key) {
        say(key + " : not a colour (use #HEX_Colour, HEX_Colour or R,G,B)", BAD);
        return false;
    }

    /** the Livemap redraws and its Deed/Ply/Fld buttons show the new state */
    private void redraw() {
        try {
            Field f = DeedData.class.getDeclaredField("onChange");
            f.setAccessible(true);
            Runnable r = (Runnable) f.get(null);
            if (r != null) r.run();
        } catch (Throwable ignored) {
            // older Livemap: it redraws on its own
        }
        try {
            @SuppressWarnings("unchecked") List<WurmComponent> list = (List<WurmComponent>) field(hud, "components");
            for (WurmComponent c : list) if (c instanceof LiveMapWindow) ((LiveMapWindow) c).updateButtonColors();
        } catch (Throwable ignored) {
            // no Livemap window yet
        }
    }

    private boolean applyFields() {
        boolean ok = true;
        for (int i = 0; i < fieldBoxes.size(); i++) {
            String key = fieldKeys.get(i)[0];
            String t = fieldBoxes.get(i).getText() == null ? "" : fieldBoxes.get(i).getText().trim();
            String old = vals.get(key);
            vals.put(key, t);
            if (!apply(key)) { vals.put(key, old); ok = false; }
        }
        return ok;
    }

    private void save() {
        if (!applyFields()) return;   // the message says which box is wrong
        try {
            List<String> lines = new ArrayList<>(Files.readAllLines(FILE, StandardCharsets.UTF_8));
            for (Map.Entry<String, String> e : vals.entrySet()) {
                if (forServer(e.getKey())) continue;
                String old = e.getKey().replace("Colour", "Color");   // an older file's myColor= line becomes myColour=
                Pattern p = Pattern.compile("\\s*(" + Pattern.quote(e.getKey()) + "|" + Pattern.quote(old) + ")\\s*=.*");
                boolean found = false;
                for (int i = 0; i < lines.size(); i++) {
                    if (!p.matcher(lines.get(i)).matches()) continue;
                    if (found) { lines.remove(i--); continue; }   // only one line per setting
                    lines.set(i, e.getKey() + "=" + e.getValue());
                    found = true;
                }
                if (!found) lines.add(e.getKey() + "=" + e.getValue());
            }
            Path tmp = Paths.get(FILE + ".part");
            Files.write(tmp, String.join("\r\n", lines).concat("\r\n").getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            if (!DeedData.getLoadedServer().isEmpty())
                for (String k : SERVER_KEYS) if (!org.gotti.wurmonline.clientmods.livehudmap.LiveHudMapMod.saveForServer(k)) throw new java.io.IOException(k + " not written");
            say("Saved in mods/livemap.properties" + (changedHiRes() ? " (hiResMap : from the next login)" : ""), OK);
        } catch (Exception e) {
            say("Could not save mods/livemap.properties : " + e.getMessage(), BAD);
        }
    }

    private boolean changedHiRes() {
        try { return Boolean.parseBoolean(vals.get("hiResMap")) != org.gotti.wurmonline.clientmods.livehudmap.renderer.RenderType.highRes; }
        catch (Throwable t) { return false; }
    }

    private void reset() {
        load();
        for (String[] d : DEFAULTS) apply(d[0]);
        for (Runnable r : syncs) r.run();
        say("Back to what is saved in mods/livemap.properties", OK);
    }

    // =========================================================================== layout
    /**
     * Two columns of rows (sections), then full-width footer rows. Each item has a fixed width or
     * shares what is left of its row (flex).
     */
    private final class Grid extends ContainerComponent {
        private final HeadsUpDisplay hud;
        private final List<Row> rows = new ArrayList<>();
        private final List<Runnable> ticks = new ArrayList<>();
        private FlexComponent[] children = new FlexComponent[0];
        private final int rowHeight;
        private int col;
        private static final int COL_W = 290, GAP = 18;

        private final class Item {
            final FlexComponent c; final int fixed; final int kind;   // kind: 0 plain, 1 text, 2 button
            Item(FlexComponent c, int fixed, int kind) { this.c = c; this.fixed = fixed; this.kind = kind; }
        }

        private final class Row {
            final int col; final List<Item> items = new ArrayList<>();
            Row(int col) { this.col = col; }
        }

        Grid(HeadsUpDisplay hud) {
            super("Livemap options controls");
            ticks.add(LivemapOptionsWindow.this::followServer);
            this.hud = hud;
            rowHeight = Math.max(22, text.getHeight() + 8);
        }

        Grid col(int c) { col = c; return this; }
        Grid row() { rows.add(new Row(col)); return this; }
        Grid footer() { rows.add(new Row(-1)); return this; }

        private Grid add(FlexComponent c, int fixed, int kind) {
            if (rows.isEmpty()) row();
            rows.get(rows.size() - 1).items.add(new Item(c, fixed, kind));
            return this;
        }

        Grid header(String s) { row(); return add(new ColourText(s, () -> GOLD), -1, 1); }

        Grid label(String s) { return add(new ColourText(s, null), -1, 1); }

        Grid colourLabel(String s, Supplier<float[]> c) { return add(new ColourText(s, c), -1, 1); }

        Grid live(Supplier<String> s, float[] c) { return add(new ColourText(s, () -> c), -1, 1); }

        Grid liveColour(Supplier<String> s, Supplier<float[]> c) { return add(new ColourText(s, c), -1, 1); }

        /** On / Off pair: shows get(); a click runs set(on) */
        Grid radio(String hover, Supplier<Boolean> get, java.util.function.Consumer<Boolean> set) {
            RadioButtonGroup group = new RadioButtonGroup();
            WurmRadioButton on = new WurmRadioButton("On", group);
            WurmRadioButton off = new WurmRadioButton("Off", group);
            group.add(on);
            group.add(off);
            on.setHoverString(hover);
            off.setHoverString(hover);
            final boolean[] last = {get.get()};
            group.click(last[0] ? on : off);
            ticks.add(() -> {
                boolean now = group.getCheckedRadioButton() == on;
                if (now != last[0]) { last[0] = now; set.accept(now); }
                boolean want = get.get();
                if (want != last[0]) { last[0] = want; group.click(want ? on : off); }
            });
            add(on, text.getWidth("On") + 26, 1);
            return add(off, text.getWidth("Off") + 26, 1);
        }

        /** a text box for vals[key]; Enter applies it */
        Grid field(String key, int chars, String hover) {
            final WurmInputField[] box = new WurmInputField[1];
            InputFieldListener l = new InputFieldListener() {
                @Override public void handleInput(String s) {
                    String old = vals.get(key);
                    vals.put(key, s.trim());
                    if (apply(key)) say(key + " : " + (s.trim().isEmpty() ? "empty" : s.trim()) + " (not saved yet)", OK);
                    else { vals.put(key, old); }
                }
                @Override public void handleInputChanged(WurmInputField f, String s) { }
                @Override public void handleEscape(WurmInputField f) { hud.stopTyping(); f.setTextMoveToEnd(vals.get(key)); }
            };
            WurmInputField f = new WurmInputField("LivemapOpt_" + key, l, 1, 32);
            box[0] = f;
            f.simpleInput = true;
            f.prompt = "";
            if (forServer(key)) { f.setMaxInput(400); serverSyncs.put(key, () -> { if (!f.hasKbFocus) f.setTextMoveToEnd(vals.get(key)); }); }
            f.setText(vals.get(key));
            fieldKeys.add(new String[]{key});
            fieldBoxes.add(f);
            syncs.add(() -> f.setTextMoveToEnd(vals.get(key)));
            return add(f, text.getWidth("0") * chars + 14, 0);
        }

        Grid dropdown(String key, String[] options, String def, String hover) {
            int i = java.util.Arrays.asList(options).indexOf(vals.get(key).toLowerCase(Locale.ROOT));
            WurmDropDown d = new WurmDropDown("LivemapOpt_" + key, Math.max(0, i < 0 ? java.util.Arrays.asList(options).indexOf(def) : i), options);
            final int[] last = {d.getValue()};
            ticks.add(() -> {
                if (d.getValue() != last[0]) {
                    last[0] = d.getValue();
                    vals.put(key, options[last[0]]);
                    apply(key);
                    say(key + " : " + options[last[0]] + " (not saved yet)", OK);
                }
            });
            syncs.add(() -> {
                int k = java.util.Arrays.asList(options).indexOf(vals.get(key).toLowerCase(Locale.ROOT));
                d.setValue(Math.max(0, k));
                last[0] = d.getValue();
            });
            if (forServer(key)) serverSyncs.put(key, syncs.get(syncs.size() - 1));
            return add(d, text.getWidth("zoomedout") + 34, 0);
        }

        Grid button(String s, String hover, Runnable run) {
            ButtonListener l = new ButtonListener() {
                @Override public void buttonPressed(WButton b) { }
                @Override public void buttonClicked(WButton b) { run.run(); }
            };
            Button b = new Button(s, l);
            b.setHoverString(hover);
            return add(b, -1, 2);
        }

        void done() {
            List<FlexComponent> all = new ArrayList<>();
            for (Row r : rows) for (Item i : r.items) { i.c.parent = this; i.c.sizeFlags = 0; all.add(i.c); }
            children = all.toArray(new FlexComponent[0]);
        }

        int minWidth() { return 2 * COL_W + GAP + 14; }

        /** the height everything needs at this width: text that doesn't fit wraps onto more lines */
        int neededHeight(int w) { return place(w, false) + 4; }

        @Override void childResized(FlexComponent c) { }

        @Override
        void performLayout() {
            if (children == null || width < 20) return;
            place(width, true);
        }

        /** works out (and with move, sets) every item's place; returns the height used */
        private int place(int fullWidth, boolean move) {
            int inner = Math.max(1, fullWidth - 14);
            int colW = (inner - GAP) / 2;
            int[] colY = {4, 4};
            int footY = -1;
            for (Row r : rows) {
                if (r.col < 0) {
                    if (footY < 0) footY = Math.max(colY[0], colY[1]) + 4;
                    footY += layoutRow(r, x + 7, inner, y + footY, move);
                } else {
                    colY[r.col] += layoutRow(r, x + 7 + r.col * (colW + GAP), colW, y + colY[r.col], move);
                }
            }
            return footY < 0 ? Math.max(colY[0], colY[1]) : footY;
        }

        /** places one row; returns its height (taller when a text in it wraps) */
        private int layoutRow(Row r, int left, int w, int yy, boolean move) {
            int fixed = 0, flex = 0;
            boolean allButtons = true;
            for (Item i : r.items) { if (i.fixed > 0) fixed += i.fixed; else flex++; allButtons &= i.kind == 2; }
            int gaps = Math.max(0, r.items.size() - 1) * 5;
            int share = flex == 0 ? 0 : Math.max(20, (w - fixed - gaps) / flex);
            int even = r.items.isEmpty() ? 0 : Math.max(20, (w - gaps) / r.items.size());
            int[] iw = new int[r.items.size()];
            int rh = rowHeight;
            for (int k = 0; k < iw.length; k++) {
                Item i = r.items.get(k);
                iw[k] = Math.max(1, allButtons ? even : i.fixed > 0 ? i.fixed : share);
                if (i.c instanceof ColourText) rh = Math.max(rh, ((ColourText) i.c).lineCount(iw[k]) * text.getHeight() + 6);
            }
            if (!move) return rh;
            int cx = left;
            for (int k = 0; k < iw.length; k++) {
                Item i = r.items.get(k);
                if (i.c instanceof ColourText) {
                    int h = ((ColourText) i.c).lineCount(iw[k]) * text.getHeight() + 1;
                    i.c.setLocation(cx, yy + (rh - h) / 2, iw[k], h);
                } else if (i.kind == 1) {
                    int h = text.getHeight() + 1;
                    i.c.setLocation(cx, yy + (rh - h) / 2, iw[k], h);
                } else if (i.kind == 2) {
                    int h = text.getHeight() + 4;
                    i.c.setLocation(cx, yy + (rh - h) / 2, iw[k], h);
                } else {
                    i.c.setLocation(cx, yy + (rh - rowHeight) / 2 + 1, iw[k], rowHeight - 3);
                }
                cx += iw[k] + 5;
            }
            return rh;
        }

        @Override
        public void gameTick() {
            for (Runnable t : ticks) { try { t.run(); } catch (RuntimeException e) { /* not ready */ } }
            for (FlexComponent c : children) c.gameTick();
            fitHeight();
        }

        @Override
        protected void renderComponent(Queue q, float f) { for (FlexComponent c : children) c.render(q, f); }

        @Override
        public FlexComponent getComponentAt(int px, int py) {
            if (!contains(px, py)) return null;
            for (FlexComponent c : children) { FlexComponent hit = c.getComponentAt(px, py); if (hit != null) return hit; }
            return this;
        }

        @Override
        protected void setColor(float r, float g, float b) {
            super.setColor(r, g, b);
            if (children != null) for (FlexComponent c : children) c.setColor(r, g, b);
        }

        void cancelEditing() {
            for (WurmInputField f : fieldBoxes) if (f.hasKbFocus) hud.stopTyping();
        }
    }

    /** text in a colour (null colour = the normal text colour), wrapped onto as many lines as its width needs */
    private static final class ColourText extends FlexComponent {
        private static final int[][] OUTLINE = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        private final Supplier<String> textOf;
        private final Supplier<float[]> colour;

        ColourText(String s, Supplier<float[]> colour) { this(() -> s, colour); }

        ColourText(Supplier<String> s, Supplier<float[]> colour) {
            super("LivemapOptText");
            this.textOf = s;
            this.colour = colour;
            setSize(text.getWidth(String.valueOf(s.get())) + 8, text.getHeight() + 1);
        }

        private String current() {
            try { String s = textOf.get(); return s == null ? "" : s; } catch (RuntimeException e) { return ""; }
        }

        int lineCount(int w) { return Math.max(1, wrap(current(), w).size()); }

        /** breaks at spaces; a word wider than the line is cut */
        private List<String> wrap(String s, int w) {
            List<String> out = new ArrayList<>();
            if (s.isEmpty()) return out;
            if (w < 30) { out.add(s); return out; }
            String line = "";
            for (String word : s.split(" ", -1)) {
                String tryLine = line.isEmpty() ? word : line + " " + word;
                if (text.getWidth(tryLine) <= w) { line = tryLine; continue; }
                if (!line.isEmpty()) out.add(line);
                while (word.length() > 1 && text.getWidth(word) > w) {
                    int n = word.length();
                    while (n > 1 && text.getWidth(word.substring(0, n)) > w) n--;
                    out.add(word.substring(0, n));
                    word = word.substring(n);
                }
                line = word;
            }
            out.add(line);
            return out;
        }

        @Override
        protected void renderComponent(Queue q, float f) {
            float[] c;
            try { c = colour == null ? null : colour.get(); } catch (RuntimeException e) { c = null; }
            List<String> lines = wrap(current(), width);
            // dark colours (black, brown, dark blue ...) get a thin light outline, so they stay readable on a
            // see-through window; the letters themselves keep the true colour
            boolean dark = c != null && 0.299f * c[0] + 0.587f * c[1] + 0.114f * c[2] < 0.4f;
            for (int k = 0; k < lines.size(); k++) {
                int ty = y + text.getHeight() * (k + 1);
                if (dark) {
                    for (int[] o : OUTLINE) {
                        text.moveTo(x + o[0], ty + o[1]);
                        text.paint(q, lines.get(k), 0.85f, 0.85f, 0.85f, 0.9f);
                    }
                }
                text.moveTo(x, ty);
                if (c == null) text.paint(q, lines.get(k), 1f, 1f, 1f, 1f);
                else text.paint(q, lines.get(k), c[0], c[1], c[2], 1f);
            }
        }
    }

    /** the game's main-menu button look, text centred */
    private static final class Button extends WButton {
        private String loadedSkin;
        private ResourceTexture skin;

        Button(String s, ButtonListener l) { super(s, l); }

        private ResourceTexture skin() {
            try {
                String n = Options.guiSkins.options[Options.guiSkins.value()].toLowerCase(Locale.ENGLISH).replace(" ", "");
                if (!n.equals(loadedSkin)) { skin = ResourceTextureLoader.getTexture("img.gui.button.mainmenu." + n); loadedSkin = n; }
                return skin;
            } catch (LinkageError | RuntimeException e) { return null; }
        }

        @Override
        protected void renderComponent(Queue q, float f) {
            ResourceTexture t = skin();
            boolean down = (isCloseHovered || isDown()) && isEnabled();
            float k = down ? 0.5f : 1f;
            if (t != null) {
                if (!hoverMode || hovered) drawTexture(q, t, r * k, g * k, b * k, 1f, x, y, width, height, 0, 0, 256, 256);
            } else {
                String keep = label;
                try { label = ""; super.renderComponent(q, f); } finally { label = keep; }
            }
            int tx = x + Math.max(0, (width - text.getWidth(label)) / 2);
            text.moveTo(tx, y + (height - text.getHeight()) / 2 + text.getHeight() + (down ? 1 : 0));
            float c = t == null ? 1f : 0f;
            text.paint(q, label, c, c, c, 1f);
        }
    }
}
