package net.vulkanmod.vulkan.queue;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.vulkanmod.vulkan.Synchronization;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.memory.MemoryManager;
import net.vulkanmod.vulkan.texture.VulkanImage;
import net.vulkanmod.vulkan.util.VUtil;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static org.lwjgl.vulkan.VK10.*;

public class GraphicsQueue extends Queue {
    public static GraphicsQueue INSTANCE;

    /**
     * 2026-10-30 (audit): each thread's open recording, so another thread never takes over or ends the render thread's (the
     * deferral state was shared static fields, unsynchronised).
     */
    private static final ThreadLocal<CommandPool.CommandBuffer> CURRENT = new ThreadLocal<>();
    /**
     * 2026-10-27 (Society Sunlit Valley: FTB Chunks re-uploads its 240x240 minimap as 225 16x16 pieces several times a second,
     * each its own submit with a fence wait every 50, 5-10 ms frames while flying over new terrain): sub-image uploads made on the
     * render thread while a frame records share one command buffer, submitted before any other graphics-queue submit or fence
     * wait (the frame's own submit waits for transfers first), so the GPU still runs them before the frame's draws.
     */
    private static final ThreadLocal<Boolean> DEFERRED = ThreadLocal.withInitial(() -> false);

    /**
     * 2026-12-21: the images uploaded into each thread's open recording. One drawn earlier in the frame and not bound again after its
     * upload stayed in the transfer layout, and the frame's draws, which run after the uploads, sampled it there
     * (InvalidImageLayout at the frame's submit).
     */
    private static final ThreadLocal<ReferenceOpenHashSet<VulkanImage>> UPLOADED = ThreadLocal.withInitial(ReferenceOpenHashSet::new);

    public GraphicsQueue(MemoryStack stack, int familyIndex) {
        super(stack, familyIndex);
    }

    public void startRecording() {
        //an open deferred buffer becomes this recording's, submitted by its endRecordingAndSubmit
        if (CURRENT.get() != null && DEFERRED.get()) {
            DEFERRED.set(false);
            return;
        }
        CURRENT.set(beginCommands());
    }

    /** Before a sub-image upload: on the render thread while a frame records, opens the shared deferred buffer if none is open. */
    public void deferUploads(boolean frameRecording) {
        if (CURRENT.get() != null || !frameRecording || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread())
            return;
        CURRENT.set(beginCommands());
        DEFERRED.set(true);
    }

    /** An upload into image was recorded in commandBuffer: if that is the open recording, its submit leaves the image readable. */
    public void uploaded(VulkanImage image, CommandPool.CommandBuffer commandBuffer) {
        if (commandBuffer == CURRENT.get()) UPLOADED.get().add(image);
    }

    /** The images uploaded in the open recording and still in the transfer layout go to the shader read layout at its end. */
    private static void uploadedToShaderRead(CommandPool.CommandBuffer commandBuffer) {
        ReferenceOpenHashSet<VulkanImage> images = UPLOADED.get();
        if (images.isEmpty()) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (VulkanImage image : images) {
                if (image.getId() != VK_NULL_HANDLE && image.getCurrentLayout() == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
                    image.readOnlyLayout(stack, commandBuffer.getHandle());
            }
        }
        images.clear();
    }

    /** Submits the deferred uploads, if any were recorded on this thread (image uploads of the frame: Synchronization.addFrameUpload). */
    public void flushDeferred() {
        if (DEFERRED.get() && CURRENT.get() != null)
            endUploadsAndSubmit();
    }

    @Override
    public synchronized long submitCommands(CommandPool.CommandBuffer commandBuffer) {
        if (commandBuffer == CURRENT.get()) {
            //the open recording itself (endRecordingAndSubmit, or a layout change that took it from getCommandBuffer)
            uploadedToShaderRead(commandBuffer);
            CURRENT.remove();
            DEFERRED.set(false);
        } else {
            flushDeferred();
        }
        return super.submitCommands(commandBuffer);
    }

    public void endRecordingAndSubmit() {
        endRecordingAndSubmit(false);
    }

    /**
     * 2026-11-12 (shader roadmap session 14): ends and submits image uploads for the current frame whose recording ends with their
     * layout transitions to shader read (the animated sprites' tick, the deferred sub-image uploads; a texture read in the frame
     * takes its transition from the upload or records it in the frame): the frame's submit does not wait for them on the CPU
     * (Synchronization.addFrameUpload says why).
     */
    public void endUploadsAndSubmit() {
        endRecordingAndSubmit(true);
    }

    private void endRecordingAndSubmit(boolean frameUpload) {
        CommandPool.CommandBuffer commandBuffer = CURRENT.get();
        if (commandBuffer == null)
            return;
        long fence = submitCommands(commandBuffer);
        if (frameUpload) {
            Synchronization.INSTANCE.addFrameUpload(commandBuffer);
        } else {
            Synchronization.INSTANCE.addCommandBuffer(commandBuffer);
        }
        if (net.vulkanmod.visuals.dev.FrameRecorder.ON) net.vulkanmod.visuals.dev.FrameRecorder.add(net.vulkanmod.visuals.dev.FrameRecorder.GFX_SUBMITS, 1);

        CURRENT.remove();
    }

    public CommandPool.CommandBuffer getCommandBuffer() {
        CommandPool.CommandBuffer current = CURRENT.get();
        return current != null ? current : beginCommands();
    }

    public long endIfNeeded(CommandPool.CommandBuffer commandBuffer) {
        if (commandBuffer == CURRENT.get()) {
            return VK_NULL_HANDLE;
        } else {
            if (net.vulkanmod.visuals.dev.FrameRecorder.ON) net.vulkanmod.visuals.dev.FrameRecorder.add(net.vulkanmod.visuals.dev.FrameRecorder.GFX_SUBMITS, 1);
            return submitCommands(commandBuffer);
        }
    }

}

