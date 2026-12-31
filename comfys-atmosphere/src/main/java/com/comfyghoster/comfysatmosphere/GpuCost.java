package com.comfyghoster.comfysatmosphere;

import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

// CRONÓMETRO DE LA GRÁFICA: cuánto tarda la tarjeta gráfica en cada efecto del mod (sombras, bloom, rayos...). Sirve para saber qué
// efecto cuesta más en cada ordenador y decidir qué opciones dar. Va APAGADO por defecto (no cuesta nada): lo encienden las pruebas.
//
// Cómo funciona: se le pide a la gráfica que apunte la hora (un "timestamp") al empezar y al acabar cada efecto. La gráfica trabaja
// con retraso, así que la respuesta llega 2 o 3 fotogramas después: hay 4 medidas "en vuelo" por efecto y solo se leen las que ya
// están listas (si no, el juego tendría que esperar a la gráfica, y eso es justo lo que da tirones)
public final class GpuCost {
    public static final int SHADOW_MAP = 0;
    public static final int ENTITY_SHADOWS = 1;
    public static final int BLOOM = 2;
    public static final int RAYS = 3;
    public static final int COMPOSITE = 4;
    public static final int MOTION_BLUR = 5;
    public static final int UNDERWATER = 6;
    public static final int CLOUDS = 7;
    public static final int GLOW = 8;
    public static final int NIGHT_SKY = 9;
    public static final int DEPTH = 10;
    public static final int DOF = 11;
    public static final int SKY_EXTRAS = 12;
    public static final int EXPOSURE = 13;
    public static final int VOLUMETRIC = 14;
    public static final int ANTIALIASING = 15;
    private static final String[] NAMES = { "mapa de sombras", "sombras de entidades", "bloom", "rayos de sol", "color y mezcla final",
            "desenfoque de movimiento", "bajo el agua", "nubes", "brillo de las fuentes de luz",
            "cielo nocturno", "oclusion, sombras de contacto y contornos", "desenfoque de profundidad", "auroras, planetas y meteoros",
            "exposicion automatica", "luz volumetrica", "suavizado de bordes" };
    private static final int SECTIONS = NAMES.length;
    private static final int RING = 4;

    public static boolean enabled;
    private static boolean failed;
    // Los "relojes" de la gráfica: [efecto][medida en vuelo][inicio, fin]
    private static int[] queries;
    private static final int[] next = new int[SECTIONS];
    private static final boolean[][] pending = new boolean[SECTIONS][RING];
    private static final double[] sumMs = new double[SECTIONS];
    private static final int[] count = new int[SECTIONS];

    private GpuCost() {
    }

    public static void begin(int section) {
        if (!enabled || failed || !ready()) {
            return;
        }
        try {
            collect(section);
            int slot = next[section];
            // (si esa medida aún no había llegado, se pierde: mejor perder una medida que esperar a la gráfica)
            pending[section][slot] = false;
            GL33C.glQueryCounter(id(section, slot, 0), GL33C.GL_TIMESTAMP);
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void end(int section) {
        if (!enabled || failed || queries == null) {
            return;
        }
        try {
            int slot = next[section];
            GL33C.glQueryCounter(id(section, slot, 1), GL33C.GL_TIMESTAMP);
            pending[section][slot] = true;
            next[section] = (slot + 1) % RING;
        } catch (Throwable t) {
            fail(t);
        }
    }

    // Lee las medidas de ese efecto que ya estén listas (sin esperar nunca)
    private static void collect(int section) {
        for (int slot = 0; slot < RING; slot++) {
            if (!pending[section][slot]) {
                continue;
            }
            int endId = id(section, slot, 1);
            if (GL15C.glGetQueryObjecti(endId, GL15C.GL_QUERY_RESULT_AVAILABLE) == 0) {
                continue;
            }
            long t0 = GL33C.glGetQueryObjecti64(id(section, slot, 0), GL15C.GL_QUERY_RESULT);
            long t1 = GL33C.glGetQueryObjecti64(endId, GL15C.GL_QUERY_RESULT);
            pending[section][slot] = false;
            if (t1 > t0) {
                sumMs[section] += (t1 - t0) / 1_000_000.0;
                count[section]++;
            }
        }
    }

    // La media de cada efecto desde la última vez que se preguntó (y vuelve a empezar a contar)
    public static String takeReport() {
        StringBuilder text = new StringBuilder();
        for (int s = 0; s < SECTIONS; s++) {
            if (queries != null) {
                collect(s);
            }
            if (count[s] == 0) {
                continue;
            }
            if (text.length() > 0) {
                text.append(" · ");
            }
            text.append(NAMES[s]).append(' ').append(String.format(java.util.Locale.ROOT, "%.2f", sumMs[s] / count[s])).append(" ms");
            if (s == SHADOW_MAP) {
                // (el mapa de sombras no se dibuja en cada fotograma: cuántas veces se dibujó)
                text.append(" (×").append(count[s]).append(')');
            }
            sumMs[s] = 0.0;
            count[s] = 0;
        }
        return text.length() == 0 ? "sin medidas" : text.toString();
    }

    private static boolean ready() {
        if (queries == null) {
            queries = new int[SECTIONS * RING * 2];
            GL15C.glGenQueries(queries);
        }
        return true;
    }

    private static int id(int section, int slot, int which) {
        return queries[(section * RING + slot) * 2 + which];
    }

    private static void fail(Throwable t) {
        failed = true;
        ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: cannot time the graphics card ({})", t.toString());
    }
}
