package net.vulkanmod.vulkan.shader;

/**
 * The next descriptor set a pipeline's sets for one frame slot write, and when they start over. 2026-12-14: the slot's index was reset at a
 * frame's start only for pipelines bound in the frame before, which used the other slot, so a pipeline drawn every other frame (the
 * minimap's chunk texture, refreshed on a frame limit) never had its slot reset and its pool doubled until the set layouts no longer
 * fit the thread's stack. A slot is used only in frames of its own number, each after that frame's fence, so the first bind of a new
 * frame (Renderer.getFrameSerial) starts its sets over whatever was drawn in between.
 */
final class DescriptorCursor {
    private long frame = Long.MIN_VALUE;
    private int idx = -1;

    /** At each bind: the sets start over when this is the first bind in a new frame (frameSerial). */
    void bind(long frameSerial) {
        if (frameSerial != this.frame) {
            this.frame = frameSerial;
            this.idx = -1;
        }
    }

    /** Whether no set has been written in this frame (the next bind must write one). */
    boolean fresh() {
        return this.idx == -1;
    }

    /** The next set's index. */
    int next() {
        return ++this.idx;
    }

    /** The current set's index, -1 before the frame's first. */
    int idx() {
        return this.idx;
    }

    /** After the pool was made again (larger): its sets start at 0. */
    void restart() {
        this.idx = 0;
    }
}
