package com.comfyghoster.comfysfirstperson.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.Camera;

// La altura de los ojos que usa la CÁMARA: al levantarse o agacharse, Minecraft la mueve poco a poco (la del jugador cambia de golpe)
@Mixin(Camera.class)
public interface CameraAccessor {
    @Accessor("eyeHeight")
    float comfysfirstperson$eyeHeight();

    @Accessor("eyeHeightOld")
    float comfysfirstperson$eyeHeightOld();
}
