package com.comfyghoster.comfystimber.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfystimber.client.ChopClient;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

// Mientras talas un árbol, Minecraft no "mina" el tronco a la vez (los hachazos los cuenta ChopClient y los manda al servidor)
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void comfystimber$start(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (ChopClient.intercepts(pos)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void comfystimber$continue(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (ChopClient.intercepts(pos)) {
            cir.setReturnValue(false);
        }
    }
}
