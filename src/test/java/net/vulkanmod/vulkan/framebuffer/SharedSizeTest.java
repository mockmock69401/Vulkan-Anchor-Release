package net.vulkanmod.vulkan.framebuffer;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-13. Validation in the
 * user's game: VUID-VkFramebufferCreateInfo-flags-04533/04534, a depth attachment of 660x976 under a framebuffer of 854x990. A
 * framebuffer made from a GL framebuffer's attachments takes the extent they all cover, as GL draws where they all are.
 */
class SharedSizeTest {
    @Test
    void theFramebufferIsWhereEveryAttachmentIs() throws Exception {
        String src = Files.readString(Path.of("src/main/java/net/vulkanmod/vulkan/framebuffer/Framebuffer.java"));
        int at = src.indexOf("public Builder(VulkanImage colorAttachment, VulkanImage depthAttachment)");
        assertTrue(at > 0);
        String ctor = src.substring(at, src.indexOf("\n        }", at));
        assertTrue(ctor.contains("int[] size = sharedSize(colorAttachment, depthAttachment);"), ctor);
        assertTrue(src.contains("return new int[]{Math.min(color.width, depth.width), Math.min(color.height, depth.height)};"));
        assertFalse(ctor.contains("sizeSource"), "not the colour's size alone");
    }
}
