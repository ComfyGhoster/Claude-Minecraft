package com.comfyghoster.comfyscombat.client;

import net.minecraft.client.player.AbstractClientPlayer;

// Cuánto avanza un jugador por tick (bloques, en horizontal), para los modificadores de Player Animator. Ellos NO pueden usar
// getX() - xo: su tick va al PRINCIPIO del tick del jugador, cuando Minecraft acaba de igualar la posición anterior a la actual, y siempre
// da 0 (por eso las piernas se quedaban quietas al andar cubierto o con el mazo alzado). Aquí se recuerda dónde estaba en el tick anterior
final class Pace {
    private double x;
    private double z;
    private double dx;
    private double dz;
    private int tick = Integer.MIN_VALUE / 2;

    // Se llama una vez por tick. (Si la capa estuvo parada, o fue un teletransporte, cuenta como quieto)
    double step(AbstractClientPlayer player) {
        dx = player.getX() - x;
        dz = player.getZ() - z;
        boolean known = player.tickCount - tick == 1;
        x = player.getX();
        z = player.getZ();
        tick = player.tickCount;
        double speed = Math.sqrt(dx * dx + dz * dz);
        return known && speed < 4.0 ? speed : 0.0;
    }

    // Hacia dónde fue ese último paso
    double dx() {
        return dx;
    }

    double dz() {
        return dz;
    }
}
