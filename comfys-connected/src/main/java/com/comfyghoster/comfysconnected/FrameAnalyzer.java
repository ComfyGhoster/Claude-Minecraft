package com.comfyghoster.comfysconnected;

import com.mojang.blaze3d.platform.NativeImage;

// Busca el MARCO de una textura (el borde que la rodea: el contorno blanco del vidrio, el borde oscuro de la piedra lisa...) y fabrica las
// versiones sin él. Se mira cada lado por separado: un lado tiene marco si sus primeras filas (1, 2... píxeles) son bastante parecidas entre
// sí y bastante distintas de las filas de justo dentro. Para no confundir un dibujo cualquiera con un marco (las juntas de unos ladrillos,
// por ejemplo, que solo están abajo), tienen que tenerlo los cuatro lados
public final class FrameAnalyzer {
    // Lo grueso que es el marco de cada lado, en píxeles (0 = ese lado no tiene)
    public record Frame(int top, int bottom, int left, int right) {
    }

    // Las versiones que se fabrican (en este orden): sin arriba/abajo, sin los lados, sin ninguno, y sin ninguno pero con las esquinitas
    public static final String[] SUFFIXES = { "notb", "nolr", "inner", "corner" };

    private static final float MIN_CONTRAST = 18.0f;
    private static final float MAX_UNEVEN = 30.0f;

    private FrameAnalyzer() {
    }

    // El marco de esta textura, o null si no tiene (o no es cuadrada)
    public static Frame detect(NativeImage image) {
        int n = image.getWidth();
        if (n != image.getHeight() || n < 16 || n > 512) {
            return null;
        }
        int top = side(image, n, 0);
        int bottom = side(image, n, 1);
        int left = side(image, n, 2);
        int right = side(image, n, 3);
        // Solo si los CUATRO lados tienen marco (un marco de verdad rodea la textura; los tablones, por ejemplo, solo tienen rayas arriba y
        // abajo)
        if (top == 0 || bottom == 0 || left == 0 || right == 0) {
            return null;
        }
        return new Frame(top, bottom, left, right);
    }

    // El píxel del lado "side" (0 arriba, 1 abajo, 2 izquierda, 3 derecha) en la posición "along" y a "depth" píxeles del borde
    private static int pixel(NativeImage image, int n, int side, int along, int depth) {
        return switch (side) {
            case 0 -> image.getPixelRGBA(along, depth);
            case 1 -> image.getPixelRGBA(along, n - 1 - depth);
            case 2 -> image.getPixelRGBA(depth, along);
            default -> image.getPixelRGBA(n - 1 - depth, along);
        };
    }

    // Lo que "pesa" un píxel para comparar: el color multiplicado por su opacidad (un píxel casi transparente apenas cuenta su color) y la
    // opacidad
    private static void features(int c, float[] out) {
        float a = (c >>> 24) & 255;
        float k = a / 255.0f;
        out[0] = (c & 255) * k;
        out[1] = ((c >> 8) & 255) * k;
        out[2] = ((c >> 16) & 255) * k;
        out[3] = a;
    }

    // Lo grueso que es el marco de un lado (0 = no tiene). Se prueba con 1, 2... píxeles y se queda el que más se distingue de lo de dentro
    private static int side(NativeImage image, int n, int side) {
        int maxT = Math.max(1, n / 8);
        int from = maxT;
        int to = n - maxT;
        float best = 0.0f;
        int bestT = 0;
        float[] f = new float[4];
        for (int t = 1; t <= maxT; t++) {
            float[] stripMean = new float[4];
            float[] innerMean = new float[4];
            int count = 0;
            for (int i = from; i < to; i++) {
                for (int d = 0; d < t; d++) {
                    features(pixel(image, n, side, i, d), f);
                    add(stripMean, f);
                    features(pixel(image, n, side, i, d + t), f);
                    add(innerMean, f);
                    count++;
                }
            }
            scale(stripMean, 1.0f / count);
            scale(innerMean, 1.0f / count);
            // Lo desigual que es la franja del borde (un marco de verdad es casi del mismo color a lo largo)
            float uneven = 0.0f;
            for (int i = from; i < to; i++) {
                for (int d = 0; d < t; d++) {
                    features(pixel(image, n, side, i, d), f);
                    uneven += distance(f, stripMean);
                }
            }
            uneven /= count;
            float contrast = distance(stripMean, innerMean);
            float s = Config.sensitivity();
            if (contrast > MIN_CONTRAST / s && uneven < MAX_UNEVEN * s && contrast > uneven * 1.2f && contrast > best) {
                best = contrast;
                bestT = t;
            }
        }
        return bestT;
    }

    private static void add(float[] sum, float[] f) {
        for (int i = 0; i < 4; i++) {
            sum[i] += f[i];
        }
    }

    private static void scale(float[] v, float k) {
        for (int i = 0; i < 4; i++) {
            v[i] *= k;
        }
    }

    private static float distance(float[] a, float[] b) {
        float d = 0.0f;
        for (int i = 0; i < 4; i++) {
            d += Math.abs(a[i] - b[i]);
        }
        return d / 4.0f;
    }

    // Las 4 versiones de la textura sin marco (en el orden de SUFFIXES). Quitar un borde = rellenar esas filas con las de justo dentro
    public static NativeImage[] variants(NativeImage source, Frame frame) {
        NativeImage noTopBottom = copy(source);
        removeTopBottom(noTopBottom, frame);
        NativeImage noSides = copy(source);
        removeSides(noSides, frame);
        NativeImage inner = copy(source);
        removeTopBottom(inner, frame);
        removeSides(inner, frame);
        // La esquina interior: sin marco, salvo las esquinitas (donde se juntan los marcos de los bloques de alrededor)
        NativeImage corner = copy(inner);
        int n = source.getWidth();
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                boolean vertical = y < frame.top() || y >= n - frame.bottom();
                boolean horizontal = x < frame.left() || x >= n - frame.right();
                if (vertical && horizontal) {
                    corner.setPixelRGBA(x, y, source.getPixelRGBA(x, y));
                }
            }
        }
        return new NativeImage[] { noTopBottom, noSides, inner, corner };
    }

    private static NativeImage copy(NativeImage source) {
        NativeImage image = new NativeImage(source.getWidth(), source.getHeight(), false);
        image.copyFrom(source);
        return image;
    }

    private static void removeTopBottom(NativeImage image, Frame frame) {
        int n = image.getWidth();
        for (int x = 0; x < n; x++) {
            for (int y = 0; y < frame.top(); y++) {
                image.setPixelRGBA(x, y, image.getPixelRGBA(x, y + frame.top()));
            }
            for (int y = 0; y < frame.bottom(); y++) {
                image.setPixelRGBA(x, n - 1 - y, image.getPixelRGBA(x, n - 1 - y - frame.bottom()));
            }
        }
    }

    private static void removeSides(NativeImage image, Frame frame) {
        int n = image.getWidth();
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < frame.left(); x++) {
                image.setPixelRGBA(x, y, image.getPixelRGBA(x + frame.left(), y));
            }
            for (int x = 0; x < frame.right(); x++) {
                image.setPixelRGBA(n - 1 - x, y, image.getPixelRGBA(n - 1 - x - frame.right(), y));
            }
        }
    }
}
