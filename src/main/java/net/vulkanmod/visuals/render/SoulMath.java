package net.vulkanmod.visuals.render;

/**
 * 2026-12-15: the Java mirror of soul.glsl (soul fire's light in the soul light colour). Every const and function there is here under the
 * same name (SoulLightTest compares them). Positions are camera-relative blocks {x, y, z}.
 */
public final class SoulMath {
    public static final float SOUL_SHARE_SPAN = 2.0f;
    public static final float SOUL_EDGE = 2.0f;
    public static final float SOUL_LEVEL_LIFT = 4.0f;

    private SoulMath() {
    }

    /** soul.glsl soulDistance. */
    public static float soulDistance(float[] pos, float[] lo) {
        float d = 0;
        for (int i = 0; i < 3; i++) d += Math.max(Math.max(lo[i] - pos[i], pos[i] - (lo[i] + 1)), 0);
        return d;
    }

    /** soul.glsl soulShare. */
    public static float soulShare(float[] pos, float block, float[] lo, float level) {
        float expected = level - soulDistance(pos, lo);
        if (!(expected > 0) || !(block > 0)) return 0;
        return clamp((expected + SOUL_SHARE_SPAN - block) / SOUL_SHARE_SPAN) * clamp(expected / SOUL_EDGE);
    }

    /** soul.glsl soulHeldShare. */
    public static float soulHeldShare(float held, float block) {
        if (!(held > 0)) return 0;
        return clamp((held + SOUL_SHARE_SPAN - block) / SOUL_SHARE_SPAN) * clamp(held / SOUL_EDGE);
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }
}
