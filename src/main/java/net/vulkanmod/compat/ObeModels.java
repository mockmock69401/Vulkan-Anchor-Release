package net.vulkanmod.compat;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Optimised Block Entities (OBE, fr.madu59.obe) meshes chests and other block entities into the chunk, and picks each one's model
 * from its block entity (a Lootr chest's opened or unopened texture) where its VulkanMod mixin wraps BlockRenderer.renderBlock's
 * getBlockModel call. This build's BlockRenderer has no renderBlock (BuildTask takes the model through blockModel), so that wrap never
 * applied while OBE's other VulkanMod mixins did: the chest went into the chunk with OBE's default model. 2026-12-15: the chunk build calls OBE's own
 * correction, SectionMeshingUtil.getCorrectedModel(state, blockEntity, model), where OBE is installed.
 */
public final class ObeModels {
    private static final MethodHandle CORRECTED = find();

    private ObeModels() {
    }

    private static MethodHandle find() {
        try {
            Class<?> util = Class.forName("fr.madu59.obe.client.util.meshing.SectionMeshingUtil", false, ObeModels.class.getClassLoader());
            return MethodHandles.publicLookup().findStatic(util, "getCorrectedModel",
                    MethodType.methodType(BakedModel.class, BlockState.class, BlockEntity.class, BakedModel.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    /** Whether OBE's correction was found (OBE installed, the method as 1.2.16 has it). */
    public static boolean present() {
        return CORRECTED != null;
    }

    /** The model OBE meshes for the block at state with blockEntity (null: none there); the model itself without OBE. */
    public static BakedModel corrected(BlockState state, BlockEntity blockEntity, BakedModel model) {
        if (CORRECTED == null || blockEntity == null) return model;
        try {
            BakedModel corrected = (BakedModel) CORRECTED.invokeExact(state, blockEntity, model);
            return corrected != null ? corrected : model;
        } catch (Throwable t) {
            return model;
        }
    }
}
