package net.vulkanmod.visuals.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FluidState;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * 2026-11-20 (frame-drop follow-up): the reflected sky map of reflection.comp (skyMapAt).
 * The sky, the aurora and the far clouds a level surface mirrors, by direction, made once a frame by a first dispatch of the reflection pass
 * from the camera's mirror image under the water below it, so the water's pixels read them instead of marching the clouds each. This class
 * sets the map's window (the azimuths the view's below-horizon directions mirror into, with a margin for the ripples; all around when the
 * view looks steeply down; off when the view sees nothing below the horizon) and the mirror image's height.
 */
public final class ReflectSkyMap {
    /** The reflection pass's loose uniform slot (skyMapParams) and its bindings: the map read (sampler) and written (storage image). */
    public static final int SLOT = 36, BINDING_READ = 15, BINDING_WRITE = 16;
    /**
     * The map's tiles (TILE x TILE texels, one work group of its dispatch) at BINDING_TILES: a uint each made this frame with its neighbours,
     * then two shares of a uint each the pass read, by the frame's parity (skyMapParams.w 1 or 2). A frame's map makes only the tiles the frame
     * before read, and their neighbours.
     */
    public static final int BINDING_TILES = 17, TILE = 8;
    /**
     * Azimuth columns over the window and elevation rows (0..90 degrees as the row's square); the image is two of these side by side.
     * 2026-12-19: 384 rows made one up to 9 pixels tall at 2560x1440, and the
     * clouds' edges stepped from row to row; 2048 x 1024 looked the same as this and took 0.5 ms more
     */
    public static final int COLUMNS = 1536, ROWS = 768;
    /** Radians added on each side of the view's azimuths (the ripples and wakes turn a ray off its mirror direction). */
    public static final float MARGIN = 0.35f;
    /** A view direction this close to straight down (its horizontal part below this) mirrors every azimuth: the map goes all around. */
    public static final float STEEP = 0.26f;
    static final float TAU = (float) (2 * Math.PI);
    /** NDC samples a side over the view when its azimuths are found. */
    static final int GRID = 9;
    /** Blocks under the camera searched for the water's surface; below that the sea level stands in. */
    static final int SEARCH = 96;
    /** The NDC depths of the two points whose step is a view direction (viewDirections). */
    static final float NEAR_DEPTH = 0.1f, FAR_DEPTH = 0.9f;

    private ReflectSkyMap() {
    }

    /**
     * The map's {first azimuth, span} (radians, atan2(x, z) of world directions) for the view whose camera-relative world directions dirs
     * gives (x, y, z triples), or null when none of them looks below the horizon. All around ({0, 2 pi}) when one looks steeply down or the
     * window would cover it anyway.
     */
    public static float[] window(float[] dirs) {
        double[] az = new double[dirs.length / 3];
        int n = 0;
        for (int i = 0; i + 2 < dirs.length; i += 3) {
            float x = dirs[i], y = dirs[i + 1], z = dirs[i + 2];
            if (!(y < 0)) continue;
            float len = (float) Math.sqrt(x * x + y * y + z * z);
            if (!(len > 0)) continue;
            if (Math.sqrt(x * x + z * z) / len < STEEP) return new float[]{0, TAU};
            az[n++] = Math.atan2(x, z);
        }
        if (n == 0) return null;
        //The smallest arc holding them all: the circle less the widest gap between neighbouring azimuths
        java.util.Arrays.sort(az, 0, n);
        double gap = az[0] + TAU - az[n - 1];
        int after = 0;
        for (int i = 1; i < n; i++) {
            if (az[i] - az[i - 1] > gap) {
                gap = az[i] - az[i - 1];
                after = i;
            }
        }
        double span = TAU - gap + 2 * MARGIN;
        if (span >= TAU) return new float[]{0, TAU};
        return new float[]{(float) (az[after] - MARGIN), (float) span};
    }

    /**
     * The view's directions (camera relative, world space) at GRID x GRID NDC points: invProjection to view space, invView's rotation to world.
     * 2026-12-21 (walking along a dock in third person): a direction is
     * the step between two depths on the point's line, not the one point at depth 0.5 seen from the origin. Vanilla's view bobbing moves
     * the eye inside the projection matrix by up to a tenth of a block, and the point at depth 0.5 is about that far from the eye, so at
     * the bottom of each step every direction turned upward, the window was null (nothing below the horizon) and the map went off: the
     * water marched its own clouds for a few frames, fainter, and the mirrored clouds blinked with the steps.
     */
    public static float[] viewDirections(Matrix4fc invProjection, Matrix4fc invView) {
        float[] out = new float[GRID * GRID * 3];
        Vector3f v = new Vector3f(), near = new Vector3f();
        int k = 0;
        for (int j = 0; j < GRID; j++) {
            for (int i = 0; i < GRID; i++) {
                float x = -1 + 2f * i / (GRID - 1), y = -1 + 2f * j / (GRID - 1);
                invProjection.transformProject(x, y, NEAR_DEPTH, near);
                invProjection.transformProject(x, y, FAR_DEPTH, v);
                v.sub(near);
                invView.transformDirection(v);
                out[k++] = v.x;
                out[k++] = v.y;
                out[k++] = v.z;
            }
        }
        return out;
    }

