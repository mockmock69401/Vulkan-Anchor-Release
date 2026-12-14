package net.vulkanmod.mixin.window;

import net.minecraft.client.MouseHandler;
import net.vulkanmod.config.BackgroundRun;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 2026-12-13: a test run (BackgroundRun) never grabs the mouse, so the PC stays usable while it plays. */
@Mixin(MouseHandler.class)
public class MouseHandlerBackgroundM {
    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private void vulkanmod$keepMouseFree(CallbackInfo ci) {
        if (BackgroundRun.enabled()) ci.cancel();
    }
}
