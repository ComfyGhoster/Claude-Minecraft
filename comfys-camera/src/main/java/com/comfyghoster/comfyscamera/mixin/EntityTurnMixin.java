package com.comfyghoster.comfyscamera.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscamera.client.ShoulderCamera;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

// Con movimiento libre, el ratón gira la CÁMARA y no al personaje
@Mixin(Entity.class)
public abstract class EntityTurnMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void comfyscamera$turnCamera(double yRot, double xRot, CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player && ShoulderCamera.isDecoupled()) {
            ShoulderCamera.turn(yRot, xRot);
            ci.cancel();
        }
    }
}
