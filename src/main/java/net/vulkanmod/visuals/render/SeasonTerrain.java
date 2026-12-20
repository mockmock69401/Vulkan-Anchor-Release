package net.vulkanmod.visuals.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.vulkanmod.visuals.VisualsLog;

/**
 * 2026-12-20: the season around the camera for the sun's path, with a
 * season mod that gives some land one season all year: Serene Seasons' tropical biomes are always in summer, and land cold enough for
 * snow always in winter (the rule Sunlit's scripts go by); the rest has the calendar's season. Not the biome underfoot but the share of
 * each within REACH blocks decides, the nearer the more, so walking along a border does not swing the sun to and fro, and the surface's
 * biomes are read: neither a cave below nor the height the player flies at matters. OrbitSlide moves the sun there.
 */
final class SeasonTerrain {
    /** How far around the camera the land counts (blocks), and the distance between the places read. */
    static final int REACH = 112, STEP = 32;

    private static boolean failed;

    private SeasonTerrain() {
    }

    /** How much of a summer it is around the viewer: 1 at midsummer, -1 at midwinter; 1 without a season mod or where it has no seasons. */
    static float summer(ClientLevel level, Entity viewer) {
        double share = SeasonMods.yearShare(level);
        if (!Double.isFinite(share)) return 1;
        float calendar = calendar(share);
        if (viewer == null || failed || !SeasonMods.hasTerrain()) return calendar;
        try {
            return around(level, viewer.getBlockX(), viewer.getBlockZ(), calendar);
        } catch (RuntimeException e) {
            failed = true;
            VisualsLog.warn("The land's season could not be read, the sun's path goes by the calendar's: " + e);
            return calendar;
        }
    }

    /** The calendar's season at a share of the year (SeasonMods). */
    static float calendar(double yearShare) {
        return (float) Math.cos(2 * Math.PI * (yearShare - SeasonMods.MIDSUMMER));
    }

    private static float around(ClientLevel level, int x, int z, float calendar) {
        Mean mean = new Mean();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dx = -REACH + REACH % STEP; dx < REACH; dx += STEP) {
            for (int dz = -REACH + REACH % STEP; dz < REACH; dz += STEP) {
                float weight = weight(dx, dz);
                if (!(weight > 0) || !level.getChunkSource().hasChunk((x + dx) >> 4, (z + dz) >> 4)) continue;
                at.set(x + dx, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz), z + dz);
                Holder<Biome> biome = level.getBiome(at);
                float season = SeasonMods.terrain(biome, biome.value().coldEnoughToSnow(at));
                mean.add(Float.isNaN(season) ? calendar : season, weight);
            }
        }
        return mean.of(calendar);
    }

    /** A place's weight by its distance (blocks): full underfoot, none from REACH on. */
    static float weight(int dx, int dz) {
        return Math.max(0, 1 - (float) (dx * dx + dz * dz) / (REACH * REACH));
    }

    /** A weighted mean. */
    static final class Mean {
        private float sum, weights;

        void add(float value, float weight) {
            this.sum += value * weight;
            this.weights += weight;
        }

        float of(float none) {
            return this.weights > 0 ? this.sum / this.weights : none;
        }
    }
}
