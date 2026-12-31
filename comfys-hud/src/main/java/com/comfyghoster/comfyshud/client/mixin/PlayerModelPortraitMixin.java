package com.comfyghoster.comfyshud.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyshud.client.Portrait;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

// Solo mientras se dibuja el muñeco del inventario o del retrato (Portrait.forceStanding): los brazos caen rectos a los lados.
// Mods como "What Are They Up To" (WATUT) ponen al jugador en pose de "escribiendo" (brazos al frente) siempre que hay una
// pantalla abierta, y en el inventario se vería así. Este Mixin va con prioridad alta para ejecutarse DESPUÉS de los suyos.
// Golpear (attackTime) y usar un objeto sí se siguen viendo
@Mixin(value = PlayerModel.class, priority = 9000)
public abstract class PlayerModelPortraitMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim", at = @At("RETURN"))
    private void comfyshud$straightArms(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        if (!Portrait.forceStanding()) {
            return;
        }
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        // Golpeando, usando un objeto o con una animación permitida en marcha (un combo, un giro, la caída fuerte): no se tocan
        if (model.attackTime > 0.0f || entity.isUsingItem() || Portrait.animating()) {
            return;
        }
        // La postura de reposo de Minecraft: brazos caídos con una respiración muy suave
        float breathe = Mth.cos(ageInTicks * 0.09f) * 0.05f + 0.05f;
        float sway = Mth.sin(ageInTicks * 0.067f) * 0.05f;
        // (con la antorcha alzada (Comfy's Animations) el brazo que la lleva se queda alzándola: ese no se toca)
        if (!Portrait.torchRaised(true)) {
            model.rightArm.xRot = sway;
            model.rightArm.yRot = 0.0f;
            model.rightArm.zRot = breathe;
            model.rightSleeve.copyFrom(model.rightArm);
        }
        if (!Portrait.torchRaised(false)) {
            model.leftArm.xRot = -sway;
            model.leftArm.yRot = 0.0f;
            model.leftArm.zRot = -breathe;
            model.leftSleeve.copyFrom(model.leftArm);
        }
    }
}
