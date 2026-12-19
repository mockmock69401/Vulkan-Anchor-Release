package net.vulkanmod.visuals.render;

/**
 * P7l design 3.1: the light volume's layout. A section sits in the slot given by its section position modulo the slot counts
 * (a ring around the camera), 4096 bytes in DataLayer order (y*256 + z*16 + x); the ready table holds per slot the key of
 * the section uploaded there, so a slot still holding another section reads as unknown.
 */
public final class LightVolumeMath {
    public static final int SECTION_BYTES = 4096;
    /** Sections read and uploaded per frame, nearest first. */
    public static final int SECTION_BUDGET = 64;
    /** The key's y field has 7 bits. */
    public static final int MAX_SECTIONS_Y = 128;
    /** Frames between full scans for slots missing their section (a chunk that arrived late). */
    public static final int RESCAN_FRAMES = 30;

    public record Layout(int slotsX, int slotsY, int slotsZ, int minSectionY) {
        public int slots() {
            return this.slotsX * this.slotsY * this.slotsZ;
        }

        public long bytes() {
            return (long) this.slots() * SECTION_BYTES;
        }

        public int half() {
            return this.slotsX / 2;
        }

        public int slot(int sx, int sy, int sz) {
            return Math.floorMod(sx, this.slotsX) + this.slotsX * (Math.floorMod(sz, this.slotsZ) + this.slotsZ * (sy - this.minSectionY));
        }

        public boolean inRange(int sx, int sy, int sz, int cameraSx, int cameraSz) {
            return Math.abs(sx - cameraSx) <= this.half() && Math.abs(sz - cameraSz) <= this.half()
                    && sy >= this.minSectionY && sy < this.minSectionY + this.slotsY;
        }

        /** x and z: their 12 low bits, y: 7 bits above the minimum, bit 31 set (0 is an empty slot). lightvolume.glsl mirrors it. */
        public int key(int sx, int sy, int sz) {
            return (sx & 0xFFF) | (sz & 0xFFF) << 12 | ((sy - this.minSectionY) & 0x7F) << 24 | 1 << 31;
        }

        /** 2026-12-19: the chunk columns, each with a word behind the sections' keys in the ready table (openWord). */
        public int columns() {
            return this.slotsX * this.slotsZ;
        }

        public int column(int sx, int sz) {
            return Math.floorMod(sx, this.slotsX) + this.slotsX * Math.floorMod(sz, this.slotsZ);
        }

        /**
         * The word of a chunk every block of which is at sky 15 from height blocks above the minimum section's bottom (0..4095): the height, x's
         * 10 low bits, z's 9 and bit 31 (0: not known). lightvolume.glsl's lightOpenAbove mirrors it.
         */
        public static int openWord(int sx, int sz, int height) {
            return height & 0xFFF | (sx & 0x3FF) << 12 | (sz & 0x1FF) << 22 | 1 << 31;
        }

        /** The section within range of the camera's section that slot holds: x, y, z. */
        public int[] sectionAt(int slot, int cameraSx, int cameraSz) {
            int ix = slot % this.slotsX, iz = (slot / this.slotsX) % this.slotsZ, iy = slot / (this.slotsX * this.slotsZ);
            int x0 = cameraSx - this.half(), z0 = cameraSz - this.half();
            return new int[]{x0 + Math.floorMod(ix - x0, this.slotsX), this.minSectionY + iy, z0 + Math.floorMod(iz - z0, this.slotsZ)};
        }
    }

    private LightVolumeMath() {
    }

    /**
     * 2026-12-19: the height from which each chunk in the volume is all open sky, kept as its sections are uploaded: known once all of them
     * are of the same chunk.
     */
    static final class OpenHeights {
        private final Layout layout;
        /** By slot: the section's key and 0..16, the layers from its bottom up to its highest block under sky 15. */
        private final int[] keys, darks;

        OpenHeights(Layout layout) {
            this.layout = layout;
            this.keys = new int[layout.slots()];
            this.darks = new int[layout.slots()];
        }

        /** A section's bytes (DataLayer order) uploaded; returns its column's word, 0 while not known. */
        int uploaded(int sx, int sy, int sz, java.nio.ByteBuffer bytes) {
            int slot = this.layout.slot(sx, sy, sz);
            this.keys[slot] = this.layout.key(sx, sy, sz);
            int dark = 16;
            while (dark > 0 && open(bytes, dark - 1)) dark--;
            this.darks[slot] = dark;
            int height = 0;
            for (int i = 0; i < this.layout.slotsY(); i++) {
                int s = this.layout.slot(sx, this.layout.minSectionY() + i, sz);
                if (this.keys[s] != this.layout.key(sx, this.layout.minSectionY() + i, sz)) return 0;
                if (this.darks[s] > 0) height = i * 16 + this.darks[s];
            }
            return Layout.openWord(sx, sz, height);
        }

        private static boolean open(java.nio.ByteBuffer bytes, int y) {
            for (int i = y * 256; i < y * 256 + 256; i++) if ((bytes.get(i) & 15) != 15) return false;
            return true;
        }

        void clear() {
            java.util.Arrays.fill(this.keys, 0);
        }
    }

    /** Vanilla's render distance (chunks) around the camera's section, over the dimension's sections (at most MAX_SECTIONS_Y). */
    public static Layout layout(int renderDistance, int minSectionY, int sectionsY) {
        int n = 2 * Math.max(renderDistance, 2) + 1;
        return new Layout(n, Math.min(sectionsY, MAX_SECTIONS_Y), n, minSectionY);
    }

    /** The data buffer is bound whole as one storage buffer, so it cannot exceed the device's maxStorageBufferRange. */
    public static boolean fitsStorageRange(Layout layout, long maxStorageBufferRange) {
        return layout.bytes() <= maxStorageBufferRange;
    }
}
