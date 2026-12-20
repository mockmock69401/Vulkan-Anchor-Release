package net.vulkanmod.visuals.render;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import net.vulkanmod.visuals.config.ColourPresets;
import net.vulkanmod.visuals.config.VisualsConfig;
import net.vulkanmod.visuals.dh.DhVertexFormat;
import net.vulkanmod.visuals.vk.shader.ShaderFiles;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** 2026-12-20: the sparkling snow (SnowSparkleMath, snowsparkle.glsl, FoliageMarker.SNOW_ALPHA). */
class SnowSparkleTest {
    private static final String GLSL = ShaderFiles.read("post/snowsparkle.glsl"), COPY = ShaderFiles.read("post/scene_copy.comp").replace("\r\n", "\n");
    private static final Vector3f UP = new Vector3f(0, 1, 0), SUN = new Vector3f(0.5f, 0.8f, 0.1f).normalize();
    /** A pixel's angle at 1440 rows and a 70 degree view. */
    private static final float PIXEL = (float) (2 * Math.tan(Math.toRadians(35)) / 1440);

    @Test
    void theShaderAgreesWithTheMirror() throws Exception {
        Matcher m = Pattern.compile("const float SPARKLE_(\\w+) = ([-0-9.]+);").matcher(GLSL);
        int found = 0;
        while (m.find()) {
            assertEquals(Float.parseFloat(m.group(2)), SnowSparkleMath.class.getField(m.group(1)).getFloat(null), 0, m.group(1));
            found++;
        }
        assertEquals(18, found);
        assertTrue(COPY.contains("grains*snowParams.w*SPARKLE_GAIN*directLight)"), "none in the shade");
        assertTrue(GLSL.contains("const vec3 SPARKLE_COOL = vec3(0.85, 1.0, 1.25);"));
        assertTrue(GLSL.contains("const vec3 SPARKLE_TONE_COLOUR = vec3(0.56, 0.96, 1.98);"));
        assertFalse(Pattern.compile("(?m)^\\s*(layout|uniform)\\b").matcher(GLSL).find(), "no uniforms or bindings");
        assertTrue(COPY.contains("layout(location = " + SnowSparkleMath.SLOT + ") uniform vec4 snowParams;"));
        assertTrue(COPY.indexOf("visuals/post/galaxy.glsl>") < COPY.indexOf("visuals/post/snowsparkle.glsl>"));
    }

    @Test
    void onlySnowIsMarked() {
        for (String snow : new String[]{"snow", "snow_block", "powder_snow", "snow_bricks", "snow_slab", "packed_snow"}) {
            assertEquals(FoliageMarker.SNOW, FoliageMarker.smoothKind(snow), snow);
        }
        for (String other : new String[]{"white_concrete", "white_wool", "calcite", "diorite", "powder_snow_cauldron", "snowy_grass_block", "snow_golem_head"}) {
            assertNotEquals(FoliageMarker.SNOW, FoliageMarker.smoothKind(other), other);
        }
        assertEquals(FoliageMarker.METAL, FoliageMarker.smoothKind("iron_block"));
        assertEquals(FoliageMarker.POLISHED, FoliageMarker.smoothKind("quartz_block"));
        assertEquals(LightingMath.SNOW_ALPHA_CODE, LightingMath.alphaCode(FoliageMarker.alpha(null, 1, false, FoliageMarker.SNOW)));
        assertEquals(FoliageMarker.SNOW_ALPHA, FoliageMarker.swayAlpha(FoliageMarker.SNOW_ALPHA, FoliageMarker.STILL, 1), 0, "the wind leaves it");
        assertTrue(ShaderFiles.read("post/lighting.glsl").contains("const int SNOW_ALPHA_CODE = " + LightingMath.SNOW_ALPHA_CODE + ";"));
        assertTrue(COPY.contains("alphaCode(colour.a) == SNOW_ALPHA_CODE"));
        //Not a mark another reader takes: no plant, light source, smooth block or portal
        for (int code : new int[]{254, 253, 251, 250, 249, 248, 247, 246, 245, 244, 243}) assertNotEquals(code, LightingMath.SNOW_ALPHA_CODE);
        assertTrue(LightingMath.SNOW_ALPHA_CODE > FoliageMarker.HANG_BASE + 4 * FoliageMarker.HANG_LEVELS - 1);
    }

    @Test
    void offWritesNothingAndTheCameraWraps() {
        assertArrayEquals(new float[4], SnowSparkleMath.params(0, 12, 70, 5), 0);
        assertArrayEquals(new float[]{6, 70, 251, 1}, SnowSparkleMath.params(100, 262, 70, -5), 0);
        assertEquals(2f, SnowSparkleMath.params(900, 0, 0, 0)[3], 0);
        assertTrue(COPY.contains("if (snowParams.w > 0.0 && passRan"));
        assertEquals(0, new VisualsConfig().snowSparkle);
        assertEquals(100, VisualsConfig.defaults().snowSparkle);
        assertEquals(0, ColourPresets.look("snow_sparkle", ColourPresets.DEFAULT));
        assertEquals(0, ColourPresets.look("snow_sparkle", ColourPresets.HORROR));
    }

