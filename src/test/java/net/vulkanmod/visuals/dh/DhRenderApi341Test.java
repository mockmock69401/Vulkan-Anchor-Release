package net.vulkanmod.visuals.dh;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainVertexFormat;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainContainerUniformBufferWrapper;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiVertexBufferWrapper;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3i;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 2026-12-14, DH 3.4.1: DH 3.4.1 changed its render API without a new API
 * number (an AbstractMethodError for getTextureAtlasWrapper as the world opened). The fork's definition implements both DH 3.4.1's
 * and DH 3.3.5 to 3.4.0's, and still loads where DH 3.4.1's new types are missing.
 */
class DhRenderApi341Test {
    /** The render API types only DH 3.4.1 and later have. */
    private static final Set<String> DH_341_ONLY = Set.of(
            "com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiBlockTextureAtlas",
            "com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass",
            "com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainVertexFormat");

    /** Loads DH's API and the fork's DH classes itself, as with DH 3.3.5 to 3.4.0: DH 3.4.1's new types are not there. */
    private static final class OlderDhLoader extends ClassLoader {
        OlderDhLoader() {
            super(DhRenderApi341Test.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                if (DH_341_ONLY.contains(name)) throw new ClassNotFoundException(name + " (not in DH 3.4.0)");
                if (!name.startsWith("com.seibel.") && !name.startsWith("net.vulkanmod.visuals.dh.")) return super.loadClass(name, resolve);
                Class<?> c = findLoadedClass(name);
                if (c == null) {
                    try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (in == null) throw new ClassNotFoundException(name);
                        byte[] bytes = in.readAllBytes();
                        c = defineClass(name, bytes, 0, bytes.length);
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
                if (resolve) resolveClass(c);
                return c;
            }
        }
    }

    @Test
    void theDefinitionLoadsWithOlderDh() throws Exception {
        ClassLoader older = new OlderDhLoader();
        //initialising links (verifies) the class and its renderers, as DhRegistration.install does with any DH 3.3.5 or later
        for (String name : List.of("DhRenderDefinition", "DhRenderDefinition$1", "DhRenderDefinition$2", "DhRenderDefinition$3",
                "DhRenderDefinition$4", "DhTerrain", "DhTerrain$1", "DhTerrain$2")) {
            Class<?> c = Class.forName("net.vulkanmod.visuals.dh." + name, true, older);
            assertSame(older, c.getClassLoader(), name);
        }
        //the atlas itself is DH 3.4.1's alone
        assertThrows(NoClassDefFoundError.class, () -> Class.forName("net.vulkanmod.visuals.dh.DhNoAtlas", true, older));
    }

    @Test
    void theDefinitionImplementsDh341sRenderApi() {
        assertFalse(Modifier.isAbstract(DhRenderDefinition.class.getModifiers()));
        DhRenderDefinition def = new DhRenderDefinition();
        //a no-op atlas, not null: DH's upload handler calls it
        assertSame(DhNoAtlas.get(), def.getTextureAtlasWrapper());
        def.getTextureAtlasWrapper().tryCreateOrResize(4096, 256);
        assertEquals(EDhApiTerrainVertexFormat.POS_META_COLOR_MATERIAL_NORMAL_TEXTURE, def.getTerrainVertexFormat());
        assertEquals(DhVertexFormat.BYTES, def.getTerrainVertexFormat().bytesPerVertex);
    }

    private static IDhApiVertexBufferWrapper vbo() {
        return new IDhApiVertexBufferWrapper() {
            @Override
            public void uploadVertexBuffer(java.nio.ByteBuffer buffer, int vertexCount) {
            }

            @Override
            public void uploadIndexBuffer(java.nio.ByteBuffer buffer, int indexCount) {
            }

            @Override
            public int getVertexCount() {
                return 0;
            }

            @Override
            public void close() {
            }
        };
    }

    private static IDhApiTerrainBufferContainer container(IDhApiVertexBufferWrapper[] opaque, IDhApiVertexBufferWrapper[] transparent,
                                                          IDhApiVertexBufferWrapper[] withoutSsao) {
        return new IDhApiTerrainBufferContainer() {
            @Override
            public IDhApiVertexBufferWrapper[] getVboOpaqueWrappers() {
                return opaque;
            }

            @Override
            public IDhApiVertexBufferWrapper[] getVboTransparentWrappers() {
                return transparent;
            }

            @Override
            public IDhApiVertexBufferWrapper[] getVboWithoutSsaoWrappers() {
                return withoutSsao;
            }

            @Override
            public IDhApiTerrainContainerUniformBufferWrapper getUniformContainer() {
                return null;
            }

            @Override
            public byte getDetailLevel() {
                return 0;
            }

            @Override
            public int getLodPosX() {
                return 0;
            }

            @Override
            public int getLodPosZ() {
                return 0;
            }

            @Override
            public DhApiVec3i getMinCornerBlockPos() {
                return null;
            }
        };
    }

    private static IDhApiReadOnlyList<IDhApiTerrainBufferContainer> list(IDhApiTerrainBufferContainer... items) {
        return new IDhApiReadOnlyList<>() {
            @Override
            public IDhApiTerrainBufferContainer get(int i) {
                return items[i];
            }

            @Override
            public int size() {
                return items.length;
            }
        };
    }

    @Test
    void dh341sOpaqueFrameTakesTheBuffersKeptOutOfSsaoToo() {
        IDhApiVertexBufferWrapper a = vbo(), b = vbo(), t = vbo(), n = vbo();
        IDhApiVertexBufferWrapper[] opaque = {a, b}, transparent = {t}, withoutSsao = {n};
        DhFrameCapture.Containers view = DhTerrain.viewWithoutSsao(list(container(opaque, transparent, withoutSsao), null,
                container(opaque, transparent, null)));
        assertEquals(3, view.size());
        assertArrayEquals(new Object[]{a, b, n}, view.buffers(0, true));
        assertArrayEquals(new Object[]{t}, view.buffers(0, false), "the transparent pass is DH's transparent set alone");
        assertNull(view.buffers(1, true));
        assertSame(opaque, view.buffers(2, true), "none kept out of SSAO: the opaque set as it is");
        //DH 3.3.5 to 3.4.0's view: the opaque set alone
        assertSame(opaque, DhTerrain.view(list(container(opaque, transparent, withoutSsao))).buffers(0, true));
        assertNull(DhTerrain.concat(null, new Object[0]));
        assertArrayEquals(new Object[]{n}, DhTerrain.concat(new Object[0], new Object[]{n}));
    }
}
