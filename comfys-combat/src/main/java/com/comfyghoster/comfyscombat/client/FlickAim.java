package com.comfyghoster.comfyscombat.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

// Hacia dónde movía la cámara el jugador (tú) al empezar un golpe: la estela de ese golpe se inclina en diagonal según esa
// dirección. Solo vale para tus golpes (los de otros jugadores salen con su estela normal) y solo en el tick en que empiezan
final class FlickAim {
    // Movimiento de la cámara en los últimos ticks (grados): yaw positivo = hacia la derecha; pitch positivo = hacia abajo
    private static double yaw;
    private static double pitch;
    private static long tick = Long.MIN_VALUE / 2;
    private static final int VALID_TICKS = 3;

    private FlickAim() {
    }

    static void set(double yawDegrees, double pitchDegrees, long gameTick) {
        yaw = yawDegrees;
        pitch = pitchDegrees;
        tick = gameTick;
    }

    private static boolean fresh(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == entity && mc.level != null && mc.level.getGameTime() - tick <= VALID_TICKS;
    }

    // Inclinación (grados) de un tajo horizontal: según lo que subió o bajó la cámara a la vez
    static double tilt(Entity entity) {
        return fresh(entity) ? Mth.clamp(pitch * 1.2, -45.0, 45.0) : 0.0;
    }

    // Giro (grados) de un tajo vertical hacia un lado: según lo que se movió la cámara de lado a la vez
    static double turn(Entity entity) {
        return fresh(entity) ? Mth.clamp(yaw * 1.0, -45.0, 45.0) : 0.0;
    }
}
