package net.vulkanmod.compat.opengl;

import com.mojang.blaze3d.vertex.VertexFormat;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

/** 2026-12-13: UniversalCraft's raw draws replayed (ExternalPassDraw): the indexed vertices gathered, the modes it can draw. */
class ExternalPassDrawTest {
    @Test
    void indexedVerticesAreGatheredInOrder() {
        int stride = 8;
        ByteBuffer vertices = MemoryUtil.memAlloc(4 * stride).order(ByteOrder.nativeOrder());
        for (int v = 0; v < 4; v++) for (int b = 0; b < stride; b++) vertices.put(v * stride + b, (byte) (v * 10 + b));
        //a quad as two triangles, the shared quad index pattern 0 1 2 2 3 0
        ByteBuffer indices = MemoryUtil.memAlloc(6 * 2).order(ByteOrder.nativeOrder());
        short[] pattern = {0, 1, 2, 2, 3, 0};
        for (int i = 0; i < 6; i++) indices.putShort(i * 2, pattern[i]);
        ByteBuffer out = ExternalPassDraw.gather(vertices, stride, indices, GL11.GL_UNSIGNED_SHORT, 0, 6);
        try {
            assertNotNull(out);
            for (int i = 0; i < 6; i++) assertEquals((byte) (pattern[i] * 10 + 3), out.get(i * stride + 3), "vertex " + i);
            //an offset into the index buffer, in bytes
            ByteBuffer tail = ExternalPassDraw.gather(vertices, stride, indices, GL11.GL_UNSIGNED_SHORT, 6, 3);
            assertNotNull(tail);
            assertEquals((byte) 23, tail.get(3));
            MemoryUtil.memFree(tail);
            //an index past the vertices, a range past the indices, an unknown type: nothing
            indices.putShort(0, (short) 9);
            assertNull(ExternalPassDraw.gather(vertices, stride, indices, GL11.GL_UNSIGNED_SHORT, 0, 6));
            assertNull(ExternalPassDraw.gather(vertices, stride, indices, GL11.GL_UNSIGNED_SHORT, 4, 6));
            assertNull(ExternalPassDraw.gather(vertices, stride, indices, GL11.GL_FLOAT, 0, 1));
        } finally {
            if (out != null) MemoryUtil.memFree(out);
            MemoryUtil.memFree(vertices);
            MemoryUtil.memFree(indices);
        }
    }

    @Test
    void theTriangleModesAreReplayed() {
        assertEquals(VertexFormat.Mode.TRIANGLES, ExternalPassDraw.mode(GL11.GL_TRIANGLES));
        assertEquals(VertexFormat.Mode.TRIANGLE_STRIP, ExternalPassDraw.mode(GL11.GL_TRIANGLE_STRIP));
        assertEquals(VertexFormat.Mode.TRIANGLE_FAN, ExternalPassDraw.mode(GL11.GL_TRIANGLE_FAN));
        assertNull(ExternalPassDraw.mode(GL11.GL_LINES), "vanilla's lines need their own layout");
        assertEquals(2, ExternalPassDraw.indexBytes(GL11.GL_UNSIGNED_SHORT));
        assertEquals(4, ExternalPassDraw.indexBytes(GL11.GL_UNSIGNED_INT));
        assertFalse(ExternalPassDraw.fromRenderPass(), "a draw from anywhere else is not replayed");
    }
}
