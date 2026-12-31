package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.GpuTimer;

import net.minecraft.client.renderer.GameRenderer;

// EL DESGLOSE DE "MANO Y POST-PROCESO": unas marcas de tiempo más entre el evento AFTER_LEVEL y el principio de la interfaz, para partir
// esa fase en trozos (ver GpuTimer). Son marcas, no cronómetros de efecto (GpuSpans): no tapan a la mano ni a los efectos de pantalla
// que se cronometran dentro. Todas con require = 0: si otro mod cambia ese sitio y el Mixin no lo encuentra, esa marca simplemente no
// está y su rato se suma al trozo de antes (el informe lo dice). GpuTimer.mark no hace nada si el monitor no mide con detalle
@Mixin(GameRenderer.class)
public abstract class PostSplitMixin {
    private static final String COMFYSMONITOR_DISPATCH = "Lnet/neoforged/neoforge/client/ClientHooks;dispatchRenderStage("
            + "Lnet/neoforged/neoforge/client/event/RenderLevelStageEvent$Stage;Lnet/minecraft/client/renderer/LevelRenderer;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;ILnet/minecraft/client/Camera;"
            + "Lnet/minecraft/client/renderer/culling/Frustum;)V";
    private static final String COMFYSMONITOR_RENDER_LEVEL = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V";
    private static final String COMFYSMONITOR_OUTLINE = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V";
    private static final String COMFYSMONITOR_BIND = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V";

    // 1) GameRenderer.renderLevel: justo después de lanzar el evento AFTER_LEVEL (acaban los oyentes de los mods; empieza la mano)
    @Inject(method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V", at = @At(value = "INVOKE", target = COMFYSMONITOR_DISPATCH,
            shift = At.Shift.AFTER), require = 0)
    private void comfysmonitor$listenersEnd(CallbackInfo ci) {
        GpuTimer.mark(GpuTimer.POST_LISTENERS_END);
    }

    // 2) GameRenderer.render: cuando renderLevel ha vuelto (con la mano y lo que otros mods pongan al final de renderLevel)
    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At(value = "INVOKE", target = COMFYSMONITOR_RENDER_LEVEL,
            shift = At.Shift.AFTER), require = 0)
    private void comfysmonitor$levelEnd(CallbackInfo ci) {
        GpuTimer.mark(GpuTimer.POST_LEVEL_END);
    }

    // 3) y 4) Los contornos del efecto "brillo" (levelRenderer.doEntityOutline): antes y después
    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At(value = "INVOKE", target = COMFYSMONITOR_OUTLINE), require = 0)
    private void comfysmonitor$outlineStart(CallbackInfo ci) {
        GpuTimer.mark(GpuTimer.POST_OUTLINE_START);
    }

    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At(value = "INVOKE", target = COMFYSMONITOR_OUTLINE,
            shift = At.Shift.AFTER), require = 0)
    private void comfysmonitor$outlineEnd(CallbackInfo ci) {
        GpuTimer.mark(GpuTimer.POST_OUTLINE_END);
    }

    // 5) Justo antes de volver a dibujar en la pantalla principal (bindWrite): ya pasó el efecto de cámara (postEffect.process), si lo
    // había. De aquí a la interfaz: limpiar, preparar las matrices de la interfaz y lo que metan otros mods
    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At(value = "INVOKE", target = COMFYSMONITOR_BIND), require = 0)
    private void comfysmonitor$effectEnd(CallbackInfo ci) {
        GpuTimer.mark(GpuTimer.POST_EFFECT_END);
    }
}
