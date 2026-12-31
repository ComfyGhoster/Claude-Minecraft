package com.comfyghoster.comfyscore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscore.client.EmfBridge;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;

// setupAnim coloca las piezas del jugador en cada fotograma (Minecraft, y encima Player Animator con las animaciones). Al terminar,
// EmfBridge copia esa pose y se la pasa a EMF Compat para que la ponga por encima de Fresh Animations.
// Prioridad 2700: después del puente de Better Combat (2600), que también se engancha aquí
@Mixin(value = PlayerModel.class, priority = 2700)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim", at = @At("RETURN"))
    private void comfyscore$sharePose(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player) {
            EmfBridge.afterSetupAnim((PlayerModel<?>) (Object) this, player);
        }
    }
}
