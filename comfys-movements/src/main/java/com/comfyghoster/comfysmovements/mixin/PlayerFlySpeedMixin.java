package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfysmovements.client.FlyMoves;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

// La velocidad al volar en creativo: correr rápido y subir recto (FlyMoves). Solo el jugador de este ordenador
@Mixin(Player.class)
public abstract class PlayerFlySpeedMixin {
    @ModifyReturnValue(method = "getFlyingSpeed", at = @At("RETURN"))
    private float comfysmovements$flySpeed(float speed) {
        return (Object) this instanceof LocalPlayer local ? speed * FlyMoves.speedFactor(local) : speed;
    }
}
