package com.comfyghoster.comfystales.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad con Rustling Leaves (hojas caídas simuladas en el suelo). No tiene API, pero su simulación tiene
// funciones públicas que el propio mod usa (como en Comfy's Combat):
// - disturb(...): lo que pasa cuando algo atraviesa las hojas; su último número es la fuerza del golpe al aterrizar.
//   Rustling Leaves ya lo hace con todo el mundo, pero aquí se le da un golpe extra al pisar en cada brinco para que las
//   hojas salten.
// - blow(x, y, z, dirección x/y/z, longitud, apertura, fuerza): una corriente de viento. Detrás del elfo y hacia donde
//   va, arrastra las hojas tras él: "le siguen".
// Los valores no están probados con el mod (no está en el entorno de pruebas). Todo por reflexión: si el mod no está o
// cambia por dentro, los brincos funcionan igual (sin mover hojas)
final class LeavesCompat {
    // Solo cerca de la cámara (la simulación de hojas no llega más lejos)
    private static final double MAX_DISTANCE = 48.0;
    // Golpe extra al pisar (Rustling Leaves usa la velocidad de caída; un brinco cae a ~0,2)
    private static final float LANDING_IMPACT = 0.45f;
    // La corriente: empieza este tanto detrás del jugador, mide esto, se abre esto y empuja con esta fuerza
    private static final float GUST_BEHIND = 1.2f;
    private static final float GUST_LENGTH = 3.5f;
    private static final float GUST_SPREAD = 0.45f;
    private static final float GUST_POWER = 0.3f;
    private static final float GUST_LIFT = 0.12f;

    private static boolean resolved;
    private static Field simulationField;
    private static Method disturb;
    private static Method blow;

    private LeavesCompat() {
    }

    // dx, dz: lo que avanzó en el último tick (la dirección en la que va)
    static void hopLanding(AbstractClientPlayer player, double dx, double dz) {
        if (!resolve()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.distanceToSqr(player) > MAX_DISTANCE * MAX_DISTANCE) {
            return;
        }
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-3) {
            return;
        }
        float dirX = (float) (dx / length);
        float dirZ = (float) (dz / length);
        try {
            // La simulación solo existe con un mundo cargado
            Object simulation = simulationField.get(null);
            if (simulation == null) {
                return;
            }
            disturb.invoke(simulation, player.getX(), player.getY(), player.getZ(), dx, -0.2, dz,
                    player.getBbWidth(), player.getBbHeight(), false, LANDING_IMPACT);
            blow.invoke(simulation, player.getX() - dirX * GUST_BEHIND, player.getY() + 0.15, player.getZ() - dirZ * GUST_BEHIND,
                    dirX, GUST_LIFT, dirZ, GUST_LENGTH, GUST_SPREAD, GUST_POWER);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysTales.LOGGER.warn("Calling Rustling Leaves failed; the Deer Step will no longer move leaves", e);
            disturb = null;
        }
    }

    private static boolean resolve() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("rustling_leaves")) {
                try {
                    simulationField = Class.forName("com.pockyl.rustling_leaves.client.LeafManager").getDeclaredField("simulation");
                    simulationField.setAccessible(true);
                    Class<?> simulation = Class.forName("com.pockyl.rustling_leaves.sim.LeafSimulation");
                    disturb = simulation.getMethod("disturb", double.class, double.class, double.class, double.class,
                            double.class, double.class, float.class, float.class, boolean.class, float.class);
                    blow = simulation.getMethod("blow", double.class, double.class, double.class, float.class, float.class,
                            float.class, float.class, float.class, float.class);
                    ComfysTales.LOGGER.info("Rustling Leaves found: the Deer Step hops stir up the fallen leaves");
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    ComfysTales.LOGGER.warn("Rustling Leaves is installed but could not be reached (different version?); "
                            + "the Deer Step hops will not move leaves", e);
                    disturb = null;
                }
            }
        }
        return disturb != null && blow != null;
    }
}
