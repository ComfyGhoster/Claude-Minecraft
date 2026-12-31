package com.comfyghoster.comfysatmosphere.sky;

import com.mojang.blaze3d.platform.NativeImage;

// EL CIELO NOCTURNO, calculado con matemáticas (ruido), una sola vez y en un hilo aparte:
//  - paint(): la imagen de fondo (la Vía Láctea con su núcleo dorado, sus nubes de estrellas y sus bandas de polvo oscuro, y las
//    nebulosas de colores). Es una imagen "equirectangular" (como un mapamundi) de la esfera del cielo.
//  - stars(): las estrellas sueltas (miles, de tamaños y colores distintos; las más brillantes con destellos en cruz) y algunas
//    galaxias lejanas. Van aparte, como puntitos, para que se vean nítidas.
//
// Todo está en las coordenadas "del cielo" de Minecraft: las mismas con las que dibuja el sol (+Y), la luna (-Y) y las estrellas, que
// giran alrededor del eje X a lo largo del día. Por eso la imagen gira sola con la noche
final class SkyField {
    static final int WIDTH = 2048;
    static final int HEIGHT = 1024;

    // La Vía Láctea: el plano de la galaxia (su normal N), hacia dónde está su núcleo (C) y el tercer eje (B)
    static final double[] N = normalize(0.6, 0.3, 0.74);
    static final double[] C;
    static final double[] B;

    static {
        double[] v = { 0.0, -0.75, 0.66 };
        double dot = v[0] * N[0] + v[1] * N[1] + v[2] * N[2];
        C = normalize(v[0] - dot * N[0], v[1] - dot * N[1], v[2] - dot * N[2]);
        B = cross(N, C);
    }

    // Las nebulosas: dónde (longitud y latitud en la galaxia, en radianes), su tamaño, su color y su fuerza
    private static final double[][] NEBULAE = {
            { 0.9, 0.06, 0.12, 1.0, 0.22, 0.30, 0.30 },
            { -1.4, -0.08, 0.10, 0.85, 0.25, 0.75, 0.26 },
            { 2.3, 0.25, 0.15, 0.15, 0.75, 0.78, 0.24 },
            { 2.65, 0.08, 0.12, 0.25, 0.45, 1.0, 0.26 },
            { -0.35, -0.24, 0.19, 0.9, 0.15, 0.22, 0.20 },
            { -2.4, 0.36, 0.13, 0.18, 0.7, 0.72, 0.22 },
            { 1.7, 0.75, 0.16, 0.3, 0.5, 1.0, 0.20 },
            { -2.0, -0.6, 0.12, 0.95, 0.2, 0.35, 0.22 },
            { 0.25, 0.42, 0.09, 0.7, 0.3, 0.95, 0.18 },
    };

    private SkyField() {
    }

    // ---------------------------------------------------------------- La imagen de fondo

    // Cada píxel de la imagen es una dirección del cielo. Se guarda la raíz del brillo (así los tonos oscuros, que son casi todo, tienen
    // más precisión: sin escalones); el shader la vuelve a elevar al cuadrado
    static void paint(NativeImage image) {
        double[][] nebulae = new double[NEBULAE.length][];
        for (int i = 0; i < NEBULAE.length; i++) {
            double[] n = NEBULAE[i];
            double[] dir = galactic(n[0], n[1]);
            nebulae[i] = new double[] { dir[0], dir[1], dir[2], n[2], n[3], n[4], n[5], n[6], i * 37.1 };
        }
        float[] color = new float[3];
        for (int py = 0; py < HEIGHT; py++) {
            double theta = (py + 0.5) / HEIGHT * Math.PI;
            double sinT = Math.sin(theta);
            double cosT = Math.cos(theta);
            for (int px = 0; px < WIDTH; px++) {
                double phi = ((px + 0.5) / WIDTH - 0.5) * 2.0 * Math.PI;
                double x = cosT;
                double y = sinT * Math.cos(phi);
                double z = sinT * Math.sin(phi);
                sample(x, y, z, nebulae, color);
                image.setPixelRGBA(px, py, encode(color, px, py));
            }
        }
    }

