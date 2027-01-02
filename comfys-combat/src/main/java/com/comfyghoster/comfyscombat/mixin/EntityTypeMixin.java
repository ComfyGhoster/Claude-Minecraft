package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.EntityType;

// El tridente lanzado se ve desde tan lejos como el mazo lanzado (10 chunks en vez de 4): si no, su baliza desaparecería a 64 bloques
@Mixin(EntityType.class)
public abstract class EntityTypeMixin {
    @Inject(method = "clientTrackingRange", at = @At("RETURN"), cancellable = true)
    private void comfyscombat$tridentRange(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this == EntityType.TRIDENT) {
            cir.setReturnValue(Math.max(10, cir.getReturnValue()));
        }
    }
}
