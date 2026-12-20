package net.vulkanmod.mixin.visuals;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.vulkanmod.visuals.render.SunOrbit;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * 2026-12-20: the sky vanilla draws follows the sun's path (SunOrbit). renderSky turns its pose five times: the sunrise fan by XP(90), ZP(0 or
 * 180: west or east) and ZP(90), then the sun, the moon and the stars by YP(-90) and XP(the time of day). The second turns the fan to the
 * sun's side instead, the fifth the sky about the path's axis (the stars' declination is taken back in LevelRendererStarsMixin). On
 * vanilla's path both stay as they are.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererSunPathMixin {
    @ModifyArg(method = "renderSky", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V", ordinal = 1))
    private Quaternionf visuals$sunriseFan(Quaternionf vanilla) {
        SunOrbit orbit = SunOrbit.current();
        ClientLevel level = Minecraft.getInstance().level;
        if (orbit.vanilla() || level == null) return vanilla;
        return Axis.ZP.rotation(orbit.fanTurn(level.getTimeOfDay(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true))));
    }

    @ModifyArg(method = "renderSky", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V", ordinal = 4))
    private Quaternionf visuals$skyTurn(Quaternionf vanilla) {
        SunOrbit orbit = SunOrbit.current();
        ClientLevel level = Minecraft.getInstance().level;
        if (orbit.vanilla() || level == null) return vanilla;
        return orbit.skyTurn(level.getTimeOfDay(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)));
    }
}
