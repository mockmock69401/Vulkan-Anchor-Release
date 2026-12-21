package dev.vulkanfix.mixin.mobvariants;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 2026-12-21: Entity.addAdditionalSaveData (protected), for MobVariantNbt's calls in place of More Mob Variants' own. */
@Mixin(Entity.class)
public interface EntityNbtAccessor {
    @Invoker("addAdditionalSaveData")
    void vulkanfix$addAdditionalSaveData(CompoundTag tag);
}
