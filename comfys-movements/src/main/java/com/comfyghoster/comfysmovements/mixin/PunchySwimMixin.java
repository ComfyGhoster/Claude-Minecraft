package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmovements.client.RenderingPlayer;

// Punchy Moves (opcional: @Pseudo no falla si no está instalado) pone su propia animación de nado después de la nuestra y la tapa. Mientras
// es la de Comfy's Movements la que anima el nado de ese jugador, se salta la pose de movimiento de Punchy (nadar, gatear...). Con
// "require = 0": si una versión de Punchy cambia el método, no pasa nada (solo vuelve a taparnos el nado)
@Pseudo
@Mixin(targets = "punchymoves.client.animation.LocomotionController", remap = false)
public abstract class PunchySwimMixin {
    @Inject(method = "apply", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void comfysmovements$ourSwim(CallbackInfo ci) {
        if (RenderingPlayer.swimIsOurs()) {
            ci.cancel();
        }
    }
}