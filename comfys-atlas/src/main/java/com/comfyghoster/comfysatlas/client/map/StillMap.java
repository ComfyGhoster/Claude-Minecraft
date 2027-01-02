package com.comfyghoster.comfysatlas.client.map;

import java.util.Arrays;

import net.minecraft.util.Mth;

// EL DIBUJO QUIETO del mapa de la mano: el terreno dividido en casillas fijas al mundo (del tamaño de un píxel de la página). Cada casilla se pinta una sola
// vez, con la media de sus bloques, y se queda así: al andar el dibujo se desliza entero, sin parpadear. Lo que cambie en el mundo sale al volver a abrir o
// cerrar el libro (refresh). Lo que aún no está explorado sí se va añadiendo
final class StillMap {
    // (casillas guardadas: una ventana que da la vuelta sobre sí misma; de sobra para las dos páginas)
    private static final int SIDE = 512;
    private static final int[] COLORS = new int[SIDE * SIDE];
    private static final long[] KEYS = new long[SIDE * SIDE];
    private static int cell = 1;
    private static String dimension = "";

    private StillMap() {
    }

    static void refresh() {
        Arrays.fill(KEYS, Long.MIN_VALUE);
    }

    // Antes de cada repintado: bloques que mide el lado de una casilla
    static void prepare(float zoom) {
        int wanted = Math.max(1, Math.round(1.0f / zoom));
        String now = String.valueOf(MapStore.dimension());
        if (wanted != cell || !now.equals(dimension)) {
            cell = wanted;
            dimension = now;
            refresh();
        }
    }

    // El color (ARGB, 0 = sin explorar) de la casilla donde cae ese punto del mundo
    static int at(double x, double z) {
        int cx = Math.floorDiv(Mth.floor(x), cell), cz = Math.floorDiv(Mth.floor(z), cell);
        int i = (cz & SIDE - 1) * SIDE + (cx & SIDE - 1);
        long key = (long) cx << 32 | cz & 0xFFFFFFFFL;
        if (KEYS[i] == key) {
            return COLORS[i];
        }
        int r = 0, g = 0, b = 0, n = 0;
        for (int dz = 0; dz < cell; dz++) {
            for (int dx = 0; dx < cell; dx++) {
                int c = MapStore.sample(cx * cell + dx, cz * cell + dz);
                if (c >>> 24 != 0) {
                    r += c >> 16 & 255;
                    g += c >> 8 & 255;
                    b += c & 255;
                    n++;
                }
            }
        }
        if (n == 0) {
            return 0;
        }
        int color = 0xFF000000 | r / n << 16 | g / n << 8 | b / n;
        if (n == cell * cell) {
            KEYS[i] = key;
            COLORS[i] = color;
        }
        return color;
    }

    static {
        refresh();
    }
}
