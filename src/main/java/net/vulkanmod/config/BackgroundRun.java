package net.vulkanmod.config;

/**
 * 2026-12-13: -Dvulkanmod.dev.background=true,
 * set only by the test harnesses, makes the game a background window: it opens without the focus (WindowMixin's hints) and never
 * grabs the mouse (MouseHandlerBackgroundM). The harness also turns off pauseOnLostFocus, so an unfocused run plays on.
 */
public final class BackgroundRun {
    public static final String PROPERTY = "vulkanmod.dev.background";
    private static final boolean ENABLED = Boolean.getBoolean(PROPERTY);

    private BackgroundRun() {
    }

    public static boolean enabled() {
        return ENABLED;
    }
}
