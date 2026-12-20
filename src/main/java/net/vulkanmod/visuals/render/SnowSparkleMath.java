package net.vulkanmod.visuals.render;

import org.joml.Vector3f;

/**
 * 2026-12-20: snowsparkle.glsl's mirror, constants under the same
 * names without SPARKLE_ (SnowSparkleTest compares them), and the composite's snowParams (SLOT). The look is described in the shader.
 */
public final class SnowSparkleMath {
    /** The composite's slot: snowParams. */
    public static final int SLOT = 106;
    /** The setting's range, percent. */
    public static final int STRENGTH_MAX = 200;
    /** The camera's x and z wrap here (blocks; a multiple of every cell's size). */
    public static final int PERIOD = 256;

    public static final float WORLD_RADIUS = 0.0036f, RADIUS_MIN = 0.5f, RADIUS_MAX = 0.88f, AREA = 95f, CHANCE = 0.45f, REACH = 2.6f, TURN = 26f, DUTY = 0.5f,
            START = 35f, END = 80f, SEEN_MIN = 0.1f, LEVEL_MIN = -8f, GAIN = 15.4f, MOON = 0.25f, SUN = 0.15f, TONE = 0.68f,
            TONE_SHARE = 0.9f, TONE_LOW = 0.3f;
    static final float[] COOL = {0.85f, 1.0f, 1.25f}, TONE_COLOUR = {0.56f, 0.96f, 1.98f};

    private SnowSparkleMath() {
    }

    /** snowParams for a setting (percent) and the camera: all 0 when off. */
    public static float[] params(int setting, double x, double y, double z) {
        float s = Math.max(0, Math.min(STRENGTH_MAX, setting)) / 100f;
        if (!(s > 0)) return new float[4];
        return new float[]{(float) wrap(x), (float) y, (float) wrap(z), s};
    }

    static double wrap(double v) {
        return v - PERIOD * Math.floor(v / PERIOD);
    }

    static float[] tone(float[] lit, float share, float high) {
        float own = Math.max(0.2126f * lit[0] + 0.7152f * lit[1] + 0.0722f * lit[2], 0), level = own / (1 + own / TONE);
        float t = TONE_SHARE * clamp01(share) * (TONE_LOW + (1 - TONE_LOW) * clamp01(high));
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) out[i] = lit[i] + (TONE_COLOUR[i] * level - lit[i]) * t;
        return out;
    }

    static float level(float qx, float qy, int face, float level, float pixel, float radius, Vector3f h, Vector3f dir) {
        float cell = (float) Math.pow(2, level), ax = qx / cell, ay = qy / cell, s = 0;
        int bx = (int) Math.floor(ax - 0.5f), by = (int) Math.floor(ay - 0.5f), id = (int) level * 8 + face;
        for (int k = 0; k < 4; k++) {
            int cx = bx + (k & 1), cy = by + (k >> 1);
            if (GalaxyMath.galaxyHash(cx, cy, id) > CHANCE) continue;
            float ox = (ax - cx - GalaxyMath.galaxyHash(cx, cy, id + 8192)) * cell, oy = (ay - cy - GalaxyMath.galaxyHash(cx, cy, id + 16384)) * cell;
            Vector3f offset = face == 0 ? new Vector3f(ox, 0, oy) : face == 1 ? new Vector3f(0, oy, ox) : new Vector3f(ox, oy, 0);
            float along = offset.dot(dir);
            float far = offset.sub(dir.x * along, dir.y * along, dir.z * along).length() / (pixel * radius);
            if (far > REACH) continue;
            float x = GalaxyMath.galaxyHash(cx, cy, id + 1024), y = GalaxyMath.galaxyHash(cx, cy, id + 2048), z = GalaxyMath.galaxyHash(cx, cy, id + 4096);
            Vector3f axis = new Vector3f(x * 2 - 1 + 1e-3f, y * 2 - 1 + 1e-3f, z * 2 - 1 + 1e-3f).normalize();
            float turn = Math.abs(fract(h.dot(axis) * TURN + z * 7) - 0.5f) * 2, own = fract(x * 13), d = far / (0.85f + 0.35f * own);
            s = Math.max(s, smoothstep(1 - DUTY, 1, turn) * (0.3f + 0.7f * own * own) * (float) Math.exp(-d * d));
        }
        return s;
    }

    static float sparkle(Vector3f pos, Vector3f n, Vector3f dir, Vector3f l, float dist, float pixelAngle) {
        if (dist >= END) return 0;
        int face = Math.abs(n.y) > 0.5f ? 0 : Math.abs(n.x) > Math.abs(n.z) ? 1 : 2;
        float qx = face == 1 ? pos.z : pos.x, qy = face == 0 ? pos.z : pos.y;
        float pixel = Math.max(dist * pixelAngle, 1e-5f), seen = Math.max(Math.abs(n.dot(dir)), SEEN_MIN);
        float radius = Math.max(RADIUS_MIN, Math.min(RADIUS_MAX, WORLD_RADIUS / pixel * 0.8f));
        float level = Math.max((float) (Math.log(pixel * radius * Math.sqrt(AREA / seen)) / Math.log(2)), LEVEL_MIN);
        float k = (float) Math.floor(level), f = level - k;
        Vector3f h = new Vector3f(l).sub(dir).add(1e-5f, 1e-5f, 1e-5f).normalize();
        float s = level(qx, qy, face, k, pixel, radius, h, dir) * (1 - f) + level(qx, qy, face, k + 1, pixel, radius, h, dir) * f;
        float toward = clamp01(dir.dot(l) * 0.5f + 0.5f);
        return s * (0.6f + 0.9f * toward * toward) * (1 - smoothstep(START, END, dist));
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }

    private static float clamp01(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private static float smoothstep(float e0, float e1, float v) {
        float t = clamp01((v - e0) / (e1 - e0));
        return t * t * (3 - 2 * t);
    }
}
