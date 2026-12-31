package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.GpuSpans;

import net.minecraft.resources.ResourceLocation;

// GRÁFICA POR EFECTO: los efectos de pantalla de Lodestone (la librería que usan Malum y otros). Cada uno dice el archivo de su efecto
// ("mod:..."), y por ahí se sabe de qué mod es. @Pseudo: si Lodestone no está instalado no pasa nada
@Pseudo
@Mixin(targets = "team.lodestar.lodestone.systems.postprocess.PostProcessor", remap = false)
public abstract class LodestonePostSpanMixin {
    @Shadow(remap = false)
    public abstract ResourceLocation getPostChainLocation();

    @Unique
    private String comfysmonitor$span;

    @Inject(method = "applyPostProcess", at = @At("HEAD"), require = 0, remap = false)
    private void comfysmonitor$begin(CallbackInfo ci) {
        if (comfysmonitor$span == null) {
            ResourceLocation location = getPostChainLocation();
            comfysmonitor$span = "lodestone:" + (location == null ? "?" : location.toString());
        }
        GpuSpans.begin(comfysmonitor$span);
    }

    @Inject(method = "applyPostProcess", at = @At("RETURN"), require = 0, remap = false)
    private void comfysmonitor$end(CallbackInfo ci) {
        GpuSpans.end();
    }
}
