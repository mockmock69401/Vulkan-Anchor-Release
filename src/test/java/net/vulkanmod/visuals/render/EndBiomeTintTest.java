package net.vulkanmod.visuals.render;

import net.minecraft.world.phys.Vec3;
import net.vulkanmod.visuals.vk.shader.ShaderFiles;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-13:
 * the End sky takes the colour of the End biome around the camera (EndBiomeTint, endsky.glsl endBiomeHue), each palette's style its own
 * way, and vanilla's End biomes keep the sky as it was.
 */
class EndBiomeTintTest {
    private static final String END = ShaderFiles.read("post/endsky.glsl").replace(String.valueOf((char) 13), "");
    private static final String COPY = ShaderFiles.read("post/scene_copy.comp").replace(String.valueOf((char) 13), "");
    private static final int AMBER = 0xFFB847, MUSHROOM = 0x297AAD, SHADOW = 0x000000, GRAVEYARD = 0xF42E4F;
    private static final float[] UP = {0, 0.05f, 0.9987f}, HIGH = {0, 0.95f, 0.312f};

    private static float lum(float[] c) {
        return 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2];
    }

    private static float[] biome(int fog) {
        return new float[]{((fog >> 16) & 0xFF) / 255f, ((fog >> 8) & 0xFF) / 255f, (fog & 0xFF) / 255f, 1};
    }

    @Test
    void vanillasEndBiomesGiveNoTint() {
        float[] t = EndBiomeTint.sample((x, y, z) -> EndBiomeTint.VANILLA_END_FOG, new Vec3(100.3, 70, -20.7));
        assertArrayEquals(new float[]{0, 0, 0, 0}, t);
        //and no tint leaves both skies as they were
        assertArrayEquals(EndSkyMath.endSpaceSky(UP), EndSkyMath.endSpaceSky(UP, t), 1e-7f);
        assertArrayEquals(EndSkyMath.endAnimeSky(HIGH), EndSkyMath.endAnimeSky(HIGH, t), 1e-7f);
    }

    @Test
    void aBetterEndBiomeTintsByItsShareAround() {
        float[] inside = EndBiomeTint.sample((x, y, z) -> AMBER, new Vec3(8, 70, 8));
        assertEquals(1, inside[3], 1e-6);
        assertEquals(1, inside[0], 1e-6);
        assertEquals(0xB8 / 255f, inside[1], 1e-6);
        //at the edge between Amber Land (x >= 0) and a vanilla biome: about half, the colour still Amber Land's own
        float[] edge = EndBiomeTint.sample((x, y, z) -> x >= 0 ? AMBER : EndBiomeTint.VANILLA_END_FOG, new Vec3(0, 70, 8));
        assertTrue(edge[3] > 0.3 && edge[3] < 0.7, "share " + edge[3]);
        assertEquals(1, edge[0], 1e-6);
        float[] far = EndBiomeTint.sample((x, y, z) -> x >= 0 ? AMBER : EndBiomeTint.VANILLA_END_FOG, new Vec3(-40, 70, 8));
        assertEquals(0, far[3]);
    }

    @Test
    void theTintFollowsOverTime() {
        float[] amber = biome(AMBER), none = {0, 0, 0, 0};
        float[] t = EndBiomeTint.follow(none, amber, 0.1f);
        assertEquals(amber[0], t[0], 1e-6, "from no tint the colour starts at the biome's");
        assertTrue(t[3] > 0 && t[3] < 0.3);
        for (int i = 0; i < 40; i++) t = EndBiomeTint.follow(t, amber, 0.1f);
        assertEquals(1, t[3], 0.01);
        float[] out = EndBiomeTint.follow(t, none, 0.5f);
        assertEquals(amber[0], out[0], 1e-6, "fading out keeps the colour");
        assertTrue(out[3] < t[3]);
        assertArrayEquals(amber, EndBiomeTint.follow(null, amber, Float.NaN), 0);
    }

    @Test
    void spaceGlowsInTheBiomesColourLowDown() {
        float[] plain = EndSkyMath.endSpaceSky(UP);
        float[] amber = EndSkyMath.endSpaceSky(UP, biome(AMBER));
        assertTrue(amber[0] > amber[2], "amber: red over blue");
        assertTrue(lum(amber) > lum(plain), "a glow");
        float[] mushroom = EndSkyMath.endSpaceSky(UP, biome(MUSHROOM));
        assertTrue(mushroom[2] > mushroom[0], "Foggy Mushroomland stays blue");
        float[] zenith = EndSkyMath.endSpaceSky(new float[]{0, 1, 0}, biome(AMBER));
        float[] plainZenith = EndSkyMath.endSpaceSky(new float[]{0, 1, 0});
        assertTrue(zenith[2] > zenith[0], "the zenith keeps its navy");
        assertEquals(lum(plainZenith), lum(zenith), 0.03 * lum(plainZenith), "and its light");
        assertTrue(lum(EndSkyMath.endSpaceSky(UP, biome(SHADOW))) < lum(plain), "Shadow Forest's black fog darkens the haze");
    }

    @Test
    void animesGradientTakesTheBiomesPastel() {
        float[] plain = EndSkyMath.endAnimeSky(UP);
        float[] graveyard = EndSkyMath.endAnimeSky(UP, biome(GRAVEYARD));
        assertTrue(graveyard[0] > plain[0] && graveyard[1] < plain[1], "Dragon Graveyards: a redder horizon " + java.util.Arrays.toString(graveyard) + " " + java.util.Arrays.toString(plain));
        assertEquals(lum(plain), lum(graveyard), 0.02 * lum(plain) + 1e-6, "the gradient's light kept");
        float[] mushroom = EndSkyMath.endAnimeSky(UP, biome(MUSHROOM));
        assertTrue(mushroom[2] > mushroom[0], "a blue horizon " + java.util.Arrays.toString(mushroom));
        //the upper sky takes less of the hue than the horizon (its indigo stays: the night above)
        assertTrue(EndSkyMath.END_BIOME_ANIME_ZENITH < EndSkyMath.END_BIOME_ANIME_LAVENDER
                && EndSkyMath.END_BIOME_ANIME_LAVENDER < EndSkyMath.END_BIOME_ANIME_HORIZON);
        float[] high = EndSkyMath.endAnimeSky(HIGH, biome(GRAVEYARD));
        assertTrue(high[2] > high[0], "still indigo overhead");
    }

    @Test
    void horrorsSkyStaysBlackAndTheCompositeIsWired() {
        String sky = END.substring(END.indexOf("vec3 endSky(vec3 dir"));
        sky = sky.substring(0, sky.indexOf("\n}\n"));
        assertTrue(sky.trim().endsWith("return vec3(0.0);"), "Horror's sky: black whatever the biome");
        assertTrue(END.contains("tint = horror ? endBiomeHue(tint, biome, END_BIOME_HORROR_GROUND, END_BIOME_HORROR_SATURATION)"));
        assertTrue(EndSkyMath.END_BIOME_HORROR_GROUND < EndSkyMath.END_BIOME_SPACE_GROUND);
        assertTrue(COPY.contains("layout(location = 88) uniform vec4 endBiomeParams;"));
        assertEquals(88, EndBiomeTint.COPY_END_BIOME);
        assertTrue(END.indexOf("float endBiomeLight(") < END.indexOf("vec3 endBiomeHue("), "declared before use");
    }
}
