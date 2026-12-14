package net.vulkanmod.visuals.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.vulkanmod.gl.GlTexture;
import net.vulkanmod.vulkan.texture.VulkanImage;

import java.io.InputStream;
import java.util.Optional;

/**
 * 2026-12-12: how far vanilla's moon art reaches in the moon's
 * square, measured from the moon_phases.png the resource packs give, so the round moon drops all of vanilla's (water.glsl
 * vanillaMoonKept). A fixed VANILLA_MOON_MASK of 0.056 fits vanilla's art (4 texels from the cell's centre of 16); Prominence II's Ashen
 * pack draws a moon of 5, whose top and bottom rows showed as lines above and below the round moon.
 * <p>
 * The size is the farthest texel bright enough to show (ART_THRESHOLD of 255 in its colour times its alpha: vanilla blends the moon
 * additively) from its cell's centre, over all eight phases, as a radius in the disc plane (the moon's quad is QUAD_HALF there; the
 * texel's farthest corner), plus MARGIN for the soft edge. Measured again when the texture is reloaded (its image is replaced); 0 (the
 * shader's VANILLA_MOON_RADIUS) until the texture is loaded, or when it cannot be read.
 * <p>
 * 2026-12-13: the mask is a disc (water.glsl moonArtCover) and every texel the art
 * lights at all counts (ART_THRESHOLD 1): Ashen's moon wears a halo of 1 to 20 of 255 around its bright face, which a threshold of 60
 * left out, and the night's exposure showed it outside the square mask as a faint square around the round moon.
 */
public final class MoonArt {
    static final ResourceLocation MOON = ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png");
    /** LevelRenderer.renderSky's moon: a square of half size 20 at distance 100. */
    public static final float QUAD_HALF = 0.2f;
    public static final int ART_THRESHOLD = 1;
    public static final float MARGIN = 0.006f;
    /** The mask never goes past the quad's corners (nothing of vanilla's moon lies outside it). */
    public static final float MAX = QUAD_HALF * (float) Math.sqrt(2) + MARGIN;

    private static VulkanImage measuredImage;
    private static long measuredView;
    private static float measured;
    private static boolean failed;

    private MoonArt() {
    }

    /**
     * The radius of the moon art in rgba (getPixelRGBA's ABGR ints, w x h, vanilla's 4 x 2 phase cells), in the disc plane, with
     * MARGIN; 0 for an image with no art or not split in 4 x 2 cells.
     */
    public static float radius(int[] abgr, int w, int h) {
        if (abgr == null || w < 4 || h < 2 || abgr.length < w * h) return 0;
        int cw = w / 4, ch = h / 2;
        if (cw < 1 || ch < 1) return 0;
        float best = -1;
        for (int cy = 0; cy < 2; cy++) {
            for (int cx = 0; cx < 4; cx++) {
                for (int y = 0; y < ch; y++) {
                    for (int x = 0; x < cw; x++) {
                        int p = abgr[(cy * ch + y) * w + cx * cw + x];
                        int a = p >>> 24, b = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, r = p & 0xFF;
                        if (Math.max(r, Math.max(g, b)) * a < ART_THRESHOLD * 255) continue;
                        //The texel's farthest corner from the cell's centre, as a share of the cell's half size
                        float dx = (Math.abs(x + 0.5f - cw / 2f) + 0.5f) / (cw / 2f);
                        float dy = (Math.abs(y + 0.5f - ch / 2f) + 0.5f) / (ch / 2f);
                        best = Math.max(best, (float) Math.hypot(dx, dy));
                    }
                }
            }
        }
        return best < 0 ? 0 : Math.min(MAX, best * QUAD_HALF + MARGIN);
    }

    /** This frame's mask (render thread): the loaded texture's art, measured once per image; 0 before it loads or if it fails. */
    public static float mask() {
        if (failed) return 0;
        try {
            Minecraft mc = Minecraft.getInstance();
            AbstractTexture t = mc.getTextureManager().getTexture(MOON, null);
            GlTexture gl = t == null ? null : GlTexture.getTexture(t.getId());
            VulkanImage image = gl == null ? null : gl.getVulkanImage();
            if (image == null) return 0;
            if (image != measuredImage || image.getImageView() != measuredView) {
                measured = measure(mc);
                measuredImage = image;
                measuredView = image.getImageView();
            }
            return measured;
        } catch (Exception | LinkageError e) {
            failed = true;
            net.vulkanmod.visuals.VisualsLog.warn("The moon art's size was not measured, the round moon drops the vanilla size: " + e);
            return 0;
        }
    }

    private static float measure(Minecraft mc) throws Exception {
        Optional<Resource> resource = mc.getResourceManager().getResource(MOON);
        if (resource.isEmpty()) return 0;
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            int w = image.getWidth(), h = image.getHeight();
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) px[y * w + x] = image.getPixelRGBA(x, y);
            }
            return radius(px, w, h);
        }
    }
}
