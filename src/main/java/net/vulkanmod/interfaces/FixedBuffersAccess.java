package net.vulkanmod.interfaces;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.RenderType;

import java.util.Map;

/** MultiBufferSource.BufferSource's fixed builders (BufferSourceM). */
public interface FixedBuffersAccess {
    Map<RenderType, BufferBuilder> vulkanmod$fixedBuffers();

    /** The shared builder of the render types that are not fixed (in 1.20.1 the chunk layers' too), and the type it holds now. */
    BufferBuilder vulkanmod$builder();

    java.util.Optional<RenderType> vulkanmod$lastState();
}
