package dev.vulkanfix.mixin.mobvariants;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * 2026-12-21 (Prominence II's overworld; Experimental > Mod Compatibility): carries MobVariantNbt into More Mob Variants' own layers
 * (pig mud, sheared wool colour, sheep horns), whose render writes the mob to NBT each frame. It adds nothing itself;
 * VulkanfixMixinPlugin.postApply sends those writes to MobVariantNbt (MergedHandlerGate.redirectNbtCalls).
 */
// Another mod's classes, absent from the build's classpath: @Pseudo lets the annotation processor pass them
@Pseudo
@Mixin(targets = {"com.github.nyuppo.client.render.entity.feature.PigMudFeatureRenderer",
        "com.github.nyuppo.client.render.entity.feature.ShearedWoolColorFeatureRenderer",
        "com.github.nyuppo.client.render.entity.feature.SheepHornsFeatureRenderer"}, remap = false)
public abstract class LayerNbtCarrierMixin {
}
