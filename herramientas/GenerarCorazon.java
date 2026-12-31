import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

// EL CORAZÓN DE CRISTAL (Comfy's HUD): genera, píxel a píxel, las texturas del corazón de la vida.
//  - HUD (40 x 38): heart_back (el cristal vacío por dentro: también es la máscara del líquido), heart_frame (el borde de cristal
//    facetado como una gema, el contorno oscuro y los brillos, que van ENCIMA del líquido) y heart_cracks (las grietas)
//  - Inventario (16 x 16): heart_empty, heart_full (con el líquido rojo ya pintado) y heart_cracks
// Uso: java herramientas/GenerarCorazon.java <carpeta textures/gui>
public final class GenerarCorazon {
    private static final int OUTLINE = 0x1A0A12;
    // El borde de cristal: de la cara en sombra (oscura, algo violeta) a la cara iluminada (casi blanca, rosada)
    private static final int[] FACET = { 0x3B2440, 0x5E3F66, 0x8C6B95, 0xB89CC2, 0xDCCBE4, 0xF6EEFA };
    // El líquido de la vida (para el corazón del inventario, que va ya pintado)
    private static final int[] BLOOD = { 0x4A0710, 0x7A0E1A, 0xA81A24, 0xD23434, 0xF06A58, 0xFFB09A };

    private record Shape(double cx, double cy, double sx, double sy) {
        // El corazón clásico: (u² + v² − 1)³ − u²·v³ ≤ 0 (con v hacia arriba)
        double f(double px, double py) {
            double u = (px - cx) / sx;
            double v = (cy - py) / sy;
            double a = u * u + v * v - 1.0;
            return a * a * a - u * u * v * v * v;
        }

        boolean in(int x, int y) {
            return f(x + 0.5, y + 0.5) <= 0.0;
        }
    }

    private static Shape outer(int w, int h, double top) {
        double sx = (w - 2) / 2.0 / 1.14;
        double sy = (h - 1 - top) / 2.24;
        return new Shape(w / 2.0, top + 1.24 * sy, sx, sy);
    }

    private static Shape inner(Shape o, double top, double t) {
        double sx = o.sx - t;
        double sy = o.sy - t * 0.95;
        return new Shape(o.cx, top + t + 1.24 * sy, sx, sy);
    }

    public static void main(String[] args) throws Exception {
        File gui = new File(args[0]);
        File hud = new File(gui, "hud");
        hud.mkdirs();
        heart(hud, 40, 38, 1.0, 3.2, true, "heart_back", "heart_frame", "heart_cracks");
        // El del inventario: filas del corazón de la 1 a la 14 (PackScreen llena entre HEART_TOP y HEART_BOTTOM)
        small(gui);
        System.out.println("ok");
    }

