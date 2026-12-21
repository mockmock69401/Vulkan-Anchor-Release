package net.vulkanmod.compat.create;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.vulkanmod.Initializer;
import net.vulkanmod.interfaces.FixedBuffersAccess;
import net.vulkanmod.mixin.render.RenderSystemAccessor;
import net.vulkanmod.vulkan.Drawer;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.VRenderSystem;
import net.vulkanmod.vulkan.memory.AutoIndexBuffer;
import net.vulkanmod.vulkan.memory.MemoryTypes;
import net.vulkanmod.vulkan.memory.VertexBuffer;
import net.vulkanmod.vulkan.shader.GraphicsPipeline;
import net.vulkanmod.vulkan.shader.Pipeline;
import net.vulkanmod.vulkan.texture.VTextureSelector;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static org.lwjgl.vulkan.VK10.*;

/**
 * PROTOTYPE (2026-12-21, Prominence II's Create villages): with Flywheel's backend off, Ponder's ShadeSeparatingSuperByteBuffer
 * transforms every vertex of every rotating part on the CPU each frame (about 10 MB). Here a part drawn into the level's solid,
 * cutout or cutout-mipped batch is kept as one instance instead (its matrices, colour, light and the light directions), its template
 * mesh uploaded once, and the batch's end draws each template once for all its instances (instanced_block.vsh does renderInto's
 * per-vertex work). Calls this does not take (level light, scrolling UVs, a shader pack, other consumers) run as before.
 */
public final class CreateInstancing {
    /** Instance layout (instanced_block.vsh locations 6..15): model mat4, normal columns + light 0, tint, light 1 + diffuse, light. */
    static final int STRIDE = 152;
    private static final int F4 = VK_FORMAT_R32G32B32A32_SFLOAT;
    private static final int[] FORMATS = {F4, F4, F4, F4, F4, F4, F4, F4, F4, VK_FORMAT_R32G32_SINT};
    private static final int[] OFFSETS = {0, 16, 32, 48, 64, 80, 96, 112, 128, 144};

    private static final int TEMPLATE_STRIDE = 36;
    private static final int TEMPLATE_BUFFER_BYTES = 48 << 20;

    private static final boolean STATS = Boolean.getBoolean("vulkanmod.dev.createStats");

    private CreateInstancing() {
    }

    /** One buffer (an sbb) uploaded: where its vertices are, and this batch's instances. */
    private static final class Mesh {
        final long offset;
        final int vertexCount;
        ByteBuffer instances = MemoryUtil.memAlloc(STRIDE * 16);
        int count;
        RenderType renderType;

        Mesh(long offset, int vertexCount) {
            this.offset = offset;
            this.vertexCount = vertexCount;
        }
    }

    private static final Mesh UNSUPPORTED = new Mesh(-1, 0);

    private static final Map<Object, Mesh> MESHES = new WeakHashMap<>();
    private static final Map<RenderType, List<Mesh>> PENDING = new IdentityHashMap<>();
    private static final Map<RenderType, GraphicsPipeline> PIPELINES = new IdentityHashMap<>();
    private static MultiBufferSource.BufferSource mainSource;
    private static VertexBuffer templateBuffer;
    private static boolean broken;

    private static Class<?> sbbClass;
    private static Field templateField, spriteShiftField, dataField, vertexCountField;
    private static MethodHandle reset, shaderPackInUse;

    private static final Matrix4f MODEL = new Matrix4f();
    private static final Matrix3f NORMAL = new Matrix3f();
    private static final Vector3f L0 = new Vector3f(), L1 = new Vector3f();

    //Stats (-Dvulkanmod.dev.createStats=true): calls and vertices taken / left, per 5 s
    private static long statTaken, statTakenVerts, statLeft, statLeftVerts, statLevelLight, statShift, statConsumer, statPack, statInstancesDrawn,
            statDraws;
    private static long statSince;
    private static final java.util.Set<String> SEEN = new java.util.HashSet<>();

