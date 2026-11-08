package com.comfyghoster.comfyspack.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyspack.client.Portrait;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

// Solo mientras se dibuja el retrato: el personaje está "de pie" (no agachado, nadando ni tumbado) y no va montado
@Mixin(Entity.class)
public abstract class EntityPortraitMixin {
    @Inject(method = "getPose", at = @At("HEAD"), cancellable = true)
    private void comfyspack$standingPose(CallbackInfoReturnable<Pose> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(Pose.STANDING);
        }
    }

    @Inject(method = "isPassenger", at = @At("HEAD"), cancellable = true)
    private void comfyspack$notRiding(CallbackInfoReturnable<Boolean> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(false);
        }
    }

    // Para los mods y resource packs que animan al jugador según su estado al dibujarlo (EMF / Fresh Animations...):
    // en el suelo, sin velocidad, sin correr, fuera del agua y sin agacharse
    @Inject(method = "onGround", at = @At("HEAD"), cancellable = true)
    private void comfyspack$onGround(CallbackInfoReturnable<Boolean> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getDeltaMovement", at = @At("HEAD"), cancellable = true)
    private void comfyspack$still(CallbackInfoReturnable<Vec3> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(Vec3.ZERO);
        }
    }

    @Inject(method = { "isSprinting", "isSwimming", "isInWater", "isUnderWater", "isInWaterOrBubble", "isInLava", "isShiftKeyDown" },
            at = @At("HEAD"), cancellable = true)
    private void comfyspack$calm(CallbackInfoReturnable<Boolean> cir) {
        if (Portrait.forceStanding()) {
            cir.setReturnValue(false);
        }
    }
}
