package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.OffThreadSounds;
import com.comfyghoster.comfysmonitor.core.WorldStats;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

// SONIDOS: cada sonido que se va a reproducir (su id y quién lo pidió). Sirve para ver si un mod "llena" el juego de sonidos.
// Además vigila que nadie ponga o quite sonidos desde otro hilo (ver OffThreadSounds): eso crashea el juego al azar
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Inject(method = "play", at = @At("HEAD"))
    private void comfysmonitor$play(SoundInstance sound, CallbackInfo ci) {
        if (!RenderSystem.isOnRenderThread()) {
            OffThreadSounds.report("played", sound);
            return; // (el contador de sonidos solo es seguro en el hilo de dibujo)
        }
        if (Monitor.on && Monitor.trackers && sound != null) {
            WorldStats.soundPlayed(sound.getLocation());
        }
    }

    @Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"))
    private void comfysmonitor$stop(SoundInstance sound, CallbackInfo ci) {
        if (!RenderSystem.isOnRenderThread()) {
            OffThreadSounds.report("stopped", sound);
        }
    }
}
