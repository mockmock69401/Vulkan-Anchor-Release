package net.vulkanmod.interfaces;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.vulkanmod.vulkan.shader.GraphicsPipeline;

public interface ShaderMixed {

    GraphicsPipeline getPipeline();

    GraphicsPipeline getPipeline(VertexFormat drawFormat);

    /** Builds the shader's pipeline; the loader's constructor hook calls it once (ShaderInstanceM). */
    void vulkanmod$create(ResourceProvider resourceProvider, VertexFormat format);

    /**
     * 2026-12-12: after the RenderSystem's textures are bound for pipeline, the textures a mod gave the shader by name
     * (ShaderInstance.setSampler) on their samplers, as vanilla's apply binds them (ShaderInstanceM).
     */
    default void vulkanmod$bindNamedSamplers(net.vulkanmod.vulkan.shader.Pipeline pipeline) {
    }

    /**
     * 2026-12-13: the model-view (or projection) matrix its caller had set on the shader before its last apply, which sets both from the
     * RenderSystem (ShaderInstanceM): what a raw GL draw after apply would read from the program (ExternalPassDraw). Null if none.
     */
    default float[] vulkanmod$callerMatrix(boolean projection) {
        return null;
    }
}

