package net.vulkanmod.compat;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-15 (a searched Lootr chest kept its unlooted orange): OBE's VulkanMod mixin that picks a meshed block entity's model wraps a
 * BlockRenderer.renderBlock this build does not have, so the chunk build asks OBE itself (ObeModels) for the model of a block with a
 * block entity.
 */
class ObeModelsTest {
    @Test
    void withoutObeTheModelIsTheBlocksOwn() {
        assertFalse(ObeModels.present(), "no OBE on the test classpath");
        assertNull(ObeModels.corrected(null, null, null));
    }

    @Test
    void theChunkBuildAsksObeForABlockEntitysModel() throws Exception {
        String build = Files.readString(Path.of("src/main/java/net/vulkanmod/render/chunk/build/task/BuildTask.java"));
        int model = build.indexOf("BakedModel model = blockRenderer.blockModel(blockState);");
        int obe = build.indexOf("model = net.vulkanmod.compat.ObeModels.corrected(blockState, blockEntity, model);");
        assertTrue(model >= 0 && obe > model, "OBE's model right after the block's own, before its render types and quads");
        assertTrue(obe < build.indexOf("blockRenderer.renderTypes(model, blockState, blockPos, modelData)"));
        String renderer = Files.readString(Path.of("src/main/java/net/vulkanmod/render/chunk/build/BlockRenderer.java"));
        assertFalse(renderer.contains("void renderBlock("), "OBE's own wrap would apply again (then this is not needed)");
    }
}
