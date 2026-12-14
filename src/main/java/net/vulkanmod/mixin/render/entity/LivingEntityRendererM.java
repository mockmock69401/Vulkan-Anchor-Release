package net.vulkanmod.mixin.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.vulkanmod.compat.render.GuiEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererM<T extends LivingEntity, M extends EntityModel<T>> {
    @Inject(method = "render", at = @At("HEAD"))
    private void vulkanMod$deferGuiLivingEntityRenderStateBoundary(T entity, float entityYaw, float partialTicks,
                                                                   PoseStack poseStack, MultiBufferSource buffer,
                                                                   int packedLight, CallbackInfo ci) {
        if (!GuiEntityRenderState.isGuiEntityPreview(packedLight)) {
            return;
        }

        GuiEntityRenderState.prepareDeferredDraw();
    }

    /** 2026-12-14: an entity seen only as vanilla's 15% ghost (a spectator) writes no depth while the post-process runs (GhostRenderType). */
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void vulkanMod$ghostWithoutDepth(T entity, boolean bodyVisible, boolean translucent, boolean glowing,
                                             CallbackInfoReturnable<RenderType> cir) {
        if (translucent && net.vulkanmod.visuals.render.GhostRenderType.replaces()) {
            cir.setReturnValue(net.vulkanmod.visuals.render.GhostRenderType.of(
                    ((LivingEntityRenderer<T, M>) (Object) this).getTextureLocation(entity)));
        }
    }
}

