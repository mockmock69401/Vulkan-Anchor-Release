package net.vulkanmod.vulkan.texture;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.vulkan.VK10.*;

/**
 * 2026-12-13. Validation found
 * two faults in its cosmetic outline's composite shader (ColorSampler, DepthSampler, no uniforms): the depth texture, a
 * GL_DEPTH24_STENCIL8 one, was sampled through a view of both aspects (VUID-VkDescriptorImageInfo-imageView-01976), and an empty UBO
 * was bound with a zero range (VUID-VkDescriptorBufferInfo-range-00341).
 */
class SampledViewTest {
    @Test
    void depthAndStencilImagesAreSampledThroughTheirDepth() throws Exception {
        assertEquals(VK_IMAGE_ASPECT_DEPTH_BIT | VK_IMAGE_ASPECT_STENCIL_BIT, VulkanImage.getAspect(VK_FORMAT_D24_UNORM_S8_UINT));
        assertEquals(VK_IMAGE_ASPECT_DEPTH_BIT, VulkanImage.getAspect(VK_FORMAT_D32_SFLOAT));
        String image = Files.readString(Path.of("src/main/java/net/vulkanmod/vulkan/texture/VulkanImage.java"));
        assertTrue(image.contains("createImageView(this.id, this.format, VK_IMAGE_ASPECT_DEPTH_BIT, this.mipLevels)"));
        assertTrue(image.contains("vkDestroyImageView(Vulkan.getVkDevice(), this.depthSampleView, null)"), "freed with the image");
        String descriptor = Files.readString(Path.of("src/main/java/net/vulkanmod/vulkan/shader/descriptor/ImageDescriptor.java"));
        assertTrue(descriptor.contains("view = image.getSampledImageView();"));
        String pipeline = Files.readString(Path.of("src/main/java/net/vulkanmod/vulkan/shader/Pipeline.java"));
        assertTrue(pipeline.contains(": sampled.getSampledImageView();"), "an attachment's copy too");
    }

    @Test
    void aShaderWithoutUniformsHasNoUbo() throws Exception {
        String shader = Files.readString(Path.of("src/main/java/net/vulkanmod/mixin/render/ShaderInstanceM.java"));
        assertTrue(shader.contains("builder.setUniforms(ubo.getUniforms().isEmpty() ? Collections.emptyList() : Collections.singletonList(ubo),"));
        //its samplers keep bindings 1 and 2: the layout's entries are filled in order, not at their binding's number (past the end)
        String pipeline = Files.readString(Path.of("src/main/java/net/vulkanmod/vulkan/shader/Pipeline.java"));
        assertTrue(pipeline.contains("bindings.get(n++)"));
        assertFalse(pipeline.contains("bindings.get(ubo.getBinding())") || pipeline.contains("bindings.get(imageDescriptor.getBinding())"));
    }
}
