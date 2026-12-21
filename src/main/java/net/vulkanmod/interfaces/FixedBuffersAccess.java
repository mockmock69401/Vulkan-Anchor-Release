package net.vulkanmod.interfaces;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.RenderType;

import java.util.Map;

/** MultiBufferSource.BufferSource's builders started for this batch, by render type (BufferSourceM). */
public interface FixedBuffersAccess {
    Map<RenderType, BufferBuilder> vulkanmod$startedBuilders();
}
