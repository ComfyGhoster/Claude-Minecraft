package com.comfyghoster.comfysthoughts;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

// Con Comfy's Cinematics, las frases de entrar al mundo y de reaparecer las lanza su cinemática (ThoughtsApi.playJoinWorld y playRespawn).
// Pero cada cinemática se puede apagar: entonces no avisa a nadie, y la frase tiene que lanzarla Thoughts como si Cinematics no estuviera.
// Se mira su opción por el nombre (reflexión), sin depender de ese mod al compilar
final class CinematicsCompat {
    private CinematicsCompat() {
    }

    static boolean playsJoin() {
        return enabled("JOIN_CINEMATIC");
    }

    static boolean playsRespawn(boolean deathScreen, boolean hardcore) {
        // Su cinemática sale en lugar de la ventana de muerte: no hay si el mundo reaparece al momento (doImmediateRespawn), y en modo
        // extremo deja la ventana normal
        return deathScreen && !hardcore && enabled("DEATH_CINEMATIC");
    }

    private static boolean enabled(String option) {
        if (!ModList.get().isLoaded("comfyscinematics")) {
            return false;
        }
        try {
            Object value = Class.forName("com.comfyghoster.comfyscinematics.Config").getField(option).get(null);
            return !(value instanceof ModConfigSpec.BooleanValue flag) || flag.get();
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return true; // otra versión de Cinematics: se supone encendida, como siempre
        }
    }
}
