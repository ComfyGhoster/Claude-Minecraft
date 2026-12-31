package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.GpuSpans;

import net.minecraft.client.renderer.LevelRenderer;

// GRÁFICA POR EFECTO: las nubes y la lluvia/nieve. Se cronometran donde Minecraft las llama: así cuentan aunque otro mod (Sodium, uno de
// clima...) las dibuje a su manera
@Mixin(LevelRenderer.class)
public abstract class LevelRendererSpanMixin {
    private static final String COMFYSMONITOR_CLOUDS = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V";
    private static final String COMFYSMONITOR_WEATHER = "Lnet/minecraft/client/renderer/LevelRenderer;renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V";

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = COMFYSMONITOR_CLOUDS), require = 0)
    private void comfysmonitor$cloudsBegin(CallbackInfo ci) {
        GpuSpans.begin("nubes");
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = COMFYSMONITOR_CLOUDS, shift = At.Shift.AFTER), require = 0)
    private void comfysmonitor$cloudsEnd(CallbackInfo ci) {
        GpuSpans.end();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = COMFYSMONITOR_WEATHER), require = 0)
    private void comfysmonitor$weatherBegin(CallbackInfo ci) {
        GpuSpans.begin("lluvia");
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = COMFYSMONITOR_WEATHER, shift = At.Shift.AFTER), require = 0)
    private void comfysmonitor$weatherEnd(CallbackInfo ci) {
        GpuSpans.end();
    }
}
