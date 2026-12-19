package net.vulkanmod.gl;

import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 2026-10-30 (audit): glTexSubImage2D through _texSubImage2D (BMC5 Wakes fix) reads the caller's pixel size and keeps the mip level. */
class GlTextureUploadTest {

    @Test
    void theClientPixelSizeFollowsFormatAndType() {
        assertEquals(3, GlTexture.sourcePixelSize(GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, 4));
        assertEquals(4, GlTexture.sourcePixelSize(GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 4));
        assertEquals(4, GlTexture.sourcePixelSize(GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, 4));
        assertEquals(1, GlTexture.sourcePixelSize(GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, 4));
        assertEquals(16, GlTexture.sourcePixelSize(GL11.GL_RGBA, GL11.GL_FLOAT, 4));
        assertEquals(8, GlTexture.sourcePixelSize(GL11.GL_RGBA, GL30.GL_HALF_FLOAT, 4));
        assertEquals(4, GlTexture.sourcePixelSize(0x1234, GL11.GL_UNSIGNED_BYTE, 4), "unknown: the image's size");
    }

    @Test
    void theMipLevelReachesTheCopy() throws Exception {
        String s = Files.readString(Path.of("src/main/java/net/vulkanmod/gl/GlTexture.java"));
        assertTrue(s.contains("this.vulkanImage.uploadSubTextureAsync(level, width, height"));
        assertFalse(s.contains("uploadSubTextureAsync(0, width, height"));
        assertFalse(s.contains("getByteBuffer(width, height, boundTexture.vulkanImage.formatSize"));
    }

    // 2026-12-19 (audit): each BGRA type has its own order in memory, and a PBO offset is the buffer's position
    @Test
    void bgraPixelsBecomeRgbaByTheirTypeAndFromTheBuffersPosition() {
        java.nio.ByteBuffer in = org.lwjgl.system.MemoryUtil.memAlloc(8);
        try {
            in.put(new byte[]{9, 9, 9, 9, 1, 2, 3, 4}).position(4);
            assertEquals(java.util.List.of(3, 2, 1, 4), converted(GlUtil.BGRAtoRGBA_buffer(in, GL11.GL_UNSIGNED_BYTE)), "B G R A");
            assertEquals(java.util.List.of(3, 2, 1, 4), converted(GlUtil.BGRAtoRGBA_buffer(in, GL12.GL_UNSIGNED_INT_8_8_8_8_REV)), "B G R A");
            assertEquals(java.util.List.of(2, 3, 4, 1), converted(GlUtil.BGRAtoRGBA_buffer(in, GL12.GL_UNSIGNED_INT_8_8_8_8)), "A R G B");
            in.position(5);
            assertEquals(java.util.List.of(2, 3, 4, 255), converted(GlUtil.RGBtoRGBA_buffer(in)));
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(in);
        }
    }

    private static java.util.List<Integer> converted(java.nio.ByteBuffer out) {
        try {
            assertEquals(4, out.remaining());
            return java.util.List.of(out.get(0) & 0xFF, out.get(1) & 0xFF, out.get(2) & 0xFF, out.get(3) & 0xFF);
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(out);
        }
    }
}