    /**
     * ShadeSeparatingSuperByteBuffer.renderInto at its head: true when this keeps the call as an instance (the caller then resets
     * the buffer and returns, as renderInto does after its loop).
     */
    public static boolean record(Object sbb, PoseStack input, VertexConsumer consumer, int[] shadeSwap, PoseStack transforms,
                                 float r, float g, float b, float a, boolean disableDiffuse, boolean hasCustomLight, int packedLight,
                                 boolean useLevelLight, boolean invertFakeDiffuseNormal) {
        if (broken || !Initializer.CONFIG.createInstancing || !RenderSystem.isOnRenderThread()) return false;
        try {
            RenderType rt = renderTypeOf(consumer);
            if (rt == null) {
                if (STATS) {
                    statConsumer++;
                    if (SEEN.add(consumer.getClass().getName()) && SEEN.size() < 20) {
                        Initializer.LOGGER.info("[CreateInstancing] consumer not taken: {}", consumer.getClass().getName());
                    }
                }
                return false;
            }
            if (useLevelLight) {
                if (STATS) statLevelLight++;
                return false;
            }
            init(sbb.getClass());
            if (spriteShiftField.get(sbb) != null) {
                if (STATS) statShift++;
                return false;
            }
            if (net.vulkanmod.visuals.shaderpack.PackEntityCapture.capturing()) {
                if (STATS) statPack++;
                return false;
            }
            Mesh mesh = MESHES.get(sbb);
            if (mesh == null) {
                mesh = upload(templateField.get(sbb), shadeSwap);
                MESHES.put(sbb, mesh);
            }
            if (mesh == UNSUPPORTED || (mesh.count > 0 && mesh.renderType != rt)) return false;

            boolean applyDiffuse = !disableDiffuse && !(boolean) shaderPackInUse.invokeExact();
            if (mesh.count == 0) {
                mesh.renderType = rt;
                PENDING.computeIfAbsent(rt, k -> new ArrayList<>()).add(mesh);
            }
            write(mesh, input, transforms, r, g, b, a, applyDiffuse, hasCustomLight, packedLight, invertFakeDiffuseNormal);
            Object ignored = reset.invoke(sbb);
            if (STATS) {
                statTaken++;
                statTakenVerts += mesh.vertexCount;
            }
            return true;
        } catch (Throwable t) {
            broken = true;
            Initializer.LOGGER.error("Create instancing is off: it failed", t);
            return false;
        }
    }

    /** A call left to the CPU loop (stats only). */
    public static void left(int vertexCount) {
        if (STATS) {
            statLeft++;
            statLeftVerts += vertexCount;
        }
    }

    /**
     * The level's solid, cutout or cutout-mipped batch this consumer writes, or null: in 1.20.1 those are not fixed buffers, so a
     * part's consumer is the main source's shared builder while it holds one of them (lastState), and the batch ends at the next
     * getBuffer of another type (RenderType.end, where flush draws its instances).
     */
    private static RenderType renderTypeOf(VertexConsumer consumer) {
        if (!(consumer instanceof BufferBuilder)) return null;
        MultiBufferSource.BufferSource source = Minecraft.getInstance().renderBuffers().bufferSource();
        mainSource = source;
        FixedBuffersAccess access = (FixedBuffersAccess) source;
        //vanilla's source: its shared builder; a mod's subclass (ImmediatelyFast's BatchableBufferSource: a builder per type) sets
        // lastState to the type of the builder it hands out as well
        if (source.getClass() == MultiBufferSource.BufferSource.class && consumer != access.vulkanmod$builder()) return null;
        RenderType rt = access.vulkanmod$lastState().orElse(null);
        return rt == RenderType.solid() || rt == RenderType.cutout() || rt == RenderType.cutoutMipped() ? rt : null;
    }

