package net.vulkanmod.visuals.render;

import net.vulkanmod.visuals.vk.shader.ShaderFiles;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-19: with the square
 * shape the water mirrors the resource packs' own moon, at its phase, and their own sun is drawn (SkyArt).
 */
class SkyArtTest {
    private static int at(byte[] art, int column, int row, float u, float v, int channel) {
        int x = column * SkyArt.CELL + (int) (u * SkyArt.CELL), y = row * SkyArt.CELL + (int) (v * SkyArt.CELL);
        return art[(y * SkyArt.CELL * SkyArt.COLUMNS + x) * 4 + channel] & 255;
    }

    private static int abgr(int a, int b, int g, int r) {
        return a << 24 | b << 16 | g << 8 | r;
    }

    @Test
    void everyPhaseAndTheSunHaveTheirCell() {
        //Phase p is grey 100 + 10 p with one red texel at its top left; the sun a disc texel between two of glow
        int[] moon = new int[128 * 64], sun = {abgr(255, 40, 40, 40), abgr(255, 200, 239, 239), abgr(255, 30, 30, 30), 0};
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 128; x++) {
                int p = y / 32 * 4 + x / 32, c = 100 + 10 * p;
                moon[y * 128 + x] = x % 32 == 0 && y % 32 == 0 ? abgr(255, 0, 0, 255) : abgr(255, c, c, c);
            }
        }
        byte[] art = SkyArt.bake(moon, 128, 64, sun, 2, 2);
        for (int p = 0; p < 8; p++) {
            assertEquals(100 + 10 * p, at(art, p % 4, p / 4, 0.5f, 0.5f, 0), "phase " + p);
            assertEquals(255, at(art, p % 4, p / 4, 0.02f, 0.02f, 0), "phase " + p + "'s corner");
            assertEquals(0, at(art, p % 4, p / 4, 0.02f, 0.02f, 2), "phase " + p + "'s corner");
        }
        assertEquals(239, at(art, 0, 2, 0.75f, 0.25f, 0), "the sun's disc");
        assertEquals(200, at(art, 0, 2, 0.75f, 0.25f, 2), "in its colour");
        assertEquals(0, at(art, 0, 2, 0.25f, 0.25f, 0), "its glow is left out");
        //Alpha scales the colour (vanilla's additive blend); larger art is averaged; images too small give none
        int[] faint = new int[128 * 64];
        Arrays.fill(faint, abgr(128, 200, 200, 200));
        assertEquals(100, at(SkyArt.bake(faint, 128, 64, sun, 2, 2), 1, 1, 0.5f, 0.5f, 1), 1);
        int[] large = new int[1024 * 512];
        for (int i = 0; i < large.length; i++) large[i] = i % 2 == 0 ? abgr(255, 200, 200, 200) : abgr(255, 0, 0, 0);
        assertEquals(100, at(SkyArt.bake(large, 1024, 512, sun, 2, 2), 2, 0, 0.5f, 0.5f, 1), 1);
        assertNull(SkyArt.bake(moon, 3, 1, sun, 2, 2));
        assertNull(SkyArt.bake(null, 128, 64, sun, 2, 2));
    }

    /** LevelRenderer.renderSky's quads through its own pose: each corner of the moon's and the sun's lies at its texture corner. */
    @Test
    void theArtLiesAsVanillaLaysIt() {
        for (float turn : new float[]{30, 75, 110, 250, 300}) {
            Matrix4f pose = new Matrix4f().rotateY((float) Math.toRadians(-90)).rotateX((float) Math.toRadians(turn));
            float[] sun = unit(pose.transformPosition(new Vector3f(0, 100, 0))), moon = {-sun[0], -sun[1], -sun[2]};
            //x, z, u, v of renderSky's vertices (a little inside the corner)
            for (float[] c : new float[][]{{-1, -1, 0, 0}, {1, -1, 1, 0}, {1, 1, 1, 1}, {-1, 1, 0, 1}}) {
                float[] at = SkyArt.place(WaterMath.discPlane(unit(pose.transformPosition(new Vector3f(c[0] * 29, 100, c[1] * 29))), sun), true);
                assertEquals(c[2], at[0], 0.02f, "sun u at " + turn);
                assertEquals(c[3], at[1], 0.02f, "sun v at " + turn);
            }
            for (float[] c : new float[][]{{-1, 1, 1, 1}, {1, 1, 0, 1}, {1, -1, 0, 0}, {-1, -1, 1, 0}}) {
                float[] at = SkyArt.place(WaterMath.discPlane(unit(pose.transformPosition(new Vector3f(c[0] * 19.4f, -100, c[1] * 19.4f))), moon), false);
                assertEquals(c[2], at[0], 0.02f, "moon u at " + turn);
                assertEquals(c[3], at[1], 0.02f, "moon v at " + turn);
            }
            assertNull(SkyArt.place(WaterMath.discPlane(unit(pose.transformPosition(new Vector3f(31, 100, 0))), sun), true), "outside the quad");
        }
    }

    private static float[] unit(Vector3f v) {
        v.normalize();
        return new float[]{v.x, v.y, v.z};
    }

    @Test
    void theShadersDrawTheArtOnlyWithTheSquareShape() {
        CelestialUniforms.Values square = CelestialUniforms.off();
        assertTrue(WaterMath.celestialArt(square.withArt(true).celestial()));
        assertFalse(WaterMath.celestialArt(square.withArt(false).celestial()) || WaterMath.celestialRound(square.withArt(true).celestial())
                || WaterMath.celestialOwnSky(square.withArt(true).celestial()));
        for (float shape : new float[]{WaterMath.CELESTIAL_ROUND, WaterMath.CELESTIAL_OWN_SKY}) {
            CelestialUniforms.Values other = new CelestialUniforms.Values(new float[]{shape, 3, 1, 1}, new float[4], new float[24]);
            assertSame(other, other.withArt(true));
            assertFalse(WaterMath.celestialArt(other.celestial()));
        }
        assertEquals(0.5f, WaterMath.moonLit(new float[]{WaterMath.CELESTIAL_ART, 2, 0, 0}), 1e-6f, "its glint follows the phase");
        String water = ShaderFiles.read("post/water.glsl").replace(String.valueOf((char) 13), "");
        assertTrue(water.contains("return skyArtAt(dir, centre, SUN_ART_HALF, vec2(0.0, 2.0));"));
        assertTrue(water.contains("return skyArtAt(dir, centre, -MOON_ART_HALF, vec2(mod(phase, 4.0), floor(phase/4.0)));"));
        assertTrue(water.contains("return sunRadiance(a)*sunSeen(dir, a.sun.xyz, celestial);"));
        assertTrue(water.contains("moonSeen(r, moon, celestial), moonLit(celestial), ripple)"));
    }
}
