package com.comfyghoster.comfysthoughts.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysthoughts.ThoughtFx;

import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;

// El motor de sonido de Minecraft calcula el volumen de cada sonido multiplicando su volumen propio por el
// de su categoría (música, bloques, mobs...). Aquí, justo al devolver el volumen de una categoría, lo
// multiplicamos por el factor de "ducking" (1.0 normalmente; mientras habla el personaje, 0.55 el resto y 0.75 la música).
// Se salvan MASTER (es el volumen general, lo bajaría todo, incluida la voz) y VOICE (la categoría de la voz del personaje).
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Inject(method = "getVolume", at = @At("RETURN"), cancellable = true)
    private void comfysthoughts$duck(SoundSource category, CallbackInfoReturnable<Float> cir) {
        if (category == SoundSource.MUSIC) {
            // La música baja menos que el resto (opción musicDuckAmount): debe seguir oyéndose clara mientras habla la voz
            cir.setReturnValue(cir.getReturnValueF() * ThoughtFx.musicDuckFactor());
        } else if (category != SoundSource.MASTER && category != SoundSource.VOICE) {
            cir.setReturnValue(cir.getReturnValueF() * ThoughtFx.duckFactor());
        }
    }
}
