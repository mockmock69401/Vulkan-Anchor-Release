package net.vulkanmod.visuals.render;

/**
 * 2026-12-20: foliagelight.glsl's mirror, constants under the same names without
 * FOLIAGE_ (FoliageLightTest compares them), and the composite's foliageParams (SLOT: x the strength). The look is described in the shader.
 */
public final class FoliageLightMath {
    /** The composite's slot: foliageParams. */
    public static final int SLOT = 107;
    /** The setting's range, percent. */
    public static final int STRENGTH_MAX = 200;

    public static final float LEAST = 1.25f, TEXEL = 0.11f, TEXEL_MAX = 1.9f, SHARE = 0.556f, SKY_LOW = 1f, SKY_HIGH = 6f, GAP_DARK = 0.11f,
            GAP_FILL = 0.95f, GAP_LOW = 0.36f, GAP_HIGH = 0.7f, GAP_NEAR = 4f, GAP_FAR = 10f, TEXEL_PIXELS_MAX = 80f;
    public static final int TAPS = 14, FIRST_TAPS = 5;

    private FoliageLightMath() {
    }

    /** foliageParams.x for a setting (percent). */
    public static float strength(int setting) {
        return Math.max(0, Math.min(STRENGTH_MAX, setting)) / 100f;
    }

    static float lift(float own, float now, float open, float direct, float weight) {
        float shadow = 1 - clamp(direct, 0, 1);
        float texel = own < 0 ? 1 : clamp((float) Math.sqrt(TEXEL / Math.max(own, 0.005f)), 1, TEXEL_MAX);
        float least = Math.max(1, LEAST * open / Math.max(now, 1e-4f));
        return (1 + (texel - 1) * weight * shadow) * (1 + (least - 1) * weight);
    }

    static float[] gapTap(int i, float turn) {
        float ring = i % 3 == 0 ? 1.1f : i % 3 == 1 ? 2.2f : 3.4f;
        double a = (i * 0.381966 + turn) * 6.2831853;
        return new float[]{(float) Math.cos(a) * ring, (float) Math.sin(a) * ring};
    }

    static float gap(float share) {
        float t = clamp((share - GAP_LOW) / (GAP_HIGH - GAP_LOW), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
