package com.comfyghoster.comfysatlas.client.map;

import java.util.Random;

// EL PINTOR DE LAS NUBES del mapa: a partir de cuánto se ha despejado cada punto (0 = sin explorar, 1 = explorado) pinta un manto de nubes hechas
// de bolas, píxel a píxel. Aquí no hay nada de Minecraft, solo números. Las bolas salen de una imagen calculada una vez (BALLS) que el
// viento desplaza; las del borde sobresalen un poco por encima de lo explorado, así el límite es redondeado y no cuadrado
final class CloudPainter {
    // Lo más que una bola del borde tapa de lo explorado, en píxeles de nube
    static final int REACH = 11;
    private static final int SIZE = 256;
    private static final int MASK = SIZE - 1;
    // De la sombra a la luz, el borde, y la sombra que cae sobre el mapa
    private static final int[] TONES = { 0xFFAFB7C6, 0xFFC8CFD8, 0xFFDFE3E6, 0xFFF1F1EE, 0xFFFFFDF7 };
    private static final int RIM = 0xFF8593AB;
    private static final int SHADOW = 0x55182030;
    private static final float FAR = 1.0e6f;

    private static float[] balls;
    private float[] distance = new float[0];
    private float[] height = new float[0];

    // cleared y out miden w * h. (ox, oz) es el píxel de nube de la esquina: el dibujo queda quieto respecto al mundo
    void paint(float[] cleared, int[] out, int w, int h, long ox, long oz, double seconds) {
        ensure();
        if (distance.length != w * h) {
            distance = new float[w * h];
            height = new float[w * h];
        }
        // Lo lejos que está cada píxel de lo que sigue tapado (dos pasadas por la imagen). Un trozo a medio despejar cuenta como cerca
        for (int i = 0; i < w * h; i++) {
            distance[i] = cleared[i] >= 1.0f ? FAR : cleared[i] * REACH;
        }
        for (int z = 0; z < h; z++) {
            for (int x = 0; x < w; x++) {
                near(z * w + x, x, z, -1, w, h);
            }
        }
        for (int z = h - 1; z >= 0; z--) {
            for (int x = w - 1; x >= 0; x--) {
                near(z * w + x, x, z, 1, w, h);
            }
        }
        long ax = ox - (long) (seconds * 2.0), az = oz - (long) (seconds * 0.5);
        long bx = ox - (long) (seconds * 0.8) + 97, bz = oz + (long) (seconds * 0.5) + 31;
        for (int z = 0; z < h; z++) {
            for (int x = 0; x < w; x++) {
                height[z * w + x] = 0.78f * ball(ax + x, az + z) + 0.22f * ball(bx + x, bz + z);
            }
        }
        for (int z = 0; z < h; z++) {
            for (int x = 0; x < w; x++) {
                int i = z * w + x;
                float in = inside(i);
                if (in <= 0.0f) {
                    boolean shaded = x >= 2 && z >= 3 && inside(i - 2 - 3 * w) > 0.0f;
                    out[i] = shaded ? SHADOW : 0;
                } else if (in < 1.0f) {
                    out[i] = RIM;
                } else {
                    // La luz viene de arriba a la izquierda, como en el relieve del mapa; los pliegues entre bolas, más oscuros
                    float back = x >= 2 && z >= 2 ? height[i - 2 - 2 * w] : height[i];
                    float light = 0.42f + (height[i] - back) * 2.4f + (height[i] - 0.5f) * 1.1f;
                    out[i] = TONES[Math.max(0, Math.min(TONES.length - 1, (int) (light * TONES.length)))];
                }
            }
        }
    }

    // Cuántos píxeles hay hasta el borde de la nube (0 o menos = fuera)
    private float inside(int i) {
        return (height[i] - 0.18f) * 1.5f * REACH - distance[i] + (distance[i] <= 0.0f ? REACH : 0.0f);
    }

    private void near(int i, int x, int z, int side, int w, int h) {
        boolean row = z + side >= 0 && z + side < h;
        if (x + side >= 0 && x + side < w) {
            distance[i] = Math.min(distance[i], distance[i + side] + 1.0f);
        }
        if (row) {
            int next = i + side * w;
            distance[i] = Math.min(distance[i], distance[next] + 1.0f);
            if (x > 0) {
                distance[i] = Math.min(distance[i], distance[next - 1] + 1.414f);
            }
            if (x < w - 1) {
                distance[i] = Math.min(distance[i], distance[next + 1] + 1.414f);
            }
        }
    }

    private static float ball(long x, long z) {
        return balls[((int) z & MASK) * SIZE + ((int) x & MASK)];
    }

    // Bolas de tres tamaños, unas sobre otras (la distancia al centro más cercano de una rejilla desordenada). La imagen encaja consigo misma
    // por los cuatro lados
    private static void ensure() {
        if (balls != null) {
            return;
        }
        float[] out = new float[SIZE * SIZE];
        add(out, 8, 0.52f, 11L);
        add(out, 17, 0.33f, 23L);
        add(out, 36, 0.15f, 37L);
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (float v : out) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        for (int i = 0; i < out.length; i++) {
            out[i] = (out[i] - min) / (max - min);
        }
        balls = out;
    }

    private static void add(float[] out, int cells, float weight, long seed) {
        float step = SIZE / (float) cells;
        Random random = new Random(seed);
        float[] px = new float[cells * cells], pz = new float[cells * cells];
        for (int i = 0; i < px.length; i++) {
            px[i] = random.nextFloat();
            pz[i] = random.nextFloat();
        }
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                float gx = x / step, gz = z / step, best = 9.0f;
                int ix = (int) gx, iz = (int) gz;
                for (int j = -1; j <= 1; j++) {
                    for (int i = -1; i <= 1; i++) {
                        int c = Math.floorMod(iz + j, cells) * cells + Math.floorMod(ix + i, cells);
                        float dx = ix + i + px[c] - gx, dz = iz + j + pz[c] - gz;
                        best = Math.min(best, dx * dx + dz * dz);
                    }
                }
                out[z * SIZE + x] += weight * (1.0f - Math.min(1.0f, best));
            }
        }
    }
}
