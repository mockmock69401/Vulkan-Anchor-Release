package dev.vulkanfix.mixin.minecells;

import net.minecraft.client.model.geom.ModelPart;
import net.vulkanmod.compat.MineCellsFlags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2026-12-21 (Prominence II's tutorial tavern; Experimental > Mod Compatibility): Mine Cells 2.0.0's flag model, a pole and cloth
 * segments 0 deep, drawn without its zero-area faces while the switch is on (MineCellsFlags.markFlatFaces). Not required (require 0):
 * another Mine Cells without this constructor draws its flags as before.
 */
// Another mod's class, absent from the build's classpath: @Pseudo lets the annotation processor pass it
@Pseudo
@Mixin(targets = "com.github.mim1q.minecells.client.render.blockentity.FlagBlockEntityRenderer$BiomeBannerBlockEntityModel", remap = false)
public abstract class FlagModelMixin {
    @Inject(method = "<init>", at = @At("RETURN"), require = 0, remap = false)
    private void vulkanfix$markFlatFaces(ModelPart root, CallbackInfo ci) {
        MineCellsFlags.markFlatFaces(root);
    }
}
