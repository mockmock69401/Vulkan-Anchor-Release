package net.vulkanmod.render.chunk;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 2026-12-14 (render-thread profile, Prominence II standing still): the section graph was walked every frame (0.13-0.25 ms), as a
 * dirty section whose chunk is not render-ready cannot be built and counted as left over. Only sections the rebuild budget left
 * untried ask for another walk; a chunk that becomes ready asks through ChunkStatusMap.
 */
class SectionGraphIdleTest {
    @Test
    void onlyTheBudgetAsksForAnotherWalk() throws Exception {
        String graph = Files.readString(Path.of("src/main/java/net/vulkanmod/render/chunk/graph/SectionGraph.java")).replace("\r\n", "\n");
        String rebuilds = graph.substring(graph.indexOf("private void scheduleRebuilds()"), graph.indexOf("private boolean notInFrustum("));
        assertFalse(rebuilds.contains("scheduledRebuilds + urgentRebuilds < this.rebuildQueue.size()"), "unbuildable sections asked every frame");
        assertTrue(rebuilds.contains("if (scheduledRebuilds >= maxScheduledRebuilds) {\n                leftByBudget = true;"));
        assertTrue(rebuilds.contains("if (leftByBudget) {\n            WorldRenderer.getInstance().scheduleGraphUpdate();"));

        String status = Files.readString(Path.of("src/main/java/net/vulkanmod/render/chunk/ChunkStatusMap.java"));
        int ready = status.indexOf("if ((current & CHUNK_READY) == CHUNK_READY) {");
        assertTrue(ready > 0 && status.indexOf("scheduleGraphUpdateIfRendererExists();", ready) > ready, "a chunk becoming ready walks the graph");
        //a block changed in a section (also one whose chunk is not ready yet) walks the graph itself
        String section = Files.readString(Path.of("src/main/java/net/vulkanmod/render/chunk/RenderSection.java"));
        String dirty = section.substring(section.indexOf("public void setDirty(boolean playerChanged) {"));
        dirty = dirty.substring(0, dirty.indexOf("\n    }"));
        assertTrue(dirty.contains("WorldRenderer.getInstance().scheduleGraphUpdate();"), "setDirty walks the graph");
    }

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
