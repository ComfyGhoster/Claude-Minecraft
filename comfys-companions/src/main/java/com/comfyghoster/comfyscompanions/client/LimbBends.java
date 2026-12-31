package com.comfyghoster.comfyscompanions.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

// ¿Están activados los dobleces de codos y rodillas? Es una opción de Comfy's Core ("limbBends", en la pestaña Animaciones de
// Comfy's HUD) que vale para todos los mods Comfy's. Se pregunta por su nombre, sin depender de ese mod: si no está, sí se doblan
public final class LimbBends {
    private static boolean looked;
    private static MethodHandle enabled;

    private LimbBends() {
    }

    public static boolean enabled() {
        if (!looked) {
            looked = true;
            try {
                Class<?> type = Class.forName("com.comfyghoster.comfyscore.api.client.LimbBends");
                enabled = MethodHandles.publicLookup().findStatic(type, "enabled", MethodType.methodType(boolean.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                enabled = null;
            }
        }
        if (enabled == null) {
            return true;
        }
        try {
            return (boolean) enabled.invokeExact();
        } catch (Throwable e) {
            return true;
        }
    }
}
