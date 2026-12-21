package net.vulkanmod.mixin.render;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.vulkanmod.interfaces.ExtendedRenderType;
import net.vulkanmod.render.vertex.TerrainRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderType.class)
public class RenderTypeM implements ExtendedRenderType {
    TerrainRenderType terrainRenderType;
    private boolean vulkanmod$sortsOnUpload;
    
    @Inject(method = "<init>", at = @At("RETURN"))
    private void inj(String string, VertexFormat vertexFormat, VertexFormat.Mode mode, int i, boolean bl, boolean bl2, Runnable runnable, Runnable runnable2, CallbackInfo ci) {
        this.vulkanmod$sortsOnUpload = bl2;
        terrainRenderType = switch (string) {
            case "solid" -> TerrainRenderType.SOLID;
            case "cutout" -> TerrainRenderType.CUTOUT;
            case "cutout_mipped" -> TerrainRenderType.CUTOUT_MIPPED;
            case "translucent" -> TerrainRenderType.TRANSLUCENT;
            case "tripwire" -> TerrainRenderType.TRIPWIRE;
            default -> null;
        };
    }
    
    /**
     * PROTOTYPE (2026-12-21): Create's parts kept as instances for this render type are drawn with its batch. Here, not in
     * BufferSource.endBatch: ImmediatelyFast's BatchableBufferSource overrides that without calling it, but both end a batch here,
     * with or without vertices in it.
     */
    @Inject(method = "end", at = @At("HEAD"))
    private void vulkanmod$drawCreateInstances(com.mojang.blaze3d.vertex.BufferBuilder builder, com.mojang.blaze3d.vertex.VertexSorting sorting,
                                               CallbackInfo ci) {
        net.vulkanmod.compat.create.CreateInstancing.flush((RenderType) (Object) this);
    }

    @Override
    public TerrainRenderType getTerrainRenderType() {
        return terrainRenderType;
    }

    @Override
    public boolean vulkanmod$sortsOnUpload() {
        return this.vulkanmod$sortsOnUpload;
    }
}

