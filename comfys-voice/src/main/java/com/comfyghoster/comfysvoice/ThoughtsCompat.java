package com.comfyghoster.comfysvoice;

import java.lang.reflect.Method;

import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Thoughts (el otro mod de la serie).
// Thoughts tiene gritos de combate ("Take this!") que no deben sonar a la vez que el gruñido de ataque de Voice.
// No dependemos de Thoughts al compilar: si está instalado, buscamos su clase ThoughtsApi por el nombre (reflexión)
// y le preguntamos; si no está, no pasa nada y Voice funciona como siempre.
final class ThoughtsCompat {
    private static boolean resolved;
    private static Method onAttackClick;

    private ThoughtsCompat() {
    }

    // True si Thoughts dice un grito de combate ahora mismo (o acaba de empezar uno con este clic):
    // en ese caso Voice NO debe reproducir su sonido de ataque
    static boolean thoughtsHandlesAttack() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysthoughts")) {
                try {
                    onAttackClick = Class.forName("com.comfyghoster.comfysthoughts.ThoughtsApi").getMethod("onAttackClick");
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysVoice.LOGGER.warn("Comfy's Thoughts is installed but its ThoughtsApi could not be found; attack sounds will not be coordinated", e);
                }
            }
        }
        if (onAttackClick == null) {
            return false;
        }
        try {
            return (boolean) onAttackClick.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysVoice.LOGGER.warn("Calling Comfy's Thoughts failed; disabling the coordination", e);
            onAttackClick = null;
            return false;
        }
    }
}
