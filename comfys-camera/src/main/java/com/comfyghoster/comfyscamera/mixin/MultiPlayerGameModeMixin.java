package com.comfyghoster.comfyscamera.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyscamera.client.ShoulderCamera;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

// Lo que se lanza o se usa (bolas de nieve, perlas, cubos, flechas...) sale hacia la mira también cuando la cámara no gira por su cuenta
// (montado, con élitros o sin movimiento libre): ver ShoulderCamera.lookAtCrosshair
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    // (este aviso al servidor ya lleva la dirección dentro)
    @Inject(method = "useItem", at = @At("HEAD"))
    private void comfyscamera$aimUse(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (player instanceof LocalPlayer local) {
            ShoulderCamera.lookAtCrosshair(local);
        }
    }

    @Inject(method = "useItem", at = @At("RETURN"))
    private void comfyscamera$aimUseEnd(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        comfyscamera$back(player);
    }

    // (el de soltar el arco no la lleva: se le dice antes)
    @Inject(method = "releaseUsingItem", at = @At("HEAD"))
    private void comfyscamera$aimRelease(Player player, CallbackInfo ci) {
        if (player instanceof LocalPlayer local && ShoulderCamera.lookAtCrosshair(local)) {
            local.connection.send(new ServerboundMovePlayerPacket.Rot(local.getYRot(), local.getXRot(), local.onGround()));
        }
    }

    @Inject(method = "releaseUsingItem", at = @At("RETURN"))
    private void comfyscamera$aimReleaseEnd(Player player, CallbackInfo ci) {
        comfyscamera$back(player);
    }

    private static void comfyscamera$back(Player player) {
        if (player instanceof LocalPlayer local && ShoulderCamera.lookBack(local)) {
            ((LocalPlayerAccessor) local).comfyscamera$setYRotLast(local.getYRot() + 360.0f);
        }
    }
}
