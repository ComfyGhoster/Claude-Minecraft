package com.comfyghoster.comfysmelodies;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

// Una canción sonando. Va en la categoría MÚSICA (respeta el control de volumen de música de Opciones > Música y sonidos)
// y no tiene posición: suena "dentro de la cabeza", igual que la música normal.
// Minecraft llama a tick() cada tick mientras suena: ahí se hacen los fundidos de entrada y salida
public class MusicInstance extends AbstractTickableSoundInstance {
    public final Track track;
    private float fade;          // 0 = silencio, 1 = volumen completo
    private float fadeStep;      // cuánto cambia "fade" por tick (positivo = subiendo, negativo = bajando)
    private boolean fadingOut;

    public MusicInstance(Track track, float fadeInSeconds) {
        super(SoundEvent.createVariableRangeEvent(track.sound()), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        this.track = track;
        this.looping = false;
        this.delay = 0;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.x = 0.0;
        this.y = 0.0;
        this.z = 0.0;
        if (fadeInSeconds <= 0.0f) {
            this.fade = 1.0f;
            this.fadeStep = 0.0f;
        } else {
            this.fade = 0.0f;
            this.fadeStep = 1.0f / (fadeInSeconds * 20.0f);
        }
        this.volume = track.volume() * fade;
    }

    @Override
    public void tick() {
        if (fadeStep != 0.0f) {
            fade += fadeStep;
            if (fade >= 1.0f) {
                fade = 1.0f;
                fadeStep = 0.0f;
            } else if (fade <= 0.0f) {
                fade = 0.0f;
                fadeStep = 0.0f;
                if (fadingOut) {
                    stop();
                }
            }
        }
        this.volume = track.volume() * fade;
    }

    // Empieza a bajar hasta el silencio y entonces se detiene sola
    public void fadeOut(float seconds) {
        fadingOut = true;
        if (seconds <= 0.0f) {
            fade = 0.0f;
            stop();
        } else {
            fadeStep = -1.0f / (seconds * 20.0f);
        }
    }

    public boolean isFadingOut() {
        return fadingOut;
    }

    // Empieza con volumen 0 para poder hacer el fundido de entrada (si no, Minecraft no la reproduciría)
    @Override
    public boolean canStartSilent() {
        return true;
    }
}
