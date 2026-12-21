package net.vulkanmod.visuals.shaderpack;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 2026-12-21: a pack's buffer object is as large as it asked or the pack stops; it was cut to 512 MiB and written past its end. */
class PackStorageSizeTest {
    private static final long GIB = 1L << 30;

    @Test
    void aBufferIsNeverSmallerThanThePackAsked() {
        //Complementary r5.7.1 with COLORED_LIGHTING 512 and world space reflections
        assertEquals(810_549_248L, PackStorage.checkedSize(0, 810_549_248L, 4 * GIB - 1));
        assertEquals(4, PackStorage.checkedSize(1, 0, GIB));
        assertEquals(8, PackStorage.checkedSize(1, 5, GIB));
    }

    @Test
    void aSizeTheDeviceCannotBindStopsThePackWithTheReason() {
        String why = assertThrows(IllegalStateException.class, () -> PackStorage.checkedSize(3, 810_549_248L, GIB / 8)).getMessage();
        assertTrue(why.contains("bufferObject.3") && why.contains("773 MiB") && why.contains("128 MiB"), why);
    }
}
