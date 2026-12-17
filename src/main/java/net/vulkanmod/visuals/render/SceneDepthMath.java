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
     * The scene depth: the depth after the translucent terrain (after) where the front fragment (front, distance blocks from the camera)
     * was drawn in front of it and wrote no terrain light (frontTerrain false) over a surface that did (afterTerrain), within
     * OVERLAY_REACH; else the main depth.
     */
    public static float sceneDepth(float front, float after, boolean frontTerrain, boolean afterTerrain, float distance) {
        if (front < after && after != 1.0f && !frontTerrain && afterTerrain && distance <= OVERLAY_REACH) return after;
        return front;
    }
}
