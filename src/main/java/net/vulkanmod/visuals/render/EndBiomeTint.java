package net.vulkanmod.visuals.render;

import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.phys.Vec3;
import net.vulkanmod.visuals.vk.LooseUniformWriter;

/**
 * 2026-12-13: the End's sky (endsky.glsl) takes the colour of the End biome around the camera. BetterEnd gives each of its biomes a fog
 * colour of its own (Amber Land 255,184,71; Foggy Mushroomland 41,122,173; Chorus Forest 87,26,87; Shadow Forest black; Dragon Graveyards
 * 244,46,79; ...), where vanilla's End biomes all share VANILLA_END_FOG; its own sky renderer draws nebulae over them. The composite's
 * slot COPY_END_BIOME carries the biomes' fog colour (display sRGB 0..1, xyz) and the share of the camera's surroundings in such a biome
 * (w; 0 among vanilla's End biomes, where the End sky is as before). Each palette's sky takes it its own way (endsky.glsl endBiomeHue).
 *
 * <p>The colour is sampled as vanilla's FogRenderer samples the fog colour (CubicSampler: a 6x6x6 Gaussian over the quart positions around
 * the camera), so it changes smoothly across a biome's edge, and followed over FOLLOW_SECONDS (a teleport fades in).
 */
public final class EndBiomeTint {
    /** The composite's slot (scene_copy.comp endBiomeParams). */
    public static final int COPY_END_BIOME = 88;
    /** Vanilla's End biomes' fog colour (and BCLib's default for an End biome): no tint. */
    public static final int VANILLA_END_FOG = 0xA080A0;
    /** How long a change takes to settle (seconds; exponential, about 95% after this). */
    public static final float FOLLOW_SECONDS = 2.0f;
    /** CubicSampler's kernel. */
    private static final double[] KERNEL = {0.0, 1.0, 4.0, 6.0, 4.0, 1.0, 0.0};

    private EndBiomeTint() {
    }

    /** The fog colour's lookup, by quart position (biomes are stored per 4 blocks). */
    public interface Fogs {
        int fogAt(int qx, int qy, int qz);
    }

    /** The biome fog lookup of a BiomeManager. */
    public static Fogs fogs(BiomeManager biomes) {
        return (x, y, z) -> {
            Biome b = biomes.getNoiseBiomeAtQuart(x, y, z).value();
            return b.getFogColor();
        };
    }

    /**
     * The tint around position (world blocks): {r, g, b, share}, the colour the average of the non-vanilla fog colours (display 0..1), the
     * share their weight in the kernel. No such biome: {0, 0, 0, 0}.
     */
    public static float[] sample(Fogs fogs, Vec3 position) {
        double px = (position.x - 2) * 0.25, py = (position.y - 2) * 0.25, pz = (position.z - 2) * 0.25;
        int ix = (int) Math.floor(px), iy = (int) Math.floor(py), iz = (int) Math.floor(pz);
        double dx = px - ix, dy = py - iy, dz = pz - iz;
        double all = 0, tinted = 0, r = 0, g = 0, b = 0;
        for (int l = 0; l < 6; l++) {
            double wx = KERNEL[l + 1] + dx * (KERNEL[l] - KERNEL[l + 1]);
            for (int n = 0; n < 6; n++) {
                double wy = KERNEL[n + 1] + dy * (KERNEL[n] - KERNEL[n + 1]);
                for (int o = 0; o < 6; o++) {
                    double wz = KERNEL[o + 1] + dz * (KERNEL[o] - KERNEL[o + 1]);
                    double w = wx * wy * wz;
                    if (w <= 0) continue;
                    all += w;
                    int fog = fogs.fogAt(ix - 2 + l, iy - 2 + n, iz - 2 + o) & 0xFFFFFF;
                    if (fog == VANILLA_END_FOG) continue;
                    tinted += w;
                    r += w * ((fog >> 16) & 0xFF) / 255.0;
                    g += w * ((fog >> 8) & 0xFF) / 255.0;
                    b += w * (fog & 0xFF) / 255.0;
                }
            }
        }
        if (tinted <= 0 || all <= 0) return new float[]{0, 0, 0, 0};
        return new float[]{(float) (r / tinted), (float) (g / tinted), (float) (b / tinted), (float) (tinted / all)};
    }

    /**
     * current followed toward target over dt seconds (FOLLOW_SECONDS); null current: target as it is. While the share fades out the colour
     * stays (no fade through black); from no share the colour starts at the target's.
     */
    public static float[] follow(float[] current, float[] target, float dt) {
        if (current == null || !Float.isFinite(dt)) return target.clone();
        float k = 1 - (float) Math.exp(-3 * Math.max(0, dt) / FOLLOW_SECONDS);
        float[] out = new float[4];
        boolean keepColour = target[3] <= 0;
        boolean takeColour = current[3] <= 1e-3f;
        for (int i = 0; i < 3; i++) {
            out[i] = keepColour ? current[i] : takeColour ? target[i] : current[i] + (target[i] - current[i]) * k;
        }
        out[3] = current[3] + (target[3] - current[3]) * k;
        if (out[3] < 1e-4f && target[3] <= 0) out[3] = 0;
        return out;
    }

    public static void write(LooseUniformWriter w, float[] tint) {
        if (!w.has(COPY_END_BIOME)) return;
        if (tint == null) w.putVec4(COPY_END_BIOME, 0, 0, 0, 0);
        else w.putVec4(COPY_END_BIOME, tint[0], tint[1], tint[2], tint[3]);
    }
}
