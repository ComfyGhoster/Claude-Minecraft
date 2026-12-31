package com.comfyghoster.comfysscarymonsters.attack;

import java.lang.reflect.Method;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

// Compatibilidad con Comfy's Combat: durante un duelo (1 vs 1, Espada vs Espada o Confrontamiento) ningún zombi se te sube encima.
// Por reflexión: si Combat no está (o es una versión vieja sin esa función), no pasa nada
final class CombatCompat {
    private static boolean tried;
    private static Method inDuel;

    private CombatCompat() {
    }

    static boolean inDuel(ServerPlayer player) {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    inDuel = Class.forName("com.comfyghoster.comfyscombat.duel.TangleCrowd").getMethod("inDuel", LivingEntity.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysScaryMonsters.LOGGER.warn("Comfy's Combat is installed but too old to tell about its duels (update it)");
                }
            }
        }
        if (inDuel == null) {
            return false;
        }
        try {
            return (boolean) inDuel.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysScaryMonsters.LOGGER.warn("Asking Comfy's Combat about duels failed; disabling it", e);
            inDuel = null;
            return false;
        }
    }
}
