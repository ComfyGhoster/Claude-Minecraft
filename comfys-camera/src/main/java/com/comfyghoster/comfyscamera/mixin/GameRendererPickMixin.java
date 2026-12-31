package com.comfyghoster.comfyscamera.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscamera.client.ShoulderCamera;

import net.minecraft.client.renderer.GameRenderer;

// Lo que se apunta: con la cámara al hombro, lo que hay en el centro de la pantalla visto desde la cámara
@Mixin(GameRenderer.class)
public abstract class GameRendererPickMixin {
    @Inject(method = "pick(F)V", at = @At("TAIL"))
    private void comfyscamera$centerPick(float partialTicks, CallbackInfo ci) {
        ShoulderCamera.pick(partialTicks);
    }
}
