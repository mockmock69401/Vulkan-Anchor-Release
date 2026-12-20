package net.vulkanmod.visuals.render;

import org.joml.Vector3f;

/** The sun's direction and daylight weight from the level's time of day and rain, shared by every pass that lights or fogs by the sun. */
public final class SunMath {
    private SunMath() {
    }

    /**
     * Toward the sun; timeOfDay 0 is noon. 2026-12-20: on this frame's path (SunOrbit.current); on vanilla's, as LevelRenderer.renderSky
     * turns it: YP(-90°) then XP(timeOfDay * 360°) applied to (0, 1, 0).
     */
    public static Vector3f sunDirection(float timeOfDay) {
        return SunOrbit.current().direction(timeOfDay);
    }

    /** The height vanilla's sun has (the sine of its elevation), which the game's own darkening of the sky goes by on every path. */
    public static float vanillaHeight(float timeOfDay) {
        return (float) Math.cos(timeOfDay * 2 * Math.PI);
    }

    /** Full above 0.2 sun height, none below the horizon or in full rain. */
    public static float dayFactor(float sunHeight, float rainLevel) {
        float t = Math.max(0, Math.min(1, sunHeight / 0.2f));
        return t * t * (3 - 2 * t) * (1 - Math.max(0, Math.min(1, rainLevel)));
    }
}
