package com.comfyghoster.comfysfirstperson.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysfirstperson.client.FirstPersonLayer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;

// CUERPO ENTERO en primera persona: la armadura se ve en el pecho y las piernas, pero SIN las mangas del peto. Desde los ojos los brazos
// van encuadrados aparte (delante de la cámara) y las mangas se quedaban colgando de los hombros. Solo en nuestra pasada de primera persona
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    @Inject(method = "setPartVisibility", at = @At("TAIL"))
    private void comfysfirstperson$noSleeves(HumanoidModel<?> model, EquipmentSlot slot, CallbackInfo ci) {
        if (FirstPersonLayer.drawingBodyLayers) {
            model.rightArm.visible = false;
            model.leftArm.visible = false;
        }
    }
}
