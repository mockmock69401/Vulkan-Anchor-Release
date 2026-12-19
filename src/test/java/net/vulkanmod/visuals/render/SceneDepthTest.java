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
        assertTrue(SCENE.contains("    if (front < after) {\n        if (!terrainLightIs(imageLoad(terrainLight, p).r, front)) {"));
    }

    @Test
    void anOverlayNearTheCameraIsLookedThrough() {
        //A placement preview's face in front of the water: the water's depth; in front of the sky or an LOD: theirs (2026-12-19)
        assertEquals(0.9f, SceneDepthMath.sceneDepth(0.8f, 0.9f, false, 3), 0f);
        assertEquals(1.0f, SceneDepthMath.sceneDepth(0.8f, 1.0f, false, 3), 0f);
        //A particle (it writes the terrain light) stays, and so does what lies past the reach (a cloud)
        assertEquals(0.8f, SceneDepthMath.sceneDepth(0.8f, 0.9f, true, 3), 0f);
        assertEquals(0.8f, SceneDepthMath.sceneDepth(0.8f, 1.0f, false, 40), 0f);
        //Nothing drawn after the translucent terrain: the main depth
        assertEquals(0.9f, SceneDepthMath.sceneDepth(0.9f, 0.9f, false, 3), 0f);
    }

    /** 2026-12-19: the preview's 27% black takes the same share of the composited scene as of vanilla's colour, wherever it lies. */
    @Test
    void theOverlayIsLaidOverWhatItCovers() {
        float[] behind = {0.2f, 0.4f, 0.6f}, scene = {0.5f, 0.1f, 2f}, shown = {0.2f * 0.73f, 0.4f * 0.73f, 0.6f * 0.73f};
        float[] laid = SceneDepthMath.overlayLaid(scene, shown, behind);
        float keep = AtmosphereUniforms.vanillaToScene(0.73f) / AtmosphereUniforms.vanillaToScene(1);
        for (int i = 0; i < 3; i++) assertEquals(scene[i] * keep, laid[i], 0.04f * scene[i], "channel " + i);
        //Nothing changed: the scene; a night sky one 8-bit step darker: hardly darker; a light overlay adds its light
        assertArrayEquals(scene, SceneDepthMath.overlayLaid(scene, behind, behind), 1e-4f);
        assertTrue(SceneDepthMath.overlayLaid(scene, new float[]{0, 0, 2 / 255f}, new float[]{0, 0, 3 / 255f})[1] > 0.4f * scene[1]);
        assertTrue(SceneDepthMath.overlayLaid(scene, new float[]{0.9f, 0.9f, 0.9f}, behind)[0] > scene[0]);
        String copy = ShaderFiles.read("post/scene_copy.comp").replace(String.valueOf((char) 13), "");
        String overlay = ShaderFiles.read("post/overlay.comp");
        assertEquals(SceneDepthMath.OVERLAY_DARK_SLACK, Float.parseFloat(constant(overlay, "float", "OVERLAY_DARK_SLACK")));
        assertTrue(copy.contains("bool overdrawn = !overlay && overdrawnAfterTranslucent(behind, colour.rgb);"), "water under it keeps its reflection");
        assertTrue(copy.contains("        colour = behindColour;\n"));
    }

    /** After the reflection (its refraction bent the preview's edges), by as many groups as scene_depth.comp asks for. */
    @Test
    void theOverlayIsLaidAfterTheReflection() throws Exception {
        String post = Files.readString(Path.of("src/main/java/net/vulkanmod/visuals/render/VkPostProcess.java"));
        int reflection = post.indexOf("        this.computeReflection(cmd, depths"), laid = post.indexOf("        this.layOverlay(cmd, mainColourView, depths.main());");
        assertTrue(reflection > 0 && laid > reflection && laid < post.indexOf("VkGpuTimer.mark(cmd, \"post.bloom\");"));
        assertTrue(SCENE.contains("overlayGroups[0] = uint(size.x + 7)/8u;") && ShaderFiles.read("post/overlay.comp").contains("layout(local_size_x = 8, local_size_y = 8) in;"));
        var meta = net.vulkanmod.visuals.vk.shader.ShaderCatalog.visuals().get("postOverlay");
        assertNotNull(meta);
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
