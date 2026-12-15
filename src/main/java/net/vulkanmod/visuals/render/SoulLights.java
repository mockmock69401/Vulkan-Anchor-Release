package net.vulkanmod.visuals.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.vulkanmod.visuals.vk.LooseUniformWriter;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 2026-12-15: the soul light sources around the
 * camera, whose block light the composite colours in the soul light colour (soul.glsl, scene_copy.comp soulShareAt). Every SCAN_FRAMES
 * frames the chunk sections within SCAN_SECTIONS of the camera's that may hold one (their palette says so: LevelChunkSection.maybeHas)
 * are read; the MAX_SOURCES nearest are kept. A soul source: a soul torch, soul lantern, soul fire or lit soul campfire, and any block
 * whose id names soul that gives light (modded soul candles and lanterns); soul sand and soil give none.
 * <p>
 * Slots (composite): SOUL_COLOUR rgb the soul light colour (linear), w 1 when on; SOUL_FIRST .. SOUL_FIRST + MAX_SOURCES - 1, one per
 * source: xyz its block's low corner relative to the camera (blocks), w its light level (0: no more sources).
 */
public final class SoulLights {
    public static final int SOUL_COLOUR = 89;
    public static final int SOUL_FIRST = 90;
    public static final int MAX_SOURCES = 16;
    /** Sections around the camera's section scanned (2: a 5x5x5 section cube, 80 blocks across). */
    public static final int SCAN_SECTIONS = 2;
    public static final int SCAN_FRAMES = 20;

    /** A soul source: its block, block coordinates, and its light level. */
    public record Source(int x, int y, int z, int level) {
        double distanceSq(double px, double py, double pz) {
            double dx = this.x + 0.5 - px, dy = this.y + 0.5 - py, dz = this.z + 0.5 - pz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    private static final Map<Block, Boolean> NAMED = new IdentityHashMap<>();
    private static final Predicate<BlockState> SOUL = SoulLights::isSource;

    private List<Source> sources = List.of();
    private int frames = SCAN_FRAMES;
    private ClientLevel level;

    /** Whether a block in this state casts soul light. */
    public static boolean isSource(BlockState state) {
        if (state.is(Blocks.SOUL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH) || state.is(Blocks.SOUL_LANTERN) || state.is(Blocks.SOUL_FIRE)) {
            return true;
        }
        if (state.is(Blocks.SOUL_CAMPFIRE)) return state.getValue(CampfireBlock.LIT);
        return state.getLightEmission() > 0 && named(state.getBlock());
    }

    /** Whether the block's id names soul (cached: the registry lookup runs once a block). */
    static boolean named(Block block) {
        synchronized (NAMED) {
            return NAMED.computeIfAbsent(block, b -> namesSoul(BuiltInRegistries.BLOCK.getKey(b).getPath()));
        }
    }

    /** Whether an id's path names soul as a word of its own ("soul_lantern", "blue_soul_candle"; not "soulless" or "consoul"). */
    public static boolean namesSoul(String path) {
        for (String word : path.split("[_/.]")) if (word.equals("soul")) return true;
        return false;
    }

    /** The up to MAX_SOURCES sources nearest (x, y, z), nearest first. */
    public static List<Source> nearest(List<Source> sources, double x, double y, double z) {
        List<Source> sorted = new ArrayList<>(sources);
        sorted.sort((a, b) -> Double.compare(a.distanceSq(x, y, z), b.distanceSq(x, y, z)));
        return sorted.size() > MAX_SOURCES ? List.copyOf(sorted.subList(0, MAX_SOURCES)) : List.copyOf(sorted);
    }

    /** This frame's sources around the camera (rescanned every SCAN_FRAMES frames and in a new level); none without a level. */
    public List<Source> update(ClientLevel level, double x, double y, double z) {
        if (level == null) {
            this.level = null;
            this.sources = List.of();
            return this.sources;
        }
        if (level != this.level || ++this.frames >= SCAN_FRAMES) {
            this.level = level;
            this.frames = 0;
            try {
                this.sources = nearest(scan(level, x, y, z), x, y, z);
            } catch (RuntimeException e) {
                this.sources = List.of();
            }
        }
        return this.sources;
    }

    private static List<Source> scan(ClientLevel level, double x, double y, double z) {
        List<Source> found = new ArrayList<>();
        int cx = (int) Math.floor(x) >> 4, cy = (int) Math.floor(y) >> 4, cz = (int) Math.floor(z) >> 4;
        for (int sx = cx - SCAN_SECTIONS; sx <= cx + SCAN_SECTIONS; sx++) {
            for (int sz = cz - SCAN_SECTIONS; sz <= cz + SCAN_SECTIONS; sz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(sx, sz, false);
                if (chunk == null) continue;
                LevelChunkSection[] sections = chunk.getSections();
                for (int sy = cy - SCAN_SECTIONS; sy <= cy + SCAN_SECTIONS; sy++) {
                    int index = level.getSectionIndexFromSectionY(sy);
                    if (index < 0 || index >= sections.length) continue;
                    LevelChunkSection s = sections[index];
                    if (s == null || s.hasOnlyAir() || !s.maybeHas(SOUL)) continue;
                    for (int ly = 0; ly < 16; ly++) {
                        for (int lz = 0; lz < 16; lz++) {
                            for (int lx = 0; lx < 16; lx++) {
                                BlockState state = s.getBlockState(lx, ly, lz);
                                if (SOUL.test(state)) {
                                    found.add(new Source((sx << 4) + lx, (sy << 4) + ly, (sz << 4) + lz, state.getLightEmission()));
                                }
                            }
                        }
                    }
                }
            }
        }
        return found;
    }

    /**
     * The composite's slots for sources around a camera at (x, y, z) in the soul light colour rgb (0xRRGGBB): its linear colour, and every
     * source absent when off.
     */
    public static void write(LooseUniformWriter w, List<Source> sources, double x, double y, double z, int rgb, boolean on) {
        if (w.has(SOUL_COLOUR)) {
            float[] c = linear(rgb);
            w.putVec4(SOUL_COLOUR, c[0], c[1], c[2], on ? 1 : 0);
        }
        for (int i = 0; i < MAX_SOURCES; i++) {
            int slot = SOUL_FIRST + i;
            if (!w.has(slot)) continue;
            if (on && i < sources.size()) {
                Source s = sources.get(i);
                w.putVec4(slot, (float) (s.x() - x), (float) (s.y() - y), (float) (s.z() - z), s.level());
            } else {
                w.putVec4(slot, 0, 0, 0, 0);
            }
        }
    }

    /** A display colour 0xRRGGBB in linear light (PostMath.displayToLinear per channel). */
    public static float[] linear(int rgb) {
        float[] c = new float[3];
        for (int i = 0; i < 3; i++) c[i] = PostMath.displayToLinear(((rgb >> (16 - 8 * i)) & 0xFF) / 255f);
        return c;
    }
}
