package com.comfyghoster.comfysmelodies;

import java.lang.reflect.Method;

import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

// Comfy's Scary Monsters (opcional) decide los EVENTOS LUNARES de juego, como la luna zombie (en el servidor, con la semilla del mundo,
// y se lo manda a los clientes). Se le pregunta por reflexión a su API (api.LunarEventsApi.isZombieMoon), así que sin ese mod no pasa
// nada: nunca hay luna zombie
final class ScaryMonstersCompat {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static boolean resolved;
    private static Method isZombieMoon;

    private ScaryMonstersCompat() {
    }

    static boolean isZombieMoon(Level level) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysscarymonsters")) {
                try {
                    isZombieMoon = Class.forName("com.comfyghoster.comfysscarymonsters.api.LunarEventsApi").getMethod("isZombieMoon", Level.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    LOGGER.warn("Comfy's Scary Monsters is installed but its lunar events API was not found; no zombie moon music", e);
                }
            }
        }
        if (isZombieMoon == null) {
            return false;
        }
        try {
            return (boolean) isZombieMoon.invoke(null, level);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("Comfy's Scary Monsters lunar events API failed; no zombie moon music from now on", e);
            isZombieMoon = null;
            return false;
        }
    }
}
