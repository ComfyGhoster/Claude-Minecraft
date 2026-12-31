package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Method;

import net.neoforged.fml.ModList;

// Puente con Comfy's Scary Monsters (por reflexión: si no está, no hace nada). Sus criaturas reaccionan a los golpes en tu pantalla; aquí
// se le dice lo fuerte que fue cada golpe de Combat (0 suave ... 3 muy fuerte), para que la reacción vaya a juego (un remate o el giro
// las mandan más lejos que un golpe rápido)
final class ScaryMonstersCompat {
    private static boolean resolved;
    private static Method boost;
    private static Method recoil;

    private ScaryMonstersCompat() {
    }

    // Un parry o un choque: "entityId" sale rebotado, lejos de (fromX, fromZ), con esta fuerza (como la de un golpe: 1 normal)
    static void recoil(int entityId, double fromX, double fromZ, float power) {
        hit(-1, 0);
        if (recoil == null) {
            return;
        }
        try {
            recoil.invoke(null, entityId, fromX, fromZ, power);
        } catch (ReflectiveOperationException | RuntimeException e) {
            recoil = null;
        }
    }

    static void hit(int targetId, int strength) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysscarymonsters")) {
                try {
                    Class<?> reactions = Class.forName("com.comfyghoster.comfysscarymonsters.client.ReactionClient");
                    boost = reactions.getMethod("boost", int.class, int.class);
                    recoil = reactions.getMethod("recoil", int.class, double.class, double.class, float.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    boost = null;
                    recoil = null;
                }
            }
        }
        if (boost == null || targetId < 0) {
            return;
        }
        try {
            boost.invoke(null, targetId, strength);
        } catch (ReflectiveOperationException | RuntimeException e) {
            boost = null;
        }
    }
}
