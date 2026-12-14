package net.vulkanmod.visuals.render;

import net.vulkanmod.visuals.config.PostOn;
import net.vulkanmod.visuals.config.VisualsConfig;
import net.vulkanmod.visuals.vk.shader.ShaderFiles;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-12: a dimension whose sky a mod draws
 * itself (Fabric API's DimensionRenderingRegistry) keeps that sky: no round moon or sun from the time of day, no aurora, the stars and
 * planets as drawn, only the far clouds over them.
 */
class OwnSkyTest {
    private static PostProcessSettings round() {
        VisualsConfig c = PostOn.defaults();
        c.celestialShape = CelestialUniforms.SHAPE_ROUND;
        c.aurora = CelestialUniforms.AURORA_NIGHT_AND_END;
        c.auroraStrength = 100;
        return PostProcessSettings.from(c);
    }

    @Test
    void theSlotSaysTheSkyIsTheMods() {
        float midnight = -1;
        CelestialUniforms.Values own = CelestialUniforms.compute(round(), CelestialUniforms.Sky.OWN, midnight, 0, 0, 1, 0, 0, 0, false);
        assertEquals(WaterMath.CELESTIAL_OWN_SKY, own.celestial()[0], 0);
        assertTrue(WaterMath.celestialOwnSky(own.celestial()));
        assertFalse(WaterMath.celestialRound(own.celestial()), "no round disc");
        assertFalse(own.auroraOn(), "no aurora");
        CelestialUniforms.Values sun = CelestialUniforms.compute(round(), CelestialUniforms.Sky.SUN, midnight, 0, 0, 1, 0, 0, 0, false);
        assertFalse(WaterMath.celestialOwnSky(sun.celestial()));
        assertTrue(WaterMath.celestialRound(sun.celestial()));
        assertFalse(WaterMath.celestialOwnSky(CelestialUniforms.off().celestial()));
    }

    @Test
    void theCompositeKeepsTheModsPixels() {
        String water = ShaderFiles.read("post/water.glsl");
        assertTrue(water.contains("const float CELESTIAL_OWN_SKY = -1.0;"));
        assertTrue(water.contains("return celestial.x < CELESTIAL_OWN_SKY*0.5;"));
        String comp = ShaderFiles.read("post/scene_copy.comp");
        int own = comp.indexOf("if (celestialOwnSky(celestial)) {");
        int stars = comp.indexOf("vec3 stars = vanillaStars(");
        assertTrue(own > 0 && own < stars, "before the overworld's sky is made");
        assertTrue(comp.contains("return vec4((scene*(1.0 - ownCloud.a) + ownCloud.rgb)*underwaterExposure(), 0.0);"));
    }
}
