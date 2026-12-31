package com.comfyghoster.comfysscarymonsters.attack;

import java.lang.reflect.Method;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad con Comfy's Movements: el esquive (E) evita el salto de los zombis. Movements tiene
// MovementsApi.tryDodge(ServerPlayer): "¿está esquivando ahora?" (y si es justo a tiempo, cámara lenta y "¡Esquivado!").
// Por reflexión: si Movements no está (o es una versión vieja sin esa función), no hay esquive y no pasa nada más
public final class MovementsCompat {
    private static boolean tried;
    private static Method tryDodge;

    private MovementsCompat() {
    }

    public static boolean tryDodge(ServerPlayer player) {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    tryDodge = Class.forName("com.comfyghoster.comfysmovements.MovementsApi").getMethod("tryDodge", ServerPlayer.class);
                    ComfysScaryMonsters.LOGGER.debug("Comfy's Movements found: its dodge avoids zombie lunges");
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysScaryMonsters.LOGGER.warn("Comfy's Movements is installed but too old to dodge zombie lunges (update it)");
                }
            }
        }
        if (tryDodge == null) {
            return false;
        }
        try {
            return (boolean) tryDodge.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysScaryMonsters.LOGGER.warn("Asking Comfy's Movements about the dodge failed; disabling it", e);
            tryDodge = null;
            return false;
        }
    }
}
