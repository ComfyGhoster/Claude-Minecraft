package com.comfyghoster.comfysatmosphere.clouds;

import com.comfyghoster.comfysatmosphere.Config;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Está en el mismo paquete que Clouds para poder usar lo que no es público
public final class DevClouds {
    private DevClouds() {
    }

    // Muchas nubes con figura (y se rehacen)
    public static void debugFigures(boolean on) {
        CloudField.forceFigures = on;
        Clouds.version++;
    }

    // Un sitio DENTRO de una nube gruesa cerca de la cámara (en el mundo: x, y, z), o null si no hay ninguna cerca
    public static double[] findInside(ClientLevel level, Vec3 cam) {
        double wind = level.getGameTime() * Clouds.WIND * Config.CLOUD_WIND_SPEED.get();
        float amount = Clouds.amount(level, 1.0f);
        float base = Config.CLOUD_HEIGHT.get();
        float[] out = new float[2];
        for (int r = 0; r < 600; r += 8) {
            for (int a = 0; a < 24; a++) {
                double x = cam.x + wind + r * Math.cos(a * Math.PI / 12.0);
                double z = cam.z + r * Math.sin(a * Math.PI / 12.0);
                if (CloudField.column(x, z, amount, base, out) && out[1] - out[0] > 14.0f
                        && CloudField.column(x + 8.0, z, amount, base, out) && out[1] - out[0] > 14.0f) {
                    return new double[] { x - wind, (out[0] + out[1]) * 0.5, z };
                }
            }
        }
        return null;
    }

    // Qué parte del cielo tiene nube en un cuadrado de 1024 bloques alrededor de (x, z) (0 a 1), con la cantidad dada
    public static float coverageAt(double x, double z, float amount) {
        float[] out = new float[2];
        int hits = 0;
        int total = 0;
        for (int j = -32; j < 32; j++) {
            for (int i = -32; i < 32; i++) {
                total++;
                if (CloudField.column(x + i * 16.0, z + j * 16.0, amount, Config.CLOUD_HEIGHT.get(), out)) {
                    hits++;
                }
            }
        }
        return hits / (float) total;
    }
}
