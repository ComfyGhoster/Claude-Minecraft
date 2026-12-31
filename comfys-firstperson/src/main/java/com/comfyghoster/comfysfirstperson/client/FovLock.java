package com.comfyghoster.comfysfirstperson.client;

import org.joml.Math;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;

// Los brazos en primera persona NO dependen del campo de visión. Son parte del mundo, así que cuando el FOV se abre (al correr, con
// efectos de velocidad, la carga de otros mods...) se verían más pequeños y metidos hacia el centro, como si se adelantaran. Aquí se
// guarda cada fotograma el FOV real del mundo (después de todos los mods) y se calcula cuánto hay que separar los brazos del centro de
// la vista para que en pantalla queden igual que con el FOV de los ajustes. Solo se compensa cuando el FOV se ABRE (el zoom, que lo
// cierra, tiene su propia pose: las manos bajan)
public final class FovLock {
    private static float factor = 1.0f;

    private FovLock() {
    }

    public static void onFov(ViewportEvent.ComputeFov event) {
        // (el FOV del mundo; el de la mano de Minecraft se calcula aparte y no cuenta)
        if (!event.usedConfiguredFov()) {
            return;
        }
        double base = Minecraft.getInstance().options.fov().get();
        double now = event.getFOV();
        if (base <= 1.0 || now <= 1.0) {
            factor = 1.0f;
            return;
        }
        double ratio = Math.tan(Math.toRadians(now) * 0.5) / Math.tan(Math.toRadians(base) * 0.5);
        factor = (float) Mth.clamp(ratio, 1.0, 1.8);
    }

    // Cuánto separar del centro (1 = nada)
    static float factor() {
        return factor;
    }

}
