package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.GpuSpans;

import net.minecraft.client.renderer.GameRenderer;

// GRÁFICA POR EFECTO: la mano (y lo que llevas en ella). Se cronometra donde Minecraft la llama, no dentro: así cuenta aunque otro mod
// cambie cómo se dibuja la mano
@Mixin(GameRenderer.class)
public abstract class GameRendererSpanMixin {
    private static final String COMFYSMONITOR_HAND = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/Camera;FLorg/joml/Matrix4f;)V";

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = COMFYSMONITOR_HAND), require = 0)
    private void comfysmonitor$handBegin(CallbackInfo ci) {
        GpuSpans.begin("mano");
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = COMFYSMONITOR_HAND, shift = At.Shift.AFTER), require = 0)
    private void comfysmonitor$handEnd(CallbackInfo ci) {
        GpuSpans.end();
    }
}