    // ---------------------------------------------------------------- HUD
    private static void heart(File dir, int w, int h, double top, double t, boolean big, String backName, String frameName,
            String cracksName) throws Exception {
        Shape o = outer(w, h, top);
        Shape in = inner(o, top, t);
        int[] back = new int[w * h];
        int[] frame = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (in.in(x, y)) {
                    back[y * w + x] = glassInside(x, y, in);
                } else if (o.in(x, y)) {
                    frame[y * w + x] = 0xFF000000 | facet(x, y, o, in, t);
                }
            }
        }
        // Contorno oscuro de 1 px por fuera, y una línea fina oscura entre el borde y el hueco (el cristal tiene grosor)
        outline(frame, w, h, (x, y) -> !o.in(x, y), OUTLINE);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (in.in(x, y) && (!in.in(x + 1, y) || !in.in(x - 1, y) || !in.in(x, y - 1) || !in.in(x, y + 1))) {
                    // Arriba a la izquierda la arista interior coge luz; abajo a la derecha, sombra
                    double nx = x + 0.5 - in.cx;
                    double ny = y + 0.5 - (in.cy - in.sy * 0.2);
                    boolean lit = nx * 0.6 + ny * 0.8 > 0;
                    frame[y * w + x] = lit ? 0xFFF8F0FF : 0xFF2A1630;
                }
            }
        }
        highlights(frame, w, h, in);
        write(dir, backName, back, w, h);
        write(dir, frameName, frame, w, h);
        write(dir, cracksName, cracks(w, h, in, big), w, h);
    }

    // El cristal vacío por dentro: rojo muy oscuro casi negro, más oscuro hacia los bordes, con un velo algo más claro arriba
    private static int glassInside(int x, int y, Shape s) {
        double u = (x + 0.5 - s.cx) / s.sx;
        double v = (y + 0.5 - (s.cy - s.sy * 0.15)) / s.sy;
        double d = Math.min(1.0, Math.sqrt(u * u + v * v));
        int c = mix(0x2A0E18, 0x0A0306, Math.pow(d, 2.2));
        if (u + v < -0.75) {
            c = mix(c, 0x4A2436, 0.35);
        }
        return 0xE8000000 | c;
    }

    // El borde facetado: el contorno del corazón se parte en caras planas (cada ~22°) como una gema tallada; cada cara tiene un tono
    // según hacia dónde mira (luz arriba a la izquierda), y dentro del grosor la mitad exterior es algo más oscura (bisel)
    private static int facet(int x, int y, Shape o, Shape in, double t) {
        double px = x + 0.5 - o.cx;
        double py = y + 0.5 - (o.cy - o.sy * 0.25);
        double a = Math.atan2(py, px);
        double step = Math.PI / 8.0;
        double fa = (Math.floor(a / step) + 0.5) * step;
        double light = -(Math.cos(fa) * -0.62 + Math.sin(fa) * -0.78);
        // ¿En la mitad interior del grosor? (más cerca del hueco)
        boolean innerHalf = false;
        for (int dy = -1; dy <= 1 && !innerHalf; dy++) {
            for (int dx = -1; dx <= 1 && !innerHalf; dx++) {
                innerHalf = in.in(x + dx, y + dy);
            }
        }
        boolean outerEdge = !o.in(x + 1, y) || !o.in(x - 1, y) || !o.in(x, y + 1) || !o.in(x, y - 1);
        double level = 2.4 - light * 2.2;
        if (innerHalf) {
            level += 0.9;
        }
        if (outerEdge) {
            level -= 0.8;
        }
        // Las aristas entre caras: una línea más clara de vez en cuando
        double frac = (a / step) - Math.floor(a / step);
        if (frac < 0.12 && light < 0.2) {
            level += 0.8;
        }
        return FACET[clamp((int) Math.round(level), 0, FACET.length - 1)];
    }

    // Los brillos encima del líquido: un arco grande en el lóbulo izquierdo, un destello en estrella, un reflejo suave en el derecho y
    // un brillo de luz rebotada abajo
    private static void highlights(int[] px, int w, int h, Shape in) {
        double lx = in.cx - in.sx * 0.52;
        double ly = in.cy - in.sy * 0.68;
        double rl = in.sx * 0.42;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!in.in(x, y)) {
                    continue;
                }
                double dx = x + 0.5 - lx;
                double dy = y + 0.5 - ly;
                double d = Math.sqrt(dx * dx + dy * dy);
                double a = Math.toDegrees(Math.atan2(dy, dx));
                if (d >= rl - 1.3 && d <= rl && a >= -175 && a <= -95) {
                    px[y * w + x] = 0xC8FFFFFF;
                } else if (d >= rl - 2.3 && d < rl - 1.3 && a >= -160 && a <= -110) {
                    px[y * w + x] = 0x60FFFFFF;
                }
                // Reflejo del lóbulo derecho: una franja diagonal tenue
                double rx = x + 0.5 - (in.cx + in.sx * 0.55);
                double ry = y + 0.5 - (in.cy - in.sy * 0.62);
                if (Math.abs(rx + ry * 0.6) < 0.8 && ry > -in.sy * 0.25 && ry < in.sy * 0.12) {
                    px[y * w + x] = 0x48FFFFFF;
                }
                // Luz rebotada en la parte baja (dentro, cerca del borde)
                double bx = (x + 0.5 - in.cx) / in.sx;
                double by = (y + 0.5 - in.cy) / in.sy;
                if (by > 0.25 && by < 0.55 && Math.abs(bx) < 0.35 && !in.in(x, y + 2) && in.in(x, y + 1)) {
                    px[y * w + x] = 0x50FFD8E0;
                }
            }
        }
        // El destello en estrella (4 puntas) arriba a la izquierda
        int sx = (int) Math.round(lx - rl * 0.15);
        int sy = (int) Math.round(ly + rl * 0.15);
        set(px, w, h, sx, sy, 0xFFFFFFFF);
        set(px, w, h, sx + 1, sy, 0xB0FFFFFF);
        set(px, w, h, sx - 1, sy, 0xB0FFFFFF);
        set(px, w, h, sx, sy + 1, 0xB0FFFFFF);
        set(px, w, h, sx, sy - 1, 0xB0FFFFFF);
    }

    // Las grietas: dos ramas que salen de un punto de impacto arriba a la derecha y bajan zigzagueando, con ramitas. Núcleo claro y
    // borde oscuro (se leen sobre el líquido y sobre el cristal)
    private static int[] cracks(int w, int h, Shape in, boolean big) {
        int[] px = new int[w * h];
        double sx = in.cx + in.sx * (big ? 0.55 : 0.35);
        double sy = in.cy - in.sy * (big ? 0.78 : 0.55);
        double[][] dirs = big ? new double[][] { { -0.95, 0.35 }, { -0.15, 1.0 }, { 0.55, 0.9 } }
                : new double[][] { { -0.7, 0.8 }, { 0.3, 1.0 } };
        int seed = 7;
        for (double[] d : dirs) {
            double x = sx;
            double y = sy;
            double len = big ? 11 + 5 * hash(seed, 3) : 4;
            for (int i = 0; i < len; i++) {
                double jx = (hash(seed, i) - 0.5) * 0.9;
                x += d[0] + jx;
                y += d[1] + (hash(seed + 1, i) - 0.5) * 0.6;
                int ix = (int) Math.floor(x);
                int iy = (int) Math.floor(y);
                if (!in.in(ix, iy)) {
                    break;
                }
                px[iy * w + ix] = 0xF0FFF4FA;
                // Ramita de vez en cuando
                if (big && i > 2 && hash(seed + 2, i) < 0.22) {
                    int bx = ix + (d[0] > 0 ? 1 : -1);
                    int by = iy + 1;
                    for (int k = 0; k < 3 && in.in(bx, by); k++) {
                        px[by * w + bx] = 0xD0FFF4FA;
                        bx += d[0] > 0 ? 1 : -1;
                        by += k % 2;
                    }
                }
            }
            seed += 5;
        }
        // Punto de impacto, más claro
        set(px, w, h, (int) sx, (int) sy, 0xFFFFFFFF);
        // Borde oscuro a la derecha/abajo de cada línea clara
        int[] copy = px.clone();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((copy[y * w + x] >>> 24) != 0 || !in.in(x, y)) {
                    continue;
                }
                boolean near = (x > 0 && (copy[y * w + x - 1] >>> 24) > 0xC0) || (y > 0 && (copy[(y - 1) * w + x] >>> 24) > 0xC0);
                if (near) {
                    px[y * w + x] = 0xA0140810;
                }
            }
        }
        return px;
    }

    // ---------------------------------------------------------------- inventario (16 x 16)
    private static void small(File gui) throws Exception {
        int w = 16;
        int h = 16;
        double top = 1.0;
        Shape o = new Shape(8.0, top + 1.24 * ((h - 2 - top) / 2.24), (w - 1) / 2.0 / 1.14, (h - 2 - top) / 2.24);
        Shape in = inner(o, top, 1.4);
        int[] empty = new int[w * h];
        int[] full = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (in.in(x, y)) {
                    empty[y * w + x] = glassInside(x, y, in);
                    // El líquido: más claro arriba a la izquierda, oscuro abajo, con un par de burbujas
                    double u = (x + 0.5 - in.cx) / in.sx;
                    double v = (y + 0.5 - in.cy) / in.sy;
                    double l = 2.6 - v * 1.6 - u * 0.7;
                    int c = BLOOD[clamp((int) Math.round(l), 0, BLOOD.length - 1)];
                    full[y * w + x] = 0xFF000000 | c;
                } else if (o.in(x, y)) {
                    int c = 0xFF000000 | facet(x, y, o, in, 1.4);
                    empty[y * w + x] = c;
                    full[y * w + x] = c;
                }
            }
        }
        outline(empty, w, h, (x, y) -> !o.in(x, y), OUTLINE);
        outline(full, w, h, (x, y) -> !o.in(x, y), OUTLINE);
        // Burbujas y brillos
        set(full, w, h, 9, 10, 0xFFFF9A86);
        set(full, w, h, 6, 8, 0xFFFF9A86);
        int[][] shine = { { 3, 4 }, { 4, 3 }, { 5, 3 } };
        for (int[] p : shine) {
            set(empty, w, h, p[0], p[1], 0xD0FFFFFF);
            set(full, w, h, p[0], p[1], 0xFFFFFFFF);
        }
        set(full, w, h, 4, 5, 0xFFFFD8D0);
        set(full, w, h, 11, 4, 0xC0FFE0E0);
        write(gui, "heart_empty", empty, w, h);
        write(gui, "heart_full", full, w, h);
        write(gui, "heart_cracks", cracks(w, h, in, false), w, h);
    }

    // ---------------------------------------------------------------- ayudas
    private interface Allowed {
        boolean test(int x, int y);
    }

    private static void outline(int[] px, int w, int h, Allowed allowed, int color) {
        int[] copy = px.clone();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((copy[y * w + x] >>> 24) != 0 || !allowed.test(x, y)) {
                    continue;
                }
                boolean near = false;
                for (int dy = -1; dy <= 1 && !near; dy++) {
                    for (int dx = -1; dx <= 1 && !near; dx++) {
                        if (dx != 0 && dy != 0) {
                            continue;
                        }
                        int nx = x + dx;
                        int ny = y + dy;
                        near = nx >= 0 && ny >= 0 && nx < w && ny < h && (copy[ny * w + nx] >>> 24) == 0xFF;
                    }
                }
                if (near) {
                    px[y * w + x] = 0xFF000000 | color;
                }
            }
        }
    }

    private static void set(int[] px, int w, int h, int x, int y, int argb) {
        if (x >= 0 && y >= 0 && x < w && y < h) {
            px[y * w + x] = argb;
        }
    }

    private static void write(File dir, String name, int[] px, int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, w, h, px, 0, w);
        ImageIO.write(img, "png", new File(dir, name + ".png"));
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static double hash(int x, int y) {
        long h = x * 73856093L ^ y * 19349663L ^ 83492791L;
        h ^= h >>> 13;
        h *= 0x5bd1e995L;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65535.0;
    }
}
