package net.vulkanmod.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.vulkanmod.interfaces.ModelPartCubeMixed;
import net.vulkanmod.visuals.config.VisualsConfig;

/**
 * 2026-12-21 (Experimental > Mod Compatibility): Mine Cells' waving flags
 * (FlagBlockEntityRenderer, block entity "minecells:biome_banner") in Prominence II's tutorial tavern, 7 to 14 % of the render thread
 * under JFR (verify-runs prom-final3).
 *
 * <p>What is fixed here: the model, a pole and 6 (14 on the large flag) cloth segments, each segment a cube 0 deep, so 4 of its 6
 * faces have no area and rasterise nothing. The flag model's cubes (marked by the vulkanfix FlagModelMixin) are drawn without those
 * faces (CubeModel.drawnPolygons): 18 of 42 faces on a small flag, 34 of 90 on a large one. The picture is the same.</p>
 *
 * <p>What is not: most of the time JFR put under the flags was not theirs. The first flag of a frame ends the batch before it,
 * Prominent's entrance fog (entity_translucent_emissive), and that batch's quad sort is counted under the flag; the fog costs it
 * wherever it ends. Each flag also ends the previous flag's batch (entityCutout of its own texture, about 20 a frame in the tavern),
 * but grouping flags by texture in the block entity loop (tried 2026-12-21) did not lower that: between two flags in the loop there is
 * nearly always another block entity that draws nothing (OBE's baked ones, EntityCulling's hidden ones), and holding flags across
 * those at the buffer level would move them past other draws.</p>
 */
public final class MineCellsFlags {
    private MineCellsFlags() {
    }

    /** The switch (Experimental > Mod Compatibility). */
    public static boolean enabled() {
        VisualsConfig c = VisualsConfig.get();
        return c != null && c.compatMineCellsFlags;
    }

    /** FlagModelMixin: the flag model's cubes (root, the baked layer) leave out their zero-area faces while the switch is on. */
    public static void markFlatFaces(ModelPart root) {
        root.visit(new PoseStack(), (pose, path, index, cube) ->
                ((ModelPartCubeMixed) (Object) cube).getCubeModel().skipFlatFacesWhen(MineCellsFlags::enabled));
    }
}
