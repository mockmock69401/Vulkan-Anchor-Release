package net.vulkanmod.visuals.render;

import net.vulkanmod.visuals.config.ColourPresets;
import net.vulkanmod.visuals.config.VisualsConfig;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 2026-12-20: the clouds' light
 * went from the moon's to the sun's in one frame as the sun crossed the horizon. It now changes as evenly as the sky's own light.
 */
class CloudTwilightTest {
    private static final Matrix4f PROJ = new Matrix4f().perspective((float) Math.toRadians(70), 16f / 9f, 0.05f, 1000f);
    /** A tick of time of day. */
    private static final float TICK = 1 / 24000f;

    @AfterEach
    void vanillaPath() {
        SunOrbit.set(SunOrbit.VANILLA);
    }

    private static AtmosphereMath.CloudLight light(int palette, int style, float timeOfDay) {
        VisualsConfig c = new VisualsConfig();
        ColourPresets.apply(c, palette);
        c.cloudStyle = style;
        c.farClouds = true;
        PostProcessSettings s = PostProcessSettings.from(c);
        AtmosphereFrame f = new AtmosphereFrame(11, PROJ.invert(new Matrix4f()), PROJ.invert(new Matrix4f()), new Matrix4f(), new Matrix4f(PROJ), 66, 63,
                0.75f, 0.4f, 0.3f, false, false, timeOfDay, 0, 0, null, new float[]{121 / 255f, 167 / 255f, 1}, 256, null,
                new CloudFrame(192, 100, 200, new float[]{1, 1, 1}));
        return CloudUniforms.compute(s, f, AtmosphereUniforms.compute(s, f, 11, true, false), 11, true, true, 16).light();
    }

    @Test
    void theCloudsLightChangesEvenlyThroughSunriseAndSunset() {
        for (SunOrbit orbit : new SunOrbit[]{SunOrbit.VANILLA, SunOrbit.of(36, SunOrbit.TILT), SunOrbit.of(60, -SunOrbit.TILT)}) {
            SunOrbit.set(orbit);
            for (int palette = 0; palette < ColourPresets.LEVELS; palette++) {
                for (int style : new int[]{CloudMath.STYLE_VANILLA, CloudMath.STYLE_REALISTIC, CloudMath.STYLE_ANIME}) {
                    for (float middle : new float[]{0.25f, 0.75f}) {
                        float[][] lit = new float[751][];
                        for (int i = 0; i < lit.length; i++) lit[i] = light(palette, style, middle + (i * 4 - 1500) * TICK).lit();
                        for (int k = 0; k < 3; k++) {
                            float low = Float.MAX_VALUE, high = 0, step = 0;
                            for (int i = 0; i < lit.length; i++) {
                                low = Math.min(low, lit[i][k]);
                                high = Math.max(high, lit[i][k]);
                                if (i > 0) step = Math.max(step, Math.abs(lit[i][k] - lit[i - 1][k]));
                            }
                            //The whole change from night to day takes over 3000 ticks here: no 4 of them hold more than 4% of it
                            assertTrue(step <= 0.04f * (high - low), "palette " + palette + " style " + style + " at " + middle + ", channel " + k
                                    + ": a step of " + step + " of " + (high - low));
                        }
                    }
                }
            }
        }
    }

    /** The side the clouds are lit from turns from the sun to the moon only where their shading is flat (clouds.glsl CLOUD_SHADE_LEVEL) and the sun's light is gone. */
    @Test
    void theLitSideTurnsWhereNothingShowsIt() {
        Vector3f before = null;
        float height = 0;
        for (int i = 0; i <= 1000; i++) {
            float y = 0.5f - i * 0.001f;
            Vector3f sun = new Vector3f(-(float) Math.sqrt(1 - y * y), y, 0), l = CloudUniforms.lightDirection(sun);
            assertEquals(1, l.length(), 1e-4f);
            assertTrue(l.y >= 0, "lit from above at " + y);
            assertEquals(y > AtmosphereUniforms.SUN_FADE_LOW ? -1 : 1, Math.signum(l.x), "at " + y);
            if (before != null) assertEquals(height, l.y, 0.006f, "at " + y);
            if (before != null && Math.signum(before.x) != Math.signum(l.x)) assertEquals(0, Math.max(height, l.y), 0.001f);
            before = l;
            height = l.y;
        }
    }

    @Test
    void theDayAndTheNightKeepTheirLight() {
        Vector3f high = new Vector3f(-0.6f, 0.8f, 0), low = new Vector3f(0.6f, -0.8f, 0);
        assertArrayEquals(new float[]{-0.6f, 0.8f, 0}, array(CloudUniforms.lightDirection(high)), 1e-6f);
        assertArrayEquals(new float[]{-0.6f, 0.8f, 0}, array(CloudUniforms.lightDirection(low)), 1e-6f);
    }

    private static float[] array(Vector3f v) {
        return new float[]{v.x, v.y, v.z};
    }
}
