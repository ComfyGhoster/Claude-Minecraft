package com.comfyghoster.comfysmelodies;

import java.lang.reflect.Method;

import net.neoforged.fml.ModList;

// Absolute AFK Cinema (opcional) trae su propia música para sus cinemáticas. Para no solaparse con ella, el director de Comfy's
// Melodies se aparta mientras la cinemática está en marcha. Se mira por reflexión (CinemaController.INSTANCE.isActive()), así que
// sin ese mod no pasa nada
final class AfkCinemaCompat {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static boolean resolved;
    private static Object controller;
    private static Method[] checks = new Method[0];

    private AfkCinemaCompat() {
    }

    static boolean playing() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("absoluteafkcinema")) {
                try {
                    Class<?> type = Class.forName("de.delinked.absoluteafkcinema.client.CinemaController");
                    controller = type.getField("INSTANCE").get(null);
                    checks = new Method[] { type.getMethod("isActive"), type.getMethod("isShowing") };
                } catch (ReflectiveOperationException | LinkageError e) {
                    LOGGER.warn("Absolute AFK Cinema is installed but its controller was not found; the music may overlap", e);
                }
            }
        }
        if (controller == null) {
            return false;
        }
        try {
            for (Method check : checks) {
                if ((boolean) check.invoke(controller)) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            controller = null;
        }
        return false;
    }
}
