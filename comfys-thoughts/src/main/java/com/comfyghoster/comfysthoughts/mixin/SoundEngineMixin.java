package com.comfyghoster.comfysthoughts.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysthoughts.HeadSoundInstance;
import com.comfyghoster.comfysthoughts.ThoughtFx;
import com.comfyghoster.comfysthoughts.ThoughtManager;

import net.minecraft.client.Camera;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Shadow
    @Final
    private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    // El motor de sonido de Minecraft calcula el volumen de cada sonido multiplicando su volumen propio por el
    // de su categoría (música, bloques, mobs...). Aquí, justo al devolver el volumen de una categoría, lo
    // multiplicamos por el factor de "ducking" (1.0 normalmente; mientras habla el personaje, 0.55 el resto y 0.75 la música).
    // Se salvan MASTER (es el volumen general, lo bajaría todo, incluida la voz) y VOICE (la categoría de la voz del personaje).
    @Inject(method = "getVolume", at = @At("RETURN"), cancellable = true)
    private void comfysthoughts$duck(SoundSource category, CallbackInfoReturnable<Float> cir) {
        if (category == SoundSource.MUSIC) {
            // La música baja menos que el resto (opción musicDuckAmount): debe seguir oyéndose clara mientras habla la voz
            cir.setReturnValue(cir.getReturnValueF() * ThoughtFx.musicDuckFactor());
        } else if (category != SoundSource.MASTER && category != SoundSource.VOICE) {
            cir.setReturnValue(cir.getReturnValueF() * ThoughtFx.duckFactor());
        }
    }

    // Minecraft coloca aquí el "oído" donde está la cámara, en CADA fotograma, pero los sonidos solo se mueven 20 veces por segundo (y
    // ninguna con el juego en pausa, como en las cinemáticas). Al ir rápido, la voz se quedaba atrás: más floja y saltando de un altavoz a
    // otro. Colocando la voz en el mismo sitio y a la vez que el oído, nunca se separan
    @Inject(method = "updateSource", at = @At("TAIL"))
    private void comfysthoughts$followEar(Camera camera, CallbackInfo ci) {
        HeadSoundInstance voice = ThoughtManager.currentVoice();
        if (voice == null || !camera.isInitialized()) {
            return;
        }
        ChannelAccess.ChannelHandle handle = this.instanceToChannel.get(voice);
        if (handle != null && handle.isStopped()) {
            voice.markFinished();
        } else if (handle != null) {
            Vec3 ear = camera.getPosition();
            voice.moveTo(ear);
            handle.execute(channel -> channel.setSelfPosition(ear));
        }
    }
}
