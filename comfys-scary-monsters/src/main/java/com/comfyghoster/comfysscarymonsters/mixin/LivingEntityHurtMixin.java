package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysscarymonsters.client.ReactionClient;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// En tu ordenador, cuando el servidor avisa de que una criatura ha recibido daño (con quién se lo hizo y desde dónde), empieza su
// reacción al golpe (ReactionClient)
@Mixin(LivingEntity.class)
public abstract class LivingEntityHurtMixin {
    @Inject(method = "handleDamageEvent", at = @At("HEAD"))
    private void comfysscarymonsters$react(DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide()) {
            ReactionClient.onDamage(self, source);
        }
    }
}
