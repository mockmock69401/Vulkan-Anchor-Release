package net.vulkanmod.visuals.vk;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 2026-12-13: the SPIR-V kept between launches (SpirvCacheFile). */
class SpirvCacheFileTest {
    private static byte[] bytes(Map<String, byte[]> entries, String version) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SpirvCacheFile.write(out, version, entries);
        return out.toByteArray();
    }

    @Test
    void entriesComeBackAsWritten() throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("COMPUTE post_taa abc 100", new byte[]{3, 2, 0x23, 7, 0, 0, 1, 0});
        entries.put("COMPUTE scene_copy def 200", new byte[]{1, 2, 3, 4});
        Map<String, byte[]> back = SpirvCacheFile.read(new ByteArrayInputStream(bytes(entries, "0.2.3")), "0.2.3");
        assertEquals(entries.keySet(), back.keySet());
        for (String k : entries.keySet()) assertArrayEquals(entries.get(k), back.get(k));
    }

    @Test
    void anotherVersionOrADamagedFileGivesNothing() throws Exception {
        Map<String, byte[]> entries = Map.of("k", new byte[]{1, 2, 3, 4});
        assertTrue(SpirvCacheFile.read(new ByteArrayInputStream(bytes(entries, "0.2.2")), "0.2.3").isEmpty(), "another build");
        byte[] good = bytes(entries, "0.2.3");
        good[0] = 'X';
        assertTrue(SpirvCacheFile.read(new ByteArrayInputStream(good), "0.2.3").isEmpty(), "not a cache");
        //SPIR-V is whole words: a length that is not is damage
        assertTrue(SpirvCacheFile.read(new ByteArrayInputStream(bytes(Map.of("k", new byte[]{1, 2, 3}), "0.2.3")), "0.2.3").isEmpty());
        byte[] cut = java.util.Arrays.copyOf(bytes(entries, "0.2.3"), 12);
        assertThrows(java.io.EOFException.class, () -> SpirvCacheFile.read(new ByteArrayInputStream(cut), "0.2.3"));
    }
}
