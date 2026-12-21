package dev.vulkanfix.mixin.mobvariants;

import net.minecraft.client.renderer.entity.AbstractZombieRenderer;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.ChickenRenderer;
import net.minecraft.client.renderer.entity.CowRenderer;
import net.minecraft.client.renderer.entity.PigRenderer;
import net.minecraft.client.renderer.entity.SheepRenderer;
import net.minecraft.client.renderer.entity.SkeletonRenderer;
import net.minecraft.client.renderer.entity.SpiderRenderer;
import net.minecraft.client.renderer.entity.WolfRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.layers.SheepFurLayer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 2026-12-21 (Prominence II's overworld; Experimental > Mod Compatibility): carries MobVariantNbt into More Mob Variants' renderer
 * hooks (its CatRendererMixin ... ZombieRendererMixin (on AbstractZombieRenderer), CustomEyesFeatureMixin, SheepWoolFeatureMixin). It adds nothing itself; applied
 * after the default priority, it finds those hooks merged, and VulkanfixMixinPlugin.postApply sends their NBT writes to MobVariantNbt
 * (MergedHandlerGate.redirectNbtCalls).
 */
@Mixin(value = {CatRenderer.class, ChickenRenderer.class, CowRenderer.class, PigRenderer.class, SheepRenderer.class, SkeletonRenderer.class,
        SpiderRenderer.class, WolfRenderer.class, AbstractZombieRenderer.class, EyesLayer.class, SheepFurLayer.class}, priority = 2000)
public abstract class RendererNbtCarrierMixin {
}
