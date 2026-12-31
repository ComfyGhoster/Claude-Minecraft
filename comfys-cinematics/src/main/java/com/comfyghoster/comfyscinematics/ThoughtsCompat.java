package com.comfyghoster.comfyscinematics;

import java.lang.reflect.Method;

import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

// Puente con Comfy's Thoughts (por reflexión: si no está instalado, no pasa nada): la voz de entrada al mundo y los textos.
// Si cambias los nombres de ThoughtsApi en Thoughts, hay que cambiarlos aquí
final class ThoughtsCompat {
    private static boolean resolved;
    private static Method joinWorld;
    private static Method showText;
    private static Method respawn;

    private ThoughtsCompat() {
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!ModList.get().isLoaded("comfysthoughts")) {
            return;
        }
        try {
            Class<?> api = Class.forName("com.comfyghoster.comfysthoughts.ThoughtsApi");
            joinWorld = api.getMethod("playJoinWorld");
            showText = api.getMethod("showText", Component.class, int.class);
            respawn = api.getMethod("playRespawn");
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysCinematics.LOGGER.warn("Comfy's Thoughts is installed but its API could not be found (old version?)", e);
        }
    }

    // La frase de entrada al mundo (con su audio)
    static void joinWorld() {
        resolve();
        call(joinWorld);
    }

    // La frase de reaparecer (con su audio)
    static void respawn() {
        resolve();
        call(respawn);
    }

    // Un texto con el estilo de los pensamientos
    static void say(Component text, int ticks) {
        resolve();
        call(showText, text, ticks);
    }

    private static void call(Method method, Object... args) {
        if (method == null) {
            return;
        }
        try {
            method.invoke(null, args);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCinematics.LOGGER.warn("Calling Comfy's Thoughts failed", e);
        }
    }
}