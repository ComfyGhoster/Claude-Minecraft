package com.comfyghoster.comfysmovements;

import java.util.Map;

import com.google.common.collect.MapMaker;

// Mapas con un jugador como clave que se vacían solos cuando el jugador deja de existir. Comparan el OBJETO (==), no el número de entidad:
// - al reaparecer, el jugador nuevo tiene el mismo número que el muerto y Minecraft los da por iguales (con un WeakHashMap normal heredaba
//   su estado: reaparecía "deslizándose" o "gateando")
// - Player Animator crea sus capas ANTES de que el jugador reciba su número: lo guardado entonces ya no se encontraba después
// Sirven desde varios hilos a la vez y no admiten valores null
public final class PlayerMaps {
    private PlayerMaps() {
    }

    public static <K, V> Map<K, V> create() {
        return new MapMaker().weakKeys().makeMap();
    }
}
