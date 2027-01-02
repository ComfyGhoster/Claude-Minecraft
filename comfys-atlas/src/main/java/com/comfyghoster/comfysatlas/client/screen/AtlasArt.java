package com.comfyghoster.comfysatlas.client.screen;

import java.util.Random;

// EL PINCEL DEL ATLAS: todo el libro en pixel art con volumen, pintado píxel a píxel al tamaño exacto en que se ve (nada se repite en mosaico ni se estira).
// Cada cosa es una forma con su relieve: de él sale la luz (arriba a la izquierda), que se reparte en una paleta corta de tonos con tramado entre tono y
// tono, como se hace a mano. Es el mismo método que el tendero de Comfy's Mod Menu.
// No usa nada de Minecraft (solo llena tablas de colores ARGB): herramientas/VerAtlas.java lo pinta en un PNG sin abrir el juego. Lo sube BookArt
public final class AtlasArt {
    // Lo que sobresale del libro por cada lado (enredaderas, cantoneras y sombra)
    public static final int MARGIN = 26;
    // Lo que la tapa asoma por fuera de las medidas del libro
    private static final int COVER = 4;

    // Las paletas, de la sombra a la luz
    private static final int[] LEATHER = { 0x1C0D0B, 0x2F1610, 0x482317, 0x63321F, 0x7F452A, 0x9C5C38, 0xBA7A4C };
    private static final int[] BRASS = { 0x3A2210, 0x66401A, 0x94652A, 0xBF8C3A, 0xDDB258, 0xF3D586, 0xFFF3C4 };
    private static final int[] EMERALD = { 0x07301F, 0x0C5232, 0x16804A, 0x2CB36A, 0x6BE39C, 0xD9FFE6 };
    private static final int[] PAPER = { 0x6E4A2B, 0x8F683D, 0xAE8852, 0xC6A269, 0xD7B87F, 0xE2C892, 0xEBD5A4, 0xF2E0B6 };
    private static final int[] LEAF = { 0x14271A, 0x1F3D22, 0x2F5A2B, 0x467A34, 0x669C40, 0x92BF55, 0xC3DF7D };
    private static final int[] LEAF_BACK = { 0x10201C, 0x173029, 0x204536, 0x2C5D42, 0x3D774D, 0x55935A, 0x74AD69 };
    private static final int[] LEAF_GOLD = { 0x3B1F10, 0x6B3514, 0x9C5A1C, 0xC98529, 0xE7AE45, 0xF7D478, 0xFFF0B3 };
    private static final int[] BARK = { 0x21140D, 0x3A2416, 0x573923, 0x775235, 0x98704B };
    private static final int[] PETAL = { 0x7D4A63, 0xB87592, 0xE0A6B8, 0xF6D3DA, 0xFFF3F3 };
    private static final int[] WAX = { 0x3D0B0C, 0x651517, 0x8E2322, 0xB53A30, 0xD65F4B, 0xF29A7D };
    private static final int[] WOOD = { 0x24130B, 0x402415, 0x5F3A20, 0x80532F, 0xA47343, 0xC6975F };
    private static final int INK = 0x3B2A1A;
    private static final int[] BAYER = { 0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5 };

    private AtlasArt() {
    }

    // Un lienzo de colores ARGB
    public static final class Canvas {
        public final int w;
        public final int h;
        public final int[] px;

        public Canvas(int w, int h) {
            this.w = Math.max(1, w);
            this.h = Math.max(1, h);
            px = new int[this.w * this.h];
        }

        int get(int x, int y) {
            return x < 0 || y < 0 || x >= w || y >= h ? 0 : px[y * w + x];
        }

        void set(int x, int y, int rgb) {
            if (x >= 0 && y >= 0 && x < w && y < h) {
                px[y * w + x] = 0xFF000000 | rgb;
            }
        }

        // Una veladura: encima de lo que haya, con opacidad a (0 a 255)
        void glaze(int x, int y, int rgb, int a) {
            if (x < 0 || y < 0 || x >= w || y >= h || a <= 0) {
                return;
            }
            int old = px[y * w + x];
            int oa = old >>> 24;
            int out = a + oa * (255 - a) / 255;
            int r = mix(old >> 16 & 255, rgb >> 16 & 255, a, oa, out);
            int g = mix(old >> 8 & 255, rgb >> 8 & 255, a, oa, out);
            int b = mix(old & 255, rgb & 255, a, oa, out);
            px[y * w + x] = out << 24 | r << 16 | g << 8 | b;
        }

        private static int mix(int under, int over, int a, int oa, int out) {
            return (over * a + under * (oa * (255 - a) / 255)) / Math.max(1, out);
        }

        void draw(Canvas other, int ox, int oy) {
            for (int y = 0; y < other.h; y++) {
                for (int x = 0; x < other.w; x++) {
                    int c = other.px[y * other.w + x];
                    glaze(x + ox, y + oy, c & 0xFFFFFF, c >>> 24);
                }
            }
        }
    }

    // ---------- utilidades ----------

    private static float noise(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 982451653;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0f;
    }

    // Ruido suave: manchas de unos "cell" píxeles
    private static float smooth(float x, float y, float cell, int seed) {
        float gx = x / cell;
        float gy = y / cell;
        int ix = (int) Math.floor(gx);
        int iy = (int) Math.floor(gy);
        float fx = ease(gx - ix);
        float fy = ease(gy - iy);
        float top = lerp(fx, noise(ix, iy, seed), noise(ix + 1, iy, seed));
        float low = lerp(fx, noise(ix, iy + 1, seed), noise(ix + 1, iy + 1, seed));
        return lerp(fy, top, low);
    }

    private static float ease(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }

    // El tono de una paleta para una luz de 0 a 1, tramado (dither: 0 = escalones limpios, 1 = tramado entero)
    private static int tone(int[] ramp, float v, int x, int y, float dither) {
        float t = (BAYER[(y & 3) * 4 + (x & 3)] + 0.5f) / 16.0f - 0.5f;
        int i = Math.round(v * (ramp.length - 1) + t * dither);
        return ramp[Math.max(0, Math.min(ramp.length - 1, i))];
    }

    private interface Shape {
        boolean in(int x, int y);
    }

