package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;

// Para leer cuánto le falta a TU bloque para romperse (ToolSwing: que el último golpe caiga justo cuando se rompe). Solo lee, no cambia nada
@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
    // Lo que lleva roto el bloque que estás picando (0 a 1)
    @Accessor("destroyProgress")
    float comfyscombat$destroyProgress();

    // Ticks de espera antes de empezar el siguiente bloque (5 tras romper uno)
    @Accessor("destroyDelay")
    int comfyscombat$destroyDelay();
}
