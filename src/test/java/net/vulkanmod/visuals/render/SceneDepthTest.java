package net.vulkanmod.visuals.render;

import net.vulkanmod.visuals.vk.shader.ShaderFiles;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-16: Reacharound's placement preview, see-through debug quads drawn after the translucent terrain, stood in the main depth, so
 * the post passes lit and fogged its faces and stopped taking the water under it for water. The post passes read the scene depth
 * (scene_depth.comp), which looks through such an overlay.
 */
class SceneDepthTest {
    private static final String SCENE = ShaderFiles.read("post/scene_depth.comp").replace(String.valueOf((char) 13), "");
    private static final String VOLUME = ShaderFiles.read("post/lightvolume.glsl").replace(String.valueOf((char) 13), "");

    private static String constant(String src, String type, String name) {
        Matcher m = Pattern.compile("const " + type + " " + name + " = ([0-9.u]+);").matcher(src);
        assertTrue(m.find(), name);
        return m.group(1);
    }

    @Test
    void theShaderReadsTheTerrainLightAsTheLightVolumeDoes() {
        for (String[] c : new String[][]{{"uint", "TERRAIN_LIGHT_NONE"}, {"float", "TERRAIN_LIGHT_DEPTH_STEPS"}, {"uint", "TERRAIN_LIGHT_DEPTH_MAX"},
                {"uint", "TERRAIN_LIGHT_DEPTH_SLACK"}}) {
            assertEquals(constant(VOLUME, c[0], c[1]), constant(SCENE, c[0], c[1]), c[1]);
        }
        assertEquals(SceneDepthMath.OVERLAY_REACH, Float.parseFloat(constant(SCENE, "float", "OVERLAY_REACH")));
        assertTrue(SCENE.contains("if (!terrainLightIs(v, front) && terrainLightIs(v, after)) {"));
        assertTrue(SCENE.contains("if (front < after && after != FAR) {"));
    }

    @Test
    void anOverlayOverTheTerrainNearTheCameraIsLookedThrough() {
        //A placement preview's face in front of the water: the water's depth
        assertEquals(0.9f, SceneDepthMath.sceneDepth(0.8f, 0.9f, false, true, 3), 0f);
        //A particle (it writes the terrain light) stays, and so does what lies over the sky, or past the reach (a cloud)
        assertEquals(0.8f, SceneDepthMath.sceneDepth(0.8f, 0.9f, true, true, 3), 0f);
        assertEquals(0.8f, SceneDepthMath.sceneDepth(0.8f, 1.0f, false, false, 3), 0f);
        assertEquals(0.8f, SceneDepthMath.sceneDepth(0.8f, 0.9f, false, true, 40), 0f);
        //Nothing drawn after the translucent terrain: the main depth
        assertEquals(0.9f, SceneDepthMath.sceneDepth(0.9f, 0.9f, false, true, 3), 0f);
    }

    @Test
    void thePostPassesReadTheSceneDepth() throws Exception {
        String renderer = Files.readString(Path.of("src/main/java/net/vulkanmod/visuals/render/VisualsRenderer.java"));
        int scene = renderer.indexOf("long sceneDepth = copies && terrainFilled");
        assertTrue(scene > 0 && scene > renderer.indexOf("if (terrainFilled) this.terrainLight.toCompute(cmd);"));
        assertTrue(renderer.indexOf("VkPostProcess.Depths depths = PostInputs.depths(sceneDepth,") > scene);
        String programs = Files.readString(Path.of("src/main/java/net/vulkanmod/visuals/vk/shader/VisualsPrograms.java"));
        assertTrue(programs.contains("add(c, \"postSceneDepth\", defs(\"USE_ZERO_ONE_DEPTH\", \"\"), c.compute(\"post/scene_depth.comp\"));"));
    }
}
