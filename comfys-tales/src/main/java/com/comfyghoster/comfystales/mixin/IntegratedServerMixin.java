package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfystales.client.CreatorHold;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;

// Mientras se crea el personaje la primera vez, el servidor integrado cree que el juego está en pausa (no simula ni genera nada), pero el
// cliente NO se pausa (así la música del creador sigue sonando). Ver CreatorHold
@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {
    // (WrapOperation y no Redirect: si otro mod toca esta misma línea, conviven; con dos Redirect el juego no arrancaba)
    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;isPaused()Z"))
    private boolean comfystales$holdWhileCreating(Minecraft mc, Operation<Boolean> original) {
        // (al salir del mundo, Minecraft lo suelta y espera a que se cierre: en pausa no atendía la desconexión y el juego se quedaba colgado)
        return original.call(mc) || CreatorHold.holding() && mc.getSingleplayerServer() == (Object) this;
    }
}
