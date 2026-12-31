package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfystales.client.CharacterBody;
import com.comfyghoster.comfystales.client.EmfCompat;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;

// Un Mixin "engancha" código nuestro a un método de Minecraft. setupAnim coloca las piezas del jugador en cada fotograma
// (Minecraft, y encima Player Animator con los saltitos). Al terminar, EmfCompat copia esa pose y se la pasa a EMF Compat
// para que la ponga por encima de Fresh Animations. Prioridad 2700: después del puente de Better Combat (2600).
// Y las proporciones del personaje creado (CharacterBody): al empezar se vuelve la escala de las piezas a 1 (el modelo es el mismo para
// todos los jugadores) y al terminar, antes de pasar la pose a EMF, se aplican las de este jugador
@Mixin(value = PlayerModel.class, priority = 2700)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim", at = @At("HEAD"))
    private void comfystales$resetBody(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer) {
            CharacterBody.reset((PlayerModel<?>) (Object) this);
        }
    }

    @Inject(method = "setupAnim", at = @At("RETURN"))
    private void comfystales$sharePose(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player) {
            CharacterBody.apply((PlayerModel<?>) (Object) this, player);
            EmfCompat.afterSetupAnim((PlayerModel<?>) (Object) this, player);
        }
    }
}
