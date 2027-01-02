package com.comfyghoster.comfysatmosphere.water;

import java.util.Arrays;

// UNA CAPA DE CUADRITOS sobre el mapa de la costa (ShoreMap): cada cuadrito guarda una cantidad (0 a 255) que se va apagando. La usan la arena mojada y la
// espuma. Solo se recorren los que tienen algo
final class PixelLayer {
    byte[] value = new byte[0];
    int[] list = new int[256];
    int count;
    private int side;

    void allocate(int side) {
        this.side = side;
        value = new byte[side * side];
        count = 0;
    }

    // Como mínimo esa cantidad en el cuadrito (en coordenadas de cuadrito)
    void mark(int x, int z, int amount) {
        if (x < 0 || z < 0 || x >= side || z >= side || amount <= 0) {
            return;
        }
        int i = x + z * side;
        if (value[i] == 0) {
            if (count == list.length) {
                list = Arrays.copyOf(list, count * 2);
            }
            list[count++] = i;
        }
        value[i] = (byte) Math.max(value[i] & 255, Math.min(255, amount));
    }

    void fade(int step) {
        for (int k = count - 1; k >= 0; k--) {
            int i = list[k];
            int v = (value[i] & 255) - step;
            if (v <= 0) {
                value[i] = 0;
                list[k] = list[--count];
            } else {
                value[i] = (byte) v;
            }
        }
    }

    void clear() {
        Arrays.fill(value, (byte) 0);
        count = 0;
    }

    // Se queda con lo de otra capa del mismo tamaño (y la deja vacía)
    void take(PixelLayer old) {
        byte[] v = value;
        value = old.value;
        old.value = v;
        int[] l = list;
        list = old.list;
        old.list = l;
        count = old.count;
        old.clear();
    }
}
