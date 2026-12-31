package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.GpuSpans;

import net.minecraft.client.renderer.PostChain;

// GRÁFICA POR EFECTO: los efectos de pantalla de Minecraft (PostChain) que usan muchos mods (bloom, desenfoques, visión de araña...).
// Su nombre es el de su archivo ("mod:shaders/post/efecto.json"): por ahí se sabe de qué mod es (ver GpuSpans)
@Mixin(PostChain.class)
public abstract class PostChainSpanMixin {
    @Shadow
    public abstract String getName();

    // (el nombre se escribe una vez: si no, se crearía un texto nuevo en cada fotograma)
    @Unique
    private String comfysmonitor$span;

    @Inject(method = "process", at = @At("HEAD"), require = 0)
    private void comfysmonitor$begin(float partialTick, CallbackInfo ci) {
        if (comfysmonitor$span == null) {
            comfysmonitor$span = "post:" + getName();
        }
        GpuSpans.begin(comfysmonitor$span);
    }

    @Inject(method = "process", at = @At("RETURN"), require = 0)
    private void comfysmonitor$end(float partialTick, CallbackInfo ci) {
        GpuSpans.end();
    }
}
