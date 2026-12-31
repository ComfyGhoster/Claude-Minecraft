package com.comfyghoster.comfysatmosphere.sky;

import java.lang.reflect.Method;

import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

// PUENTE OPCIONAL CON COMFY'S SCARY MONSTERS: los eventos lunares que cambian el juego (la LUNA ZOMBIE) los decide ese mod en el
// servidor (con la semilla del mundo) y se los manda a los clientes. Atmosphere solo los DIBUJA. Se pregunta por reflexión a su API
// (api.LunarEventsApi.isZombieMoon), así ninguno depende del otro: sin Scary Monsters, la luna zombie no sale nunca.
// La respuesta se guarda un tick (el cielo, la niebla y las nubes la piden varias veces por fotograma)
final class ScaryMonstersBridge {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static boolean resolved;
    private static Method isZombieMoon;
    private static Level cachedLevel;
    private static long cachedTime = Long.MIN_VALUE;
    private static boolean cached;

    private ScaryMonstersBridge() {
    }

    static boolean isZombieMoon(Level level) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysscarymonsters")) {
                try {
                    isZombieMoon = Class.forName("com.comfyghoster.comfysscarymonsters.api.LunarEventsApi").getMethod("isZombieMoon", Level.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    LOGGER.warn("Comfy's Scary Monsters is installed but its lunar events API was not found; no zombie moon visuals", e);
                }
            }
        }
        if (isZombieMoon == null || level == null) {
            return false;
        }
        long time = level.getGameTime();
        if (level == cachedLevel && time == cachedTime) {
            return cached;
        }
        try {
            cached = (boolean) isZombieMoon.invoke(null, level);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("Comfy's Scary Monsters lunar events API failed; no zombie moon visuals from now on", e);
            isZombieMoon = null;
            cached = false;
        }
        cachedLevel = level;
        cachedTime = time;
        return cached;
    }
}
