package net.vulkanmod.mixin.render;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.vulkanmod.compat.render.GuiEntityRenderState;
import net.vulkanmod.compat.render.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiBufferSource.BufferSource.class)
public class BufferSourceM implements net.vulkanmod.interfaces.FixedBuffersAccess {
    //Forge's SRG names (the annotation processor maps no field shadows here): fixedBuffers, builder, lastState
    @org.spongepowered.asm.mixin.Shadow(remap = false)
    @org.spongepowered.asm.mixin.Final
    protected java.util.Map<RenderType, com.mojang.blaze3d.vertex.BufferBuilder> f_109905_;

    @org.spongepowered.asm.mixin.Shadow(remap = false)
    @org.spongepowered.asm.mixin.Final
    protected com.mojang.blaze3d.vertex.BufferBuilder f_109904_;

    @org.spongepowered.asm.mixin.Shadow(remap = false)
    protected java.util.Optional<RenderType> f_109906_;

    @Override
    public java.util.Map<RenderType, com.mojang.blaze3d.vertex.BufferBuilder> vulkanmod$fixedBuffers() {
        return this.f_109905_;
    }

    @Override
    public com.mojang.blaze3d.vertex.BufferBuilder vulkanmod$builder() {
        return this.f_109904_;
    }

    @Override
    public java.util.Optional<RenderType> vulkanmod$lastState() {
        return this.f_109906_;
    }

    @Unique
    private boolean vulkanMod$endingFullBatch;

    @Inject(method = "endBatch()V", at = @At("HEAD"))
    private void vulkanMod$beginGuiEntityFullBatch(CallbackInfo ci) {
        net.vulkanmod.compat.create.CreateInstancing.drainAll((MultiBufferSource.BufferSource) (Object) this);
        this.vulkanMod$endingFullBatch = vulkanMod$hasDeferredGuiDrawState();
        if (this.vulkanMod$endingFullBatch) {
            vulkanMod$prepareDeferredGuiDrawState();
        }
    }

    @Inject(method = "endBatch()V", at = @At("RETURN"))
    private void vulkanMod$endGuiEntityFullBatch(CallbackInfo ci) {
        if (this.vulkanMod$endingFullBatch) {
            this.vulkanMod$endingFullBatch = false;
            vulkanMod$restoreDeferredGuiDrawState();
        }
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V", at = @At("HEAD"))
    private void vulkanMod$beginGuiEntityRenderTypeBatch(RenderType renderType, CallbackInfo ci) {
        if (!this.vulkanMod$endingFullBatch && vulkanMod$hasDeferredGuiDrawState()) {
            vulkanMod$prepareDeferredGuiDrawState();
        }
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V", at = @At("RETURN"))
    private void vulkanMod$endGuiEntityRenderTypeBatch(RenderType renderType, CallbackInfo ci) {
        if (!this.vulkanMod$endingFullBatch) {
            vulkanMod$restoreDeferredGuiDrawState();
        }
    }

    @Unique
    private static boolean vulkanMod$hasDeferredGuiDrawState() {
        return GuiEntityRenderState.hasDeferredDrawState() || GuiItemRenderState.hasDeferredDrawState();
    }

    @Unique
    private static void vulkanMod$prepareDeferredGuiDrawState() {
        if (GuiEntityRenderState.hasDeferredDrawState()) {
            GuiEntityRenderState.prepareDeferredDraw();
        }

        if (GuiItemRenderState.hasDeferredDrawState()) {
            GuiItemRenderState.prepareDeferredDraw();
        }
    }

    @Unique
    private static void vulkanMod$restoreDeferredGuiDrawState() {
        GuiItemRenderState.restoreDeferredDrawState();
        GuiEntityRenderState.restoreDeferredDrawState();
    }
}

