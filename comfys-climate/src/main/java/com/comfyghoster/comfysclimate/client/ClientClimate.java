package com.comfyghoster.comfysclimate.client;

import com.comfyghoster.comfysclimate.ClimateNetwork;

import net.minecraft.util.Mth;

// Lo que el cliente sabe de su temperatura (se lo manda el servidor cada vez que cambia). Lo que se ve va suavizado para que los orbes
// y los efectos no den saltos
public final class ClientClimate {
    static float body;
    static float ambient;
    static float wet;
    // Los puntos de abrigo de lo que lleva puesto
    static float warmth;
    static boolean received;
    // Lo que se enseña (se acerca suave a "body")
    static float shown;

    private ClientClimate() {
    }

    public static void receive(ClimateNetwork.ClimatePayload payload) {
        body = payload.body();
        ambient = payload.ambient();
        wet = payload.wet();
        warmth = payload.warmth();
        if (!received) {
            shown = body;
        }
        received = true;
    }

    static void reset() {
        body = 0.0f;
        ambient = 0.0f;
        wet = 0.0f;
        warmth = 0.0f;
        shown = 0.0f;
        received = false;
    }

    // Cada fotograma: lo que se ve se acerca a la temperatura de verdad
    static void smooth(float dt) {
        shown += (body - shown) * Mth.clamp(dt * 3.0f, 0.0f, 1.0f);
    }

    public static float shown() {
        return received ? shown : 0.0f;
    }
}
