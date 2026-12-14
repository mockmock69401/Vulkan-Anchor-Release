package net.vulkanmod.visuals.dh;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiCustomRenderRegister;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.enums.config.EDhApiDepthDirection;
import com.seibel.distanthorizons.api.enums.config.EDhApiDepthRange;
import com.seibel.distanthorizons.api.enums.config.EDhApiRenderingApi;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiGenericObjectVertexBufferContainer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class DhRenderDefinitionTest {
    private final DhRenderDefinition def = new DhRenderDefinition();

    @Test
    void identity() {
        assertEquals("VulkanMod", this.def.getName());
        //DH on 1.20.1 hard-codes Minecraft's API as OpenGL and rejects any other
        assertEquals(EDhApiRenderingApi.OPEN_GL, this.def.getRenderApi());
        assertFalse(this.def.isNativeRenderer());
    }

    @Test
    void depthAsDhBuildsItsProjection() {
        assertEquals(EDhApiDepthDirection.FORWARD_Z, this.def.getDepthDirection());
        assertEquals(EDhApiDepthRange.NEG_ONE_TO_POS_ONE, this.def.getDepthRange());
    }

    @Test
    void everyRendererIsThere() {
        assertNotNull(this.def.getMetaRenderer());
        assertNotNull(this.def.getTerrainRenderer());
        assertNotNull(this.def.getSsaoRenderer());
        assertNotNull(this.def.getFogRenderer());
        assertNotNull(this.def.getFarFadeRenderer());
        assertNotNull(this.def.getAntiAliasRenderer());
        assertNotNull(this.def.getDebugWireframeRenderer());
        assertNotNull(this.def.getVanillaFadeRenderer());
        assertNotNull(this.def.getTestTriangleRenderer());
        assertNotNull(this.def.getGenericRenderer());
        assertInstanceOf(DhTerrain.class, this.def.getTerrainRenderer());
    }

    @Test
    void theNoOpRenderersAcceptCalls() throws Exception {
        this.def.getMetaRenderer().runRenderPassSetup(null);
        this.def.getMetaRenderer().copyToMcTexture(null);
        //DH 3.3.5 to 3.4.0's terrain call, and DH 3.4.1's per pass
        ((DhTerrain) this.def.getTerrainRenderer()).render(null, true, null);
        for (EDhApiTerrainRenderPass pass : EDhApiTerrainRenderPass.values()) this.def.getTerrainRenderer().render(null, pass, null);
        this.def.getFogRenderer().render(null, null);
        //DH 3.4.1's generic calls, and DH 3.3.5 to 3.4.0's render (not in DH 3.4.1's interface)
        this.def.getGenericRenderer().preRender(null);
        this.def.getGenericRenderer().render(null, (IDhApiRenderableBoxGroup) null);
        this.def.getGenericRenderer().postRender(null);
        java.lang.reflect.Method older = this.def.getGenericRenderer().getClass().getMethod("render", DhApiRenderParam.class,
                IDhApiCustomRenderRegister.class, boolean.class);
        older.setAccessible(true);
        older.invoke(this.def.getGenericRenderer(), null, null, false);
        this.def.getGenericRenderer().close();
    }

    @Test
    void factories() {
        DhContainerUniform uniform = (DhContainerUniform) this.def.createLodContainerUniformWrapper();
        assertFalse(uniform.valid());
        uniform.close();
        IDhApiGenericObjectVertexBufferContainer generic = this.def.createGenericObjectVboContainer();
        assertSame(IDhApiGenericObjectVertexBufferContainer.EState.NEW, generic.getState());
        generic.setState(IDhApiGenericObjectVertexBufferContainer.EState.RENDER);
        assertSame(IDhApiGenericObjectVertexBufferContainer.EState.RENDER, generic.getState());
        generic.uploadDataToGpu();
        generic.close();
    }
}
