package com.comfyghoster.comfystales.client;

import java.lang.reflect.Method;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

// Puente con Comfy's Melodies (opcional) para el "Está sonando" de la pausa y la lista de canciones. Va por reflexión a su clase
// MelodiesApi: así Tales funciona igual sin Melodies (y Melodies sin Tales). Si algo falla, el puente se apaga y no se muestra nada
final class MelodiesBridge {
    private static boolean resolved;
    @Nullable
    private static Class<?> api;

    private MelodiesBridge() {
    }

    static boolean available() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysmelodies")) {
                try {
                    api = Class.forName("com.comfyghoster.comfysmelodies.MelodiesApi");
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysTales.LOGGER.warn("Comfy's Melodies is installed but its API was not found", e);
                }
            }
        }
        return api != null;
    }

    @Nullable
    private static Object call(String name, Class<?>[] types, Object... args) {
        if (!available()) {
            return null;
        }
        try {
            Method m = api.getMethod(name, types);
            return m.invoke(null, args);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            ComfysTales.LOGGER.warn("Comfy's Melodies API call '{}' failed; hiding the music menu", name, e);
            api = null;
            return null;
        }
    }

    // El título de lo que suena, o null si hay silencio
    @Nullable
    static Component nowPlaying() {
        return call("nowPlaying", new Class<?>[0]) instanceof Component c ? c : null;
    }

    @Nullable
    static String currentId() {
        return call("currentId", new Class<?>[0]) instanceof String s ? s : null;
    }

    static Component silencePhrase() {
        return call("silencePhrase", new Class<?>[0]) instanceof Component c ? c : Component.empty();
    }

    // Todas las canciones: {grupo, id, título}
    @SuppressWarnings("unchecked")
    static List<String[]> library() {
        Object o = call("library", new Class<?>[0]);
        return o instanceof List<?> list ? (List<String[]>) list : List.of();
    }

    static boolean musicPaused() {
        return call("isMusicPaused", new Class<?>[0]) instanceof Boolean b && b;
    }

    static boolean togglePause() {
        return call("toggleMusicPause", new Class<?>[0]) instanceof Boolean b && b;
    }

    static boolean canChoose() {
        return call("canChoose", new Class<?>[0]) instanceof Boolean b && b;
    }

    static boolean choose(String id) {
        return call("choose", new Class<?>[] { String.class }, id) instanceof Boolean b && b;
    }
}
