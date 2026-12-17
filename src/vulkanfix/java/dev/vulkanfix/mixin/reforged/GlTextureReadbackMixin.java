package dev.vulkanfix.mixin.reforged;

import dev.vulkanfix.compat.ReforgedReadback;
import net.vulkanmod.gl.GlTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Reforged's glGetTexImage into a pixel pack buffer submits its own command buffer and waits, so it reads the image
 * before this frame's (unsubmitted) draws into it, and ignores format/type. Xaero renders each zoomed-out branch map
 * texture and reads it straight back into a PBO, then caches those bytes: below 0.5x zoom the map showed stale,
 * channel-rotated tiles. Record the copy into the frame being built instead; the PBO is filled when it is mapped.
 *
 * 2026-12-17 (Prominence II, Fabric: zoomed out, Xaero's World Map drew tiles of purple noise, of letters and of solid blue along
 * the explored area's edge): since 2026-11-30 GL11.glGetTexImage calls the overload that also takes the caller's memory size
 * (getTexImage(IIIIJJI)V), and the 5-argument one this hooked was no longer called, so every readback went the old way and
 * Xaero cached each tile as the image held it before it was drawn (black in fresh memory, other textures' leftovers in reused
 * memory). The hook is on the overload every glGetTexImage reaches.
 */
@Mixin(value = GlTexture.class, remap = false)
public abstract class GlTextureReadbackMixin {
    @Inject(method = "getTexImage(IIIIJJI)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void vulkanfix$deferPackReadback(int target, int level, int format, int type, long pixels, long clientBytes, int pixelBytes,
                                                    CallbackInfo ci) {
        if (level == 0 && ReforgedReadback.requestIntoPackBuffer(format, type, pixels)) {
            ci.cancel();
        }
    }
}
