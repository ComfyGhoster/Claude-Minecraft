package com.comfyghoster.comfysvoice;

import java.lang.reflect.Method;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Combat (giro de espada y combate a mano de la serie):
// - al mantener el botón de atacar con una espada, Combat carga el giro: ahí no tiene sentido repetir el gruñido cada segundo
// - peleando a puñetazos (mano vacía o algo que no es un arma), mantener el botón no encadena golpes: tampoco se repite
// No dependemos de Combat al compilar: si está instalado, buscamos su clase CombatApi por el nombre (reflexión)
final class CombatCompat {
    private static boolean resolved;
    private static Method isChargingSpin;
    private static Method fightsWithFists;

    private CombatCompat() {
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!ModList.get().isLoaded("comfyscombat")) {
            return;
        }
        try {
            Class<?> api = Class.forName("com.comfyghoster.comfyscombat.CombatApi");
            isChargingSpin = api.getMethod("isChargingSpin");
            try {
                fightsWithFists = api.getMethod("fightsWithFists");
            } catch (NoSuchMethodException e) {
                // Versión de Combat sin combate a mano con objetos: se usa la regla de la mano vacía
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysVoice.LOGGER.warn("Comfy's Combat is installed but its CombatApi could not be found; attack sounds will repeat while charging", e);
        }
    }

    // True si el jugador está cargando el giro (solo en el cliente)
    static boolean isChargingSpin() {
        resolve();
        if (isChargingSpin == null) {
            return false;
        }
        try {
            return (boolean) isChargingSpin.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysVoice.LOGGER.warn("Calling Comfy's Combat failed; disabling the coordination", e);
            isChargingSpin = null;
            return false;
        }
    }

    // True si el jugador pelea a puñetazos (solo en el cliente). Sin Combat (o con una versión vieja): si la mano está vacía
    static boolean fightsWithFists(Minecraft mc) {
        resolve();
        if (fightsWithFists != null) {
            try {
                return (boolean) fightsWithFists.invoke(null);
            } catch (ReflectiveOperationException | RuntimeException e) {
                fightsWithFists = null;
            }
        }
        return mc.player != null && mc.player.getMainHandItem().isEmpty();
    }
}