    /** The grains over a size x size window of flat snow seen from height blocks above at distance dist, as the composite draws it. */
    private static float[][] window(float dist, float height, int size, float moved) {
        float[][] out = new float[size][size];
        float down = (float) Math.asin(height / dist);
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                float pitch = down + (j - size / 2f) * PIXEL, yaw = (i - size / 2f) * PIXEL;
                Vector3f dir = new Vector3f((float) (Math.sin(yaw) * Math.cos(pitch)), (float) -Math.sin(pitch), (float) (Math.cos(yaw) * Math.cos(pitch)));
                float t = height / -dir.y;
                out[j][i] = SnowSparkleMath.sparkle(new Vector3f(dir).mul(t).add(40.3f + moved, 70, 17.7f), UP, dir, SUN, t, PIXEL);
            }
        }
        return out;
    }

    /** {grains in 100 x 100 pixels, their mean width in pixels at half their peak} for the grains that show: SPARKLE_GAIN draws 0.02 as a third of white. */
    private static float[] grains(float[][] w) {
        int n = w.length, count = 0, pixels = 0;
        for (int j = 2; j < n - 2; j++) {
            for (int i = 2; i < n - 2; i++) {
                float v = w[j][i];
                if (v < 0.02f) continue;
                boolean peak = true;
                int wide = 0;
                for (int y = -2; y <= 2; y++) {
                    for (int x = -2; x <= 2; x++) {
                        float o = w[j + y][i + x];
                        if (Math.abs(x) <= 1 && Math.abs(y) <= 1 && (o > v || o == v && (y < 0 || y == 0 && x < 0))) peak = false;
                        if (o > v / 2) wide++;
                    }
                }
                if (peak) {
                    count++;
                    pixels += wide;
                }
            }
        }
        return new float[]{count * 1e4f / ((n - 4) * (n - 4)), (float) (2 * Math.sqrt(pixels / (double) Math.max(count, 1) / Math.PI))};
    }

    /**
     * On the screen 57 to 70 grains in 100 x 100 pixels, 2.3 pixels across. Counted here
     * before the TAA, which hides the faint ones and widens the rest.
     */
    @Test
    void theGrainsAreAsSmallAndAsManyNearAndFar() {
        for (float dist : new float[]{3, 5, 8, 13, 21, 30}) {
            float[] g = grains(window(dist, 1.6f, 300, 0));
            assertTrue(g[0] > 30 && g[0] < 200, dist + " blocks: " + g[0] + " in 100 x 100");
            assertTrue(g[1] > 0.9f && g[1] < 2.4f, dist + " blocks: " + g[1] + " pixels");
        }
        Vector3f dir = new Vector3f(0, -0.2f, 1).normalize();
        for (int i = 0; i < 2000; i++) {
            assertEquals(0, SnowSparkleMath.sparkle(new Vector3f(i * 0.07f, 70, 3), UP, dir, SUN, SnowSparkleMath.END, PIXEL), 0, "none past SPARKLE_END");
        }
    }

    /**
     * The grains keep to no rows: seen from straight above (one cell size over the window), their places' wave of the cells' length is about
     * as weak as chance makes it (the earlier placement's: 0.6), and the nearest grain is as far as at random (Clark and Evans 1954: 1; rows 2).
     */
    @Test
    void theGrainsLieAtRandom() {
        Vector3f dir = new Vector3f(0, -1, 0);
        for (int lv = -6; lv <= -3; lv++) {
            float cell = (float) Math.pow(2, lv), radius = 0.7f, pixel = cell / (float) Math.sqrt(SnowSparkleMath.AREA) / radius;
            int n = 420;
            java.util.List<float[]> found = new java.util.ArrayList<>();
            float[][] w = new float[n][n];
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) w[j][i] = SnowSparkleMath.level(13.1f + i * pixel, 7.7f + j * pixel, 0, lv, pixel, radius, SUN, dir);
            }
            for (int j = 1; j < n - 1; j++) {
                for (int i = 1; i < n - 1; i++) {
                    boolean peak = w[j][i] > 0.05f;
                    for (int k = 0; k < 9 && peak; k++) peak = k == 4 || w[j - 1 + k / 3][i - 1 + k % 3] < w[j][i];
                    if (peak) found.add(new float[]{13.1f + i * pixel, 7.7f + j * pixel});
                }
            }
            int m = found.size();
            assertTrue(m > 200, "" + m);
            for (int axis = 0; axis < 2; axis++) {
                double c = 0, s = 0;
                for (float[] p : found) {
                    c += Math.cos(2 * Math.PI * p[axis] / cell);
                    s += Math.sin(2 * Math.PI * p[axis] / cell);
                }
                assertTrue(Math.hypot(c, s) / m < 0.15, "level " + lv + " axis " + axis + ": rows " + Math.hypot(c, s) / m);
            }
            double near = 0;
            for (float[] p : found) {
                double best = 1e9;
                for (float[] q : found) if (q != p) best = Math.min(best, Math.hypot(p[0] - q[0], p[1] - q[1]));
                near += best;
            }
            double random = near / m * 2 * Math.sqrt(m) / (n * pixel);
            assertTrue(random > 0.9 && random < 1.2, "level " + lv + ": the nearest grain " + random);
        }
    }

    /** A plant in Snow! Real Magic's snow block takes no mark: its texture is not the snow's. */
    @Test
    void aPlantInTheSnowIsNoSnow() {
        assertFalse(FoliageMarker.outside(0.5f, 0.5f, 0.4f, 0.4f, 0.6f, 0.6f));
        assertTrue(FoliageMarker.outside(0.7f, 0.5f, 0.4f, 0.4f, 0.6f, 0.6f));
        assertTrue(FoliageMarker.outside(0.5f, 0.3f, 0.4f, 0.4f, 0.6f, 0.6f));
        FoliageMarker.setSmooth(FoliageMarker.SNOW);
        FoliageMarker.setSnowSprite(null);
        assertFalse(FoliageMarker.besideSnow(0.5f, 0.5f), "a block of snow alone is snow whatever its texture");
        FoliageMarker.setSmooth(FoliageMarker.ROUGH);
    }

    /** Still for a still eye, and other grains flash once it has moved half a block. */
    @Test
    void theGrainsFlashAsTheEyeMoves() {
        Vector3f dir = new Vector3f(0.2f, -0.5f, 1).normalize(), pos = new Vector3f();
        int lit = 0, changed = 0;
        for (int i = 0; i < 40000; i++) {
            pos.set(10 + (i % 200) * 0.004f, 70, 20 + (i / 200) * 0.004f);
            float a = SnowSparkleMath.sparkle(pos, UP, dir, SUN, 4, PIXEL);
            assertEquals(a, SnowSparkleMath.sparkle(pos, UP, dir, SUN, 4, PIXEL), 0);
            assertTrue(a >= 0 && a <= 1.5f);
            if (a < 0.1f) continue;
            lit++;
            float b = SnowSparkleMath.sparkle(pos, UP, new Vector3f(0.33f, -0.5f, 1).normalize(), SUN, 4, PIXEL);
            if (b < a / 2) changed++;
        }
        assertTrue(lit > 100, "" + lit);
        assertTrue(changed > lit / 5, changed + " of " + lit);
    }

    /** The sun's white is calmed under a high sun, keeps its order of brightness, turns cooler, and the shade and the night stay. */
    @Test
    void theToneCalmsSunlitSnowAlone() {
        float[] sunlit = {2.6f, 2.4f, 2.0f}, dimmer = {2.0f, 1.85f, 1.5f};
        float[] t = SnowSparkleMath.tone(sunlit, 1, 1), u = SnowSparkleMath.tone(dimmer, 1, 1), low = SnowSparkleMath.tone(sunlit, 1, 0);
        assertTrue(t[1] < 1 && t[2] > t[0], "below the screen's white, and cool");
        assertTrue(u[1] < t[1], "a darker texel stays darker");
        assertTrue(low[0] > low[2], "a low sun's gold stays");
        assertArrayEquals(sunlit, SnowSparkleMath.tone(sunlit, 0, 1), 0, "the shade, the night and strength 0");
    }

    /** Distant Horizons' snow has its material's bit, whatever shade DH lays on it; nothing else of its has. */
    @Test
    void anLodsSnowIsToldByItsMaterial() {
        assertEquals(EDhApiBlockMaterial.SNOW.index, DhVertexFormat.MATERIAL_SNOW);
        assertEquals(LightingMath.LOD_SNOW_BIT, DhVertexFormat.LIGHT_SNOW_BIT);
        assertEquals(0, LightingMath.LOD_SNOW_BIT & (LightingMath.LOD_WATER_BIT | 0x7FF), "above the light, the face and the water bit");
        for (EDhApiBlockMaterial m : EDhApiBlockMaterial.values()) {
            int a = DhVertexFormat.lightAttachment(0x4F, 1, m.index);
            assertEquals(m == EDhApiBlockMaterial.SNOW, (a & LightingMath.LOD_SNOW_BIT) != 0, m.name());
            assertEquals(0x4F, a & 0xFF, m.name());
        }
        String vert = ShaderFiles.read("dh/terrain.vert"), lighting = ShaderFiles.read("post/lighting.glsl");
        assertTrue(vert.contains("const uint DH_SNOW_MATERIAL = " + DhVertexFormat.MATERIAL_SNOW + "u;"));
        assertTrue(vert.contains("| (vFace.x == DH_SNOW_MATERIAL ? LOD_SNOW_BIT : 0u)"));
        for (String s : new String[]{vert, lighting}) assertTrue(s.contains("const uint LOD_SNOW_BIT = " + LightingMath.LOD_SNOW_BIT + "u;"));
        assertTrue(COPY.contains("if (fromLod ? lodSnow(texelFetch(lodLight, lodTexel(p, size), 0).r) : alphaCode(colour.a) == SNOW_ALPHA_CODE) {"));
    }
}
