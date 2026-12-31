package com.comfyghoster.comfysatmosphere.post;

import java.lang.reflect.Method;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

// Comfy's First Person, por reflexión (no es obligatorio): ¿se ve ahora una PATADA en primera persona? La pierna pasa muy cerca de la
// cámara (sobre todo en la patada giratoria del elfo, que cruza el centro de la pantalla) y el desenfoque de profundidad y el motion blur
// la emborronarían. Devuelve un peso suave de 0 a 1 (1 = patada giratoria; 0,7 = otra patada) para dejar nítido lo muy cercano
public final class FirstPersonKick {
    private static boolean tried;
    private static Method legFocus;
    private static float weight;
    private static long lastNanos;

    private FirstPersonKick() {
    }

    private static float raw() {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("comfysfirstperson")) {
                try {
                    legFocus = Class.forName("com.comfyghoster.comfysfirstperson.client.FirstPersonLayer").getMethod("legFocus");
                } catch (ReflectiveOperationException | LinkageError e) {
                    legFocus = null;
                }
            }
        }
        if (legFocus == null || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            return 0.0f;
        }
        try {
            float v = (Float) legFocus.invoke(null);
            return v >= 1.5f ? 1.0f : v > 0.0f ? 0.7f : 0.0f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            legFocus = null;
            return 0.0f;
        }
    }

    // Se llama una vez por fotograma: sube rápido al empezar la patada (~0,05 s) y baja algo más despacio al acabar (~0,25 s)
    public static float update() {
        float target = raw();
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 1.0f : Math.min(0.25f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        float tau = target > weight ? 0.05f : 0.25f;
        weight += (target - weight) * (1.0f - (float) Math.exp(-dt / tau));
        return weight;
    }

    // El último peso calculado (sin actualizar)
    public static float weight() {
        return weight;
    }
}
