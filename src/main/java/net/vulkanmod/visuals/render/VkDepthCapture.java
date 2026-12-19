package net.vulkanmod.visuals.render;

import net.vulkanmod.visuals.vk.DeferredFree;
import net.vulkanmod.visuals.vk.LooseUniformWriter;
import net.vulkanmod.visuals.vk.VkBindings;
import net.vulkanmod.visuals.vk.VkComputeProgram;
import net.vulkanmod.visuals.vk.VkFrames;
import net.vulkanmod.visuals.vk.VkGpuBuffer;
import net.vulkanmod.visuals.vk.VkImage2D;
import net.vulkanmod.visuals.vk.VkSamplers;
import org.joml.Matrix4fc;
import org.lwjgl.vulkan.VkCommandBuffer;

import static org.lwjgl.vulkan.VK10.*;

/**
 * Vanilla's main depth right before and right after its translucent terrain (design 2026-10-11 P7e-1 3.2), copied by a
 * compute pass (depth_capture.comp) into R32F images the lighting pass compares: where they differ a translucent surface
 * lies over an opaque one. Entities and block entities are drawn before the first copy, particles and clouds after the
 * second. The pair counts only when both were taken in this frame at the main target's size. 2026-10-29: with the AFTER depth the
 * main colour too (colour_capture.comp, captureColour), which the composite compares with the final colour to find what was
 * drawn over the translucent terrain afterwards (rain and snow particles) and leave it unreflected. 2026-12-04: TERRAIN, the main depth
 * right after the opaque terrain (before the entities), while the Anime Nether's lava look runs: its shore (netherlook.glsl) reads it so
 * that a mob or a particle over the lava is never taken for a bank. 2026-12-16: the scene depth (scene_depth.comp, sceneDepth), the main
 * depth the post passes read, which looks through a mod's overlay drawn over the world after the translucent terrain.
 */
public final class VkDepthCapture {
    static final int FORMAT = VK_FORMAT_R32_SFLOAT;
    static final int COLOUR_FORMAT = VK_FORMAT_R8G8B8A8_UNORM;
    public static final int BEFORE = 0, AFTER = 1, TERRAIN = 2;
    private static final int DST = 0, SRC = 1;
    /** scene_depth.comp's bindings and its uniform. */
    static final int SCENE_MAIN = 1, SCENE_AFTER = 2, SCENE_TERRAIN_LIGHT = 3, SCENE_OVERLAY_GROUPS = 4, SCENE_INV_PROJ = 0;
    /** 2026-12-19: overlay.comp's dispatch size, written by the scene depth pass (0 groups while it looks through no overlay). */
    private final VkGpuBuffer overlayGroups;

    /** The frame each copy was taken in. */
    static final class Serials {
        private final long[] taken = {Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE};

        void taken(int slot, long serial) {
            this.taken[slot] = serial;
        }

        boolean both(long serial) {
            return this.taken[BEFORE] == serial && this.taken[AFTER] == serial;
        }

        boolean has(int slot, long serial) {
            return this.taken[slot] == serial;
        }

        void clear() {
            java.util.Arrays.fill(this.taken, Long.MIN_VALUE);
        }
    }

    private final DeferredFree deferred;
    private final VkComputeProgram program;
    private final VkComputeProgram colourProgram;
    private final VkComputeProgram sceneProgram;
    private final LooseUniformWriter sceneUniforms;
    private final long nearest;
    private final Serials serials = new Serials();
    private VkImage2D before, after, terrain, colourAfter, scene;
    private long colourSerial = Long.MIN_VALUE;
    private int width, height;

