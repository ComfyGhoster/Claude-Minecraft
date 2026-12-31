package com.comfyghoster.comfysanimations.client;

import net.minecraft.util.Mth;

// LAS CURVAS con las que entran y salen los gestos de espera y las reacciones (GestureLayer)
final class Pose {
    private Pose() {
    }

    // Curva suave de 0 a 1 (empieza y acaba despacio)
    public static float smooth(float x) {
        x = Mth.clamp(x, 0.0f, 1.0f);
        return x * x * (3.0f - 2.0f * x);
    }

    // Sube suave entre "a" y "b" (ticks), se queda en 1 y baja suave entre "c" y "d". Sirve para encadenar gestos dentro de una animación
    public static float window(float t, float a, float b, float c, float d) {
        return smooth((t - a) / Math.max(0.001f, b - a)) * (1.0f - smooth((t - c) / Math.max(0.001f, d - c)));
    }
}
