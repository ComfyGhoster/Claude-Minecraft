package com.comfyghoster.comfyshud.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyshud.client.Portrait;

// Punchy Moves (opcional: @Pseudo no falla si no está instalado) decide su animación de nadar mirando al jugador REAL en cada tick,
// así que los trucos de Portrait (fingir que no está en el agua) no la quitan. Mientras se dibuja el muñeco se salta su pose de
// movimiento (nadar, gatear...): el muñeco queda de pie. "require = 0": si una versión de Punchy cambia el método, no pasa nada
@Pseudo
@Mixin(targets = "punchymoves.client.animation.LocomotionController", remap = false)
public abstract class PunchyLocomotionPortraitMixin {
    @Inject(method = "apply", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void comfyshud$noLocomotion(CallbackInfo ci) {
        if (Portrait.forceStanding()) {
            ci.cancel();
        }
    }
}