    public VkDepthCapture(DeferredFree deferred) {
        this.deferred = deferred;
        VkComputeProgram program = null, colourProgram = null, sceneProgram = null;
        LooseUniformWriter sceneUniforms;
        long nearest = 0;
        VkGpuBuffer overlayGroups;
        try {
            program = VkComputeProgram.of("postDepthCapture");
            if (program.meta().pushSize() != 0) throw new IllegalStateException("postDepthCapture: expected no loose uniforms");
            colourProgram = VkComputeProgram.of("postColourCapture");
            sceneProgram = VkComputeProgram.of("postSceneDepth");
            sceneUniforms = new LooseUniformWriter(sceneProgram.meta());
            if (sceneUniforms.inUniformBuffer()) throw new IllegalStateException("postSceneDepth: expected its uniform in push constants");
            nearest = VkSamplers.nearestClamp();
            overlayGroups = VkGpuBuffer.device(16, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_INDIRECT_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT);
        } catch (RuntimeException | LinkageError e) {
            if (program != null) program.free();
            if (colourProgram != null) colourProgram.free();
            if (sceneProgram != null) sceneProgram.free();
            if (nearest != 0) VkSamplers.free(nearest);
            throw e;
        }
        this.program = program;
        this.colourProgram = colourProgram;
        this.sceneProgram = sceneProgram;
        this.sceneUniforms = sceneUniforms;
        this.nearest = nearest;
        this.overlayGroups = overlayGroups;
    }

    /** Recreates the images at a new size; the old ones are freed once the frames that may use them have completed. */
    public void ensureSize(int width, int height) {
        if (this.before != null && this.width == width && this.height == height) return;
        if (this.before != null) {
            VkImage2D oldBefore = this.before, oldAfter = this.after, oldTerrain = this.terrain, oldColour = this.colourAfter, oldScene = this.scene;
            this.deferred.retire(() -> {
                oldBefore.free();
                oldAfter.free();
                oldTerrain.free();
                oldColour.free();
                oldScene.free();
            }, VkFrames.serial());
            this.before = null;
            this.after = null;
            this.terrain = null;
            this.colourAfter = null;
            this.scene = null;
        }
        this.colourSerial = Long.MIN_VALUE;
        this.serials.clear();
        int usage = VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT;
        VkImage2D before = VkImage2D.create(FORMAT, width, height, 1, usage);
        VkImage2D after = null, terrain = null, colour = null, scene;
        try {
            after = VkImage2D.create(FORMAT, width, height, 1, usage);
            terrain = VkImage2D.create(FORMAT, width, height, 1, usage);
            colour = VkImage2D.create(COLOUR_FORMAT, width, height, 1, usage);
            scene = VkImage2D.create(FORMAT, width, height, 1, usage);
        } catch (RuntimeException e) {
            before.free();
            if (after != null) after.free();
            if (terrain != null) terrain.free();
            if (colour != null) colour.free();
            throw e;
        }
        this.before = before;
        this.after = after;
        this.terrain = terrain;
        this.colourAfter = colour;
        this.scene = scene;
        this.width = width;
        this.height = height;
    }

