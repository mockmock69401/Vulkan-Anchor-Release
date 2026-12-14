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

/**
 * 2026-12-13: a proxy glTexImage2D only asks whether a size fits (UniversalCraft's maximum texture size probe), it uploads nothing.
 * 1.21.1: its own GL_PROXY_TEXTURE_2D answer (proxyImage2D, the device's limit per level), now for every proxy target.
 */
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
    void aProxyNeverAskedAnswersZero() {
        assertEquals(0, GlTexture.getTexLevelParameter(GL13.GL_PROXY_TEXTURE_CUBE_MAP, 7, GL11.GL_TEXTURE_WIDTH));
    }

    @Test
    void theUploadReturnsBeforeTheBoundTexture() throws Exception {
        String s = Files.readString(Path.of("src/main/java/net/vulkanmod/gl/GlTexture.java")).replace("\r\n", "\n");
        int proxy = s.indexOf("if (isProxyTarget(target)) {\n            proxyImage2D(");
        int bound = s.indexOf("boundTexture.allocateIfNeeded(width, height, internalFormat, type);");
        assertTrue(proxy > 0 && proxy < bound, "the proxy check comes before the bound texture is reallocated");
        String facade = Files.readString(Path.of("src/main/java/net/vulkanmod/mixin/compatibility/gl/GL11FacadeM.java"));
        assertTrue(facade.contains("GlTexture.isProxyTarget(target) ? net.vulkanmod.gl.GlTexture.getTexLevelParameter(target, level, pname) : 0"));
    }
}
