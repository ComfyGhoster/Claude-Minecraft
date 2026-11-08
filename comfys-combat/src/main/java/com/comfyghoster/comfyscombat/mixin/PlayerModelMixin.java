package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscombat.client.EmfCompat;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;

// Un Mixin "engancha" código nuestro a un método de Minecraft. setupAnim coloca las piezas del jugador en cada fotograma
// (Minecraft, y encima Player Animator con la carga y el giro). Al terminar, EmfCompat copia esa pose y se la pasa a
// EMF Compat para que la ponga por encima de Fresh Animations.
// Prioridad 2700: después del puente de Better Combat (2600), que también se engancha aquí
@Mixin(value = PlayerModel.class, priority = 2700)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim", at = @At("RETURN"))
    private void comfyscombat$sharePose(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player) {
            EmfCompat.afterSetupAnim((PlayerModel<?>) (Object) this, player);
        }
    }
}
