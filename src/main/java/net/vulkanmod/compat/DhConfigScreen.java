package net.vulkanmod.compat;

import net.minecraft.client.gui.screens.Screen;
import net.vulkanmod.Initializer;

/**
 * 2026-12-14: Distant Horizons' own
 * settings screen, for the button under our settings screen's pages. DH adds its button to vanilla's options screen only (and only with
 * its showDhOptionsButtonInMinecraftUi), so a pack's own title and options screens can leave it out. DH's screen is made by
 * GetConfigScreen.getScreen(Screen parent), named GetConfigScreen_forge in DH's combined Fabric and Forge jar on Forge (where the plain
 * one names Fabric's Screen class), and GetConfigScreen in its single-loader jars; the same from DH 3.3 to 3.4.1.
 */
public final class DhConfigScreen {
    public static final String MOD_ID = "distanthorizons";
    private static final String[] FACTORIES = {
            "com.seibel.distanthorizons.common.wrappers.gui.GetConfigScreen_forge",
            "com.seibel.distanthorizons.common.wrappers.gui.GetConfigScreen"};
    private static boolean warned;

    private DhConfigScreen() {
    }

    /** Whether Distant Horizons is loaded (the button is shown only then). */
    public static boolean available() {
        return CompatDetector.isModLoaded(MOD_ID);
    }

    /** DH's settings screen returning to parent, or null when none of its factories makes one. */
    public static Screen create(Screen parent) {
        for (String name : FACTORIES) {
            try {
                Object screen = Class.forName(name, true, DhConfigScreen.class.getClassLoader()).getMethod("getScreen", Screen.class)
                        .invoke(null, parent);
                if (screen instanceof Screen s) return s;
            } catch (ReflectiveOperationException | LinkageError e) {
                //the next name (the other loader's class, or a DH without it)
            }
        }
        if (!warned) {
            warned = true;
            Initializer.LOGGER.warn("Distant Horizons is loaded but its settings screen could not be opened (no GetConfigScreen.getScreen)");
        }
        return null;
    }
}
