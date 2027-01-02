package com.comfyghoster.comfysmelodies.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmelodies.LateSongs;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

// Avisa a LateSongs de qué canciones se mandan parar y cuáles se ponen
@Mixin(SoundEngine.class)
public class SoundEngineMixin {
    @Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"))
    private void comfysmelodies$rememberStop(SoundInstance sound, CallbackInfo ci) {
        LateSongs.stopped(sound);
    }

    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"))
    private void comfysmelodies$rememberPlay(SoundInstance sound, CallbackInfo ci) {
        LateSongs.playing(sound);
    }
}