    // UNA FORMA EN RELIEVE: los bordes suben "depth" píxeles hacia dentro como un canto redondeado, y la luz sale de esa pendiente
    private static void relief(Canvas c, int x0, int y0, int w, int h, Shape shape, int[] ramp, float depth, float flat, float strength, float dither,
            int outline, int seed) {
        int reach = (int) Math.ceil(depth) + 1;
        float[] z = new float[(w + 2) * (h + 2)];
        int row = w + 2;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!shape.in(x, y)) {
                    continue;
                }
                float d = depth;
                for (int j = -reach; j <= reach; j++) {
                    for (int i = -reach; i <= reach; i++) {
                        if (i * i + j * j < d * d && !shape.in(x + i, y + j)) {
                            d = (float) Math.sqrt(i * i + j * j);
                        }
                    }
                }
                float k = 1.0f - d / depth;
                z[(y + 1) * row + x + 1] = depth * (float) Math.sqrt(Math.max(0.0f, 1.0f - k * k)) + 0.001f;
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int at = (y + 1) * row + x + 1;
                if (z[at] > 0.0f) {
                    float dx = (z[at + 1] - z[at - 1]) * 0.5f;
                    float dy = (z[at + row] - z[at - row]) * 0.5f;
                    float v = flat + strength * (dx * 0.42f + dy * 0.58f) + (noise(x, y, seed) - 0.5f) * 0.05f;
                    c.set(x0 + x, y0 + y, tone(ramp, clamp01(v), x0 + x, y0 + y, dither));
                } else if (outline >= 0 && (shape.in(x + 1, y) || shape.in(x - 1, y) || shape.in(x, y + 1) || shape.in(x, y - 1))) {
                    c.set(x0 + x, y0 + y, outline);
                }
            }
        }
    }

    private static boolean roundRect(float x, float y, float x0, float y0, float x1, float y1, float r) {
        if (x < x0 || y < y0 || x >= x1 || y >= y1) {
            return false;
        }
        float dx = Math.max(0.0f, Math.max(x0 + r - x - 0.5f, x + 0.5f - (x1 - r)));
        float dy = Math.max(0.0f, Math.max(y0 + r - y - 0.5f, y + 0.5f - (y1 - r)));
        return dx * dx + dy * dy <= r * r;
    }

    // ---------- EL LIBRO ABIERTO ----------

    // bw x bh = lo que mide el libro; las páginas, en coordenadas del libro: la izquierda empieza en pageX, la derecha acaba en bw - pageX
    public static Canvas book(int bw, int bh, int pageX, int pageY, int pageH) {
        Canvas c = new Canvas(bw + 2 * MARGIN, bh + 2 * MARGIN);
        int m = MARGIN;
        int spine = bw / 2;
        // La sombra sobre el aire, en dos escalones
        for (int y = 0; y < c.h; y++) {
            for (int x = 0; x < c.w; x++) {
                if (roundRect(x, y, m - 3, m + 1, m + bw + 11, m + bh + 13, 9)) {
                    c.px[y * c.w + x] = roundRect(x, y, m - 2, m, m + bw + 8, m + bh + 10, 7) ? 0x8C0A0503 : 0x460A0503;
                }
            }
        }
        cover(c, m - COVER, m - COVER, bw + 2 * COVER, bh + 2 * COVER);
        // (bajo los bordes comidos de la página asoma la siguiente, no el cuero)
        for (int y = pageY; y < pageY + pageH; y++) {
            for (int x = pageX; x < bw - pageX; x++) {
                c.set(m + x, m + y, tone(PAPER, 0.42f + (noise(x / 5, y / 5, 64) - 0.5f) * 0.14f, x, y, 0.5f));
            }
        }
        // Las hojas: un taco grueso que asoma por abajo y por los lados, cada vez más corto
        int under = bh - pageY - pageH - 6;
        for (int k = under; k >= 1; k--) {
            int side = Math.min(3, (k + 1) / 2);
            int y = m + pageY + pageH - 1 + k;
            for (int x = pageX - side; x < bw - pageX + side; x++) {
                int from = Math.abs(x - spine);
                // (junto al lomo el taco se hunde: las hojas bajan hacia la costura)
                int sink = from < 7 ? (7 - from) / 2 : 0;
                float v = (k % 2 == 0 ? 0.66f : 0.44f) + (noise(x / 9, k, 61) - 0.5f) * 0.2f - k * 0.02f - (from < 12 ? (12 - from) * 0.035f : 0.0f);
                if (noise(x / 4, k, 62) > 0.9f) {
                    v -= 0.16f;
                }
                c.set(m + x, y - sink, tone(PAPER, clamp01(v), x, y, 0.4f));
            }
        }
        for (int k = 3; k >= 1; k--) {
            for (int y = pageY + k; y < pageY + pageH + Math.min(under, k * 2); y++) {
                float v = (k % 2 == 0 ? 0.68f : 0.42f) + (noise(k, y / 7, 63) - 0.5f) * 0.18f;
                c.set(m + pageX - k, m + y, tone(PAPER, clamp01(v - 0.04f), k, y, 0.4f));
                c.set(m + bw - pageX + k - 1, m + y, tone(PAPER, clamp01(v - 0.12f), k, y, 0.4f));
            }
        }
        page(c, m, bw, pageX, pageY, pageH, spine, true);
        page(c, m, bw, pageX, pageY, pageH, spine, false);
        // La costura del lomo: hilo de lino en grupos de tres puntadas, con su sombra
        int groups = Math.max(3, pageH / 46);
        for (int n = 0; n < groups; n++) {
            int gy = pageY + Math.round(pageH * (n + 0.5f) / groups) - 6;
            for (int s = 0; s < 3; s++) {
                int y = m + gy + s * 5;
                for (int i = -3; i <= 3; i++) {
                    int yy = y + (Math.abs(i) >= 2 ? 1 : 0);
                    c.glaze(m + spine + i, yy + 1, 0x24120A, 130);
                    c.set(m + spine + i, yy, i < 0 ? 0xE9D6A8 : i == 0 ? 0xFFF1CB : 0xB99864);
                }
            }
        }
        // El latón: cuatro cantoneras y los dos cierres del lomo
        int x0 = m - COVER - 2;
        int x1 = m + bw + COVER + 1;
        int y1 = m + bh + COVER + 1;
        corner(c, x0, m - COVER - 2, 1, 1);
        corner(c, x1, m - COVER - 2, -1, 1);
        corner(c, x0, y1, 1, -1);
        corner(c, x1, y1, -1, -1);
        clasp(c, m + spine, m - 7, false);
        clasp(c, m + spine, m + bh - 11, true);
        return c;
    }

    // La tapa de cuero: canto redondeado, un surco, la costura y el grano
    private static void cover(Canvas c, int x0, int y0, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!roundRect(x, y, 0, 0, w, h, 6)) {
                    continue;
                }
                int edge = Math.min(Math.min(x, y), Math.min(w - 1 - x, h - 1 - y));
                boolean lit = Math.min(x, y) <= Math.min(w - 1 - x, h - 1 - y);
                float grain = (smooth(x, y, 5, 71) - 0.5f) * 0.22f + (smooth(x, y, 23, 72) - 0.5f) * 0.2f + (noise(x, y, 73) - 0.5f) * 0.1f;
                float v = switch (edge) {
                    case 0 -> 0.0f;
                    case 1 -> lit ? 0.84f : 0.34f;
                    case 2 -> lit ? 0.66f : 0.42f;
                    case 3 -> lit ? 0.5f : 0.3f;
                    case 4 -> 0.16f;
                    // Un filete dorado, gastado a trozos, y otro surco
                    case 8 -> smooth(x, y, 9, 74) > 0.3f ? -1.0f : 0.3f;
                    case 9 -> 0.2f;
                    default -> 0.44f;
                };
                // (las esquinas de la tapa, gastadas de tanto viaje)
                float worn = Math.max(0.0f, 1.0f - (Math.min(x, w - 1 - x) + Math.min(y, h - 1 - y)) / 60.0f);
                c.set(x0 + x, y0 + y, edge == 0 ? LEATHER[0] : v < -0.5f ? tone(BRASS, (lit ? 0.62f : 0.42f) + grain, x, y, 0.6f) : tone(LEATHER, clamp01(v + grain + worn * 0.08f), x, y, 0.7f));
            }
        }
        for (int x = 10; x < w - 10; x += 5) {
            stitch(c, x0 + x, y0 + 5, true);
            stitch(c, x0 + x, y0 + h - 6, true);
        }
        for (int y = 10; y < h - 10; y += 5) {
            stitch(c, x0 + 5, y0 + y, false);
            stitch(c, x0 + w - 6, y0 + y, false);
        }
    }

    private static void stitch(Canvas c, int x, int y, boolean flat) {
        for (int i = 0; i < 3; i++) {
            int px = flat ? x + i : x;
            int py = flat ? y : y + i;
            c.set(px, py, i == 0 ? 0xF0D9A0 : i == 1 ? 0xD3AE6C : 0x9A7340);
            c.glaze(px + (flat ? 0 : 1), py + (flat ? 1 : 0), 0x140805, 110);
        }
    }

    // Una página: papel viejo, curvado hacia el lomo, con manchas, bordes comidos y un dibujo a tinta muy suave en el pie
    private static void page(Canvas c, int m, int bw, int pageX, int pageY, int pageH, int spine, boolean left) {
        int x0 = left ? pageX : spine;
        int x1 = left ? spine : bw - pageX;
        int w = x1 - x0;
        int seed = left ? 100 : 200;
        Random random = new Random(left ? 41 : 97);
        // Las manchas: dónde, cómo de grandes y cuánto oscurecen
        float[][] stains = new float[7][];
        for (int i = 0; i < stains.length; i++) {
            stains[i] = new float[] { random.nextFloat() * w, random.nextFloat() * pageH, 9 + random.nextFloat() * 26, 0.03f + random.nextFloat() * 0.05f };
        }
        float[][] light = new float[pageH][w];
        for (int y = 0; y < pageH; y++) {
            for (int x = 0; x < w; x++) {
                int out = left ? x : w - 1 - x;
                int in = w - 1 - out;
                // El borde comido: muerde de 0 a 3 píxeles, y algún mellado
                float bite = smooth(y, seed, 7, 81) * 1.6f + (smooth(y, seed, 31, 82) > 0.8f ? 1.6f : 0.0f);
                float biteY = smooth(x, seed, 8, 83) * 1.5f + (smooth(x, seed, 37, 84) > 0.82f ? 1.5f : 0.0f);
                float edge = Math.min(out - bite, Math.min(y, pageH - 1 - y) - biteY);
                if (edge < 0.0f) {
                    light[y][x] = -1.0f;
                    continue;
                }
                float v = 0.83f + (smooth(x, y, 46, seed) - 0.5f) * 0.17f + (smooth(x, y, 15, seed + 1) - 0.5f) * 0.08f;
                // La hoja sube desde la costura, hace una loma y cae hacia fuera
                float gutter = clamp01(1.0f - in / 26.0f);
                v -= gutter * gutter * (left ? 0.62f : 0.5f);
                float hump = (in - 42.0f) / 26.0f;
                v += 0.07f * (float) Math.exp(-hump * hump) * (left ? 0.5f : 1.0f);
                // Los bordes, tostados
                float rim = clamp01(1.0f - edge / 13.0f);
                v -= rim * rim * 0.26f;
                if (edge < 1.0f) {
                    v -= 0.2f;
                }
                for (float[] s : stains) {
                    float d = (float) Math.hypot(x - s[0], (y - s[1]) * 1.15f) + (smooth(x, y, 6, seed + 5) - 0.5f) * 9.0f;
                    if (d < s[2]) {
                        // (el cerco de una mancha de agua es más oscuro que su centro)
                        v -= s[3] * (d > s[2] - 2.0f ? 1.5f : 0.55f);
                    }
                }
                // Fibras sueltas del papel
                if (noise(x / 3, y, seed + 7) > 0.985f) {
                    v -= 0.06f;
                }
                light[y][x] = v;
            }
        }
        for (int y = 0; y < pageH; y++) {
            for (int x = 0; x < w; x++) {
                if (light[y][x] >= 0.0f) {
                    c.set(m + x0 + x, m + pageY + y, tone(PAPER, clamp01(light[y][x]), x, y, 0.55f));
                }
            }
        }
        // (los bordes claros del lado de la luz: el filo de la hoja)
        for (int x = 4; x < w - 30; x++) {
            int px = left ? x : w - 1 - x;
            if (light[2][px] >= 0.0f && noise(x / 6, 3, seed) > 0.35f) {
                c.glaze(m + x0 + px, m + pageY + 2, 0xFFF3CF, 90);
            }
        }
    }

    // El dibujo a tinta del pie de cada página del diario: una rosa de los vientos a la izquierda, un paisaje a la derecha
    public static Canvas sketch(int pageW, int pageH, boolean left) {
        Canvas c = new Canvas(pageW, pageH);
        if (left) {
            compass(c, pageW / 2, pageH - 52, Math.min(40, pageW / 4));
        } else {
            landscape(c, 16, pageH - 12, pageW - 34);
        }
        return c;
    }

    // Una rosa de los vientos a tinta, tan suave que se puede escribir encima
    private static void compass(Canvas c, int cx, int cy, int r) {
        for (int y = -r; y <= r; y++) {
            for (int x = -r; x <= r; x++) {
                float d = (float) Math.hypot(x, y);
                int a = 0;
                if (Math.abs(d - r * 0.8f) < 0.55f || Math.abs(d - r * 0.68f) < 0.5f) {
                    a = 44;
                } else if (d > r * 0.68f && d < r * 0.8f) {
                    double turn = Math.toDegrees(Math.atan2(y, x)) / 11.25;
                    a = Math.abs(turn - Math.round(turn)) < 0.12 ? 40 : 0;
                }
                float ax = Math.abs(x);
                float ay = Math.abs(y);
                float along = Math.max(ax, ay);
                float across = Math.min(ax, ay);
                float half = (1.0f - along / r) * r * 0.2f;
                // (las puntas: una cara en sombra y otra en luz)
                if (along <= r && across <= half) {
                    boolean dark = ax > ay ? x > 0 == y > 0 : x > 0 != y > 0;
                    a = dark || across > half - 1.0f ? 74 : 26;
                } else {
                    float u = (ax + ay) * 0.7071f;
                    float v = Math.abs(ax - ay) * 0.7071f;
                    float h2 = (1.0f - u / (r * 0.62f)) * r * 0.15f;
                    if (u <= r * 0.62f && v <= h2) {
                        a = ax > ay || v > h2 - 1.0f ? 54 : 20;
                    }
                }
                c.glaze(cx + x, cy + y, INK, a);
            }
        }
    }

    // Un paisaje a tinta en el pie: montañas con su ladera rayada, pinos y un camino
    private static void landscape(Canvas c, int x0, int base, int w) {
        float[][] peaks = { { 0.2f, 21, 30 }, { 0.47f, 33, 44 }, { 0.72f, 24, 32 }, { 0.87f, 15, 17 } };
        for (int x = 0; x < w; x++) {
            float top = 0;
            float center = 0;
            for (float[] p : peaks) {
                float px = p[0] * w;
                float h = p[1] * (1.0f - Math.abs(x - px) / p[2]) + (smooth(x, 9, 5, 91) - 0.5f) * 4.0f;
                if (h > top) {
                    top = h;
                    center = px;
                }
            }
            int ridge = Math.round(top);
            if (ridge <= 1) {
                continue;
            }
            int fade = Math.min(1, Math.min(x, w - x) / 6) == 0 ? 40 : 84;
            c.glaze(x0 + x, base - ridge, INK, fade);
            c.glaze(x0 + x, base - ridge + 1, INK, fade / 2);
            for (int y = 2; y < ridge; y++) {
                // (la ladera de la derecha, en sombra)
                float snow = ridge > 17 && y < 5 + smooth(x, y, 3, 92) * 4 ? 0 : 1;
                if (x > center && (x + y * 2) % 4 == 0 && snow > 0) {
                    c.glaze(x0 + x, base - ridge + y, INK, 46 - y);
                } else if (x <= center && (x * 2 - y) % 9 == 0 && snow > 0) {
                    c.glaze(x0 + x, base - ridge + y, INK, 20);
                }
            }
        }
        Random random = new Random(12);
        for (int n = 0; n < w / 9; n++) {
            int x = x0 + 3 + random.nextInt(Math.max(1, w - 6));
            int h = 6 + random.nextInt(6);
            int y0 = base + 2 - random.nextInt(4);
            for (int y = 0; y < h; y++) {
                int half = (y % 3 + y) / 3;
                for (int i = -half; i <= half; i++) {
                    c.glaze(x + i, y0 - h + y, INK, i > 0 ? 88 : 60);
                }
            }
            c.glaze(x, y0, INK, 90);
        }
        for (int x = 0; x < w; x++) {
            if (noise(x / 5, 4, 93) > 0.3f) {
                c.glaze(x0 + x, base + 3 + (smooth(x, 2, 14, 94) > 0.5f ? 1 : 0), INK, 54);
            }
        }
    }

    // ---------- EL LATÓN ----------

    // Una cantonera labrada: escuadra con volutas caladas y una esmeralda. (x, y) = su esquina de fuera; sx, sy = hacia dónde crece
    private static void corner(Canvas c, int x, int y, int sx, int sy) {
        int size = 33;
        Shape shape = (i, j) -> {
            int u = sx > 0 ? i : size - 1 - i;
            int v = sy > 0 ? j : size - 1 - j;
            return cornerShape(u - 1, v - 1);
        };
        int ox = sx > 0 ? x - 1 : x - size + 2;
        int oy = sy > 0 ? y - 1 : y - size + 2;
        // Su sombra sobre el cuero y el papel
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                if (shape.in(i, j)) {
                    c.glaze(ox + i + 1, oy + j + 2, 0x180A05, 90);
                }
            }
        }
        relief(c, ox, oy, size, size, shape, BRASS, 2.6f, 0.5f, 0.55f, 0.6f, BRASS[0], 31);
        int gx = sx > 0 ? ox + 9 : ox + size - 10;
        int gy = sy > 0 ? oy + 9 : oy + size - 10;
        gem(c, gx, gy, 3.6f);
        // Los remaches de las puntas
        rivet(c, sx > 0 ? ox + 24 : ox + size - 25, sy > 0 ? oy + 4 : oy + size - 5);
        rivet(c, sx > 0 ? ox + 4 : ox + size - 5, sy > 0 ? oy + 24 : oy + size - 25);
    }

    private static boolean cornerShape(int u, int v) {
        if (u < 0 || v < 0 || u + v < 2) {
            return false;
        }
        // Los dos brazos, que acaban en una hoja de lanza
        int a = Math.max(u, v);
        int b = Math.min(u, v);
        if (a <= 29 && b <= (a > 24 ? (29 - a) * 0.7f + 1.5f : a > 20 ? 7 : 6) && (a <= 24 || b >= 3.5f - (29 - a) * 0.7f)) {
            return true;
        }
        // El cuarto de círculo, con su hueco y la voluta
        double d = Math.hypot(u - 8, v - 8);
        if (d <= 7.2) {
            return true;
        }
        double curl = Math.hypot(u - 13.5, v - 13.5);
        return curl <= 3.6 && curl >= 1.3 || Math.hypot(u - 17.5, v - 9.0) <= 2.3 || Math.hypot(u - 9.0, v - 17.5) <= 2.3;
    }

    private static void rivet(Canvas c, int x, int y) {
        c.set(x, y, BRASS[6]);
        c.set(x + 1, y, BRASS[3]);
        c.set(x, y + 1, BRASS[3]);
        c.set(x + 1, y + 1, BRASS[1]);
    }

    // Una esmeralda pulida en su engaste
    private static void gem(Canvas c, int cx, int cy, float r) {
        int n = (int) Math.ceil(r + 2);
        for (int y = -n; y <= n; y++) {
            for (int x = -n; x <= n; x++) {
                float d = (float) Math.hypot(x, y);
                if (d > r + 1.2f) {
                    continue;
                }
                if (d > r) {
                    c.set(cx + x, cy + y, x + y > 0 ? BRASS[5] : BRASS[0]);
                    continue;
                }
                // (la luz entra por arriba a la izquierda y sale, suave, por abajo a la derecha)
                float v = 0.42f - (x + y) * 0.07f + (x + y > r * 0.7f ? 0.3f : 0.0f);
                c.set(cx + x, cy + y, tone(EMERALD, clamp01(v), x + n, y + n, 0.3f));
            }
        }
        c.set(cx - 1, cy - 2, EMERALD[5]);
        c.set(cx - 2, cy - 1, EMERALD[5]);
    }

    // El cierre del lomo: una placa con alas y su gema
    private static void clasp(Canvas c, int cx, int y, boolean big) {
        int w = big ? 47 : 37;
        int h = big ? 19 : 13;
        float half = w / 2.0f;
        Shape shape = (i, j) -> {
            float u = Math.abs(i + 0.5f - half);
            float v = j - h / 2.0f + 0.5f;
            if (Math.hypot(u, v) <= h / 2.0f - 1.0f) {
                return true;
            }
            float wing = (1.0f - u / (half - 1.0f)) * 1.8f + 2.0f;
            return u < half - 2.0f && Math.abs(v) <= wing || Math.hypot(u - half + 4.0f, v) <= 2.6;
        };
        int ox = cx - w / 2;
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                if (shape.in(i, j)) {
                    c.glaze(ox + i + 1, y + j + 2, 0x180A05, 90);
                }
            }
        }
        relief(c, ox, y, w, h, shape, BRASS, 2.6f, 0.5f, 0.55f, 0.6f, BRASS[0], 32);
        gem(c, cx, y + h / 2, big ? 4.4f : 2.6f);
    }

    // ---------- LA ENREDADERA ----------

    // Del tamaño del libro con su margen: se dibuja encima (también del mapa). Nace en dos esquinas opuestas y asoma en las otras
    public static Canvas foliage(int bw, int bh) {
        Canvas c = new Canvas(bw + 2 * MARGIN, bh + 2 * MARGIN);
        int m = MARGIN;
        Random random = new Random(2027);
        int x1 = m + bw;
        int y1 = m + bh;
        // Arriba a la izquierda: la mata grande. Una rama por el borde de arriba y otra que cae por el lado
        vine(c, random, m - 6, m + 2, 0.02f, Math.min(128, bw / 4), 1.0f);
        vine(c, random, m + 2, m - 6, 1.52f, Math.min(104, bh / 3), 1.0f);
        bush(c, random, m + 7, m + 7, 17, 15);
        // Abajo a la derecha, su pareja
        vine(c, random, x1 + 6, y1 - 3, 3.17f, Math.min(118, bw / 4), 1.0f);
        vine(c, random, x1 - 2, y1 + 5, -1.6f, Math.min(92, bh / 3), 1.0f);
        bush(c, random, x1 - 1, y1, 15, 14);
        // Y dos brotes pequeños en las otras
        vine(c, random, x1 - 29, m - 1, 3.1f, 44, 0.8f);
        vine(c, random, m + 29, y1 + 1, -0.03f, 52, 0.85f);
        // Su sombra, caída sobre el libro
        Canvas shaded = new Canvas(c.w, c.h);
        for (int y = 0; y < c.h; y++) {
            for (int x = 0; x < c.w; x++) {
                if (c.get(x, y) != 0 && roundRect(x + 2, y + 3, m - COVER, m - COVER, x1 + COVER, y1 + COVER, 6)) {
                    shaded.px[(y + 3 < c.h ? y + 3 : y) * c.w + Math.min(c.w - 1, x + 2)] = 0x601E0F06;
                }
            }
        }
        shaded.draw(c, 0, 0);
        return shaded;
    }

    private static void vine(Canvas c, Random random, float x, float y, float angle, int length, float size) {
        float heading = angle;
        float sway = random.nextFloat() * 6.0f;
        for (int i = 0; i < length; i++) {
            float t = i / (float) length;
            heading += (angle - heading) * 0.06f + (float) Math.sin(i * 0.11f + sway) * 0.055f;
            x += (float) Math.cos(heading);
            y += (float) Math.sin(heading);
            int thick = t < 0.45f ? 2 : 1;
            for (int k = 0; k < thick; k++) {
                c.set(Math.round(x), Math.round(y) + k, BARK[k == 0 ? 3 : 1]);
            }
            if (i % 5 == 2) {
                // Las hojas, a un lado y a otro; hacia la punta, más pequeñas
                float side = (i / 5) % 2 == 0 ? 1.0f : -1.0f;
                float open = heading + side * (0.75f + random.nextFloat() * 0.6f);
                float len = (8.5f - t * 4.0f + random.nextFloat() * 2.0f) * size;
                int[] ramp = random.nextFloat() < 0.1f ? LEAF_GOLD : random.nextFloat() < 0.3f ? LEAF_BACK : LEAF;
                leaf(c, x, y, open, len, ramp, 0.5f - t * 0.05f);
            }
            if (i % 23 == 17 && t < 0.85f) {
                flower(c, Math.round(x + random.nextFloat() * 5 - 2), Math.round(y + random.nextFloat() * 5 - 2), t < 0.5f);
            }
        }
        // El zarcillo de la punta
        for (int i = 0; i < 15; i++) {
            heading += 0.09f + i * 0.035f;
            x += (float) Math.cos(heading) * 0.9f;
            y += (float) Math.sin(heading) * 0.9f;
            c.set(Math.round(x), Math.round(y), LEAF[i % 3 == 0 ? 5 : 4]);
        }
    }

    // Una mata: capas de hojas, las de atrás oscuras y azuladas, las de delante claras, y flores encima
    private static void bush(Canvas c, Random random, int cx, int cy, int radius, int leaves) {
        for (int layer = 0; layer < 3; layer++) {
            for (int n = 0; n < leaves; n++) {
                float a = (n + random.nextFloat()) / leaves * 6.2832f;
                float d = radius * (1.0f - layer * 0.3f) * (0.25f + 0.6f * random.nextFloat());
                float len = 9.5f - layer * 0.7f + random.nextFloat() * 2.5f;
                leaf(c, cx + (float) Math.cos(a) * d, cy + (float) Math.sin(a) * d, a + random.nextFloat() * 0.8f - 0.4f, len,
                        layer == 0 ? LEAF_BACK : random.nextFloat() < 0.07f ? LEAF_GOLD : LEAF, 0.34f + layer * 0.1f);
            }
        }
        for (int n = 0; n < leaves / 4; n++) {
            float a = random.nextFloat() * 6.2832f;
            float d = radius * 0.75f * random.nextFloat();
            flower(c, Math.round(cx + (float) Math.cos(a) * d), Math.round(cy + (float) Math.sin(a) * d), n % 3 != 2);
        }
    }

    // Una hoja: ancha por abajo y en punta, con su nervio, una mitad en luz y otra en sombra
    private static void leaf(Canvas c, float x, float y, float angle, float len, int[] ramp, float light) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        int n = (int) Math.ceil(len) + 2;
        for (int pass = 0; pass < 2; pass++) {
            for (int j = -n; j <= n; j++) {
                for (int i = -n; i <= n; i++) {
                    float u = i * cos + j * sin;
                    float v = -i * sin + j * cos;
                    float t = u / len;
                    if (t < -0.08f || t > 1.08f) {
                        continue;
                    }
                    float half = len * 0.33f * (float) Math.sin(Math.PI * Math.pow(clamp01(t), 0.72));
                    if (pass == 0) {
                        // (el contorno: así cada hoja se separa de las de debajo)
                        if (Math.abs(v) <= half + 0.95f) {
                            c.set(Math.round(x) + i, Math.round(y) + j, ramp[0]);
                        }
                    } else if (Math.abs(v) <= half && t >= 0.0f && t <= 1.0f) {
                        // La cara que mira a la luz (arriba a la izquierda)
                        float facing = (v > 0 ? 1.0f : -1.0f) * (sin * 0.55f - cos * 0.8f);
                        float shade = light + facing * 0.2f + (t - 0.4f) * 0.16f;
                        if (Math.abs(v) < 0.5f) {
                            shade += 0.26f;
                        } else if (Math.floorMod(Math.round(u - Math.abs(v)), 3) == 0) {
                            shade -= 0.1f;
                        }
                        c.set(Math.round(x) + i, Math.round(y) + j, tone(ramp, Math.max(0.17f, clamp01(shade)), i + n, j + n, 0.2f));
                    }
                }
            }
        }
    }

    private static void flower(Canvas c, int x, int y, boolean big) {
        float ring = big ? 2.5f : 1.5f;
        float petal = big ? 1.75f : 1.15f;
        for (int pass = 0; pass < 2; pass++) {
            for (int j = -6; j <= 6; j++) {
                for (int i = -6; i <= 6; i++) {
                    float best = 99.0f;
                    for (int k = 0; k < 5; k++) {
                        double a = k * 1.2566 - 1.5708;
                        best = Math.min(best, (float) Math.hypot(i - Math.cos(a) * ring, j - Math.sin(a) * ring));
                    }
                    if (pass == 0 && best <= petal + 0.9f) {
                        c.set(x + i, y + j, PETAL[0]);
                    } else if (pass == 1 && best <= petal) {
                        float v = 0.72f - (i + j) * 0.07f - (Math.hypot(i, j) < 1.6 ? 0.25f : 0.0f);
                        c.set(x + i, y + j, tone(PETAL, Math.max(0.25f, clamp01(v)), i + 8, j + 8, 0.2f));
                    }
                }
            }
        }
        c.set(x, y, 0xF7CF4E);
        if (big) {
            c.set(x + 1, y, 0xD9962C);
            c.set(x, y + 1, 0xD9962C);
            c.set(x + 1, y + 1, 0xA8651C);
        }
    }

    // ---------- LA TAPA DE FUERA (se ve girar al abrirlo) ----------

    public static Canvas front(int w, int h) {
        Canvas c = medallion(w, h);
        corner(c, w - 1, 0, -1, 1);
        corner(c, w - 1, h - 1, -1, -1);
        return c;
    }

    private static Canvas medallion(int w, int h) {
        Canvas c = new Canvas(w, h);
        cover(c, 0, 0, w, h);
        int cx = w / 2;
        int cy = h / 2;
        int r = Math.min(w, h) / 4;
        // Un medallón de latón con la rosa de los vientos
        relief(c, cx - r - 2, cy - r - 2, 2 * r + 5, 2 * r + 5, (i, j) -> {
            double x = i - r - 2;
            double y = j - r - 2;
            double d = Math.hypot(x, y);
            double along = Math.max(Math.abs(x), Math.abs(y));
            double across = Math.min(Math.abs(x), Math.abs(y));
            return d <= r && d >= r - 4 || across <= (1.0 - along / r) * r * 0.24 && along <= r;
        }, BRASS, 2.6f, 0.5f, 0.55f, 0.6f, BRASS[0], 33);
        gem(c, cx, cy, 4.4f);
        return c;
    }

    // ---------- EL LIBRO EN LA MANO (3D: BookModel) ----------

    // La piel del modelo, todo en una imagen de 256 x 256. Los sitios de cada cosa (x, y, ancho, alto):
    public static final int SKIN = 256;
    public static final int[] SKIN_FRONT = { 0, 0, 84, 95 };
    public static final int[] SKIN_BACK = { 84, 0, 84, 95 };
    public static final int[] SKIN_INSIDE = { 168, 0, 84, 95 };
    public static final int[] SKIN_SPINE = { 0, 96, 24, 95 };
    public static final int[] SKIN_EDGES = { 24, 96, 96, 10 };
    public static final int[] SKIN_CORNER = { 24, 108, 19, 19 };
    public static final int[] SKIN_CLASP = { 46, 108, 47, 19 };
    public static final int[] SKIN_RIBBON = { 160, 96, 10, 64 };
    public static final int[] SKIN_FLOWER = { 96, 108, 15, 15 };
    // Las hojas: seis, una al lado de otra
    public static final int[] SKIN_LEAF = { 24, 130, 20, 12 };
    // Colores lisos, un píxel por tono: esmeralda, corteza y latón
    public static final int[] SKIN_EMERALD = { 24, 146, 6, 1 };
    public static final int[] SKIN_BARK = { 32, 146, 5, 1 };
    public static final int[] SKIN_BRASS = { 40, 146, 7, 1 };

    public static Canvas skin() {
        Canvas c = new Canvas(SKIN, SKIN);
        c.draw(medallion(SKIN_FRONT[2], SKIN_FRONT[3]), SKIN_FRONT[0], SKIN_FRONT[1]);
        // (las esquinas de la imagen, rellenas: las redondea la forma del modelo)
        Canvas back = new Canvas(SKIN_BACK[2], SKIN_BACK[3]);
        cover(back, 0, 0, back.w, back.h);
        c.draw(back, SKIN_BACK[0], SKIN_BACK[1]);
        c.draw(back, SKIN_INSIDE[0], SKIN_INSIDE[1]);
        for (int y = 0; y < 95; y++) {
            for (int x = 0; x < 252; x++) {
                if (c.get(x, y) >>> 24 < 255) {
                    c.set(x, y, LEATHER[1]);
                }
            }
        }
        // El lomo: cuero con cuatro nervios y filetes dorados
        for (int y = 0; y < SKIN_SPINE[3]; y++) {
            for (int x = 0; x < SKIN_SPINE[2]; x++) {
                int band = Math.floorMod(y - 9, 19);
                float round = (float) Math.sin(Math.PI * (x + 0.5) / SKIN_SPINE[2]);
                float v = 0.18f + 0.34f * round + (smooth(x, y, 5, 401) - 0.5f) * 0.24f + (band < 3 ? 0.2f - band * 0.12f : 0.0f);
                boolean gold = band == 4 || band == 17;
                c.set(SKIN_SPINE[0] + x, SKIN_SPINE[1] + y, tone(gold ? BRASS : LEATHER, clamp01(gold ? 0.25f + 0.45f * round : v), x, y, 0.6f));
            }
        }
        // El canto de las hojas: muchas, finas y desiguales
        for (int y = 0; y < SKIN_EDGES[3]; y++) {
            for (int x = 0; x < SKIN_EDGES[2]; x++) {
                float v = (y % 2 == 0 ? 0.76f : 0.44f) + (noise(x / 11, y, 402) - 0.5f) * 0.2f - (noise(x / 5, y, 403) > 0.88f ? 0.2f : 0.0f);
                c.set(SKIN_EDGES[0] + x, SKIN_EDGES[1] + y, tone(PAPER, clamp01(v), x, y, 0.4f));
            }
        }
        Canvas corner = new Canvas(19, 19);
        smallCorner(corner, 0, 0, 19, false, false);
        c.draw(corner, SKIN_CORNER[0], SKIN_CORNER[1]);
        Canvas plate = new Canvas(47, 19);
        clasp(plate, 23, 0, true);
        for (int i = 0; i < plate.px.length; i++) {
            if (plate.px[i] >>> 24 < 255) {
                plate.px[i] = 0;
            }
        }
        c.draw(plate, SKIN_CLASP[0], SKIN_CLASP[1]);
        int[] red = cloth(0xA8322A);
        for (int y = 0; y < SKIN_RIBBON[3]; y++) {
            for (int x = 0; x < SKIN_RIBBON[2]; x++) {
                int notch = y - (SKIN_RIBBON[3] - 1) + Math.abs(x * 2 - 9) / 2;
                if (y > SKIN_RIBBON[3] - 6 && notch < -4 + 0 || y <= SKIN_RIBBON[3] - 6 || Math.abs(x * 2 - 9) >= (y - (SKIN_RIBBON[3] - 6)) * 2 - 9 + 0) {
                    boolean border = x == 0 || x == 9;
                    boolean gold = x == 2 || x == 7;
                    float v = 0.55f + (float) Math.sin(y * 0.21f) * 0.1f + (x < 4 ? 0.08f : -0.05f);
                    boolean cut = y > SKIN_RIBBON[3] - 6 && Math.abs(x * 2 - 9) < (y - (SKIN_RIBBON[3] - 6)) * 2;
                    if (!cut) {
                        c.set(SKIN_RIBBON[0] + x, SKIN_RIBBON[1] + y, border ? red[1] : gold && y % 4 != 3 ? tone(BRASS, v, x, y, 0.3f) : tone(red, v, x, y, 0.5f));
                    }
                }
            }
        }
        Canvas bloom = new Canvas(15, 15);
        flower(bloom, 7, 7, true);
        c.draw(bloom, SKIN_FLOWER[0], SKIN_FLOWER[1]);
        int[][] ramps = { LEAF, LEAF, LEAF_BACK, LEAF, LEAF_BACK, LEAF_GOLD };
        for (int i = 0; i < ramps.length; i++) {
            Canvas one = new Canvas(SKIN_LEAF[2], SKIN_LEAF[3]);
            leaf(one, 1.0f, 5.5f, 0.0f, 17.0f, ramps[i], 0.44f + i % 2 * 0.1f);
            c.draw(one, SKIN_LEAF[0] + i * SKIN_LEAF[2], SKIN_LEAF[1]);
        }
        swatch(c, SKIN_EMERALD, EMERALD);
        swatch(c, SKIN_BARK, BARK);
        swatch(c, SKIN_BRASS, BRASS);
        return c;
    }

    private static void swatch(Canvas c, int[] at, int[] ramp) {
        for (int i = 0; i < ramp.length; i++) {
            c.set(at[0] + i, at[1], ramp[i]);
        }
    }

    // Las dos páginas juntas, para el libro de la mano (sketch: con los dibujos a tinta, si no hay mapa). Las puntas de fuera, redondeadas
    public static Canvas pages(int w, int h, boolean sketch) {
        Canvas c = new Canvas(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                c.set(x, y, tone(PAPER, 0.45f, x, y, 0.5f));
            }
        }
        page(c, 0, w, 0, 0, h, w / 2, true);
        page(c, 0, w, 0, 0, h, w / 2, false);
        if (sketch) {
            c.draw(sketch(w / 2, h, true), 0, 0);
            c.draw(sketch(w / 2, h, false), w / 2, 0);
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!roundRect(x, y, 0, 0, w, h, 5)) {
                    c.px[y * w + x] = 0;
                }
            }
        }
        return c;
    }

    // ¿Cae dentro del mapa de la mano, de esquinas redondas?
    public static boolean inside(int x, int y, int x0, int y0, int x1, int y1, int radius) {
        return roundRect(x, y, x0, y0, x1, y1, radius);
    }

    // Una cantonera pequeña (la del minimapa y la del libro 3D)
    private static void smallCorner(Canvas c, int ox, int oy, int size, boolean right, boolean low) {
        int far = size - 3;
        relief(c, ox, oy, size, size, (i, j) -> {
            int u = (right ? size - 1 - i : i) - 1;
            int v = (low ? size - 1 - j : j) - 1;
            int a = Math.max(u, v);
            int b = Math.min(u, v);
            return u >= 0 && v >= 0 && u + v >= 1 && (a <= far && b <= (a > far - 3 ? far - a + 1 : 4) || Math.hypot(u - 5, v - 5) <= 4.4);
        }, BRASS, 2.0f, 0.5f, 0.55f, 0.6f, BRASS[0], 36);
        gem(c, right ? ox + size - 7 : ox + 6, low ? oy + size - 7 : oy + 6, 1.8f);
    }

    // ---------- EL MARCO DEL MINIMAPA ----------

    // Lo que sobresale el marco por cada lado
    public static final int HUD_MARGIN = 12;

    // Un marco de cuero con cantoneras de latón y una ramita. (w, h) = el minimapa con su borde; inner = lo ancho que es ese borde. El hueco, transparente
    // (el cuero mide 8 píxeles de ancho: lo que sobre del borde queda vacío por fuera)
    public static Canvas hudFrame(int w, int h, int inner) {
        int m = HUD_MARGIN;
        int o = inner - 8;
        Canvas c = new Canvas(w + 2 * m, h + 2 * m);
        for (int y = 0; y < c.h; y++) {
            for (int x = 0; x < c.w; x++) {
                if (roundRect(x, y, m + o + 2, m + o + 3, m + w - o + 2, m + h - o + 3, 6)) {
                    c.px[y * c.w + x] = 0x600A0503;
                }
            }
        }
        cover(c, m + o, m + o, w - 2 * o, h - 2 * o);
        for (int y = m + inner; y < m + h - inner; y++) {
            for (int x = m + inner; x < m + w - inner; x++) {
                if (roundRect(x, y, m + inner, m + inner, m + w - inner, m + h - inner, 6)) {
                    c.px[y * c.w + x] = 0;
                }
            }
        }
        innerShade(c, m + inner, m + inner, w - 2 * inner, h - 2 * inner, 6);
        for (int n = 0; n < 4; n++) {
            boolean right = n % 2 == 1;
            boolean low = n > 1;
            int size = 17;
            smallCorner(c, right ? m + w - o + 2 - size : m + o - 2, low ? m + h - o + 2 - size : m + o - 2, size, right, low);
        }
        Random random = new Random(5);
        Canvas leaves = new Canvas(c.w, c.h);
        vine(leaves, random, m + o + 20, m + o + 2, 0.03f, w / 4, 0.75f);
        vine(leaves, random, m + w - o - 20, m + h - o - 3, 3.12f, w / 4, 0.75f);
        c.draw(leaves, 0, 0);
        return c;
    }

    // El radio de las esquinas del mapa grande
    public static final int MAP_RADIUS = 11;

    // Cuánto se mete la fila i (desde arriba o desde abajo) de un rectángulo de esquinas redondas
    public static int inset(int i, int radius) {
        int x = 0;
        while (x < radius && !roundRect(x, i, 0, 0, 4 * radius, 4 * radius, radius)) {
            x++;
        }
        return x;
    }

    // El marco del mapa grande: dos líneas a tinta que siguen las esquinas redondas y una sombra por dentro, como si el mapa estuviera hundido en la hoja.
    // Sobresale 3 píxeles por cada lado
    public static Canvas mapFrame(int w, int h) {
        return mapFrame(w, h, MAP_RADIUS);
    }

    public static Canvas mapFrame(int w, int h, int radius) {
        Canvas c = new Canvas(w + 6, h + 6);
        innerShade(c, 3, 3, w, h, radius);
        for (int y = 0; y < c.h; y++) {
            for (int x = 0; x < c.w; x++) {
                if (ring(x, y, 2, w + 2, h + 2, radius + 1)) {
                    c.set(x, y, 0x4A3018);
                } else if (ring(x, y, 0, w + 6, h + 6, radius + 3)) {
                    c.glaze(x, y, INK, 110);
                }
            }
        }
        return c;
    }

    // El borde de un píxel de un rectángulo redondeado que empieza en (at, at)
    private static boolean ring(int x, int y, int at, int w, int h, int r) {
        return roundRect(x, y, at, at, at + w, at + h, r) && !(roundRect(x - 1, y, at, at, at + w, at + h, r) && roundRect(x + 1, y, at, at, at + w, at + h, r)
                && roundRect(x, y - 1, at, at, at + w, at + h, r) && roundRect(x, y + 1, at, at, at + w, at + h, r));
    }

    // La sombra que cae hacia dentro de un hueco, más larga por arriba y por la izquierda (de donde viene la luz)
    private static void innerShade(Canvas c, int x0, int y0, int w, int h, int r) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!roundRect(x, y, 0, 0, w, h, r)) {
                    continue;
                }
                int a = 0;
                for (int k = 1; k <= 5; k++) {
                    if (!roundRect(x - k, y - k, 0, 0, w, h, r)) {
                        a = Math.max(a, 120 - k * 20);
                    }
                    if (k <= 3 && !roundRect(x + k, y + k, 0, 0, w, h, r)) {
                        a = Math.max(a, 80 - k * 20);
                    }
                }
                c.glaze(x0 + x, y0 + y, 0x2A1A0A, a);
            }
        }
    }

    // ---------- LOS MARCAPÁGINAS ----------

    // Una cinta de tela con caída: pliegues, ribete bordado en oro y la punta en cola de golondrina. rgb = su color; light = lo viva que está
    public static Canvas ribbon(int w, int rgb, float light) {
        int h = 19;
        Canvas c = new Canvas(w + 1, h + 2);
        int[] ramp = cloth(rgb);
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    // La tela ondea un poco: sube y baja un píxel a lo largo
                    int dip = Math.round((float) Math.sin(x * 0.115f + 0.6f) * 0.9f);
                    int yy = y - 1 - dip;
                    int notch = 7 - Math.abs(yy - 7);
                    if (yy < 0 || yy > 15 || x > w - 2 - Math.max(0, notch)) {
                        continue;
                    }
                    if (pass == 0) {
                        c.glaze(x + 1, y + 2, 0x0C0503, 80);
                        continue;
                    }
                    boolean border = yy == 0 || yy == 15 || x == w - 2 - Math.max(0, notch);
                    float fold = (float) Math.sin(x * 0.23f + yy * 0.1f) * 0.1f + (float) Math.cos(x * 0.115f + 0.6f) * 0.1f;
                    float v = 0.56f + fold + (yy < 4 ? 0.1f : yy > 11 ? -0.13f : 0.0f) + light;
                    // (donde sale de entre las hojas, a la sombra)
                    v -= 0.5f * clamp01(1.0f - x / 11.0f);
                    if ((x + yy) % 2 == 0) {
                        v -= 0.025f;
                    }
                    int color = border ? ramp[0] : tone(ramp, clamp01(v), x, yy, 0.5f);
                    if (!border && (yy == 2 || yy == 13) && x < w - 3 - Math.max(0, notch)) {
                        color = x % 4 == 3 ? ramp[1] : tone(BRASS, clamp01(v + (yy == 2 ? 0.16f : 0.0f)), x, yy, 0.3f);
                    }
                    c.set(x, y, color);
                }
            }
        }
        return c;
    }

    // De un color, los tonos de su tela: las sombras tiran a violeta y las luces a amarillo
    private static int[] cloth(int rgb) {
        float[] steps = { 0.2f, 0.42f, 0.66f, 0.88f, 1.1f, 1.34f };
        int[] ramp = new int[steps.length];
        for (int i = 0; i < steps.length; i++) {
            float k = steps[i];
            float cool = (0.9f - k) * 22.0f;
            int r = channel((rgb >> 16 & 255) * k + cool * 0.5f - Math.min(0.0f, cool) * 1.6f);
            int g = channel((rgb >> 8 & 255) * k - Math.min(0.0f, cool) * 1.4f);
            int b = channel((rgb & 255) * k + cool);
            ramp[i] = r << 16 | g << 8 | b;
        }
        return ramp;
    }

    private static int channel(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    // ---------- LO SUELTO ----------

    // La tira de un aviso: cuero cosido con papel dentro y una ramita
    public static Canvas toast(int w, int h) {
        Canvas c = new Canvas(w, h);
        cover(c, 0, 0, w, h);
        for (int y = 4; y < h - 4; y++) {
            for (int x = 4; x < w - 4; x++) {
                if (roundRect(x, y, 4, 4, w - 4, h - 4, 2)) {
                    int edge = Math.min(Math.min(x, y), Math.min(w - 1 - x, h - 1 - y)) - 4;
                    float rim = clamp01(1.0f - edge / 6.0f);
                    float v = 0.87f + (smooth(x, y, 19, 311) - 0.5f) * 0.14f - rim * rim * 0.34f;
                    c.set(x, y, edge == 0 ? PAPER[1] : tone(PAPER, clamp01(v), x, y, 0.5f));
                }
            }
        }
        Random random = new Random(8);
        vine(c, random, 2, h - 3, -0.02f, 9, 0.6f);
        return c;
    }

    // Una nota de papel (el menú del mapa)
    public static Canvas note(int w, int h) {
        Canvas c = new Canvas(w + 3, h + 4);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!roundRect(x, y, 0, 0, w, h, 2)) {
                    continue;
                }
                c.glaze(x + 2, y + 3, 0x140805, 110);
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (roundRect(x, y, 0, 0, w, h, 2)) {
                    int edge = Math.min(Math.min(x, y), Math.min(w - 1 - x, h - 1 - y));
                    float rim = clamp01(1.0f - edge / 7.0f);
                    float v = 0.88f + (smooth(x, y, 21, 301) - 0.5f) * 0.14f - rim * rim * 0.3f;
                    c.set(x, y, edge == 0 ? PAPER[0] : tone(PAPER, clamp01(v), x, y, 0.5f));
                }
            }
        }
        return c;
    }

    // El marco de madera de una recompensa (22 x 22)
    public static Canvas frame() {
        Canvas c = new Canvas(24, 25);
        for (int y = 0; y < 22; y++) {
            for (int x = 0; x < 22; x++) {
                if (roundRect(x, y, 0, 0, 22, 22, 3)) {
                    c.glaze(x + 1, y + 2, 0x1E0F06, 90);
                }
            }
        }
        relief(c, 0, 0, 22, 22, (x, y) -> roundRect(x, y, 1, 1, 21, 21, 2) && !(x >= 4 && y >= 4 && x < 18 && y < 18), WOOD, 1.8f, 0.52f, 0.5f, 0.5f, WOOD[0],
                34);
        for (int y = 3; y < 19; y++) {
            for (int x = 3; x < 19; x++) {
                boolean shade = x < 5 || y < 5;
                c.set(x, y, x == 3 || y == 3 || x == 18 || y == 18 ? WOOD[0] : tone(PAPER, shade ? 0.42f : 0.66f, x, y, 0.5f));
            }
        }
        for (int i = 0; i < 4; i++) {
            rivet(c, i % 2 == 0 ? 1 : 19, i < 2 ? 1 : 19);
        }
        return c;
    }

    // La medalla de un logro (ver BookArt.medal)
    public static Canvas medal(int size, int shape, boolean done) {
        Canvas c = new Canvas(size + 1, size + 2);
        float half = size / 2.0f;
        float rim = size < 20 ? 2.0f : 3.6f;
        for (int pass = 0; pass < 3; pass++) {
            float in = pass == 2 ? rim : 0.0f;
            Shape outer = (x, y) -> {
                double dx = x + 0.5 - half;
                double dy = y + 0.5 - half;
                double d = Math.hypot(dx, dy);
                return switch (shape) {
                    case 1 -> d <= half - 0.9 - in;
                    case 2 -> d <= (half - 0.9) * (0.86 + 0.14 * Math.cos(Math.atan2(dy, dx) * 8.0)) - in;
                    default -> roundRect(x, y, 1 + in, 1 + in, size - 1 - in, size - 1 - in, Math.max(1.0f, size / 8.0f - in * 0.4f));
                };
            };
            if (pass == 1) {
                relief(c, 0, 0, size, size, outer, done ? BRASS : WOOD, size < 20 ? 1.5f : 2.2f, 0.52f, 0.5f, 0.5f, done ? BRASS[0] : WOOD[0], 37);
                continue;
            }
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    if (!outer.in(x, y)) {
                        continue;
                    }
                    if (pass == 0) {
                        c.glaze(x + 1, y + 2, 0x1E0F06, 90);
                    } else {
                        // (el hueco, con la sombra del borde por arriba y por la izquierda)
                        boolean shade = !outer.in(x - 1, y) || !outer.in(x, y - 1);
                        c.set(x, y, tone(PAPER, (done ? 0.74f : 0.5f) - (shade ? 0.3f : 0.0f), x, y, 0.4f));
                    }
                }
            }
        }
        return c;
    }

    // El sello de lacre (26 x 26): la gota aplastada, el cuño hundido y una hoja en relieve
    public static Canvas seal() {
        Canvas c = new Canvas(28, 29);
        Shape blob = (x, y) -> {
            double dx = x - 13.0;
            double dy = y - 13.0;
            double a = Math.atan2(dy, dx);
            return Math.hypot(dx, dy) <= 11.0 + Math.sin(a * 5 + 0.7) * 0.9 + Math.sin(a * 3 + 2.0) * 0.8;
        };
        for (int y = 0; y < 27; y++) {
            for (int x = 0; x < 27; x++) {
                if (blob.in(x, y)) {
                    c.glaze(x + 1, y + 2, 0x1E0F06, 110);
                }
            }
        }
        relief(c, 0, 0, 27, 27, blob, WAX, 3.4f, 0.5f, 0.42f, 0.5f, WAX[0], 35);
        for (int y = -8; y <= 8; y++) {
            for (int x = -8; x <= 8; x++) {
                double d = Math.hypot(x, y);
                if (d <= 8.2 && d > 7.1) {
                    // (el escalón del cuño: la sombra, al revés que en lo que sobresale)
                    c.set(13 + x, 13 + y, WAX[x + y < 0 ? 1 : 4]);
                } else if (d <= 7.1) {
                    c.set(13 + x, 13 + y, tone(WAX, 0.46f, x + 8, y + 8, 0.4f));
                }
            }
        }
        leaf(c, 9.0f, 18.0f, -0.85f, 12.0f, new int[] { WAX[1], WAX[2], WAX[3], WAX[4], WAX[4], WAX[5] }, 0.5f);
        return c;
    }

    // Una pluma de ave (30 x 54), con sus barbas abiertas y la punta manchada
    public static Canvas quill() {
        Canvas c = new Canvas(30, 56);
        int[] down = { 0x4A3B34, 0x7C6A5E, 0xAD9C8A, 0xD4C7B2, 0xEFE6D3, 0xFFFBF0 };
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < 54; y++) {
                for (int x = 0; x < 30; x++) {
                    float t = (52 - y) / 50.0f;
                    float axis = 5.0f + 17.0f * (float) Math.pow(clamp01(t), 1.35);
                    float v = x - axis;
                    float k = (t - 0.26f) / 0.74f;
                    float half = k <= 0 || k >= 1 ? 0 : 6.2f * (float) Math.sin(Math.PI * Math.pow(k, 0.62));
                    // (los cortes entre las barbas)
                    boolean split = v > 1 && Math.floorMod(Math.round(y + v * 0.9f), 13) == 0 || v < -1 && Math.floorMod(Math.round(y - v * 1.1f), 17) == 4;
                    boolean in = t >= 0 && t <= 1.0f && (v >= -half * 0.8f && v <= half && !split || Math.abs(v) <= 0.6f);
                    if (!in) {
                        continue;
                    }
                    if (pass == 0) {
                        c.glaze(x + 2, y + 2, 0x2A1708, 60);
                        continue;
                    }
                    float light = v < 0 ? 0.86f + v * 0.03f : 0.62f - v * 0.04f;
                    if (Math.floorMod(Math.round(y + Math.abs(v) * 1.2f), 3) == 0) {
                        light -= 0.13f;
                    }
                    if (Math.abs(v) <= 0.6f) {
                        light = t < 0.09f ? 0.0f : 0.42f;
                    }
                    c.set(x, y, t < 0.06f ? INK : tone(down, clamp01(light), x, y, 0.3f));
                }
            }
        }
        outline(c, 0x3B2D26);
        return c;
    }

    // Una línea de adorno a tinta: dos volutas con hojas y un rombo de lacre en medio
    public static Canvas flourish(int w) {
        Canvas c = new Canvas(w, 11);
        int cx = w / 2;
        for (int x = 7; x < cx - 1; x++) {
            float t = x / (float) cx;
            int a = Math.round(210 * ease(clamp01(1.25f - t)));
            int wave = Math.round((float) Math.sin(t * 7.0f) * 1.6f * (1.0f - t));
            for (int s = -1; s <= 1; s += 2) {
                c.glaze(cx + s * x, 5 + wave, INK, a);
                if (x < cx * 0.45f) {
                    c.glaze(cx + s * x, 6 + wave, INK, a / 3);
                }
                if (x % 11 == 4 && t < 0.8f) {
                    // (las hojitas)
                    int up = x / 11 % 2 == 0 ? -1 : 1;
                    for (int i = 1; i <= 3; i++) {
                        c.glaze(cx + s * (x + i), 5 + wave + up * i, INK, a);
                        c.glaze(cx + s * (x + i + 1), 5 + wave + up * i, INK, a * 2 / 3);
                    }
                }
            }
        }
        for (int y = -4; y <= 4; y++) {
            for (int x = -4; x <= 4; x++) {
                int d = Math.abs(x) + Math.abs(y);
                if (d <= 4) {
                    c.set(cx + x, 5 + y, d == 4 ? WAX[0] : x + y < -1 ? WAX[4] : x + y > 1 ? WAX[2] : WAX[3]);
                }
            }
        }
        return c;
    }

    // Contorno de un píxel alrededor de lo pintado del todo
    private static void outline(Canvas c, int rgb) {
        int[] old = c.px.clone();
        for (int y = 0; y < c.h; y++) {
            for (int x = 0; x < c.w; x++) {
                if (old[y * c.w + x] >>> 24 < 255 && (solid(old, c, x + 1, y) || solid(old, c, x - 1, y) || solid(old, c, x, y + 1) || solid(old, c, x, y - 1))) {
                    c.set(x, y, rgb);
                }
            }
        }
    }

    private static boolean solid(int[] px, Canvas c, int x, int y) {
        return x >= 0 && y >= 0 && x < c.w && y < c.h && px[y * c.w + x] >>> 24 == 255;
    }
}
