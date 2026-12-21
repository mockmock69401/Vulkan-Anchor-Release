package net.vulkanmod.compat;

import net.vulkanmod.visuals.config.ExperimentalFeatures;
import net.vulkanmod.visuals.config.VisualsConfig;
import net.vulkanmod.visuals.config.VisualsOptionLayout;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 2026-12-21: the Prominence II fixes of Experimental > Mod Compatibility (SpellbladeMagusScan, EntranceFogVertices). */
class ProminenceCompatTest {
    @AfterEach
    void restore() {
        VisualsConfig c = VisualsConfig.get();
        c.compatEntranceFogVertices = true;
        c.compatMobVariantNbt = true;
        c.compatReactiveMusicIdle = true;
        c.compatSpellbladeMagusScan = true;
    }

    /** One whole-vertex call with the values the chained calls of EntranceBlockFogRenderer.vertex write. */
    @Test
    void fogVertexIsTheChainedVertex() {
        Matrix4f mat = new Matrix4f().translate(-410.1F, -29.2F, -1084.4F).rotateY(0.7F).scale(1.0F);
        Matrix3f normalMat = new Matrix3f().rotateY(0.7F).rotateX(-0.2F);
        List<Object[]> calls = new ArrayList<>();
        com.mojang.blaze3d.vertex.VertexConsumer buffer = (com.mojang.blaze3d.vertex.VertexConsumer) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{com.mojang.blaze3d.vertex.VertexConsumer.class}, (proxy, m, args) -> {
                    calls.add(new Object[]{m.getName(), args});
                    return m.getReturnType().isInstance(proxy) ? proxy : null;
                });
        EntranceFogVertices.emit(buffer, mat, normalMat, 412.0F, 30.0F, 1080.5F, 0.7F, 0.21F);
        assertEquals(1, calls.size());
        Object[] args = (Object[]) calls.get(0)[1];
        assertEquals("vertex", calls.get(0)[0]);
        assertEquals(14, args.length);
        //VertexConsumer.vertex(Matrix4f, x, y, z) and normal(Matrix3f, x, y, z) of 1.20.1
        Vector4f p = mat.transform(new Vector4f(412.0F, 30.0F, 1080.5F, 1.0F));
        Vector3f n = normalMat.transform(new Vector3f(0.0F, 0.0F, -1.0F));
        Object[] want = {p.x(), p.y(), p.z(), 1.0F, 0.7F, 0.0F, 0.21F, 0.5F, 0.5F, 10 << 16, 15728880, n.x(), n.y(), n.z()};
        assertArrayEquals(want, args);
    }

    /** ReactiveMusic's loop sleeps only after a pass that waited for nothing (a playing song blocks for minutes). */
    @Test
    void reactiveMusicSleepsOnlyWhenIdle() {
        assertFalse(ReactiveMusicIdle.idle(0, 5_000_000L));
        assertTrue(ReactiveMusicIdle.idle(10_000_000L, 10_200_000L));
        assertFalse(ReactiveMusicIdle.idle(10_000_000L, 10_000_000L + ReactiveMusicIdle.BUSY_NANOS));
        assertFalse(ReactiveMusicIdle.idle(10_000_000L, 10_000_000L + 180_000_000_000L));
        VisualsConfig.get().compatReactiveMusicIdle = false;
        long t = System.nanoTime();
        long next = ReactiveMusicIdle.pass(t);
        assertTrue(next - t < ReactiveMusicIdle.PAUSE_NANOS, "off: no sleep");
        VisualsConfig.get().compatReactiveMusicIdle = true;
        t = System.nanoTime();
        next = ReactiveMusicIdle.pass(t);
        assertTrue(next - t >= ReactiveMusicIdle.PAUSE_NANOS / 2, "on and idle: sleeps");
    }

    @Test
    void magusSearchFindsOne() {
        assertFalse(SpellbladeMagusScan.any(List.of(), o -> true));
        assertFalse(SpellbladeMagusScan.any(List.of("a", 1, 2.0), o -> o instanceof StringBuilder));
        assertTrue(SpellbladeMagusScan.any(List.of("a", new StringBuilder(), 2.0), o -> o instanceof StringBuilder));
    }

    /** The switches are on the Experimental page's Mod Compatibility block, on by default, and do not follow the post-process. */
    @Test
    void switchesAreCompatSettings() {
        VisualsConfig defaults = new VisualsConfig();
        assertTrue(defaults.compatSpellbladeMagusScan);
        assertTrue(defaults.compatEntranceFogVertices);
        assertTrue(defaults.compatMobVariantNbt);
        assertTrue(defaults.compatReactiveMusicIdle);
        for (String key : new String[]{ExperimentalFeatures.SPELLBLADE_MAGUS_SCAN, ExperimentalFeatures.ENTRANCE_FOG_VERTICES,
                ExperimentalFeatures.MOB_VARIANT_NBT, ExperimentalFeatures.REACTIVE_MUSIC_IDLE, ExperimentalFeatures.FTB_CHUNKS_TASK_BUDGET}) {
            assertTrue(ExperimentalFeatures.isCompat(key), key);
            VisualsOptionLayout.Item item = null;
            for (VisualsOptionLayout.Page page : VisualsOptionLayout.PAGES) {
                for (VisualsOptionLayout.Block block : page.blocks()) {
                    for (VisualsOptionLayout.Item i : block.items()) if (i.key().equals(key)) item = i;
                }
            }
            assertNotNull(item, key);
            assertFalse(VisualsOptionLayout.followsMasterSwitch(item), key);
            VisualsConfig c = new VisualsConfig();
            assertEquals(1, VisualsOptionLayout.get(c, item), key);
            VisualsOptionLayout.set(c, item, 0);
            assertEquals(0, VisualsOptionLayout.get(c, item), key);
        }
        assertFalse(ExperimentalFeatures.isCompat("footprint_depth"));
    }
}
