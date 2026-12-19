package net.vulkanmod.visuals.render;

/**
 * 2026-12-16: the Java mirror of scene_depth.comp (the depth the post passes read, through a mod's overlay drawn over the terrain after
 * the translucent terrain). SceneDepthTest compares the constants and checks the rule.
 */
public final class SceneDepthMath {
    /** scene_depth.comp's OVERLAY_REACH: the farthest an overlay is from the camera, in blocks. */
    public static final float OVERLAY_REACH = 16.0f;

    private SceneDepthMath() {
    }

    /**
     * The scene depth: the depth after the translucent terrain (after; 1 the sky or an LOD) where the front fragment (front, distance
     * blocks from the camera) was drawn in front of it and wrote no terrain light (frontTerrain false), within OVERLAY_REACH; else the
     * main depth.
     */
    public static float sceneDepth(float front, float after, boolean frontTerrain, float distance) {
        return front < after && !frontTerrain && distance <= OVERLAY_REACH ? after : front;
    }

    /** overlay.comp's OVERLAY_DARK_SLACK. */
    public static final float OVERLAY_DARK_SLACK = 0.0005f;

    /** overlay.comp's overlayLaid: an overlay (vanilla's colour with it, shown, and before it, behind) laid over the composite of what it covers. */
    public static float[] overlayLaid(float[] scene, float[] shown, float[] behind) {
        float[] s = new float[3], b = new float[3], out = new float[3];
        for (int i = 0; i < 3; i++) {
            s[i] = AtmosphereUniforms.vanillaToScene(shown[i]);
            b[i] = AtmosphereUniforms.vanillaToScene(behind[i]);
        }
        float keep = Math.min((s[0] + s[1] + s[2] + OVERLAY_DARK_SLACK) / (b[0] + b[1] + b[2] + OVERLAY_DARK_SLACK), 1);
        for (int i = 0; i < 3; i++) out[i] = scene[i] * keep + Math.max(s[i] - b[i] * keep, 0);
        return out;
    }
}
