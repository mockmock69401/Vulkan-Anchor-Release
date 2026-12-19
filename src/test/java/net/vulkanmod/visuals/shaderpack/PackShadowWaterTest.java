package net.vulkanmod.visuals.shaderpack;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-19: water, stained glass and ice are drawn into the
 * pack's shadow map, and shadowtex1 is the map without them. Complementary gives its light shafts under water a density only
 * where shadowtex0 is in shadow and shadowtex1 is lit; one map for both left them none.
 */
class PackShadowWaterTest {
    @Test
    void shadowtex1IsTheMapWithoutTheTranslucentTerrain() {
        for (boolean water : new boolean[]{false, true}) {
            assertTrue(PackPost.opaqueShadow("shadowtex1", water) && PackPost.opaqueShadow("shadowtex1HW", water));
            assertFalse(PackPost.opaqueShadow("shadowtex0", water) || PackPost.opaqueShadow("shadowtex0HW", water) || PackPost.opaqueShadow("watershadow", water));
            //OptiFine: shadow is shadowtex1 where the pack has a watershadow, else shadowtex0
            assertEquals(water, PackPost.opaqueShadow("shadow", water));
        }
    }

    @Test
    void translucentTerrainCastsUnlessThePackSaysNot() throws Exception {
        assertTrue(PackShadow.translucentCasts(PackProperties.parse("", Map.of())));
        assertTrue(PackShadow.translucentCasts(PackProperties.parse("shadowTranslucent=true\n", Map.of())));
        assertFalse(PackShadow.translucentCasts(PackProperties.parse("shadowTranslucent = false\n", Map.of())));
    }

    @Test
    void theOpaqueMapIsKeptBeforeTheTranslucentTerrainIsDrawn() throws Exception {
        String src = Files.readString(Path.of("src/main/java/net/vulkanmod/visuals/shaderpack/PackShadow.java"));
        int entities = src.indexOf("this.lastEntityDraws = PackEntityDraw.draw("), call = src.indexOf("this.lastTranslucentDraws = this.opaqueDepth == null ? 0 : drawTranslucent(");
        assertTrue(entities > 0 && call > entities, "after every opaque caster");
        int copy = src.indexOf("vkCmdCopyImage(cmd, this.depth.handle()"), draw = src.indexOf("PackTerrainDraw.drawTranslucent(cmd, this.layout,");
        assertTrue(copy > 0 && draw > copy);
    }
}
