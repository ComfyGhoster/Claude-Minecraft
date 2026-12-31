package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmovements.client.SlowWalk;

import net.minecraft.client.player.LocalPlayer;

// CAMINAR LENTO: justo cuando Minecraft pasa las teclas de moverse al jugador (serverAiStep: "hacia delante" y "hacia el lado"), en modo
// lento se reducen. Se hace aquí, y no al leer las teclas, porque para entonces Minecraft ya ha decidido si corre: así correr (también
// con doble toque de W) funciona igual que siempre
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerSlowWalkMixin {
    @Inject(method = "serverAiStep", at = @At("TAIL"))
    private void comfysmovements$slowWalk(CallbackInfo ci) {
        SlowWalk.apply((LocalPlayer) (Object) this);
    }
}
