package net.vulkanmod.visuals.render;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 2026-12-14 (render-thread profile, Prominence II: the edge cover's scan took 5-8% of the render thread's samples, finding no
 * faces): the scan rests while nothing it depends on changes.
 */
class EdgeCoverIdleTest {
    @Test
    void theEdgeCoverScanWaitsForAChange() throws Exception {
        String cover = Files.readString(Path.of("src/main/java/net/vulkanmod/visuals/render/VkEdgeCover.java")).replace("\r\n", "\n");
        int at = cover.indexOf("record ScanKey(");
        String key = cover.substring(at, cover.indexOf("{", at));
        for (String part : new String[]{"statusVersion", "graphFrame", "chunkX", "chunkZ", "renderDistance", "dh", "ClientLevel level", "originX"}) {
            assertTrue(key.contains(part), part);
        }
        assertTrue(cover.contains("if (!key.equals(this.idleKey)) {"));
        assertTrue(cover.contains("if (part == SCAN_FRAMES - 1 && complete && this.cycleClean) this.idleKey = key;"));
        assertTrue(cover.contains("this.idleKey = null;"), "clear (the setting off, a new level or origin) drops the idle key");
        assertTrue(cover.contains("if (System.nanoTime() > buildUntil) return false;"), "a cycle that ran out of build time scans again");
        //a face without quads is skipped; it ended the copy, and the faces after it were never drawn
        String write = cover.substring(cover.indexOf("private void write(DeferredFree deferred) {"));
        assertTrue(write.contains("if (n == 0) continue;") && !write.contains("if (n <= 0) break;"));
    }
}
