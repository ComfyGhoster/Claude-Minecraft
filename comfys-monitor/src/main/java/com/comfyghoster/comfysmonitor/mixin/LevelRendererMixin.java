package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.GpuTimer;

import net.minecraft.client.renderer.LevelRenderer;

// Marca "empieza a dibujarse el mundo" (para separar la preparación del fotograma de la fase del cielo). NeoForge no tiene un evento
// para este momento, por eso va con un mixin
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void comfysmonitor$levelStart(CallbackInfo ci) {
        try {
            GpuTimer.mark(GpuTimer.LEVEL_START);
        } catch (Throwable ignored) {
            // (medir nunca debe romper el dibujo)
        }
    }
}
