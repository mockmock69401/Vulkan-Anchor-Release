package net.vulkanmod.gl;

import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 2026-12-13: a proxy glTexImage2D only asks whether a size fits (UniversalCraft's maximum texture size probe), it uploads nothing. */
class GlProxyTextureTest {

    @Test
    void proxyTargetsAreKnown() {
        assertTrue(GlTexture.isProxyTarget(GL11.GL_PROXY_TEXTURE_2D));
        assertTrue(GlTexture.isProxyTarget(GL11.GL_PROXY_TEXTURE_1D));
        assertTrue(GlTexture.isProxyTarget(GL12.GL_PROXY_TEXTURE_3D));
        assertTrue(GlTexture.isProxyTarget(GL30.GL_PROXY_TEXTURE_2D_ARRAY));
        assertTrue(GlTexture.isProxyTarget(GL13.GL_PROXY_TEXTURE_CUBE_MAP));
        assertFalse(GlTexture.isProxyTarget(GL11.GL_TEXTURE_2D));
    }

    @Test
    void aSizeThatFitsIsAnsweredAndOneThatDoesNotIsZero() {
        GlTexture.recordProxy(GL11.GL_RGBA8, 32768, 32768, 16384);
        assertEquals(0, GlTexture.proxyLevelParameter(GL11.GL_TEXTURE_WIDTH));
        assertEquals(0, GlTexture.proxyLevelParameter(GL11.GL_TEXTURE_HEIGHT));

        GlTexture.recordProxy(GL11.GL_RGBA8, 16384, 8192, 16384);
        assertEquals(16384, GlTexture.proxyLevelParameter(GL11.GL_TEXTURE_WIDTH));
        assertEquals(8192, GlTexture.proxyLevelParameter(GL11.GL_TEXTURE_HEIGHT));
        assertEquals(GL11.GL_RGBA8, GlTexture.proxyLevelParameter(GL11.GL_TEXTURE_INTERNAL_FORMAT));
        assertEquals(16384, GlTexture.getTexLevelParameter(GL11.GL_PROXY_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH));
    }

    @Test
    void theUploadReturnsBeforeTheBoundTexture() throws Exception {
        String s = Files.readString(Path.of("src/main/java/net/vulkanmod/gl/GlTexture.java")).replace("\r\n", "\n");
        int proxy = s.indexOf("if (proxyTexImage(target, internalFormat, width, height))");
        int bound = s.indexOf("boundTexture.allocateIfNeeded(width, height, internalFormat, type);");
        assertTrue(proxy > 0 && proxy < bound, "the proxy check comes before the bound texture is reallocated");
    }
}
