package com.comfyghoster.comfyshud.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyshud.client.Portrait;

import net.minecraft.world.entity.LivingEntity;

// Solo mientras se dibuja el retrato: sin inclinación de nadar, sin planear con élitros y sin el giro del tridente
@Mixin(LivingEntity.class)
public abstract class LivingEntityPortraitMixin {
    @Inject(method = "getSwimAmount", at = @At("HEAD"), cancellable = true)
    private void comfyshud$noSwim(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(0.0f);
        }
    }

    @Inject(method = "isFallFlying", at = @At("HEAD"), cancellable = true)
    private void comfyshud$noGlide(CallbackInfoReturnable<Boolean> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isAutoSpinAttack", at = @At("HEAD"), cancellable = true)
    private void comfyshud$noSpin(CallbackInfoReturnable<Boolean> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(false);
        }
    }
}