    private static void init(Class<?> cls) throws ReflectiveOperationException {
        if (cls == sbbClass) return;
        templateField = field(cls, "template");
        spriteShiftField = field(cls, "spriteShiftFunc");
        Class<?> templateClass = templateField.getType();
        dataField = field(templateClass, "data");
        vertexCountField = field(templateClass, "vertexCount");
        MethodHandle h = MethodHandles.lookup().unreflect(cls.getMethod("reset"));
        reset = h.asType(MethodType.methodType(Object.class, Object.class));
        Class<?> helper = Class.forName("dev.engine_room.flywheel.lib.util.ShadersModHelper", true, cls.getClassLoader());
        shaderPackInUse = MethodHandles.lookup().unreflect(helper.getMethod("isShaderPackInUse"))
                .asType(MethodType.methodType(boolean.class));
        sbbClass = cls;
    }

    private static Field field(Class<?> cls, String name) throws NoSuchFieldException {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(cls.getName() + "." + name);
    }

    /** The template's vertices, the overlay's place holding whether each takes its normal's shade (renderInto's shadeSwapVertices). */
    private static Mesh upload(Object template, int[] shadeSwap) throws ReflectiveOperationException {
        int[] data = (int[]) dataField.get(template);
        int vc = vertexCountField.getInt(template);
        if (vc == 0 || (vc & 3) != 0 || vc > AutoIndexBuffer.QUAD_U16_MAX_VERTEX_COUNT) return UNSUPPORTED;
        if (templateBuffer == null) templateBuffer = new VertexBuffer(TEMPLATE_BUFFER_BYTES, MemoryTypes.HOST_MEM);
        int bytes = vc * TEMPLATE_STRIDE;
        if (templateBuffer.getUsedBytes() + bytes > templateBuffer.getBufferSize()) return UNSUPPORTED;

        ByteBuffer buf = MemoryUtil.memAlloc(bytes);
        try {
            boolean shaded = true;
            int swapIndex = 0;
            int nextSwap = swapIndex < shadeSwap.length ? shadeSwap[swapIndex] : -1;
            for (int i = 0; i < vc; i++) {
                if (i == nextSwap) {
                    shaded = !shaded;
                    swapIndex++;
                    nextSwap = swapIndex < shadeSwap.length ? shadeSwap[swapIndex] : -1;
                }
                int base = i * 9;
                for (int k = 0; k < 9; k++) {
                    buf.putInt(i * TEMPLATE_STRIDE + k * 4, k == 6 ? (shaded ? 1 : 0) : data[base + k]);
                }
            }
            buf.position(0);
            templateBuffer.copyToVertexBuffer(TEMPLATE_STRIDE, vc, buf);
            return new Mesh(templateBuffer.getOffset(), vc);
        } finally {
            MemoryUtil.memFree(buf);
        }
    }

