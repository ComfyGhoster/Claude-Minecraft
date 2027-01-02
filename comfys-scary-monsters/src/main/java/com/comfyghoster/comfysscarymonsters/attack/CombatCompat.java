package com.comfyghoster.comfysscarymonsters.attack;

import java.lang.reflect.Method;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

// Compatibilidad con Comfy's Combat: durante un duelo (1 vs 1, Espada vs Espada o Confrontamiento) ningún zombi se te sube encima.
// Por reflexión: si Combat no está (o es una versión vieja sin esa función), no pasa nada
public final class CombatCompat {
    private static boolean tried;
    private static Method inDuel;
    private static boolean triedAnnounce;
    private static Method announce;
    private static boolean triedShake;
    private static Method shakeOff;
    private static Method shakeImpact;

    private CombatCompat() {
    }

    // Un golpe a un jugador que haría daño dentro de "impactTicks": Combat saca su destello de "parry perfecto" y dice cuántos ticks hay que
    // esperar antes de empezarlo (0 = nada que esperar, o Combat no está)
    public static int announce(LivingEntity attacker, LivingEntity target, int impactTicks) {
        if (!triedAnnounce) {
            triedAnnounce = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    announce = Class.forName("com.comfyghoster.comfyscombat.Parry").getMethod("announce", net.minecraft.world.entity.Entity.class,
                            LivingEntity.class, int.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysScaryMonsters.LOGGER.warn("Comfy's Combat is installed but too old to announce hits (update it)");
                }
            }
        }
        if (announce == null) {
            return 0;
        }
        try {
            return (int) announce.invoke(null, attacker, target, impactTicks);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysScaryMonsters.LOGGER.warn("Announcing a hit to Comfy's Combat failed; disabling it", e);
            announce = null;
            return 0;
        }
    }

    // Quitarse al zombi de encima con el gesto del arma que lleva el jugador (Combat lo anima y lo reparte a todos). { ticks hasta que sale despedido,
    // velocidad al frente, hacia arriba, hacia la izquierda }, o null si Combat no está (entonces, el gesto de siempre)
    static double[] shakeOff(ServerPlayer player) {
        if (!triedShake) {
            triedShake = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    Class<?> api = Class.forName("com.comfyghoster.comfyscombat.CombatApi");
                    shakeImpact = api.getMethod("shakeOffImpact", ServerPlayer.class, LivingEntity.class);
                    shakeOff = api.getMethod("shakeOff", ServerPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysScaryMonsters.LOGGER.warn("Comfy's Combat is installed but too old to shake zombies off with each weapon (update it)");
                }
            }
        }
        if (shakeOff == null) {
            return null;
        }
        try {
            return shakeOff.invoke(null, player) instanceof double[] plan && plan.length == 4 ? plan : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysScaryMonsters.LOGGER.warn("Shaking a zombie off with Comfy's Combat failed; disabling it", e);
            shakeOff = null;
            return null;
        }
    }

    // El momento en que sale despedido: sonido, chispas y pausa del arma
    static void shakeImpact(ServerPlayer player, LivingEntity zombie) {
        try {
            shakeImpact.invoke(null, player, zombie);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysScaryMonsters.LOGGER.warn("The effects of shaking a zombie off failed", e);
        }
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
