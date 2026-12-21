package dev.vulkanfix.mixin.spellbladenext;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 2026-12-21 (Prominence II's tutorial and overworld; Experimental > Mod Compatibility): carries the Magus scan gate
 * (SpellbladeMagusScan) into Spell Blade Next's handler on LevelRenderer. It adds nothing itself; applied after the default priority, it
 * finds that handler already merged, and VulkanfixMixinPlugin.postApply puts the gate at its start (MergedHandlerGate).
 */
@Mixin(value = LevelRenderer.class, priority = 2000)
public abstract class MagusScanCarrierMixin {
}