    private static void write(Mesh mesh, PoseStack input, PoseStack transforms, float r, float g, float b, float a, boolean applyDiffuse,
                              boolean hasCustomLight, int packedLight, boolean invertFakeDiffuseNormal) {
        if ((mesh.count + 1) * STRIDE > mesh.instances.capacity()) {
            mesh.instances = MemoryUtil.memRealloc(mesh.instances, mesh.instances.capacity() * 2);
        }
        //renderInto's matrices: the input's pose times the buffer's own transforms
        Matrix4f m = MODEL.set(input.last().pose()).mul(transforms.last().pose());
        Matrix3f n = NORMAL.set(input.last().normal()).mul(transforms.last().normal());
        Vector3f[] dirs = RenderSystemAccessor.getShaderLightDirections();
        Vector3f l0 = L0.set(dirs[0]).normalize();
        Vector3f l1 = L1.set(dirs[1]).normalize();

        long p = MemoryUtil.memAddress0(mesh.instances) + (long) mesh.count * STRIDE;
        m.getToAddress(p);
        MemoryUtil.memPutFloat(p + 64, n.m00());
        MemoryUtil.memPutFloat(p + 68, n.m01());
        MemoryUtil.memPutFloat(p + 72, n.m02());
        MemoryUtil.memPutFloat(p + 76, l0.x);
        MemoryUtil.memPutFloat(p + 80, n.m10());
        MemoryUtil.memPutFloat(p + 84, n.m11());
        MemoryUtil.memPutFloat(p + 88, n.m12());
        MemoryUtil.memPutFloat(p + 92, l0.y);
        MemoryUtil.memPutFloat(p + 96, n.m20());
        MemoryUtil.memPutFloat(p + 100, n.m21());
        MemoryUtil.memPutFloat(p + 104, n.m22());
        MemoryUtil.memPutFloat(p + 108, l0.z);
        MemoryUtil.memPutFloat(p + 112, r);
        MemoryUtil.memPutFloat(p + 116, g);
        MemoryUtil.memPutFloat(p + 120, b);
        MemoryUtil.memPutFloat(p + 124, a);
        MemoryUtil.memPutFloat(p + 128, l1.x);
        MemoryUtil.memPutFloat(p + 132, l1.y);
        MemoryUtil.memPutFloat(p + 136, l1.z);
        MemoryUtil.memPutFloat(p + 140, applyDiffuse ? 1f : 0f);
        MemoryUtil.memPutInt(p + 144, packedLight);
        //bit 0: the packed light is set (maxLight); bit 1: Ponder 1.0.82's invertFakeDiffuseNormal (the unshaded faces' normal points down)
        MemoryUtil.memPutInt(p + 148, (hasCustomLight ? 1 : 0) | (invertFakeDiffuseNormal ? 2 : 0));
        mesh.count++;
    }

    private static boolean inBlockEntities;

    /** WorldRenderer.renderBlockEntities starts: with createInstancingDefer, batch breaks keep the instances for later. */
    public static void beginBlockEntities() {
        inBlockEntities = true;
    }

    /** It ends: everything kept is drawn now (before the level's translucent geometry). */
    public static void endBlockEntities() {
        inBlockEntities = false;
        if (!PENDING.isEmpty()) drainAll();
    }

    /** BufferSource.endBatch() at its head: every kept instance is drawn. */
    public static void drainAll(MultiBufferSource.BufferSource source) {
        if (source != mainSource) return;
        drainAll();
    }

    private static void drainAll() {
        for (Map.Entry<RenderType, List<Mesh>> e : PENDING.entrySet()) {
            if (!e.getValue().isEmpty()) draw(e.getKey(), e.getValue());
        }
    }

    /**
     * RenderType.end at its head (a batch of this type is drawn): its instances, drawn in its render state. While the block
     * entities draw with createInstancingDefer, an opaque type's break keeps them, and a sorted (translucent) type's batch first
     * draws everything kept, so no opaque part is drawn after translucent geometry in front of it.
     */
    public static void flush(RenderType rt) {
        if (STATS) stats();
        if (PENDING.isEmpty()) return;
        if (inBlockEntities && Initializer.CONFIG.createInstancingDefer) {
            if (((net.vulkanmod.interfaces.ExtendedRenderType) rt).vulkanmod$sortsOnUpload()) drainAll();
            return;
        }
        List<Mesh> pending = PENDING.get(rt);
        if (pending != null && !pending.isEmpty()) draw(rt, pending);
    }

