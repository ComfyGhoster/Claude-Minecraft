package com.comfyghoster.comfyscamera.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfyscamera.client.ShoulderCamera;
import com.comfyghoster.comfyscamera.client.ViewTransition;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.gui.Gui;

// Minecraft solo dibuja la mira en primera persona: con la cámara al hombro, también. (ModifyExpressionValue se lleva bien con otros mods que
// toquen esta misma comprobación; un Redirect solo lo puede hacer uno)
@Mixin(Gui.class)
public abstract class GuiCrosshairMixin {
    @ModifyExpressionValue(method = "renderCrosshair", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z"))
    private boolean comfyscamera$crosshair(boolean firstPerson) {
        return firstPerson || ShoulderCamera.isActive() || ViewTransition.holdingFirst();
    }
}
