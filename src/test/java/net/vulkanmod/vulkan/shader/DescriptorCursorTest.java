package net.vulkanmod.vulkan.shader;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-14:
 * a frame slot's descriptor sets start over at the first bind of each new frame, also for a pipeline that skips frames.
 */
class DescriptorCursorTest {
    /** Binds of one frame slot, draws writing a set each: the highest index the slot reached. */
    private static int draws(DescriptorCursor cursor, long frame, int draws) {
        int highest = -1;
        for (int i = 0; i < draws; i++) {
            cursor.bind(frame);
            highest = cursor.next();
        }
        return highest;
    }

    @Test
    void aSlotUsedEveryOtherFrameStartsOverEachFrame() {
        //two slots: slot 0 draws in frames 0, 2, 4, ... and its pipeline only in every other one of those (frames 0, 4, 8, ...)
        DescriptorCursor slot0 = new DescriptorCursor();
        for (long frame = 0; frame < 4000; frame += 4) {
            assertEquals(9, draws(slot0, frame, 10), "frame " + frame);
        }
    }

    @Test
    void theSetsGrowWithinAFrameOnly() {
        DescriptorCursor cursor = new DescriptorCursor();
        cursor.bind(7);
        assertTrue(cursor.fresh());
        assertEquals(0, cursor.next());
        cursor.bind(7);
        assertFalse(cursor.fresh());
        assertEquals(1, cursor.next());
        cursor.restart();
        assertEquals(0, cursor.idx());
        cursor.bind(8);
        assertTrue(cursor.fresh());
        assertEquals(-1, cursor.idx());
    }
}
