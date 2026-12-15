package net.vulkanmod.visuals.render;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-14 (under a cave's roof, looking up through an opening, the surface beyond drew as flat water): the surface the camera looks
 * up to is its own column's, else under a roof the nearest open column's, and the light keeps the capped column's.
 */
class WaterSurfaceSearchTest {
    /** A block world: water and solid blocks by position, every water block full (height 0.9 at the top, as vanilla's source). */
    static final class World implements WaterSurfaceSearch.Probe {
        final Set<Long> water = new HashSet<>(), solid = new HashSet<>();

        static long key(int x, int y, int z) {
            return ((long) x & 0xFFFFF) << 40 | ((long) y & 0xFFFFF) << 20 | ((long) z & 0xFFFFF);
        }

        World fill(Set<Long> set, int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set.add(key(x, y, z));
            return this;
        }

        World clear(Set<Long> set, int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set.remove(key(x, y, z));
            return this;
        }

        public boolean water(int x, int y, int z) {
            return this.water.contains(key(x, y, z));
        }

        public boolean solid(int x, int y, int z) {
            return this.solid.contains(key(x, y, z));
        }

        public float height(int x, int y, int z) {
            return 0.9f;
        }

        public int skyFrom(int x, int z) {
            for (int y = 400; y >= 0; y--) if (water(x, y, z) || solid(x, y, z)) return y + 1;
            return 0;
        }
    }

    /** Water from y 0 to 9 over x, z 0..30; a stone roof at y 10 over x >= 10 (an opening over x 0..9). */
    private static World cave() {
        World w = new World();
        w.fill(w.water, 0, 0, 0, 30, 9, 30);
        w.fill(w.solid, 10, 10, 0, 30, 10, 30);
        return w;
    }

    private static WaterSurfaceSearch.Result find(World w, double x, double y, double z) {
        return WaterSurfaceSearch.find(w, x, y, z, WaterSurfaceSearch.RADIUS, UnderwaterUniforms.SURFACE_SCAN, 320);
    }

    @Test
    void anOpenColumnIsTheCamerasOwnSurface() {
        WaterSurfaceSearch.Result r = find(cave(), 5.5, 4.0, 15.5);
        assertFalse(r.capped());
        assertEquals(9.9f - 4.0f, r.surfaceUp(), 1e-4f);
    }

    @Test
    void underTheRoofTheNearestOpenSurfaceIsFoundAndTheColumnStaysCapped() {
        WaterSurfaceSearch.Result r = find(cave(), 14.5, 4.0, 15.5);
        assertTrue(r.capped(), "the eye's column has the roof over it");
        assertEquals(9.9f - 4.0f, r.surfaceUp(), 1e-4f, "the opening's surface, 5 blocks away");
    }

    @Test
    void beyondTheRadiusOrWithoutAnOpeningThereIsNoSurface() {
        World sealed = cave();
        sealed.fill(sealed.solid, 0, 10, 0, 9, 10, 30);
        WaterSurfaceSearch.Result r = find(sealed, 14.5, 4.0, 15.5);
        assertTrue(r.capped());
        assertEquals(0f, r.surfaceUp(), 0f);
        WaterSurfaceSearch.Result far = find(cave(), 9.5 + WaterSurfaceSearch.RADIUS + 2, 4.0, 15.5);
        assertTrue(far.capped());
        assertEquals(0f, far.surfaceUp(), 0f, "the opening more than RADIUS away");
    }

    @Test
    void anOpeningWhoseWaterDoesNotReachTheEyesLevelDoesNotCount() {
        World w = cave();
        //A pond on the roof right next to the eye: its water is not at the eye's level
        w.fill(w.water, 14, 11, 14, 16, 12, 16);
        w.clear(w.water, 0, 0, 0, 9, 9, 30);
        WaterSurfaceSearch.Result r = find(w, 14.5, 4.0, 15.5);
        assertEquals(0f, r.surfaceUp(), 0f);
    }

    @Test
    void theNearestOfTwoOpeningsWins() {
        World w = cave();
        //A second, nearer opening 2 blocks away whose water stands higher (a shaft up to y 14)
        w.clear(w.solid, 16, 10, 15, 16, 10, 15);
        w.fill(w.water, 16, 10, 15, 16, 14, 15);
        WaterSurfaceSearch.Result r = find(w, 14.5, 4.0, 15.5);
        assertEquals(14.9f - 4.0f, r.surfaceUp(), 1e-4f);
    }

    /**
     * 2026-12-15: a flooded cave (water up to y 9 under a stone roof y 10..15) with a one-block hole dug up into the roof at (14, 10, 15):
     * water does not rise into it, so it holds air with stone over it. Under the hole the column is still capped.
     */
    @Test
    void anAirPocketInTheRoofIsNotAnOpenSurface() {
        World w = new World();
        w.fill(w.water, 0, 0, 0, 30, 9, 30);
        w.fill(w.solid, 0, 10, 0, 30, 15, 30);
        w.clear(w.solid, 14, 10, 15, 14, 10, 15);
        WaterSurfaceSearch.Result r = find(w, 14.5, 4.0, 15.5);
        assertTrue(r.capped(), "the hole's air has the roof over it");
        assertEquals(0f, r.surfaceUp(), 0f, "no open surface anywhere");
        //The same hole dug through the roof: open
        w.clear(w.solid, 14, 11, 15, 14, 15, 15);
        WaterSurfaceSearch.Result open = find(w, 14.5, 4.0, 15.5);
        assertFalse(open.capped());
        assertEquals(9.9f - 4.0f, open.surfaceUp(), 1e-4f);
    }

    @Test
    void theEyeOutOfWaterHasNone() {
        WaterSurfaceSearch.Result r = find(cave(), 5.5, 12.0, 15.5);
        assertEquals(WaterSurfaceSearch.Result.NONE, r);
    }
    @Test
    void beyondARoofOnlyWhatStandsAboveTheSurfaceIsSeenThroughIt() {
        //Looking up 30 degrees at a surface 6 blocks up: the plane at 12 blocks along the view
        float up = 6, dirY = 0.5f, t = UnderwaterMath.underwaterSurfaceDistance(up, new float[]{0.866f, dirY, 0});
        assertEquals(12f, t, 1e-3f);
        //The roof's underside 0.1 above the plane (water up to the roof): the open water's surface would show it, beyond a roof it stays water
        float roof = (up + 0.1f) / dirY;
        assertTrue(UnderwaterMath.underwaterThroughSurface(up, t, dirY, roof, false, false));
        assertFalse(UnderwaterMath.underwaterThroughSurface(up, t, dirY, roof, false, true));
        //Land two blocks above the surface beyond the opening, and the sky: seen through it either way
        float land = (up + 2) / dirY;
        assertTrue(UnderwaterMath.underwaterThroughSurface(up, t, dirY, land, false, true));
        assertTrue(UnderwaterMath.underwaterThroughSurface(up, t, dirY, 1e6f, true, true));
        assertTrue(UnderwaterMath.UNDERWATER_ROOFED_CLEARANCE >= 0.5f);
    }
}
