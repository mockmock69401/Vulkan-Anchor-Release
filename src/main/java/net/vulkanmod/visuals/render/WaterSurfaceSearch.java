package net.vulkanmod.visuals.render;

/**
 * The open water surface the camera looks up to from inside water. 2026-12-14: the surface was looked for only in the camera's own column (surfaceAbove), so
 * a roof straight above hid every surface. The camera's own column first; capped, the nearest column within RADIUS whose water at the
 * eye's level rises to an open top (no solid block over it). The composite draws that plane only where the view reaches it (a roof
 * pixel nearer than the plane stays the water's), and the light keeps the capped column's (UnderwaterUniforms.caveAccess).
 */
public final class WaterSurfaceSearch {
    /** How far (blocks, square ring) the capped camera looks for an open column. */
    public static final int RADIUS = 16;

    /** What the search reads of the world: blocks by their coordinates. */
    public interface Probe {
        boolean water(int x, int y, int z);

        /** A block that caps the water (vanilla's isSolidRender). */
        boolean solid(int x, int y, int z);

        /** The fluid height of a water block (0..1 of the block). */
        float height(int x, int y, int z);

        /** The lowest height of column (x, z) with nothing above it (vanilla's WORLD_SURFACE heightmap). */
        int skyFrom(int x, int z);
    }

    /** The surface above the eye (blocks, 0 none) and whether the eye's own column is capped. */
    public record Result(float surfaceUp, boolean capped) {
        public static final Result NONE = new Result(0, false);
    }

    private WaterSurfaceSearch() {
    }

    /**
     * The open top of column (x, z) rising from y (a water block), as a world height; NaN where capped or past scan blocks. Capped
     * counts a solid block anywhere over the water's top, not only on it. 2026-12-15 (a one-block hole dug up into a flooded cave's roof): water does not
     * rise into it, so it holds air with the roof's stone over it, and that air was taken for the open surface.
     */
    static double openTop(Probe p, int x, int y, int z, int scan, int maxBuild) {
        if (!p.water(x, y, z)) return Double.NaN;
        int top = y;
        for (int i = 0; i < scan; i++) {
            int up = top + 1;
            if (up >= maxBuild) return Double.NaN;
            if (p.water(x, up, z)) {
                top = up;
                continue;
            }
            int sky = Math.min(p.skyFrom(x, z), maxBuild);
            for (int above = up; above < sky; above++, i++) {
                if (i >= scan || p.solid(x, above, z)) return Double.NaN;
            }
            return top + p.height(x, top, z);
        }
        return Double.NaN;
    }

    /** The eye at (eyeX, eyeY, eyeZ): its column's open surface, else (capped) the nearest open column's within radius. */
    public static Result find(Probe p, double eyeX, double eyeY, double eyeZ, int radius, int scan, int maxBuild) {
        int bx = (int) Math.floor(eyeX), by = (int) Math.floor(eyeY), bz = (int) Math.floor(eyeZ);
        if (!p.water(bx, by, bz)) return Result.NONE;
        double own = openTop(p, bx, by, bz, scan, maxBuild);
        if (!Double.isNaN(own)) return new Result(up(own, eyeY), false);
        for (int r = 1; r <= radius; r++) {
            double best = Double.NaN;
            long bestD = Long.MAX_VALUE;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    long d = (long) dx * dx + (long) dz * dz;
                    if (d >= bestD) continue;
                    double top = openTop(p, bx + dx, by, bz + dz, scan, maxBuild);
                    if (!Double.isNaN(top) && top > eyeY) {
                        best = top;
                        bestD = d;
                    }
                }
            }
            if (!Double.isNaN(best)) return new Result(up(best, eyeY), true);
        }
        return new Result(0, true);
    }

    private static float up(double top, double eyeY) {
        double up = top - eyeY;
        return up > 0 ? (float) up : 0;
    }
}
