package dev.vulkanfix.mixin.prominent;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.vulkanmod.compat.EntranceFogVertices;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2026-12-21 (Prominence II's tutorial; Experimental > Mod Compatibility): the entrance fog's vertices in one call each
 * (EntranceFogVertices), the same values its chained calls write. Not required (require 0): another Prominent without this method keeps
 * its own.
 */
// Another mod's class, absent from the build's classpath: @Pseudo lets the annotation processor pass it
@Pseudo
@Mixin(targets = "elocindev.prominent.client.render.EntranceBlockFogRenderer", remap = false)
public abstract class EntranceFogVertexMixin {
    @Inject(method = "vertex", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void vulkanfix$oneCall(VertexConsumer buffer, Matrix4f mat, Matrix3f normalMat, float x, float y, float z, float green,
                                          float alpha, CallbackInfo ci) {
        if (!EntranceFogVertices.enabled()) return;
        EntranceFogVertices.emit(buffer, mat, normalMat, x, y, z, green, alpha);
        ci.cancel();
    }
}