    private static void sample(double x, double y, double z, double[][] nebulae, float[] out) {
        double r = 0.0;
        double g = 0.0;
        double b = 0.0;
        // Coordenadas galácticas: latitud (lejos del plano) y longitud (0 = hacia el núcleo)
        double lat = Math.asin(clamp(x * N[0] + y * N[1] + z * N[2], -1.0, 1.0));
        double lon = Math.atan2(x * B[0] + y * B[1] + z * B[2], x * C[0] + y * C[1] + z * C[2]);
        double nearCore = Math.exp(-(lon / 0.55) * (lon / 0.55));
        double width = 0.10 + 0.17 * nearCore;
        double band = Math.exp(-(lat / width) * (lat / width));
        if (band > 0.002) {
            // (el ruido de la banda se calcula "estirado" a lo largo de ella: la longitud da una vuelta en círculo y la latitud va mucho más
            // apretada. Así los grumos y el polvo salen alargados, como en la Vía Láctea de verdad)
            double cl = Math.cos(lon);
            double sl = Math.sin(lon);
            // Nubes de estrellas: la banda no es lisa, tiene grumos más claros
            double clumps = smooth(0.25, 0.8, fbm(cl * 4.0 + 3.1, sl * 4.0 - 1.7, lat * 11.0, 3));
            double along = 0.45 + 0.55 * (0.5 + 0.5 * Math.cos(lon));
            double light = band * (0.3 + 0.7 * clumps) * along * 0.42;
            // El bulbo del centro, más brillante y dorado
            double bulge = Math.exp(-(lon / 0.4) * (lon / 0.4) - (lat / 0.14) * (lat / 0.14));
            light += bulge * 1.0 * (0.75 + 0.5 * clumps);
            // Las bandas de polvo oscuro (la "gran grieta"): a lo largo del centro de la banda, un poco ondulado, con filamentos
            double center = lat - 0.035 * Math.sin(lon * 2.3) - 0.015 * Math.sin(lon * 5.1);
            double dustBand = Math.exp(-(center / (width * 0.55)) * (center / (width * 0.55)));
            double dustNoise = smooth(0.4, 0.68, fbm(cl * 3.5 + 5.2, sl * 3.5 - 3.1, center * 20.0 + 8.7, 3))
                    * (0.55 + 0.45 * ridged(cl * 6.0 - 2.0, sl * 6.0 + 9.0, center * 30.0 + 1.0, 2));
            double dust = Math.min(0.92, dustBand * dustNoise * (0.75 + 0.35 * nearCore) * 1.25);
            light *= 1.0 - dust;
            // Un poco de variación suave (el grano lo ponen las estrellas de verdad, que van aparte)
            light *= 0.9 + 0.2 * noise(x * 40.0, y * 40.0, z * 40.0);
            // Color: dorado cerca del núcleo, blanco azulado lejos; el polvo deja un borde rojizo
            double warm = Math.exp(-(lon / 0.85) * (lon / 0.85));
            r += light * (0.78 + 0.22 * warm);
            g += light * (0.84 + 0.02 * warm);
            b += light * (1.0 - 0.38 * warm);
            double rust = dust * band * 0.05;
            r += rust;
            g += rust * 0.45;
            b += rust * 0.25;
        }
        // Las nebulosas: nubes de gas de colores, hechas de filamentos (ruido "en cresta" con las coordenadas retorcidas)
        for (double[] n : nebulae) {
            double cos = x * n[0] + y * n[1] + z * n[2];
            double angle = Math.acos(clamp(cos, -1.0, 1.0));
            if (angle > n[3] * 2.6) {
                continue;
            }
            double mask = Math.exp(-(angle / n[3]) * (angle / n[3]));
            double s = n[8];
            double wx = fbm(x * 5.0 + s, y * 5.0, z * 5.0, 3);
            double wy = fbm(x * 5.0, y * 5.0 + s, z * 5.0 + 11.0, 3);
            double wz = fbm(x * 5.0 - 7.0, y * 5.0, z * 5.0 + s, 3);
            double wisps = ridged(x * 13.0 + wx * 1.8 + s, y * 13.0 + wy * 1.8, z * 13.0 + wz * 1.8 - s, 4);
            double gas = mask * smooth(0.3, 0.85, wisps) * (0.45 + 0.55 * fbm(x * 3.0 + s, y * 3.0, z * 3.0, 2)) + mask * mask * 0.18;
            double k = gas * n[7];
            r += n[4] * k;
            g += n[5] * k;
            b += n[6] * k;
        }
        out[0] = (float) r;
        out[1] = (float) g;
        out[2] = (float) b;
    }

