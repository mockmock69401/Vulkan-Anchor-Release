package net.vulkanmod.interfaces;

import net.vulkanmod.render.vertex.TerrainRenderType;

public interface ExtendedRenderType {

    TerrainRenderType getTerrainRenderType();

    /** Whether the type sorts its quads before drawing (the translucent ones). */
    boolean vulkanmod$sortsOnUpload();
}

