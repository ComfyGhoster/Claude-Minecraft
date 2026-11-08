package com.comfyghoster.comfysthoughts;

import java.lang.reflect.Method;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con el mod "Cinematic Respawn" (la animación de cámara que sale al morir y reaparecer).
// Sin esto, la frase de entrada al mundo / reaparición suena en cuanto vuelves a tener control del jugador, que es
// ANTES de que acabe la animación del otro mod. Aquí se pregunta si la animación sigue en marcha para esperar a que termine.
//
// - Si el mod NO está instalado, se comprueba una sola vez al arrancar el juego (init) y después no se hace nada más.
// - Si el jugador omite la animación con su tecla (espacio por defecto), la espera se quita al instante.
// - Si la animación acaba sola, se espera un poco más (1,5 s) para que no pegue justo con el último fotograma.
// No dependemos de ese mod al compilar: se busca su clase por el nombre (reflexión).
final class CinematicRespawnCompat {
    private static final int GRACE_TICKS = 30;
    // Nombre de la tecla de "omitir" de Cinematic Respawn (se ve en Controles)
    private static final String SKIP_KEY_NAME = "key.cinematic_respawn.skip_cinematic";
    // Si la tecla de omitir estaba pulsada en los últimos ticks cuando acabó la animación, se considera que la omitió
    private static final int SKIP_WINDOW_TICKS = 6;

    private static boolean installed;
    private static Method isActive;
    @javax.annotation.Nullable
    private static KeyMapping skipKey;
    private static boolean skipKeySearched;

    private static boolean wasActive;
    private static int ticksSinceSkipKey = 100;
    private static int grace;

    private CinematicRespawnCompat() {
    }

    // Se llama UNA vez, al terminar de cargar el juego: ¿está instalado Cinematic Respawn?
    static void init() {
        installed = ModList.get().isLoaded("cinematic_respawn");
        if (!installed) {
            return;
        }
        try {
            isActive = Class.forName("net.gamev.cinematic_respawn.client.RespawnCinematicController").getMethod("isActive");
            ComfysThoughts.LOGGER.info("Cinematic Respawn detected: join/respawn thoughts will wait for its animation");
        } catch (ReflectiveOperationException | LinkageError e) {
            installed = false;
            ComfysThoughts.LOGGER.warn("Cinematic Respawn is installed but its controller could not be found; the join/respawn thoughts will not wait for its animation", e);
        }
    }

    // Se llama una vez por tick. Devuelve true mientras dura la animación (y un momento después si acabó sola)
    static boolean tickBusy() {
        if (!installed) {
            return false;
        }
        boolean active;
        try {
            active = (boolean) isActive.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysThoughts.LOGGER.warn("Calling Cinematic Respawn failed; disabling the coordination", e);
            installed = false;
            return false;
        }
        if (active) {
            if (!wasActive) {
                wasActive = true;
                ticksSinceSkipKey = 100;
            }
            KeyMapping key = skipKey();
            if (key != null && key.isDown()) {
                ticksSinceSkipKey = 0;
            } else if (ticksSinceSkipKey < 1000) {
                ticksSinceSkipKey++;
            }
            grace = 0;
            return true;
        }
        if (wasActive) {
            // Acaba de terminar: si la tecla de omitir estaba pulsada hace un momento, la ha omitido y no hay espera
            wasActive = false;
            grace = ticksSinceSkipKey <= SKIP_WINDOW_TICKS ? 0 : GRACE_TICKS;
        }
        if (grace > 0) {
            grace--;
            return true;
        }
        return false;
    }

    // Busca la tecla de omitir entre las teclas del juego (una sola vez)
    @javax.annotation.Nullable
    private static KeyMapping skipKey() {
        if (!skipKeySearched) {
            skipKeySearched = true;
            for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
                if (SKIP_KEY_NAME.equals(mapping.getName())) {
                    skipKey = mapping;
                    break;
                }
            }
        }
        return skipKey;
    }
}
