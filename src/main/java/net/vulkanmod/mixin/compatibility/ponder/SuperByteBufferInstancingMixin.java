package net.vulkanmod.mixin.compatibility.ponder;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.vulkanmod.compat.create.CreateInstancing;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PROTOTYPE (2026-12-21): a Create part drawn into the level's solid or cutout batch is kept as a GPU instance of its template mesh
 * (CreateInstancing) instead of renderInto's per-vertex loop on the CPU. Ponder 1.0.82 (Create 6.0.10 for NeoForge 1.21.1); the
 * 1.20.1 builds' Ponder 1.0.91 has no invertFakeDiffuseNormal.
 */
@Pseudo
@Mixin(targets = "net.createmod.catnip.render.ShadeSeparatingSuperByteBuffer", remap = false)
public abstract class SuperByteBufferInstancingMixin {
    @Shadow(remap = false) @Final private int[] shadeSwapVertices;
    @Shadow(remap = false) @Final private boolean invertFakeDiffuseNormal;
    @Shadow(remap = false) @Final private PoseStack transforms;
    @Shadow(remap = false) private float r;
    @Shadow(remap = false) private float g;
    @Shadow(remap = false) private float b;
    @Shadow(remap = false) private float a;
    @Shadow(remap = false) private boolean disableDiffuse;
    @Shadow(remap = false) private boolean hasCustomLight;
    @Shadow(remap = false) private int packedLight;
    @Shadow(remap = false) private boolean useLevelLight;

    @Inject(method = "renderInto", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void vulkanmod$instance(PoseStack input, VertexConsumer builder, CallbackInfo ci) {
        if (CreateInstancing.record(this, input, builder, this.shadeSwapVertices, this.transforms, this.r, this.g, this.b, this.a,
                this.disableDiffuse, this.hasCustomLight, this.packedLight, this.useLevelLight, this.invertFakeDiffuseNormal)) {
            ci.cancel();
        } else {
            CreateInstancing.left(0);
        }
    }
}
