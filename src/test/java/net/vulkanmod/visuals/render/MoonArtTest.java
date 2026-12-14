package net.vulkanmod.visuals.render;

import net.vulkanmod.visuals.vk.shader.ShaderFiles;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-12: the vanilla moon's mask follows the packs' moon art
 * (MoonArt). 2026-12-13: the mask is a disc reaching every texel the art lights at all,
 * Ashen's soft halo included.
 */
class MoonArtTest {
    /** A 128 x 64 moon_phases image whose eight 32-texel cells hold a square of half size half texels of grey (getPixelRGBA ints). */
    private static int[] phases(int half, int alpha, int grey) {
        int w = 128, h = 64;
        int[] px = new int[w * h];
        int texel = (alpha << 24) | (grey << 16) | (grey << 8) | grey;
        for (int cy = 0; cy < 2; cy++) {
            for (int cx = 0; cx < 4; cx++) {
                for (int y = 16 - half; y < 16 + half; y++) {
                    for (int x = 16 - half; x < 16 + half; x++) px[(cy * 32 + y) * w + cx * 32 + x] = texel;
                }
            }
        }
        return px;
    }

    @Test
    void vanillasArtFitsTheDefaultDisc() {
        //Vanilla's moon: a square 4 texels from the cell's centre, its corners at 4 sqrt 2
        float r = MoonArt.radius(phases(4, 255, 255), 128, 64);
        assertEquals(4 * (float) Math.sqrt(2) / 16f * MoonArt.QUAD_HALF + MoonArt.MARGIN, r, 1e-5f);
        assertTrue(WaterMath.VANILLA_MOON_RADIUS >= r, "the default covers vanilla's art: " + r);
    }

    @Test
    void aFaintHaloCountsAndTheMaskIsRound() {
        //Ashen's moon: a bright face of 5 texels and a halo of 1 to 20 of 255 out to about 10
        int[] ashen = phases(5, 255, 220);
        int[] halo = phases(10, 255, 3);
        for (int i = 0; i < ashen.length; i++) if (ashen[i] == 0) ashen[i] = halo[i];
        float r = MoonArt.radius(ashen, 128, 64);
        assertEquals(10 * (float) Math.sqrt(2) / 16f * MoonArt.QUAD_HALF + MoonArt.MARGIN, r, 1e-5f);
        //Round: a point on the diagonal at the halo's corner is covered, as one on the axis is
        float[] moon = {0, 0.8f, -0.6f};
        assertEquals(1, WaterMath.moonArtCover(moon, moon, r), 0);
        //A 64-texel pack: the same share of the cell
        int[] big = new int[256 * 128];
        for (int y = 0; y < 128; y++) for (int x = 0; x < 256; x++) {
            int cx = x % 64, cy = y % 64;
            if (cx >= 22 && cx < 42 && cy >= 22 && cy < 42) big[y * 256 + x] = 0xFFFFFFFF;
        }
        assertEquals(10 * (float) Math.sqrt(2) / 32f * MoonArt.QUAD_HALF + MoonArt.MARGIN, MoonArt.radius(big, 256, 128), 1e-5f);
    }

    @Test
    void blackTexelsAndOddImagesDoNotCount() {
        assertEquals(0, MoonArt.radius(phases(10, 255, 0), 128, 64), 0);
        assertEquals(0, MoonArt.radius(phases(10, 0, 255), 128, 64), 0);
        assertEquals(0, MoonArt.radius(new int[128 * 64], 128, 64), 0);
        assertEquals(0, MoonArt.radius(null, 128, 64), 0);
        assertEquals(0, MoonArt.radius(new int[2], 2, 1), 0);
        //Art filling the whole cell stops at the quad's corners
        assertEquals(MoonArt.MAX, MoonArt.radius(phases(16, 255, 255), 128, 64), 1e-5f);
    }

    @Test
    void theShaderAndTheMirrorReadTheMask() {
        assertEquals(WaterMath.VANILLA_MOON_RADIUS, WaterMath.vanillaMoonMask(0), 0);
        assertEquals(0.07f, WaterMath.vanillaMoonMask(0.07f), 0);
        String water = ShaderFiles.read("post/water.glsl");
        assertTrue(water.contains("const float VANILLA_MOON_RADIUS = " + WaterMath.VANILLA_MOON_RADIUS + ";"));
        assertTrue(water.contains("return measured > 0.0 ? measured : VANILLA_MOON_RADIUS;"));
        assertTrue(water.contains("return 1.0 - moonArtCover(dir, -a.sun.xyz, mask);"));
        assertTrue(water.contains("moonArtCover(dir, -a.sun.xyz, vanillaMoonMask(tint.w))"));
        assertTrue(water.contains("return 1.0 - smoothstep(r - DISC_EDGE, r + DISC_EDGE, length(uv));"), "round");
        //The star tint's w carries it, its colour untouched
        CelestialUniforms.Values v = CelestialUniforms.off().withVanillaMoonMask(0.07f);
        assertEquals(0.07f, v.tints()[23], 0);
        assertFalse(v.tinted());
        assertEquals(0, CelestialUniforms.off().withVanillaMoonMask(Float.NaN).tints()[23], 0);
    }

    /** 2026-12-13: the face's frame on the sky, the shader's and the mirror's alike. */
    @Test
    void theFaceTurnsWithThePath() {
        String water = ShaderFiles.read("post/water.glsl");
        assertTrue(water.contains("return vec2(-uv.y, uv.x);"));
        assertTrue(water.contains("uv = moonFaceFrame(uv);"));
    }
}
