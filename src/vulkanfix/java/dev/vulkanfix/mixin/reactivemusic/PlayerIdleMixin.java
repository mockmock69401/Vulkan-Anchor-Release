package dev.vulkanfix.mixin.reactivemusic;

import net.vulkanmod.compat.ReactiveMusicIdle;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2026-12-21 (Prominence II's game tick; Experimental > Mod Compatibility): ReactiveMusic's player thread sleeps between idle passes
 * instead of spinning (ReactiveMusicIdle), at its loop's read of kill. Not required (require 0): another ReactiveMusic keeps its loop.
 */
// Another mod's class, absent from the build's classpath: @Pseudo lets the annotation processor pass it
@Pseudo
@Mixin(targets = "circuitlord.reactivemusic.PlayerThread", remap = false)
public abstract class PlayerIdleMixin {
    @Unique
    private long vulkanfix$passStart;

    @Inject(method = "run", require = 0, remap = false,
            at = @At(value = "FIELD", target = "Lcircuitlord/reactivemusic/PlayerThread;kill:Z", opcode = Opcodes.GETFIELD, remap = false))
    private void vulkanfix$idle(CallbackInfo ci) {
        this.vulkanfix$passStart = ReactiveMusicIdle.pass(this.vulkanfix$passStart);
    }
}
