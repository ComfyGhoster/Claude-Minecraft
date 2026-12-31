package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysmovements.client.HungrySprint;

import net.minecraft.client.player.LocalPlayer;

// CORRER CON HAMBRE: Minecraft pregunta aquí si hay comida para correr (al empezar y cada tick, para seguir). Con la opción encendida, siempre
// que sí; lo que cuesta (ir más lento, cojear, tropezar) lo pone HungrySprint
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerHungrySprintMixin {
    @Inject(method = "hasEnoughFoodToStartSprinting", at = @At("RETURN"), cancellable = true)
    private void comfysmovements$hungrySprint(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && HungrySprint.allows((LocalPlayer) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}
