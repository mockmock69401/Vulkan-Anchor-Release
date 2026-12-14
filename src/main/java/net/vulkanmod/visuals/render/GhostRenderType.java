package net.vulkanmod.visuals.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.vulkanmod.visuals.Visuals;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2026-12-14:
 * vanilla draws an entity invisible to the eye but not to the player (a spectator in third person, an invisible teammate) at 15% in
 * item_entity_translucent_cull, which writes the depth. Over the sky the composite then took the pixel for a surface at the head's
 * distance: vanilla's sky colour behind the ghost was lit and hazed as a wall (whitish by day, dark by night), and the atmosphere, its
 * clouds and stars stopped at the head's outline; with the camera inside the head, over most of the screen. While the post-process
 * runs, that ghost is drawn without writing the depth: over the sky the composite draws the sky (vanilla's faint head is not kept there,
 * the composite rebuilds the sky), over the world the head stays blended in as before. The same shader and states otherwise.
 */
public final class GhostRenderType extends RenderType {
    private static final Map<ResourceLocation, RenderType> TYPES = new ConcurrentHashMap<>();

    private GhostRenderType(RenderType vanilla) {
        super("vulkananchor_ghost", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true, () -> {
            vanilla.setupRenderState();
            RenderSystem.depthMask(false);
        }, () -> {
            RenderSystem.depthMask(true);
            vanilla.clearRenderState();
        });
    }

    /** Whether the ghost is drawn without the depth: the post-process runs in this world. */
    public static boolean replaces() {
        return Visuals.active() && DimensionSkies.current().enabled;
    }

    /** item_entity_translucent_cull for this texture without the depth write. */
    public static RenderType of(ResourceLocation texture) {
        return TYPES.computeIfAbsent(texture, t -> new GhostRenderType(RenderType.itemEntityTranslucentCull(t)));
    }
}
