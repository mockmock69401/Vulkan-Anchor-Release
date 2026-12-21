package dev.vulkanfix.compat;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class VulkanfixMixinPlugin implements IMixinConfigPlugin {
    private String mixinPackage = "";

    @Override
    public void onLoad(String mixinPackage) {
        this.mixinPackage = mixinPackage + ".";
        //2026-12-14: other mods' mixins that need a mod this renderer turns off (Accessories' Sodium mixin)
        ForeignMixins.apply();
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String relative = mixinClassName.startsWith(mixinPackage)
                ? mixinClassName.substring(mixinPackage.length())
                : mixinClassName;
        return CompatGate.shouldApply(relative, id -> net.vulkanmod.loader.Loader.earlyMod(id).isPresent(), net.vulkanmod.loader.Loader.NAME);
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        //2026-12-21: Spell Blade Next's afterimage handler, merged into LevelRenderer before this carrier, gets the Magus scan gate
        if (mixinClassName.endsWith(".spellbladenext.MagusScanCarrierMixin")) {
            int gated = MergedHandlerGate.gate(targetClass, MergedHandlerGate.SPELLBLADE_MIXIN, MergedHandlerGate.SPELLBLADE_HANDLER,
                    MergedHandlerGate.SPELLBLADE_GATE);
            org.slf4j.LoggerFactory.getLogger("vulkanfix").info("[vulkanfix] Spell Blade Next's Magus afterimage handler gated: {} method(s)", gated);
        }
        //2026-12-21: More Mob Variants' NBT writes in its renderer hooks (merged into the renderers) and in its own layers
        if (mixinClassName.endsWith(".mobvariants.RendererNbtCarrierMixin") || mixinClassName.endsWith(".mobvariants.LayerNbtCarrierMixin")) {
            boolean own = mixinClassName.endsWith(".LayerNbtCarrierMixin");
            int rewritten = MergedHandlerGate.redirectNbtCalls(targetClass,
                    own ? m -> true : MergedHandlerGate.mergedFromPackage(MergedHandlerGate.MOB_VARIANTS_MIXINS), MobVariantNbt.OWNER);
            org.slf4j.LoggerFactory.getLogger("vulkanfix").info("[vulkanfix] More Mob Variants' NBT writes in {}: {} call(s)", targetClassName, rewritten);
        }
    }
}
