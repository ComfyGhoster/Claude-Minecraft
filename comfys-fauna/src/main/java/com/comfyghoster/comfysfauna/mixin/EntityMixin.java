package com.comfyghoster.comfysfauna.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysfauna.Standable;

import net.minecraft.world.entity.Entity;

// Los animales pisables son SÓLIDOS (como un barco): Minecraft solo choca con entidades que dicen canBeCollidedWith; aquí se decide,
// además, quién choca con quién (Standable.blocks: los jugadores sí, el resto según la config, y los cerdos entre ellos no)
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "canBeCollidedWith", at = @At("HEAD"), cancellable = true)
    private void comfysfauna$solid(CallbackInfoReturnable<Boolean> cir) {
        if (Standable.is((Entity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "canCollideWith", at = @At("HEAD"), cancellable = true)
    private void comfysfauna$who(Entity other, CallbackInfoReturnable<Boolean> cir) {
        if (Standable.is(other)) {
            cir.setReturnValue(Standable.blocks((Entity) (Object) this, other));
        }
    }
}
