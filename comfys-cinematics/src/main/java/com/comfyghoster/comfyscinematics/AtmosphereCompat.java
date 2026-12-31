package com.comfyghoster.comfyscinematics;

import java.lang.reflect.Method;

import net.neoforged.fml.ModList;

// Comfy's Atmosphere (por reflexión: si no está, no cambia nada): sus nubes las lleva el viento con el tiempo del juego, que al dormir no
// salta. Se le pide que las adelante. Con una versión sin ese método, sus nubes cambian de forma y de luz con la hora, pero no corren
final class AtmosphereCompat {
    // (con volumen y más cerca que las de Minecraft: a la velocidad entera pasan demasiado deprisa)
    private static final double PACE = 0.5;
    private static boolean resolved;
    private static Method drift;

    private AtmosphereCompat() {
    }

    // Adelanta sus nubes "ticks" ticks de viento. false = no está o no lleva ella las nubes ahora (hay que mover las de Minecraft)
    static boolean driftClouds(double ticks) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysatmosphere")) {
                try {
                    drift = Class.forName("com.comfyghoster.comfysatmosphere.clouds.Clouds").getMethod("addDrift", double.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    drift = null;
                }
            }
        }
        if (drift == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(drift.invoke(null, ticks * PACE));
        } catch (ReflectiveOperationException | RuntimeException e) {
            drift = null;
            return false;
        }
    }
}
