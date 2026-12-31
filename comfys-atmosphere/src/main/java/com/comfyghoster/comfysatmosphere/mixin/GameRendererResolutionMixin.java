package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.post.Resolution;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;

// LA RESOLUCIÓN 3D, solo el mundo: empieza justo antes de dibujarlo y acaba justo antes de la interfaz (con el mundo, la mano, los
// contornos brillantes y los efectos de pantalla de Minecraft ya hechos). Ver post.Resolution
@Mixin(GameRenderer.class)
public abstract class GameRendererResolutionMixin {
    @Shadow
    @Final
    Minecraft minecraft;

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void comfysatmosphere$beginWorld(CallbackInfo ci) {
        Resolution.beginWorld(minecraft);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V", ordinal = 0))
    private void comfysatmosphere$endWorld(CallbackInfo ci) {
        Resolution.endWorld(minecraft);
    }
}