    private static void draw(RenderType rt, List<Mesh> pending) {
        try {
            if (Renderer.skipRendering || broken) return;
            GraphicsPipeline pipeline = pipeline(rt);
            if (pipeline == null) return;

            rt.setupRenderState();
            try {
                Renderer renderer = Renderer.getInstance();
                Drawer drawer = Renderer.getDrawer();
                VRenderSystem.setPrimitiveTopologyGL(GL11.GL_TRIANGLES);
                renderer.bindGraphicsPipeline(pipeline);
                VTextureSelector.bindShaderTextures(pipeline);
                renderer.uploadAndBindUBOs(pipeline);

                VkCommandBuffer cmd = Renderer.getCommandBuffer();
                VertexBuffer frame = drawer.getFrameVertexBuffer();
                AutoIndexBuffer quads = drawer.getQuadsIndexBuffer();
                try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                    java.nio.LongBuffer ids = stack.mallocLong(2);
                    java.nio.LongBuffer offs = stack.mallocLong(2);
                    for (Mesh mesh : pending) {
                        mesh.instances.position(0);
                        frame.copyToVertexBuffer(STRIDE, mesh.count, mesh.instances);
                        ids.put(0, templateBuffer.getId()).put(1, frame.getId());
                        offs.put(0, mesh.offset).put(1, frame.getOffset());
                        vkCmdBindVertexBuffers(cmd, 0, ids, offs);
                        quads.checkCapacity(mesh.vertexCount);
                        drawer.bindIndexBuffer(cmd, quads.getIndexBuffer());
                        vkCmdDrawIndexed(cmd, mesh.vertexCount * 3 / 2, mesh.count, 0, 0, 0);
                        if (STATS) {
                            statInstancesDrawn += mesh.count;
                            statDraws++;
                        }
                    }
                }
            } finally {
                rt.clearRenderState();
            }
        } catch (Throwable t) {
            broken = true;
            Initializer.LOGGER.error("Create instancing is off: drawing failed", t);
        } finally {
            for (Mesh mesh : pending) {
                mesh.count = 0;
                mesh.renderType = null;
            }
            pending.clear();
        }
    }

    private static GraphicsPipeline pipeline(RenderType rt) {
        GraphicsPipeline p = PIPELINES.get(rt);
        if (p != null) return p;
        String fsh = rt == RenderType.solid() ? "rendertype_solid" : rt == RenderType.cutout() ? "rendertype_cutout" : "rendertype_cutout_mipped";
        try {
            Pipeline.Builder builder = new Pipeline.Builder(DefaultVertexFormat.NEW_ENTITY, "create/instanced_block");
            builder.parseBindingsJSON();
            builder.compileShaders("create/instanced_" + fsh, resource("/assets/vulkanmod/shaders/create/instanced_block.vsh"),
                    resource("/assets/vulkanmod/shaders/minecraft/core/" + fsh + "/" + fsh + ".fsh"));
            builder.instanced(STRIDE, FORMATS, OFFSETS);
            p = builder.createGraphicsPipeline();
            PIPELINES.put(rt, p);
            Initializer.LOGGER.info("Create instancing: pipeline for {}", fsh);
            return p;
        } catch (Throwable t) {
            broken = true;
            Initializer.LOGGER.error("Create instancing is off: its pipeline failed", t);
            return null;
        }
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = CreateInstancing.class.getResourceAsStream(path)) {
            if (in == null) throw new IOException("missing " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void stats() {
        long now = System.nanoTime();
        if (statSince == 0) statSince = now;
        if (now - statSince < 5_000_000_000L) return;
        double s = (now - statSince) / 1e9;
        Initializer.LOGGER.info(String.format(
                "[CreateInstancing] per s: taken %.0f calls %.0f verts | left %.0f calls %.0f verts (consumer %.0f, levelLight %.0f, shift %.0f, pack %.0f) | drawn %.0f instances in %.0f draws | on=%s meshes=%d tbytes=%d",
                statTaken / s, statTakenVerts / s, statLeft / s, statLeftVerts / s, statConsumer / s, statLevelLight / s, statShift / s, statPack / s,
                statInstancesDrawn / s, statDraws / s, Initializer.CONFIG.createInstancing + "/defer=" + Initializer.CONFIG.createInstancingDefer, MESHES.size(),
                templateBuffer == null ? 0 : templateBuffer.getUsedBytes()));
        statTaken = statTakenVerts = statLeft = statLeftVerts = statConsumer = statLevelLight = statShift = statPack = statInstancesDrawn = statDraws = 0;
        statSince = now;
    }
}
