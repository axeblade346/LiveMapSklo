package livemapgui;

import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.client.renderer.gui.LivemapOptionsWindow;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Livemap options window: an optional add-on for the Livemap HUD for Sklotopolis.
 * Adds "Live map options" to the game's Options menu; console: livemapgui (open/close).
 * Needs the Livemap mod (with sharedClassLoader=true); without it this mod does nothing.
 */
public class LivemapGuiMod implements WurmClientMod, Initable, ConsoleListener {

    static final Logger logger = Logger.getLogger("LivemapGui");
    private LivemapOptionsWindow window;

    @Override
    public void init() {
        HookManager.getInstance().registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "init", "(II)V",
                () -> (proxy, method, args) -> {
                    Object result = method.invoke(proxy, args);
                    try {
                        Class.forName("org.gotti.wurmonline.clientmods.livehudmap.DeedData", false, LivemapGuiMod.class.getClassLoader());
                        window = LivemapOptionsWindow.attach((HeadsUpDisplay) proxy);
                    } catch (ClassNotFoundException | NoClassDefFoundError e) {
                        logger.warning("Livemap mod not found - the Live map options window is not added");
                    } catch (Throwable t) {
                        logger.log(Level.WARNING, "Could not add the Live map options window", t);
                    }
                    return result;
                });
        ModConsole.addConsoleListener(this);
        logger.info("Live map options window loaded");
    }

    @Override
    public boolean handleInput(String input, Boolean silent) {
        if (input == null || !input.trim().equalsIgnoreCase("livemapgui")) return false;
        if (window != null) window.toggle();
        else System.out.println("[LivemapGui] not ready (log in first, and the Livemap mod must be installed)");
        return true;
    }
}
