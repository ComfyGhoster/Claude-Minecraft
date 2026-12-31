package com.comfyghoster.comfyshud.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyshud.client.Portrait;

import net.minecraft.world.entity.WalkAnimationState;

// Solo mientras se dibuja el retrato: piernas y brazos quietos aunque el jugador esté andando o corriendo
@Mixin(WalkAnimationState.class)
public abstract class WalkAnimationPortraitMixin {
    @Inject(method = "speed(F)F", at = @At("HEAD"), cancellable = true)
    private void comfyshud$still(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(0.0f);
        }
    }

    @Inject(method = "position(F)F", at = @At("HEAD"), cancellable = true)
    private void comfyshud$noStep(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(0.0f);
        }
    }
}
