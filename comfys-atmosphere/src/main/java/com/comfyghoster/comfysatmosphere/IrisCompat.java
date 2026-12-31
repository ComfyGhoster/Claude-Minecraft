package com.comfyghoster.comfysatmosphere;

import java.lang.reflect.Method;

import net.neoforged.fml.ModList;

// Iris: si tienes un shaderpack puesto, él dibuja el terreno con sus propios shaders y ya trae sus sombras, así que Comfy's Atmosphere se
// aparta (no dibuja su mapa de sombras). Se mira con reflexión (sin depender de Iris al compilar), usando su API pública
public final class IrisCompat {
    private static boolean looked;
    private static Object api;
    private static Method inUse;
    // (los argumentos vacíos, creados una vez: si no, Java crea una lista vacía nueva en cada llamada, varias por fotograma)
    private static final Object[] NO_ARGS = new Object[0];

    private IrisCompat() {
    }

    public static boolean shaderPackInUse() {
        if (!looked) {
            looked = true;
            if (ModList.get().isLoaded("iris")) {
                try {
                    Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    api = type.getMethod("getInstance").invoke(null);
                    inUse = type.getMethod("isShaderPackInUse");
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: could not ask Iris whether a shader pack is in use", e);
                }
            }
        }
        if (inUse == null) {
            return false;
        }
        try {
            return (Boolean) inUse.invoke(api, NO_ARGS);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
