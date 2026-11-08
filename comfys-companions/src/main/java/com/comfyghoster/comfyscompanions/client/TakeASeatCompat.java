package com.comfyghoster.comfyscompanions.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfyscompanions.ComfysCompanions;

import net.neoforged.fml.ModList;

// Compatibilidad opcional con el mod "Take a Seat" (la animación de sentarse con una tecla).
// Ese mod no tiene API para otros mods; lo único público es TakeASeatClient.isSitting(), que dice si TU jugador está sentado
// ahora mismo (se activa al pulsar su tecla y se desactiva al levantarte). Aquí solo se lee eso, por reflexión: no dependemos
// de ese mod al compilar, y si no está instalado no se hace nada.
public final class TakeASeatCompat {
    private static boolean checked;
    private static Method isSitting;

    private TakeASeatCompat() {
    }

    // ¿Está sentado el jugador local con Take a Seat? (false si el mod no está o algo falla)
    public static boolean isSitting() {
        if (!checked) {
            checked = true;
            if (ModList.get().isLoaded("takeaseat")) {
                try {
                    isSitting = Class.forName("com.takeaseat.client.TakeASeatClient").getMethod("isSitting");
                    ComfysCompanions.LOGGER.info("Take a Seat detected: Asha will sit down with you");
                } catch (ReflectiveOperationException | LinkageError error) {
                    ComfysCompanions.LOGGER.warn("Take a Seat is installed but its client class could not be found; Asha will not sit with you", error);
                }
            }
        }
        if (isSitting == null) {
            return false;
        }
        try {
            return (boolean) isSitting.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException error) {
            ComfysCompanions.LOGGER.warn("Reading Take a Seat failed; Asha will no longer sit with you", error);
            isSitting = null;
            return false;
        }
    }
}
