package net.vulkanmod.visuals.render;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import net.vulkanmod.visuals.config.ColourPresets;
import net.vulkanmod.visuals.config.VisualsConfig;
import net.vulkanmod.visuals.config.VisualsOptionLayout;
import net.vulkanmod.visuals.dh.DhVertexFormat;
import net.vulkanmod.visuals.vk.shader.ShaderFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** 2026-12-20: the leaves' and plants' least light in the shade, and the gaps between leaves (FoliageLightMath, foliagelight.glsl). */
class FoliageLightTest {
    private static final String GLSL = ShaderFiles.read("post/foliagelight.glsl"), COPY = ShaderFiles.read("post/scene_copy.comp").replace("\r\n", "\n");

    @Test
    void theShaderAgreesWithTheMirror() throws Exception {
        Matcher m = Pattern.compile("const (?:float|int) FOLIAGE_(\\w+) = ([-0-9.]+);").matcher(GLSL);
        int found = 0;
        while (m.find()) {
            assertEquals(Double.parseDouble(m.group(2)), FoliageLightMath.class.getField(m.group(1)).getDouble(null), 1e-6, m.group(1));
            found++;
        }
        assertEquals(15, found);
        assertFalse(Pattern.compile("(?m)^\\s*(layout|uniform)\\b").matcher(GLSL).find(), "no uniforms or bindings");
        assertTrue(COPY.contains("layout(location = " + FoliageLightMath.SLOT + ") uniform vec4 foliageParams;"));
        assertTrue(COPY.contains("if (foliageParams.x > 0.0 && passRan"));
    }

    @Test
    void leavesLeaveTheVertexStageMarked() throws Exception {
        assertEquals(LightingMath.LEAVES_ALPHA_CODE, LightingMath.alphaCode(FoliageMarker.LEAVES_ALPHA));
        Path terrain = Path.of("src/main/resources/assets/vulkanmod/shaders/basic/terrain");
        String vsh = Files.readString(terrain.resolve("terrain.vsh")), fsh = Files.readString(terrain.resolve("terrain.fsh"));
        assertTrue(vsh.contains("const float LEAVES_ALPHA = 241.25 / 255.0;"));
        assertTrue(vsh.contains("vertexColor.a = mark == WIND_LEAF ? LEAVES_ALPHA : WIND_PLANT_ALPHA;"));
        assertTrue(fsh.contains("if ((leaves ? texel.a : color.a) < AlphaCutout) {"), "cut out by the texture alone, as without the mark");
        assertTrue(ShaderFiles.read("post/lighting.glsl").contains("const int LEAVES_ALPHA_CODE = " + LightingMath.LEAVES_ALPHA_CODE + ";"));
        for (int other : new int[]{254, 253, 251, 250, 249, 248, 247, 246, 245, 244, 243, LightingMath.SNOW_ALPHA_CODE}) {
            assertNotEquals(other, LightingMath.LEAVES_ALPHA_CODE);
        }
        assertTrue(LightingMath.LEAVES_ALPHA_CODE > FoliageMarker.HANG_BASE + 4 * FoliageMarker.HANG_LEVELS - 1);
    }

    @Test
    void anLodsLeavesAreToldByTheirMaterial() {
        assertEquals(EDhApiBlockMaterial.LEAVES.index, DhVertexFormat.MATERIAL_LEAVES);
        assertEquals(LightingMath.LOD_LEAVES_BIT, DhVertexFormat.LIGHT_LEAVES_BIT);
        assertTrue(LightingMath.LOD_LEAVES_BIT < 1 << 16);
        for (EDhApiBlockMaterial m : EDhApiBlockMaterial.values()) {
            int a = DhVertexFormat.lightAttachment(0x4F, 1, m.index);
            assertEquals(m == EDhApiBlockMaterial.LEAVES, (a & LightingMath.LOD_LEAVES_BIT) != 0, m.name());
            assertEquals(0x4F, a & 0xFF, m.name());
        }
        String vert = ShaderFiles.read("dh/terrain.vert");
        assertTrue(vert.contains("const uint DH_LEAVES_MATERIAL = " + DhVertexFormat.MATERIAL_LEAVES + "u;"));
        assertTrue(vert.contains("| (vFace.x == DH_LEAVES_MATERIAL ? LOD_LEAVES_BIT : 0u);"));
        for (String s : new String[]{vert, ShaderFiles.read("post/lighting.glsl")}) {
            assertTrue(s.contains("const uint LOD_LEAVES_BIT = " + LightingMath.LOD_LEAVES_BIT + "u;"));
        }
    }

