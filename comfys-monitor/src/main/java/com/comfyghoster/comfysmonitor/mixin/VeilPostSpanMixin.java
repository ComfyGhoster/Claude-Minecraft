package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.GpuSpans;

// GRÁFICA POR EFECTO: los efectos de pantalla de Veil (la librería gráfica que traen Sable y otros mods). @Pseudo: si Veil no está
// instalado no pasa nada. Los dos métodos pueden ir uno dentro del otro: GpuSpans solo cuenta el de fuera
@Pseudo
@Mixin(targets = "foundry.veil.api.client.render.post.PostProcessingManager", remap = false)
public abstract class VeilPostSpanMixin {
    @Inject(method = "runDefaultPipeline", at = @At("HEAD"), require = 0, remap = false)
    private void comfysmonitor$defaultBegin(CallbackInfo ci) {
        GpuSpans.begin("veil");
    }

    @Inject(method = "runDefaultPipeline", at = @At("RETURN"), require = 0, remap = false)
    private void comfysmonitor$defaultEnd(CallbackInfo ci) {
        GpuSpans.end();
    }

    @Inject(method = "runPipeline(Lfoundry/veil/api/client/render/post/PostPipeline;Z)V", at = @At("HEAD"), require = 0, remap = false)
    private void comfysmonitor$pipelineBegin(CallbackInfo ci) {
        GpuSpans.begin("veil");
    }

    @Inject(method = "runPipeline(Lfoundry/veil/api/client/render/post/PostPipeline;Z)V", at = @At("RETURN"), require = 0, remap = false)
    private void comfysmonitor$pipelineEnd(CallbackInfo ci) {
        GpuSpans.end();
    }
}
