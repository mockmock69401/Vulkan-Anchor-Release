package net.vulkanmod.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.vulkanmod.visuals.config.VisualsConfig;
import net.vulkanmod.vulkan.Renderer;

import java.lang.ref.WeakReference;
import java.util.function.Predicate;

/**
 * 2026-12-21 (Prominence II's tutorial and overworld; Experimental > Mod
 * Compatibility): Spell Blade Next's RenderMixin injects before every LevelRenderer.renderEntity call in renderLevel, and each call walks
 * every entity of the level looking for a Magus, whose afterimages it draws. With N entities drawn that is N walks over all of them a
 * frame: 9 to 14 % of the render thread in Prominence II's tutorial tavern (JFR, verify-runs prom-base1), more with mobs around.
 *
 * <p>With the switch on, the handler asks skip() first (VulkanfixMixinPlugin puts the call at its start). The level is walked once a
 * frame here; when it holds no Magus the handler would draw nothing, so it returns at once for the rest of that frame. With a Magus
 * there, or the switch off, it runs as before.</p>
 */
public final class SpellbladeMagusScan {
    static final String MAGUS = "com.spellbladenext.entity.Magus";

    private static long frame = Long.MIN_VALUE;
    private static WeakReference<ClientLevel> level = new WeakReference<>(null);
    private static boolean none;
    private static Class<?> magus;
    private static boolean missing;

    private SpellbladeMagusScan() {
    }

    /** The switch (Experimental > Mod Compatibility). */
    public static boolean enabled() {
        VisualsConfig c = VisualsConfig.get();
        return c != null && c.compatSpellbladeMagusScan;
    }

    /** Called at the start of Spell Blade Next's handler: true when it would find no Magus this frame and can return at once. */
    public static boolean skip() {
        if (missing || !enabled()) return false;
        ClientLevel lvl = Minecraft.getInstance().level;
        if (lvl == null) return false;
        long f = Renderer.getFrameSerial();
        if (f != frame || level.get() != lvl) {
            Class<?> type = magusClass();
            if (type == null) return false;
            frame = f;
            level = new WeakReference<>(lvl);
            none = !any(lvl.entitiesForRendering(), type::isInstance);
        }
        return none;
    }

    /** Whether entities holds one that matches. */
    static boolean any(Iterable<?> entities, Predicate<Object> match) {
        for (Object e : entities) {
            if (match.test(e)) return true;
        }
        return false;
    }

    private static Class<?> magusClass() {
        if (magus == null && !missing) {
            try {
                magus = Class.forName(MAGUS, false, SpellbladeMagusScan.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                missing = true;
            }
        }
        return magus;
    }
}
