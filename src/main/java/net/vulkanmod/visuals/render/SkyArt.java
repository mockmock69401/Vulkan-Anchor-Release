package net.vulkanmod.visuals.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.vulkanmod.gl.GlTexture;
import net.vulkanmod.vulkan.texture.VulkanImage;

import java.io.InputStream;
import java.util.Optional;

/**
 * 2026-12-19: the sun and the moon
 * as the resource packs draw them (sun.png, moon_phases.png), for the square shape. The sky kept vanilla's moon, phase and all, while
 * the water mirrored a plain white square, and the sun was that square in both. One image of COLUMNS x ROWS cells of CELL texels: the
 * eight moon phases as in moon_phases.png, then the sun in the first cell of the third row (water.glsl skyArtAt); every colour times
 * its alpha, as vanilla's additive blend takes it, the sun without its soft glow (GLOW_LOW to GLOW_HIGH: the atmosphere draws its own).
 * <p>
 * Read again when the moon's texture is loaded anew (a resource reload replaces both). Without both images the square stays.
 */
public final class SkyArt {
    static final ResourceLocation SUN = ResourceLocation.withDefaultNamespace("textures/environment/sun.png");
    public static final int CELL = 128, COLUMNS = 4, ROWS = 3;
    /** The sun art's brightest channel (0..255) below which a texel is glow, and from which it is the disc (vanilla's glow reaches 40). */
    public static final float GLOW_LOW = 40, GLOW_HIGH = 90;
    /** LevelRenderer.renderSky's sun: a square of half size 30 at distance 100 (the moon's: MoonArt.QUAD_HALF). */
    public static final float SUN_QUAD_HALF = 0.3f;

    private static VulkanImage readImage;
    private static long readView;
    private static byte[] pixels;
    private static int version;
    private static boolean failed;

    private SkyArt() {
    }

    /** The image's RGBA bytes (render thread), or null while the textures are not loaded or cannot be read. */
    public static byte[] pixels() {
        if (failed) return null;
        try {
            Minecraft mc = Minecraft.getInstance();
            AbstractTexture t = mc.getTextureManager().getTexture(MoonArt.MOON, null);
            GlTexture gl = t == null ? null : GlTexture.getTexture(t.getId());
            VulkanImage image = gl == null ? null : gl.getVulkanImage();
            if (image == null) return pixels;
            if (image != readImage || image.getImageView() != readView) {
                int[][] moon = read(mc.getResourceManager(), MoonArt.MOON), sun = read(mc.getResourceManager(), SUN);
                pixels = moon == null || sun == null ? null : bake(moon[0], moon[1][0], moon[1][1], sun[0], sun[1][0], sun[1][1]);
                version++;
                readImage = image;
                readView = image.getImageView();
            }
            return pixels;
        } catch (Exception | LinkageError e) {
            failed = true;
            pixels = null;
            net.vulkanmod.visuals.VisualsLog.warn("The sun and moon art was not read, the square sun and moon are plain squares: " + e);
            return null;
        }
    }

    /** Counts the images read: pixels() changed when it did. */
    public static int version() {
        return version;
    }

    private static int[][] read(ResourceManager resources, ResourceLocation at) throws Exception {
        Optional<Resource> resource = resources.getResource(at);
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            int w = image.getWidth(), h = image.getHeight();
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) px[y * w + x] = image.getPixelRGBA(x, y);
            }
            return new int[][]{px, {w, h}};
        }
    }

    /**
     * The image from moon_phases.png (4 x 2 cells) and sun.png, as getPixelRGBA's ABGR ints; null for images too small to hold them. A
     * cell texel is the mean of the art's texels it covers (a 32x art's texel fills 4 x 4 of them).
     */
    public static byte[] bake(int[] moon, int mw, int mh, int[] sun, int sw, int sh) {
        if (moon == null || sun == null || mw < 4 || mh < 2 || sw < 1 || sh < 1) return null;
        byte[] out = new byte[CELL * COLUMNS * CELL * ROWS * 4];
        int cw = mw / 4, ch = mh / 2;
        for (int phase = 0; phase < 8; phase++) {
            cell(out, phase % 4, phase / 4, moon, mw, phase % 4 * cw, phase / 4 * ch, cw, ch, false);
        }
        cell(out, 0, 2, sun, sw, 0, 0, sw, sh, true);
        return out;
    }

    private static void cell(byte[] out, int column, int row, int[] art, int stride, int x0, int y0, int w, int h, boolean cutGlow) {
        for (int y = 0; y < CELL; y++) {
            int ya = y * h / CELL, yb = Math.max((y + 1) * h / CELL, ya + 1);
            for (int x = 0; x < CELL; x++) {
                int xa = x * w / CELL, xb = Math.max((x + 1) * w / CELL, xa + 1);
                float r = 0, g = 0, b = 0;
                for (int ay = ya; ay < yb; ay++) {
                    for (int ax = xa; ax < xb; ax++) {
                        int p = art[(y0 + ay) * stride + x0 + ax];
                        float a = (p >>> 24) / 255f;
                        r += (p & 0xFF) * a;
                        g += ((p >> 8) & 0xFF) * a;
                        b += ((p >> 16) & 0xFF) * a;
                    }
                }
                float share = 1f / ((yb - ya) * (xb - xa));
                if (cutGlow) share *= AtmosphereMath.smoothstep(GLOW_LOW, GLOW_HIGH, Math.max(r, Math.max(g, b)) * share);
                int at = ((row * CELL + y) * CELL * COLUMNS + column * CELL + x) * 4;
                out[at] = (byte) Math.round(r * share);
                out[at + 1] = (byte) Math.round(g * share);
                out[at + 2] = (byte) Math.round(b * share);
                out[at + 3] = (byte) 255;
            }
        }
    }

    /**
     * water.glsl's skyArtPlace: where a point of the disc plane (WaterMath.discPlane) lies in the moon's or the sun's quad (0..1, from the
     * art's top left), as LevelRenderer.renderSky lays the textures on them; null outside the quad.
     */
    public static float[] place(float[] uv, boolean sun) {
        float h = sun ? SUN_QUAD_HALF : -MoonArt.QUAD_HALF;
        float u = 0.5f + uv[0] / (2 * h), v = 0.5f + uv[1] / (2 * h);
        return u >= 0 && u < 1 && v >= 0 && v < 1 ? new float[]{u, v} : null;
    }
}