    // De brillo (0 a ~2) a un color de la imagen (ABGR, como lo quiere NativeImage), con un poco de ruido para que no haya escalones
    private static int encode(float[] c, int px, int py) {
        float dither = (hash(px, py, 7) - 0.5f) / 255.0f;
        int r = channel(c[0], dither);
        int g = channel(c[1], dither);
        int b = channel(c[2], dither);
        return 0xFF000000 | b << 16 | g << 8 | r;
    }

    private static int channel(float value, float dither) {
        double v = Math.sqrt(Math.max(0.0, Math.min(2.0, value)) * 0.5) + dither;
        return (int) Math.max(0, Math.min(255, Math.round(v * 255.0)));
    }

    // ---------------------------------------------------------------- Las estrellas

    // Cada estrella: dirección (x, y, z), medio tamaño (en bloques a 100 de distancia), color (r, g, b, ya con su brillo), fase del
    // parpadeo (0 a 1), tipo (0 = estrella, 1 = estrella brillante con destellos, 2 = galaxia lejana), giro (radianes) y alargamiento
    static final int FIELDS = 11;

    static float[] stars(int count, long seed) {
        java.util.Random random = new java.util.Random(seed);
        int galaxies = Math.max(8, count / 180);
        float[] out = new float[(count + galaxies) * FIELDS];
        int at = 0;
        for (int i = 0; i < count; i++) {
            double[] d;
            if (random.nextDouble() < 0.55) {
                // Cerca de la Vía Láctea hay más estrellas
                double lon = (random.nextDouble() * 2.0 - 1.0) * Math.PI;
                double width = 0.10 + 0.17 * Math.exp(-(lon / 0.55) * (lon / 0.55));
                d = galactic(lon, random.nextGaussian() * width * 0.7);
            } else {
                d = normalize(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
            }
            // Casi todas tenues y unas pocas muy brillantes
            double brightness = 0.08 + 0.92 * Math.pow(random.nextDouble(), 3.8);
            int kind = 0;
            double size = 0.085 + 0.13 * brightness;
            if (random.nextDouble() < 0.02) {
                kind = 1;
                brightness = 1.0;
                size = 0.75 + random.nextDouble() * 0.55;
            }
            float[] tint = starColor(random.nextDouble());
            at = put(out, at, d, size, tint, brightness, random.nextFloat(), kind, random.nextDouble() * Math.PI, 1.0);
        }
        for (int i = 0; i < galaxies; i++) {
            double[] d = normalize(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
            float[] tint = { 1.0f, 0.92f, 0.85f };
            at = put(out, at, d, 0.3 + random.nextDouble() * 0.45, tint, 0.35 + random.nextDouble() * 0.3, random.nextFloat(), 2,
                    random.nextDouble() * Math.PI, 1.0 + random.nextDouble() * 1.6);
        }
        return out;
    }

    private static int put(float[] out, int at, double[] d, double size, float[] tint, double brightness, float phase, int kind,
            double spin, double stretch) {
        out[at] = (float) d[0];
        out[at + 1] = (float) d[1];
        out[at + 2] = (float) d[2];
        out[at + 3] = (float) size;
        out[at + 4] = (float) (tint[0] * brightness);
        out[at + 5] = (float) (tint[1] * brightness);
        out[at + 6] = (float) (tint[2] * brightness);
        out[at + 7] = phase;
        out[at + 8] = kind;
        out[at + 9] = (float) spin;
        out[at + 10] = (float) stretch;
        return at + FIELDS;
    }

    // Colores de estrella según su temperatura: azuladas, blancas, amarillas, naranjas y alguna roja
    private static float[] starColor(double t) {
        if (t < 0.15) {
            return new float[] { 0.68f, 0.78f, 1.0f };
        } else if (t < 0.55) {
            return new float[] { 0.93f, 0.95f, 1.0f };
        } else if (t < 0.8) {
            return new float[] { 1.0f, 0.93f, 0.78f };
        } else if (t < 0.95) {
            return new float[] { 1.0f, 0.8f, 0.58f };
        }
        return new float[] { 1.0f, 0.62f, 0.48f };
    }

    // ---------------------------------------------------------------- Ayudas

    // Una dirección a partir de la longitud y la latitud galácticas
    static double[] galactic(double lon, double lat) {
        double cl = Math.cos(lat);
        double x = cl * (Math.cos(lon) * C[0] + Math.sin(lon) * B[0]) + Math.sin(lat) * N[0];
        double y = cl * (Math.cos(lon) * C[1] + Math.sin(lon) * B[1]) + Math.sin(lat) * N[1];
        double z = cl * (Math.cos(lon) * C[2] + Math.sin(lon) * B[2]) + Math.sin(lat) * N[2];
        return normalize(x, y, z);
    }

    // Ruido de valores en 3D (entre 0 y 1, suave) y sus sumas de varias escalas
    static double noise(double x, double y, double z) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        int zi = (int) Math.floor(z);
        double fx = x - xi;
        double fy = y - yi;
        double fz = z - zi;
        double ux = fx * fx * (3.0 - 2.0 * fx);
        double uy = fy * fy * (3.0 - 2.0 * fy);
        double uz = fz * fz * (3.0 - 2.0 * fz);
        double a = lerp(ux, hash(xi, yi, zi), hash(xi + 1, yi, zi));
        double b = lerp(ux, hash(xi, yi + 1, zi), hash(xi + 1, yi + 1, zi));
        double c = lerp(ux, hash(xi, yi, zi + 1), hash(xi + 1, yi, zi + 1));
        double d = lerp(ux, hash(xi, yi + 1, zi + 1), hash(xi + 1, yi + 1, zi + 1));
        return lerp(uz, lerp(uy, a, b), lerp(uy, c, d));
    }

    static double fbm(double x, double y, double z, int octaves) {
        double sum = 0.0;
        double amp = 0.5;
        double norm = 0.0;
        for (int i = 0; i < octaves; i++) {
            sum += noise(x, y, z) * amp;
            norm += amp;
            x = x * 2.03 + 17.1;
            y = y * 2.03 - 9.4;
            z = z * 2.03 + 3.3;
            amp *= 0.5;
        }
        return sum / norm;
    }

    // Ruido "en cresta": líneas finas y claras (filamentos)
    static double ridged(double x, double y, double z, int octaves) {
        double sum = 0.0;
        double amp = 0.5;
        double norm = 0.0;
        for (int i = 0; i < octaves; i++) {
            double n = 1.0 - Math.abs(noise(x, y, z) * 2.0 - 1.0);
            sum += n * n * amp;
            norm += amp;
            x = x * 2.07 - 5.3;
            y = y * 2.07 + 12.8;
            z = z * 2.07 - 7.7;
            amp *= 0.5;
        }
        return sum / norm;
    }

    static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / 16777215.0f;
    }

    private static double lerp(double t, double a, double b) {
        return a + (b - a) * t;
    }

    private static double smooth(double edge0, double edge1, double x) {
        double t = clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    static double[] normalize(double x, double y, double z) {
        double len = Math.sqrt(x * x + y * y + z * z);
        return new double[] { x / len, y / len, z / len };
    }

    static double[] cross(double[] a, double[] b) {
        return normalize(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]);
    }
}
