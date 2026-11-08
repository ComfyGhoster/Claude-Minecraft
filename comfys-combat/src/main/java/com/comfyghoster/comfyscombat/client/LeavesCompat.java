package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

// Compatibilidad con Rustling Leaves (hojas caídas simuladas que se amontonan en el suelo). No tiene API, pero su simulación
// tiene una función pública "explode" que el propio mod usa con las ráfagas de viento (la carga de viento de las brizas):
// con su último valor en true crea un remolino que empuja las hojas hacia fuera GIRANDO, justo lo que haría un giro de espada.
// Su radio es 2 + potencia x 2,2 (hasta 8), así que la potencia se calcula para que coincida con el radio del golpe.
// Todo por reflexión: si el mod no está o cambia por dentro, el giro funciona igual (sin mover hojas)
final class LeavesCompat {
    private static boolean resolved;
    private static Field simulationField;
    private static Method explode;

    private LeavesCompat() {
    }

    static void spin(Vec3 feet, double radius) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("rustling_leaves")) {
                try {
                    simulationField = Class.forName("com.pockyl.rustling_leaves.client.LeafManager").getDeclaredField("simulation");
                    simulationField.setAccessible(true);
                    explode = Class.forName("com.pockyl.rustling_leaves.sim.LeafSimulation")
                            .getMethod("explode", double.class, double.class, double.class, float.class, boolean.class);
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    ComfysCombat.LOGGER.warn("Rustling Leaves is installed but could not be reached (different version?); the spin attack will not push leaves", e);
                    explode = null;
                }
            }
        }
        if (explode == null) {
            return;
        }
        try {
            // La simulación solo existe con un mundo cargado
            Object simulation = simulationField.get(null);
            if (simulation != null) {
                float power = (float) Math.max(0.1, (radius - 2.0) / 2.2);
                explode.invoke(simulation, feet.x, feet.y + 0.1, feet.z, power, true);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCombat.LOGGER.warn("Calling Rustling Leaves failed; disabling the leaf push", e);
            explode = null;
        }
    }
}
