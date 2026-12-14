package net.vulkanmod.visuals.dh;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiTerrainRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import net.vulkanmod.visuals.vk.VkFrames;

/**
 * DH's terrain renderer: keeps the containers DH hands it for the frame being recorded (DhFrameCapture); DhExtension draws them.
 * With -Dvulkanmod.dh.stats it also counts the containers for the statistics line.
 */
final class DhTerrain implements IDhApiTerrainRenderer {
    static final DhTerrain INSTANCE = new DhTerrain();

    private DhTerrain() {
    }

    /**
     * Records no draws: DH calls this from its hook in the same pass that ran its uploads, before the visuals frame records the
     * copies, so a DH buffer is drawable only in commands recorded after {@link DhStaging#flush} in the same frame (the draw goes
     * in DhExtension.recordOffscreen, after the flush). DH 3.3.5 to 3.4.0's signature (DH 3.4.1 calls the one below).
     */
    public void render(DhApiRenderParam param, boolean opaquePass, IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> containers) {
        capture(param, opaquePass, containers, false);
    }

    /**
     * 2026-12-14, DH 3.4.1: DH now calls the terrain renderer per pass, the
     * opaque pass, then the opaque buffers DH keeps out of its SSAO (once its SSAO is drawn, or right after the opaque pass), then
     * the transparent pass. The opaque frame takes both opaque sets at the opaque pass (one store per pass, as DhFrameCapture keeps
     * it), so the pass without SSAO stores nothing. Only DH 3.4.1 and later load EDhApiTerrainRenderPass (this method's body).
     */
    @Override
    public void render(DhApiRenderParam param, EDhApiTerrainRenderPass pass, IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> containers) {
        if (pass == EDhApiTerrainRenderPass.OPAQUE) capture(param, true, containers, true);
        else if (pass == EDhApiTerrainRenderPass.TRANSPARENT) capture(param, false, containers, true);
    }

    private static void capture(DhApiRenderParam param, boolean opaquePass, IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> containers,
                                boolean withoutSsaoSet) {
        if (DhRegistration.disabled() || param == null || containers == null) return;
        //Nothing is thrown into DH's hook: a failure switches DH drawing off with one warning
        try {
            DhFrameCapture.INSTANCE.store(VkFrames.serial(), param, opaquePass, withoutSsaoSet ? viewWithoutSsao(containers) : view(containers));
            if (DhStats.ENABLED && opaquePass) {
                for (int i = 0; i < containers.size(); i++) DhStats.container(containers.get(i));
            }
        } catch (RuntimeException e) {
            DhInternals.disable("DH's terrain callback failed (" + e + ")", e);
        }
    }

    /** DH 3.4.1's list: the opaque buffers are DH's opaque set and its set kept out of SSAO, in that order. */
    static DhFrameCapture.Containers viewWithoutSsao(IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> list) {
        DhFrameCapture.Containers base = view(list);
        return new DhFrameCapture.Containers() {
            @Override
            public int size() {
                return base.size();
            }

            @Override
            public Object container(int i) {
                return base.container(i);
            }

            @Override
            public Object uniform(int i) {
                return base.uniform(i);
            }

            @Override
            public Object[] buffers(int i, boolean opaquePass) {
                Object[] own = base.buffers(i, opaquePass);
                if (!opaquePass) return own;
                IDhApiTerrainBufferContainer c = list.get(i);
                return c == null ? own : concat(own, c.getVboWithoutSsaoWrappers());
            }
        };
    }

    /** a then b, either may be null or empty (null when both are). */
    static Object[] concat(Object[] a, Object[] b) {
        if (b == null || b.length == 0) return a;
        if (a == null || a.length == 0) return b;
        Object[] out = new Object[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    /** The render API's container list as DhFrameCapture reads it. */
    static DhFrameCapture.Containers view(IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> list) {
        return new DhFrameCapture.Containers() {
            @Override
            public int size() {
                return list.size();
            }

            @Override
            public Object container(int i) {
                return list.get(i);
            }

            @Override
            public Object uniform(int i) {
                IDhApiTerrainBufferContainer c = list.get(i);
                return c == null ? null : c.getUniformContainer();
            }

            @Override
            public Object[] buffers(int i, boolean opaquePass) {
                IDhApiTerrainBufferContainer c = list.get(i);
                if (c == null) return null;
                return opaquePass ? c.getVboOpaqueWrappers() : c.getVboTransparentWrappers();
            }
        };
    }
}
