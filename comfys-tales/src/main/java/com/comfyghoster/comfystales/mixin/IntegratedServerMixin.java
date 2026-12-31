package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.comfyghoster.comfystales.client.CreatorHold;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;

// Mientras se crea el personaje la primera vez, el servidor integrado cree que el juego está en pausa (no simula ni genera nada), pero el
// cliente NO se pausa (así la música del creador sigue sonando). Ver CreatorHold
@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {
    @Redirect(method = "tickServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;isPaused()Z"))
    private boolean comfystales$holdWhileCreating(Minecraft mc) {
        // (al salir del mundo, Minecraft lo suelta y espera a que se cierre: en pausa no atendía la desconexión y el juego se quedaba colgado)
        return mc.isPaused() || CreatorHold.holding() && mc.getSingleplayerServer() == (Object) this;
    }
}
