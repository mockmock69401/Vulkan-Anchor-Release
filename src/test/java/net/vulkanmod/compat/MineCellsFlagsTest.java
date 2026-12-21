package net.vulkanmod.compat;

import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.vulkanmod.render.model.CubeModel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** 2026-12-21: Mine Cells' flags (MineCellsFlags): a cube's zero-area faces left out while the switch is on (CubeModel). */
class MineCellsFlagsTest {
    private static final Set<Direction> ALL = EnumSet.allOf(Direction.class);

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static CubeModel cube(float w, float h, float d, float grow, boolean mirror) {
        CubeModel c = new CubeModel();
        c.setVertices(0, 16, -w / 2, 0, 0, w, h, d, grow, grow, grow, mirror, 64, 64, ALL);
        return c;
    }

    private static Set<Direction> faces(ModelPart.Polygon[] polygons) {
        Set<Direction> s = EnumSet.noneOf(Direction.class);
        for (ModelPart.Polygon p : polygons) s.add(Direction.getNearest(p.normal.x(), p.normal.y(), p.normal.z()));
        return s;
    }

    /** A flag's cloth segment (16 x 8 x 0): only its front and back have an area; with the switch off every face is drawn. */
    @Test
    void aSegmentZeroDeepKeepsOnlyItsFrontAndBack() {
        CubeModel c = cube(16, 8, 0, 0, false);
        boolean[] on = {true};
        c.skipFlatFacesWhen(() -> on[0]);
        assertEquals(EnumSet.of(Direction.NORTH, Direction.SOUTH), faces(c.drawnPolygons()));
        on[0] = false;
        assertSame(c.getPolygons(), c.drawnPolygons());
        assertEquals(6, c.drawnPolygons().length);
    }

    /** The pole (16 x 2 x 2) and a grown segment keep every face; a mirrored segment and one 0 wide keep their two faces with area. */
    @Test
    void facesWithAnAreaStay() {
        CubeModel pole = cube(16, 2, 2, 0, false), grown = cube(16, 8, 0, 0.25F, false), mirrored = cube(16, 8, 0, 0, true),
                side = cube(0, 8, 4, 0, false);
        for (CubeModel c : List.of(pole, grown, mirrored, side)) c.skipFlatFacesWhen(() -> true);
        assertEquals(ALL, faces(pole.drawnPolygons()));
        assertEquals(ALL, faces(grown.drawnPolygons()));
        assertEquals(EnumSet.of(Direction.NORTH, Direction.SOUTH), faces(mirrored.drawnPolygons()));
        assertEquals(EnumSet.of(Direction.WEST, Direction.EAST), faces(side.drawnPolygons()));
    }

    /** A cube nobody marked draws all its faces. */
    @Test
    void unmarkedCubesDrawEveryFace() {
        CubeModel c = cube(16, 8, 0, 0, false);
        assertSame(c.getPolygons(), c.drawnPolygons());
    }
}