    /** Never darker; nothing at weight 0; the deeper the shade the more, up to the least light; a sunlit leaf keeps its texels' depth. */
    @Test
    void theLeastLightLiftsTheShadeAlone() {
        float w = FoliageLightMath.SHARE, open = 0.6f;
        for (float own : new float[]{-1, 0.01f, 0.05f, 0.11f, 0.4f}) {
            for (float now : new float[]{0, 0.05f, 0.3f, 0.6f, 3}) {
                for (float direct : new float[]{0, 0.5f, 1, 1.5f}) {
                    float f = FoliageLightMath.lift(own, now, open, direct, w);
                    assertTrue(f >= 1 && Float.isFinite(f), own + " " + now + " " + direct + ": " + f);
                    assertEquals(1, FoliageLightMath.lift(own, now, open, direct, 0), 0);
                }
            }
        }
        assertEquals(1, FoliageLightMath.lift(0.03f, 2.5f, open, 1, w), 0, "sunlit: its dark texels stay");
        assertTrue(FoliageLightMath.lift(0.03f, 0.75f, open, 0, w) > 1.2f, "shaded: they are lifted");
        assertEquals(1, FoliageLightMath.lift(0.5f, 0.75f, open, 0, w), 0, "a pale leaf (cherry) in an open shade is as it was");
        assertTrue(FoliageLightMath.lift(0.11f, 0.1f, open, 0, w) > FoliageLightMath.lift(0.11f, 0.3f, open, 0, w));
        //never brighter than the least light by lifting deep shade at strength 2
        float deep = 0.2f, lifted = deep * FoliageLightMath.lift(0.11f, deep, open, 0, 1);
        assertEquals(FoliageLightMath.LEAST * open, lifted, 1e-5f);
    }

    /** A gap inside the leaves is filled; a crown's straight edge, with leaves on one side, is not. */
    @Test
    void aGapIsFilledAndAnEdgeIsNot() {
        for (float turn = 0; turn < 1; turn += 0.05f) {
            int gap = 0, edge = 0, first = 0;
            for (int i = 0; i < FoliageLightMath.TAPS; i++) {
                float[] t = FoliageLightMath.gapTap(i, turn);
                assertTrue(Math.hypot(t[0], t[1]) < 3.5);
                //a gap one leaf texel wide and endless, seen from its middle; an edge half a texel to the left
                if (Math.abs(t[0]) > 0.5f) gap++;
                if (Math.abs(t[0]) > 0.5f && i < FoliageLightMath.FIRST_TAPS) first++;
                if (t[0] < -0.5f) edge++;
            }
            assertTrue(first > 0, "the first taps find a gap's leaves");
            assertTrue(FoliageLightMath.gap(gap / (float) FoliageLightMath.TAPS) > 0.5f, "gap at " + turn + ": " + gap);
            assertTrue(FoliageLightMath.gap(edge / (float) FoliageLightMath.TAPS) < 0.45f, "edge at " + turn + ": " + edge);
        }
        assertEquals(0, FoliageLightMath.gap(0.3f), 0);
        assertEquals(1, FoliageLightMath.gap(0.8f), 0);
    }

    @Test
    void onlyEtherealHasItAndItsOlderFilesTakeIt(@TempDir Path dir) throws Exception {
        assertEquals(0, new VisualsConfig().foliageLight);
        assertEquals(100, VisualsConfig.defaults().foliageLight);
        assertEquals(0, ColourPresets.look("foliage_light", ColourPresets.DEFAULT));
        assertEquals(0, ColourPresets.look("foliage_light", ColourPresets.HORROR));
        assertEquals(0, FoliageLightMath.strength(-5), 0);
        assertEquals(2, FoliageLightMath.strength(900), 0);
        assertEquals(FoliageLightMath.STRENGTH_MAX, VisualsOptionLayout.item("foliage_light").max());
        //revision 33: the shade and the snow, without the foliage
        VisualsConfig c = VisualsConfig.defaults();
        c.foliageLight = 0;
        VisualsConfig read = read(dir, c);
        assertEquals(ColourPresets.ANIME, read.colourPreset);
        assertEquals(100, read.foliageLight);
        c.saturation = 130;
        read = read(dir, c);
        assertEquals(ColourPresets.CUSTOM, read.colourPreset);
        assertEquals(0, read.foliageLight, "changed by hand");
        assertEquals(210, read.shadeBrightness);
    }

    private static VisualsConfig read(Path dir, VisualsConfig c) throws Exception {
        Path f = dir.resolve("foliage.json");
        c.write(f);
        Files.writeString(f, Files.readString(f).replaceAll("\"revision\": \\d+", "\"revision\": 33").replaceAll("\\s*\"foliageLight\": \\d+,", ""));
        return VisualsConfig.read(f);
    }
}
