package com.comfyghoster.comfysterrain.worldgen.noise;

// Ruido "simplex" en 2D escrito desde cero (idea de Ken Perlin / Stefan Gustavson): un valor suave entre -1 y 1 para cada punto del
// plano, que cambia poco a poco. Es la base de todo el terreno: continentes, cordilleras, colinas, ríos...
// - Cada Noise2 tiene su propia semilla: dos ruidos con semillas distintas no se parecen.
// - No guarda NADA que cambie al usarlo (sin estado mutable): se puede usar a la vez desde muchos hilos (C2ME genera chunks en
//   paralelo) sin bloqueos.
// - sample(x, z, d) además calcula la PENDIENTE del ruido (sus derivadas) en d[0], d[1]: sirve para la erosión simulada (las
//   laderas empinadas reciben menos detalle, como si el agua y el tiempo las hubieran alisado).
public final class Noise2 {
    private static final double F2 = 0.5 * (Math.sqrt(3.0) - 1.0);
    private static final double G2 = (3.0 - Math.sqrt(3.0)) / 6.0;
    private static final int GRADS = 32;
    private static final double[] GX = new double[GRADS];
    private static final double[] GZ = new double[GRADS];

    static {
        for (int i = 0; i < GRADS; i++) {
            double a = (i + 0.5) * Math.PI * 2.0 / GRADS;
            GX[i] = Math.cos(a);
            GZ[i] = Math.sin(a);
        }
    }

    private final int seed;

    public Noise2(long seed) {
        this.seed = (int) (seed ^ (seed >>> 32)) * 0x9E3779B1;
    }

    // Mezcla de bits rápida: cada esquina de la rejilla recibe una dirección "al azar" pero siempre la misma
    private int hash(int i, int j) {
        int h = seed ^ (i * 0x27D4EB2D) ^ (j * 0x165667B1);
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        h *= 0xC2B2AE35;
        h ^= h >>> 16;
        return h & (GRADS - 1);
    }

    public double sample(double x, double z) {
        return sample(x, z, null);
    }

    // Valor en [-1, 1] aprox.; si d != null, guarda la derivada respecto a x en d[0] y respecto a z en d[1]
    public double sample(double x, double z, double[] d) {
        double s = (x + z) * F2;
        int i = fastFloor(x + s);
        int j = fastFloor(z + s);
        double t = (i + j) * G2;
        double x0 = x - (i - t);
        double z0 = z - (j - t);
        int i1 = x0 > z0 ? 1 : 0;
        int j1 = 1 - i1;
        double x1 = x0 - i1 + G2;
        double z1 = z0 - j1 + G2;
        double x2 = x0 - 1.0 + 2.0 * G2;
        double z2 = z0 - 1.0 + 2.0 * G2;
        double n = 0.0;
        double dx = 0.0;
        double dz = 0.0;
        // Las tres esquinas del triángulo que contiene el punto
        double t0 = 0.5 - x0 * x0 - z0 * z0;
        if (t0 > 0.0) {
            int g = hash(i, j);
            double gd = GX[g] * x0 + GZ[g] * z0;
            double t2 = t0 * t0;
            double t4 = t2 * t2;
            n += t4 * gd;
            double k = -8.0 * t2 * t0 * gd;
            dx += k * x0 + t4 * GX[g];
            dz += k * z0 + t4 * GZ[g];
        }
        double t1 = 0.5 - x1 * x1 - z1 * z1;
        if (t1 > 0.0) {
            int g = hash(i + i1, j + j1);
            double gd = GX[g] * x1 + GZ[g] * z1;
            double t2 = t1 * t1;
            double t4 = t2 * t2;
            n += t4 * gd;
            double k = -8.0 * t2 * t1 * gd;
            dx += k * x1 + t4 * GX[g];
            dz += k * z1 + t4 * GZ[g];
        }
        double t2c = 0.5 - x2 * x2 - z2 * z2;
        if (t2c > 0.0) {
            int g = hash(i + 1, j + 1);
            double gd = GX[g] * x2 + GZ[g] * z2;
            double t2 = t2c * t2c;
            double t4 = t2 * t2;
            n += t4 * gd;
            double k = -8.0 * t2 * t2c * gd;
            dx += k * x2 + t4 * GX[g];
            dz += k * z2 + t4 * GZ[g];
        }
        if (d != null) {
            d[0] = 99.0 * dx;
            d[1] = 99.0 * dz;
        }
        return 99.0 * n;
    }

    // Ruido fractal (fBm): varias capas del mismo ruido, cada una el doble de fina y la mitad de fuerte. Da formas naturales:
    // grandes rasgos + detalle. Resultado aprox. en [-1, 1]
    public double fbm(double x, double z, int octaves) {
        return fbm(x, z, octaves, 0.5);
    }

    public double fbm(double x, double z, int octaves, double gain) {
        double sum = 0.0;
        double amp = 1.0;
        double norm = 0.0;
        for (int o = 0; o < octaves; o++) {
            // (cada capa se desplaza un poco para que no coincidan los "nudos" de la rejilla)
            sum += amp * sample(x + o * 17.31, z - o * 23.17);
            norm += amp;
            amp *= gain;
            x *= 2.03;
            z *= 2.03;
        }
        return sum / norm;
    }

    private static int fastFloor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
