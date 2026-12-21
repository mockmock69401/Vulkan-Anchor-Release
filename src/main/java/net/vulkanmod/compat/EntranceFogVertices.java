package net.vulkanmod.compat;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.vulkanmod.visuals.config.VisualsConfig;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 2026-12-21 (Prominence II's tutorial; Experimental > Mod Compatibility): Prominent's EntranceBlockFogRenderer draws
 * the orange fog of the Vaaz entrance blocks every frame, several layers for each block within 96 blocks, each vertex written element by
 * element (position, colour, uv, overlay, light, normal, endVertex). Those calls were 16 to 21 % of the render thread in the tutorial
 * (JFR, verify-runs prom-base1), most of it the buffer stepping from one element to the next.
 *
 * <p>With the switch on, EntranceFogVertexMixin writes each vertex with one call of VertexConsumer's whole-vertex method, which the
 * buffer writes in one go (BufferBuilderM). The values are the ones the chained calls write: the position and the normal through the same
 * JOML transforms as VertexConsumer.vertex(Matrix4f, ...) and normal(Matrix3f, ...), the colour, uv, overlay and light as given.</p>
 */
public final class EntranceFogVertices {
    /** LightTexture.FULL_BRIGHT, the light the fog is written with. */
    static final int FULL_BRIGHT = 15728880;

    //Render thread only
    private static final Vector4f POS = new Vector4f();
    private static final Vector3f NORMAL = new Vector3f();

    private EntranceFogVertices() {
    }

    /** The switch (Experimental > Mod Compatibility). */
    public static boolean enabled() {
        VisualsConfig c = VisualsConfig.get();
        return c != null && c.compatEntranceFogVertices;
    }

    /** The fog's vertex at (x, y, z) in one call: what EntranceBlockFogRenderer.vertex writes through its chained calls. */
    public static void emit(VertexConsumer buffer, Matrix4f mat, Matrix3f normalMat, float x, float y, float z, float green, float alpha) {
        Vector4f p = mat.transform(POS.set(x, y, z, 1.0F));
        Vector3f n = normalMat.transform(NORMAL.set(0.0F, 0.0F, -1.0F));
        buffer.vertex(p.x(), p.y(), p.z(), 1.0F, green, 0.0F, alpha, 0.5F, 0.5F, OverlayTexture.NO_OVERLAY, FULL_BRIGHT,
                n.x(), n.y(), n.z());
    }
}