    /** The mirror image's height relative to the camera for a water surface at surfaceY: 2 (surfaceY - cameraY), never above the camera. */
    public static float mirrorY(double surfaceY, double cameraY) {
        return (float) Math.min(2 * (surfaceY - cameraY), 0);
    }

    /**
     * The water's surface under the camera: the top of the first water block within SEARCH blocks down the camera's column, else the
     * level's sea level. NaN when the camera is under that surface (it sees no level water from above). With open true, COVERED when a
     * block that is not water comes first (a dock, its posts, the shore): the water under it is no surface the camera sees.
     */
    public static double surfaceBelow(ClientLevel level, double x, double y, double z, boolean open) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x), bz = Mth.floor(z), top = Mth.floor(y);
        for (int by = top; by > top - SEARCH && by >= level.getMinBuildHeight(); by--) {
            FluidState f = level.getFluidState(pos.set(bx, by, bz));
            if (!f.is(FluidTags.WATER)) {
                if (open && !level.getBlockState(pos).isAir()) return COVERED;
                continue;
            }
            if (by == top) return Double.NaN;//the camera is in the water
            return by + f.getHeight(level, pos);
        }
        double sea = level.getSeaLevel();
        return sea <= y ? sea : Double.NaN;
    }

    /** surfaceBelow's answer for a column whose first block under the camera is not water. */
    public static final double COVERED = Double.NEGATIVE_INFINITY;
    /** Blocks (horizontally) from where an open surface was last seen within which a covered column keeps it. */
    static final double HOLD = 32;
    private static java.lang.ref.WeakReference<ClientLevel> heldLevel = new java.lang.ref.WeakReference<>(null);
    private static double heldY = Double.NaN, heldX, heldZ;

    /**
     * 2026-12-21 (the same walk): the surface the map mirrors the camera under. The first water down the camera's own column was used,
     * and walking a dock that was the water under its planks and posts, 1 to 4 blocks below the lake's surface (logged in a test
     * world: 62.9, 61.9, 59.9, 58.9 within a second), so the map's mirror image jumped up to 8 blocks from step to step. A covered
     * column keeps the open surface last seen while the camera stays within HOLD blocks of it and above it; without one, the water
     * under the cover as before.
     */
    public static double surface(ClientLevel level, double x, double y, double z) {
        double found = surfaceBelow(level, x, y, z, true);
        if (found == COVERED) {
            boolean near = heldLevel.get() == level && (heldX - x) * (heldX - x) + (heldZ - z) * (heldZ - z) <= HOLD * HOLD;
            return held(heldY, near, y) ? heldY : surfaceBelow(level, x, y, z, false);
        }
        if (!Double.isNaN(found)) {
            heldLevel = new java.lang.ref.WeakReference<>(level);
            heldY = found;
            heldX = x;
            heldZ = z;
        }
        return found;
    }

    /** Whether a covered column keeps the surface last seen (y, NaN for none): seen near enough and below the camera. */
    static boolean held(double y, boolean near, double cameraY) {
        return near && !Double.isNaN(y) && y <= cameraY;
    }

    /** The pass's skyMapParams: {first azimuth, span, mirror height, 1 + the frame's parity (0 or 1)} or all 0 (off). */
    public static float[] params(float[] window, float mirrorY, int parity) {
        return window == null || Float.isNaN(mirrorY) ? new float[4] : new float[]{window[0], window[1], mirrorY, 1 + (parity & 1)};
    }

    /** The tiles of the map (each half). */
    public static int tiles() {
        return ((COLUMNS + TILE - 1) / TILE) * ((ROWS + TILE - 1) / TILE);
    }

    /** The byte offset of the share in which a frame of this parity's pass flags the tiles it reads (reflection.comp's skyMapReadShare). */
    public static long readShareOffset(int parity) {
        return 4L * tiles() * ((parity & 1) == 1 ? 2 : 1);
    }
}
