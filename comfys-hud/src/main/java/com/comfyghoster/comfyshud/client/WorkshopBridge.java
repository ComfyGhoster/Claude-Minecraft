package com.comfyghoster.comfyshud.client;

import java.lang.reflect.Method;

import net.neoforged.fml.ModList;

// Puente con Comfy's Workshop (por reflexión: sin él no hay botón): el libro de recetas del jugador, que enseña TODAS las recetas
// (el de Workshop, tecla J). Si cambian los nombres en Workshop, hay que cambiarlos aquí
final class WorkshopBridge {
    private static boolean resolved;
    private static Method open;

    private WorkshopBridge() {
    }

    static boolean available() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysworkshop")) {
                try {
                    open = Class.forName("com.comfyghoster.comfysworkshop.client.RecipeBookScreen").getMethod("open");
                } catch (ReflectiveOperationException | LinkageError e) {
                    com.comfyghoster.comfyshud.ComfysHud.LOGGER.warn("Comfy's Workshop is installed but its recipe book was not found (old version?)", e);
                }
            }
        }
        return open != null;
    }

    static void open() {
        if (available()) {
            try {
                open.invoke(null);
            } catch (ReflectiveOperationException | RuntimeException e) {
                open = null;
            }
        }
    }
}