    /**
     * Outside a render pass, after ensureSize, with the main depth readable by compute: copies it into slot's image, left
     * readable by the lighting pass. Last frame's lighting pass read the image; the copy rewrites it whole.
     */
    public void capture(VkCommandBuffer cmd, int slot, long mainDepthView) {
        VkImage2D image = this.image(slot);
        image.transitionFromUndefined(cmd, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_ACCESS_SHADER_WRITE_BIT);
        this.program.dispatchWithPush(cmd, new VkBindings().storageImage(DST, image.view()).sampledView(SRC, mainDepthView, this.nearest), null,
                (this.width + 7) / 8, (this.height + 7) / 8, 1);
        image.transition(cmd, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
        this.serials.taken(slot, VkFrames.serial());
    }

    /**
     * 2026-10-29: with the AFTER depth, outside a render pass, the main colour readable by compute: copies it into the colour image,
     * left readable by the composite.
     */
    public void captureColour(VkCommandBuffer cmd, long mainColourView) {
        this.colourAfter.transitionFromUndefined(cmd, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_ACCESS_SHADER_WRITE_BIT);
        this.colourProgram.dispatchWithPush(cmd, new VkBindings().storageImage(DST, this.colourAfter.view()).sampledView(SRC, mainColourView, this.nearest),
                null, (this.width + 7) / 8, (this.height + 7) / 8, 1);
        this.colourAfter.transition(cmd, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
        this.colourSerial = VkFrames.serial();
    }

    /**
     * 2026-12-16: with both copies taken this frame, outside a render pass, the main depth and the terrain light (terrainLightView, in
     * the general layout) readable by compute: the scene depth (scene_depth.comp), the main depth except where a mod's overlay drawn
     * after the translucent terrain covers terrain, which reads the depth after the translucent terrain. Its view, readable by the
     * post passes.
     */
    public long sceneDepth(VkCommandBuffer cmd, long mainDepthView, long terrainLightView, Matrix4fc invVanillaProj) {
        this.scene.transitionFromUndefined(cmd, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_ACCESS_SHADER_WRITE_BIT);
        this.sceneUniforms.putMat4(SCENE_INV_PROJ, invVanillaProj);
        //The last frame's dispatch read it
        barrier(cmd, VK_PIPELINE_STAGE_DRAW_INDIRECT_BIT, 0, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT);
        vkCmdFillBuffer(cmd, this.overlayGroups.handle(), 0, VK_WHOLE_SIZE, 0);
        barrier(cmd, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT);
        this.sceneProgram.dispatchWithPush(cmd, new VkBindings().storageImage(DST, this.scene.view()).sampledView(SCENE_MAIN, mainDepthView, this.nearest)
                        .sampledView(SCENE_AFTER, this.after.sampledView(), this.nearest).storageImage(SCENE_TERRAIN_LIGHT, terrainLightView)
                        .storage(SCENE_OVERLAY_GROUPS, this.overlayGroups),
                this.sceneUniforms.buffer(), (this.width + 7) / 8, (this.height + 7) / 8, 1);
        this.scene.transition(cmd, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
        barrier(cmd, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_DRAW_INDIRECT_BIT, VK_ACCESS_INDIRECT_COMMAND_READ_BIT);
        return this.scene.sampledView();
    }

    /** overlay.comp's vkCmdDispatchIndirect arguments, after sceneDepth. */
    public VkGpuBuffer overlayGroups() {
        return this.overlayGroups;
    }

    private static void barrier(VkCommandBuffer cmd, int srcStage, int srcAccess, int dstStage, int dstAccess) {
        try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
            org.lwjgl.vulkan.VkMemoryBarrier.Buffer b = org.lwjgl.vulkan.VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(srcAccess)
                    .dstAccessMask(dstAccess);
            vkCmdPipelineBarrier(cmd, srcStage, dstStage, 0, b, null, null);
        }
    }

    /** The colour copy's view when it was taken in this frame at this size, else 0. */
    public long colourAfter(long serial, int width, int height) {
        return this.colourAfter != null && this.width == width && this.height == height && this.colourSerial == serial ? this.colourAfter.sampledView() : 0;
    }

    /** 2026-12-04: the TERRAIN copy's view when it was taken in this frame at this size, else 0. */
    public long terrain(long serial, int width, int height) {
        return this.terrain != null && this.width == width && this.height == height && this.serials.has(TERRAIN, serial)
                ? this.terrain.sampledView() : 0;
    }

    /** Both copies were taken in this frame at this size, so the lighting pass may read them. */
    public boolean captured(long serial, int width, int height) {
        return this.before != null && this.width == width && this.height == height && this.serials.both(serial);
    }

    public VkImage2D image(int slot) {
        return slot == BEFORE ? this.before : slot == AFTER ? this.after : this.terrain;
    }

    /** Call when a frame starts recording: transitions of a dropped frame are undone. */
    public void tick() {
        if (this.before == null) return;
        this.before.tick();
        this.after.tick();
        this.terrain.tick();
        this.colourAfter.tick();
        this.scene.tick();
    }

    /** Only once no submitted frame can still use it. */
    public void free() {
        this.program.free();
        this.colourProgram.free();
        this.sceneProgram.free();
        this.overlayGroups.free();
        VkSamplers.free(this.nearest);
        if (this.before != null) {
            this.before.free();
            this.after.free();
            this.terrain.free();
            this.colourAfter.free();
            this.scene.free();
        }
        this.before = null;
        this.after = null;
        this.terrain = null;
        this.colourAfter = null;
        this.scene = null;
    }
}
