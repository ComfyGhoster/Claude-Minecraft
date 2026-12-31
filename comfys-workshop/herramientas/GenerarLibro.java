// Genera el pixel art del LIBRO DE RECETAS de la mesa de trabajo (Comfy's Workshop): tapas de madera tallada viva, hojas de pergamino
// con su curva y su sombra en el lomo, cinta marcapáginas, hojitas, enredaderas, setas, botones, huecos... Todo se pinta con código.
//
// Ejecutar desde la carpeta del mod (Java 21 lo ejecuta directamente, sin compilar aparte):
//     java herramientas/GenerarLibro.java
// y, si se quiere ver todo junto y ampliado, con una ruta para la hoja de muestra:
//     java herramientas/GenerarLibro.java C:\ruta\muestra.png
//
// Cómo se consigue el VOLUMEN (que no se vea plano): cada forma (una hoja, una seta, una rama) se dibuja en una "capa" con su material y
// su ALTURA en cada píxel (más alta en el centro, más baja en los bordes, como una cúpula). Luego se ilumina como si la luz viniera de
// arriba a la izquierda: donde la altura baja hacia abajo-derecha, el píxel mira a la luz y se aclara; donde baja hacia arriba-izquierda,
// queda en sombra. Los bordes llevan un contorno oscuro, como el pixel art de Minecraft.

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

public class GenerarLibro {

    // --- Colores ------------------------------------------------------------------------------------------------------

    static int rgb(int r, int g, int b) {
        return 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }

    static int hex(int c) {
        return 0xFF000000 | c;
    }

    static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }

    static int r(int c) {
        return (c >> 16) & 255;
    }

    static int g(int c) {
        return (c >> 8) & 255;
    }

    static int b(int c) {
        return c & 255;
    }

    static int a(int c) {
        return (c >>> 24) & 255;
    }

    static int withAlpha(int c, int alpha) {
        return (clamp255(alpha) << 24) | (c & 0xFFFFFF);
    }

    // Mezcla dos colores (t = 0 da a, t = 1 da b)
    static int mix(int ca, int cb, double t) {
        t = Math.max(0, Math.min(1, t));
        return rgb((int) Math.round(r(ca) + (r(cb) - r(ca)) * t), (int) Math.round(g(ca) + (g(cb) - g(ca)) * t),
                (int) Math.round(b(ca) + (b(cb) - b(ca)) * t));
    }

    // Aclara (f > 1) u oscurece (f < 1) un color
    static int mul(int c, double f) {
        return withAlpha(rgb((int) Math.round(r(c) * f), (int) Math.round(g(c) * f), (int) Math.round(b(c) * f)), a(c));
    }

    // Rampas de colores de oscuro a claro: el primero es el del contorno
    static final int[] WOOD = { hex(0x1C110A), hex(0x3A2414), hex(0x4E321C), hex(0x5E3E22), hex(0x6E4A29), hex(0x805833), hex(0x94693F),
            hex(0xAC7F4E), hex(0xC49A62) };
    static final int[] BARK = { hex(0x1E140B), hex(0x35231A), hex(0x4A3324), hex(0x5E432E), hex(0x77573A), hex(0x8F6C48) };
    static final int[] LEAF = { hex(0x16300E), hex(0x24501A), hex(0x2F6A20), hex(0x3C8527), hex(0x52A032), hex(0x72BC45), hex(0x9AD462) };
    static final int[] LEAF_GOLD = { hex(0x2E2A0C), hex(0x55511A), hex(0x7A7524), hex(0x9E9630), hex(0xC0B544), hex(0xDCD068) };
    static final int[] MOSS = { hex(0x1B2E0F), hex(0x2E4A18), hex(0x44682A), hex(0x5C8A34), hex(0x7AA846) };
    static final int[] CAP_RED = { hex(0x3A0E0A), hex(0x6E1C16), hex(0x9A2A22), hex(0xBE3C30), hex(0xDA5A48), hex(0xEE8270) };
    static final int[] CAP_BROWN = { hex(0x2E1A0C), hex(0x553416), hex(0x7A4E26), hex(0x9E6A36), hex(0xBE8A4C) };
    static final int[] STEM = { hex(0x5A4A34), hex(0x9A8866), hex(0xC2B490), hex(0xDCD2B4), hex(0xF0EAD6) };
    static final int[] SPOT = { hex(0x8A7A60), hex(0xE6DCC2), hex(0xF4EEDC), hex(0xFFFDF4) };
    static final int[] RIBBON = { hex(0x0E240B), hex(0x1A3F13), hex(0x225318), hex(0x2B661F), hex(0x367A27), hex(0x4F9636) };
    static final int[] GOLD = { hex(0x3A2408), hex(0x7A5214), hex(0xA87A22), hex(0xCFA03A), hex(0xE8C45E), hex(0xF8E39A) };
    // Gris claro para las pestañas: se TIÑEN en el juego con el color de cada categoría
    static final int[] TINT = { hex(0x2A2620), hex(0x8A8680), hex(0xAEAAA4), hex(0xCCC8C2), hex(0xE6E2DC), hex(0xFFFFFF) };

    static final int PARCH = hex(0xEADBB4);
    static final int PARCH_DARK = hex(0xDCC79A);
    static final int PARCH_LIGHT = hex(0xF4E9CC);
    static final int INK = hex(0x3B2A14);

    // --- Imagen -------------------------------------------------------------------------------------------------------

    static final class Img {
        final int w;
        final int h;
        final int[] px;

        Img(int w, int h) {
            this.w = w;
            this.h = h;
            this.px = new int[w * h];
        }

        boolean in(int x, int y) {
            return x >= 0 && y >= 0 && x < w && y < h;
        }

        void set(int x, int y, int c) {
            if (in(x, y)) {
                px[y * w + x] = c;
            }
        }

        int get(int x, int y) {
            return in(x, y) ? px[y * w + x] : 0;
        }

        // Pinta encima respetando la transparencia del color nuevo
        void over(int x, int y, int c) {
            if (!in(x, y)) {
                return;
            }
            int alpha = a(c);
            if (alpha == 0) {
                return;
            }
            int old = px[y * w + x];
            if (alpha == 255 || a(old) == 0) {
                px[y * w + x] = alpha == 255 ? c : (a(old) == 0 ? c : c);
                return;
            }
            double t = alpha / 255.0;
            int mixed = mix(old, c, t);
            px[y * w + x] = withAlpha(mixed, Math.max(a(old), alpha));
        }

        void draw(Img other, int ox, int oy) {
            for (int y = 0; y < other.h; y++) {
                for (int x = 0; x < other.w; x++) {
                    over(ox + x, oy + y, other.get(x, y));
                }
            }
        }

        Img flipX() {
            Img out = new Img(w, h);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    out.set(w - 1 - x, y, get(x, y));
                }
            }
            return out;
        }

        void save(Path path) throws IOException {
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, w, h, px, 0, w);
            Files.createDirectories(path.getParent());
            ImageIO.write(image, "png", path.toFile());
        }
    }

    // --- Ruido (para la veta de la madera, las manchas del pergamino...) -------------------------------------------------

    static double hash(int x, int y, int seed) {
        long n = x * 374761393L + y * 668265263L + seed * 2147483647L;
        n = (n ^ (n >>> 13)) * 1274126177L;
        n = n ^ (n >>> 16);
        return (n & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    // Ruido suave que SE REPITE cada "periodX" x "periodY" celdas (así las texturas que se repiten en el juego no tienen costuras)
    static double noise(double x, double y, int periodX, int periodY, int seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = smooth(x - x0);
        double fy = smooth(y - y0);
        double v00 = hash(Math.floorMod(x0, periodX), Math.floorMod(y0, periodY), seed);
        double v10 = hash(Math.floorMod(x0 + 1, periodX), Math.floorMod(y0, periodY), seed);
        double v01 = hash(Math.floorMod(x0, periodX), Math.floorMod(y0 + 1, periodY), seed);
        double v11 = hash(Math.floorMod(x0 + 1, periodX), Math.floorMod(y0 + 1, periodY), seed);
        return (v00 * (1 - fx) + v10 * fx) * (1 - fy) + (v01 * (1 - fx) + v11 * fx) * fy;
    }

    // Varias capas de ruido (grande + mediano + fino). px y py: el periodo en píxeles (tiene que ser múltiplo de "cell")
    static double fbm(double x, double y, int px, int py, int cell, int seed) {
        double total = 0;
        double amp = 0.55;
        double norm = 0;
        int c = cell;
        for (int o = 0; o < 3 && c >= 1; o++) {
            total += amp * noise(x / c, y / c, Math.max(1, px / c), Math.max(1, py / c), seed + o * 31);
            norm += amp;
            amp *= 0.5;
            c /= 2;
        }
        return total / norm;
    }

    // --- Capas con material y altura (el "motor" del volumen) ---------------------------------------------------------

    static final class Layer {
        final int w;
        final int h;
        final int[][] ramp;
        final float[] height;
        final int[] seedAt;

        Layer(int w, int h) {
            this.w = w;
            this.h = h;
            this.ramp = new int[w * h][];
            this.height = new float[w * h];
            this.seedAt = new int[w * h];
        }

        void put(int x, int y, int[] material, double hgt) {
            if (x < 0 || y < 0 || x >= w || y >= h) {
                return;
            }
            ramp[y * w + x] = material;
            height[y * w + x] = (float) hgt;
        }

        int[] mat(int x, int y) {
            if (x < 0 || y < 0 || x >= w || y >= h) {
                return null;
            }
            return ramp[y * w + x];
        }

        double hgt(int x, int y) {
            if (x < 0 || y < 0 || x >= w || y >= h || ramp[y * w + x] == null) {
                return 0;
            }
            return height[y * w + x];
        }

        // Ilumina la capa (luz de arriba a la izquierda) y la pasa a una imagen
        Img shade(double strength, int seed) {
            Img out = new Img(w, h);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int[] m = mat(x, y);
                    if (m == null) {
                        continue;
                    }
                    boolean edge = mat(x - 1, y) == null || mat(x + 1, y) == null || mat(x, y - 1) == null || mat(x, y + 1) == null;
                    if (edge) {
                        out.set(x, y, m[0]);
                        continue;
                    }
                    double gx = hgt(x + 1, y) - hgt(x - 1, y);
                    double gy = hgt(x, y + 1) - hgt(x, y - 1);
                    double lit = 0.5 + hgt(x, y) * 0.18 - (gx * 0.9 + gy * 1.1) * strength;
                    lit += (hash(x, y, seed) - 0.5) * 0.10;
                    // (borde entre dos materiales distintos: una línea algo más oscura en el que queda más bajo)
                    int[] right = mat(x + 1, y);
                    int[] down = mat(x, y + 1);
                    if ((right != m && hgt(x + 1, y) > hgt(x, y) + 0.15) || (down != m && hgt(x, y + 1) > hgt(x, y) + 0.15)) {
                        lit -= 0.25;
                    }
                    int idx = 1 + (int) Math.round(Math.max(0, Math.min(1, lit)) * (m.length - 2));
                    out.set(x, y, m[idx]);
                }
            }
            return out;
        }

        // Una cúpula elíptica (setas, copas de árbol, botones de madera...)
        void dome(double cx, double cy, double rx, double ry, int[] m, double peak) {
            for (int y = (int) Math.floor(cy - ry - 1); y <= cy + ry + 1; y++) {
                for (int x = (int) Math.floor(cx - rx - 1); x <= cx + rx + 1; x++) {
                    double dx = (x + 0.5 - cx) / rx;
                    double dy = (y + 0.5 - cy) / ry;
                    double d = dx * dx + dy * dy;
                    if (d <= 1.0) {
                        put(x, y, m, peak * Math.sqrt(1 - d));
                    }
                }
            }
        }

        // Media cúpula (el sombrero de una seta: redondo arriba, recto abajo)
        void cap(double cx, double baseY, double rx, double ry, int[] m) {
            for (int y = (int) Math.floor(baseY - ry - 1); y <= baseY; y++) {
                for (int x = (int) Math.floor(cx - rx - 1); x <= cx + rx + 1; x++) {
                    double dx = (x + 0.5 - cx) / rx;
                    double dy = (y + 0.5 - baseY) / ry;
                    double d = dx * dx + dy * dy;
                    if (d <= 1.0 && y + 0.5 <= baseY + 0.01) {
                        put(x, y, m, 1.2 * Math.sqrt(1 - d) + 0.2);
                    }
                }
            }
        }

        // Una hoja: sale de (x0, y0) en la dirección "angle" (grados), larga "len" y ancha "wid". Lleva un nervio central hundido
        void leaf(double x0, double y0, double angle, double len, double wid, int[] m) {
            double ca = Math.cos(Math.toRadians(angle));
            double sa = Math.sin(Math.toRadians(angle));
            int reach = (int) Math.ceil(len + wid + 2);
            for (int y = (int) Math.floor(y0 - reach); y <= y0 + reach; y++) {
                for (int x = (int) Math.floor(x0 - reach); x <= x0 + reach; x++) {
                    double px = x + 0.5 - x0;
                    double py = y + 0.5 - y0;
                    double u = px * ca + py * sa;
                    double v = -px * sa + py * ca;
                    if (u < 0 || u > len) {
                        continue;
                    }
                    double half = wid * Math.pow(Math.sin(Math.PI * Math.min(1, u / len * 0.92 + 0.04)), 0.85);
                    if (Math.abs(v) <= half && half > 0.35) {
                        double across = Math.abs(v) / half;
                        double hgt = (1 - across * across) * 0.9 + 0.25;
                        if (Math.abs(v) < 0.55 && u > 1 && u < len - 1.5) {
                            hgt -= 0.35;
                        }
                        put(x, y, m, hgt);
                    }
                }
            }
        }

        // Un tubo (tallo, rama, enredadera) que pasa por los puntos, con su grosor en cada punto
        void tube(double[][] pts, int[] m, double peak) {
            for (int i = 0; i + 1 < pts.length; i++) {
                double[] a = pts[i];
                double[] b = pts[i + 1];
                int steps = (int) Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) * 3) + 1;
                for (int s = 0; s <= steps; s++) {
                    double t = s / (double) steps;
                    double cx = a[0] + (b[0] - a[0]) * t;
                    double cy = a[1] + (b[1] - a[1]) * t;
                    double rad = a[2] + (b[2] - a[2]) * t;
                    for (int y = (int) Math.floor(cy - rad - 1); y <= cy + rad + 1; y++) {
                        for (int x = (int) Math.floor(cx - rad - 1); x <= cx + rad + 1; x++) {
                            double d = Math.hypot(x + 0.5 - cx, y + 0.5 - cy) / Math.max(0.5, rad);
                            if (d <= 1.0) {
                                double hgt = peak * Math.sqrt(1 - d * d) + 0.1;
                                if (mat(x, y) != m || hgt > hgt(x, y)) {
                                    put(x, y, m, hgt);
                                }
                            }
                        }
                    }
                }
            }
        }

        Img toImg() {
            return shade(1.0, 7);
        }
    }

    // Un camino curvo suave (Catmull-Rom) por unos puntos de control {x, y, grosor}
    static double[][] curve(double[][] ctrl, int perSegment) {
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i + 1 < ctrl.length; i++) {
            double[] p0 = ctrl[Math.max(0, i - 1)];
            double[] p1 = ctrl[i];
            double[] p2 = ctrl[i + 1];
            double[] p3 = ctrl[Math.min(ctrl.length - 1, i + 2)];
            for (int s = 0; s < perSegment; s++) {
                double t = s / (double) perSegment;
                double t2 = t * t;
                double t3 = t2 * t;
                double[] p = new double[3];
                for (int k = 0; k < 3; k++) {
                    p[k] = 0.5 * ((2 * p1[k]) + (-p0[k] + p2[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t2
                            + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * t3);
                }
                out.add(p);
            }
        }
        out.add(ctrl[ctrl.length - 1]);
        return out.toArray(new double[0][]);
    }

    // --- Madera tallada ------------------------------------------------------------------------------------------------

    // El color de la madera en un punto: la veta va a lo largo ("along") y cambia despacio de un lado a otro ("across").
    // Todo SE REPITE cada "period" píxeles en las dos direcciones (múltiplo de 16), para que la textura repetida no tenga costuras
    static final int WOOD_PERIOD = 64;

    static int woodAt(double along, double across, int seed, int base) {
        int p = WOOD_PERIOD;
        // Ruido estirado a lo largo (vetas largas y finas) y unos anillos que se ondulan con él
        double n = fbm(along * 0.5, across * 4.0, p / 2, p * 4, 16, seed);
        double fine = fbm(along, across * 8.0, p, p * 8, 8, seed + 3);
        double grain = Math.sin(across * (Math.PI * 2 * 11 / p) + n * 9.0);
        double v = 0.5 + (n - 0.5) * 0.7 + grain * 0.22 + (fine - 0.5) * 0.35;
        v += (hash(Math.floorMod((int) along, p), Math.floorMod((int) across, p), seed + 5) - 0.5) * 0.08;
        int idx = base + (int) Math.round((v - 0.5) * 2.2);
        idx = Math.max(2, Math.min(WOOD.length - 2, idx));
        return WOOD[idx];
    }

    // La TAPA del libro (nine-slice): marco de madera tallada con bisel, una ranura tallada, clavijas en las esquinas y el fondo (el interior
    // de la tapa, más oscuro: se ve entre las dos hojas). "front": la tapa por fuera (la del libro cerrado): el fondo es un panel claro
    static Img cover(int size, int border, boolean front, int seed) {
        Img img = new Img(size, size);
        int mid = size - 2 * border;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int dOut = Math.min(Math.min(x, y), Math.min(size - 1 - x, size - 1 - y));
                boolean side = Math.min(x, size - 1 - x) < Math.min(y, size - 1 - y);
                boolean topLeft = side ? x < size / 2 : y < size / 2;
                int along = side ? y : x;
                int across = side ? x : y;
                int alongP = Math.floorMod(along - border, mid);
                if (dOut >= border) {
                    // Fondo: interior de la tapa (oscuro) o panel de la tapa de fuera (claro, con su propia veta)
                    int ax = Math.floorMod(x - border, mid);
                    int ay = Math.floorMod(y - border, mid);
                    int c = woodAt(ax, ay, seed + 3, front ? 5 : 3);
                    if (!front) {
                        c = mul(c, 0.72);
                    }
                    img.set(x, y, c);
                    continue;
                }
                int c;
                if (dOut == 0) {
                    c = WOOD[0];
                } else if (dOut == 1) {
                    c = topLeft ? WOOD[8] : WOOD[2];
                } else if (dOut == 2) {
                    c = topLeft ? WOOD[7] : WOOD[3];
                } else if (dOut == border - 1) {
                    c = WOOD[0];
                } else if (dOut == border - 2) {
                    c = topLeft ? WOOD[2] : WOOD[6];
                } else if (dOut == border - 3) {
                    c = topLeft ? WOOD[3] : WOOD[5];
                } else {
                    c = woodAt(alongP, across, seed, 5);
                    // La ranura tallada (oscura) con su borde iluminado debajo / a la derecha
                    int groove = border / 2;
                    if (dOut == groove) {
                        c = WOOD[2];
                    } else if (topLeft && dOut == groove + 1) {
                        c = WOOD[7];
                    } else if (!topLeft && dOut == groove - 1) {
                        c = WOOD[7];
                    }
                }
                // La unión en inglete de las esquinas (una línea fina más oscura en la diagonal)
                if (dOut > 0 && dOut < border - 1 && (x == y || x == size - 1 - y) && (x < border || x >= size - border)) {
                    c = mul(c, 0.8);
                }
                img.set(x, y, c);
            }
        }
        // Clavijas de madera en las cuatro esquinas (con volumen)
        for (int cy = 0; cy < 2; cy++) {
            for (int cx = 0; cx < 2; cx++) {
                double px = cx == 0 ? border / 2.0 : size - border / 2.0;
                double py = cy == 0 ? border / 2.0 : size - border / 2.0;
                Layer peg = new Layer(size, size);
                peg.dome(px, py, 2.3, 2.3, WOOD, 1.2);
                img.draw(peg.shade(1.2, seed + cx + cy * 2), 0, 0);
            }
        }
        return img;
    }

    // --- Pergamino ------------------------------------------------------------------------------------------------------

    // Una HOJA de pergamino (nine-slice con bordes distintos): el lomo a un lado (con la sombra de la curva de la hoja), los cantos de las
    // hojas de debajo al otro lado y abajo (las rayitas dan grosor al libro). gutterLeft: el lomo está a la izquierda (hoja derecha)
    static final int PAGE_W = 112;
    static final int PAGE_H = 112;
    static final int PAGE_GUTTER = 18;
    static final int PAGE_OUTER = 6;
    static final int PAGE_TOP = 4;
    static final int PAGE_BOTTOM = 6;

    static Img page(boolean gutterLeft, int seed) {
        Img img = new Img(PAGE_W, PAGE_H);
        int periodX = PAGE_W - PAGE_GUTTER - PAGE_OUTER;
        int periodY = PAGE_H - PAGE_TOP - PAGE_BOTTOM;
        int[] edge = { hex(0x7E6440), hex(0xE6D4A8), hex(0xBEA070), hex(0xEAD9AE), hex(0xCBB081), hex(0xE0CC9E) };
        for (int y = 0; y < PAGE_H; y++) {
            for (int x = 0; x < PAGE_W; x++) {
                // Coordenadas como si el lomo estuviera siempre a la izquierda
                int lx = gutterLeft ? x : PAGE_W - 1 - x;
                int px = Math.floorMod(lx - PAGE_GUTTER, periodX);
                int py = Math.floorMod(y - PAGE_TOP, periodY);
                double big = fbm(px, py, periodX, periodY, 32, seed);
                double mid = fbm(px, py, periodX, periodY, 8, seed + 9);
                int c = mix(PARCH_DARK, PARCH_LIGHT, 0.35 + (big - 0.5) * 1.1 + (mid - 0.5) * 0.5);
                c = mul(c, 1 + (hash(px, py, seed + 2) - 0.5) * 0.05);
                // Fibras: rayitas cortas algo más oscuras
                if (hash(px / 5, py, seed + 4) > 0.965) {
                    c = mul(c, 0.95);
                }
                // Manchitas de los años
                double stain = fbm(px + 37, py + 11, periodX, periodY, 16, seed + 17);
                if (stain > 0.68) {
                    c = mix(c, hex(0xD2B47E), (stain - 0.68) * 2.2);
                }
                // La curva de la hoja hacia el lomo: cada vez más oscura, y el pliegue del lomo
                if (lx < PAGE_GUTTER) {
                    double s = lx / (double) PAGE_GUTTER;
                    c = mul(c, 1 - 0.40 * Math.pow(1 - s, 2.0));
                    if (lx == 0) {
                        c = mix(c, hex(0x6A5232), 0.6);
                    }
                }
                img.set(x, y, c);
            }
        }
        // Los cantos: a un lado (fuera) y abajo, las hojas de debajo; arriba, un canto fino
        for (int y = 0; y < PAGE_H; y++) {
            for (int x = 0; x < PAGE_W; x++) {
                int lx = gutterLeft ? x : PAGE_W - 1 - x;
                int fromOuter = PAGE_W - 1 - lx;
                int fromBottom = PAGE_H - 1 - y;
                int c = img.get(x, y);
                int d = -1;
                if (fromOuter < PAGE_OUTER && fromBottom < PAGE_BOTTOM) {
                    d = Math.min(fromOuter, fromBottom);
                } else if (fromOuter < PAGE_OUTER) {
                    d = fromOuter;
                } else if (fromBottom < PAGE_BOTTOM) {
                    d = fromBottom;
                }
                if (d >= 0) {
                    int line = edge[Math.min(d, edge.length - 1)];
                    c = d == edge.length - 1 ? mix(c, line, 0.5) : line;
                    if (lx < PAGE_GUTTER && d > 0) {
                        c = mul(c, 1 - 0.30 * Math.pow(1 - lx / (double) PAGE_GUTTER, 2.0));
                    }
                }
                if (y == 0) {
                    c = mix(c, hex(0x8A7048), 0.75);
                } else if (y == 1) {
                    c = mul(c, 1.03);
                }
                // La esquina de fuera, redondeada
                if (fromOuter == 0 && (fromBottom == 0 || y == 0)) {
                    c = 0;
                }
                img.set(x, y, c);
            }
        }
        return img;
    }

    // --- Adornos vivos -------------------------------------------------------------------------------------------------

    // Una hojita suelta (para mecerse con el viento): el tallo en la esquina de abajo a la izquierda
    static Img leafSprite(int size, double angle, int[] m, int seed) {
        Layer l = new Layer(size, size);
        l.tube(new double[][] { { 1.0, size - 1.0, 0.6 }, { 2.4, size - 2.4, 0.6 } }, BARK, 0.6);
        l.leaf(2.0, size - 2.0, angle, size * 0.95, size * 0.30, m);
        return l.shade(1.1, seed);
    }

    // Unas setas creciendo sobre la madera, con musgo a sus pies
    static Img mushrooms() {
        Layer l = new Layer(30, 22);
        // Musgo de la base
        for (int i = 0; i < 9; i++) {
            l.dome(3 + i * 3.1, 20.5, 3.0, 2.0, MOSS, 0.8);
        }
        // Seta grande (roja con motas)
        l.tube(new double[][] { { 9.5, 20, 2.2 }, { 9.8, 13, 2.0 } }, STEM, 1.0);
        l.cap(9.8, 12.5, 7.2, 6.0, CAP_RED);
        // Dos más pequeñas (marrones)
        l.tube(new double[][] { { 19.5, 20.5, 1.5 }, { 19.0, 16, 1.4 } }, STEM, 0.9);
        l.cap(19.0, 15.5, 4.6, 3.8, CAP_BROWN);
        l.tube(new double[][] { { 25.0, 20.5, 1.1 }, { 25.5, 17.5, 1.0 } }, STEM, 0.8);
        l.cap(25.6, 17.2, 3.2, 2.7, CAP_BROWN);
        Img img = l.shade(1.1, 21);
        // Motas claras en el sombrero rojo
        int[][] spots = { { 6, 9 }, { 10, 7 }, { 13, 10 }, { 8, 11 }, { 12, 8 } };
        for (int[] s : spots) {
            img.set(s[0], s[1], SPOT[2]);
            if (s[0] == 10) {
                img.set(s[0] + 1, s[1], SPOT[1]);
            }
        }
        // Una hojita de hierba entre las setas
        Layer grass = new Layer(30, 22);
        grass.leaf(15.5, 20.5, -100, 7, 1.3, LEAF);
        grass.leaf(16.5, 20.5, -70, 5, 1.1, LEAF);
        img.draw(grass.shade(1.0, 3), 0, 0);
        return img;
    }

    // Una rama retorcida con hojas (para una esquina de la tapa). Entra por la derecha y se enrosca hacia la izquierda
    static Img branch() {
        int w = 60;
        int h = 34;
        Layer l = new Layer(w, h);
        double[][] path = curve(new double[][] { { 59, 9, 2.6 }, { 48, 7, 2.3 }, { 36, 9, 2.0 }, { 25, 6, 1.6 }, { 15, 7, 1.3 }, { 8, 12, 1.0 },
                { 7, 17, 0.8 }, { 11, 18, 0.6 }, { 12, 15, 0.5 } }, 6);
        l.tube(path, BARK, 1.1);
        // Una ramita que cuelga
        l.tube(curve(new double[][] { { 40, 9, 1.2 }, { 42, 15, 1.0 }, { 40, 21, 0.7 }, { 37, 24, 0.5 } }, 6), BARK, 0.9);
        Img img = l.shade(1.1, 5);
        // Las hojas encima de la rama
        Layer leaves = new Layer(w, h);
        double[][] spots = { { 52, 8, -150, 9, 2.6 }, { 45, 9, 70, 8, 2.4 }, { 33, 9, -120, 8, 2.4 }, { 29, 7, 60, 9, 2.6 }, { 20, 6, -140, 7, 2.2 },
                { 15, 8, 100, 7, 2.2 }, { 37, 23, 120, 7, 2.2 }, { 42, 17, 20, 7, 2.1 }, { 9, 13, -170, 6, 2.0 } };
        int i = 0;
        for (double[] s : spots) {
            leaves.leaf(s[0], s[1], s[2], s[3], s[4], i % 4 == 3 ? LEAF_GOLD : LEAF);
            i++;
        }
        img.draw(leaves.shade(1.1, 9), 0, 0);
        return img;
    }

    // Una enredadera que sube por el lomo (se repite hacia abajo: el principio y el final encajan)
    static Img vine() {
        int w = 14;
        int h = 40;
        Layer l = new Layer(w, h);
        List<double[]> pts = new ArrayList<>();
        for (int y = -2; y <= h + 2; y++) {
            pts.add(new double[] { 7 + 2.6 * Math.sin(y / (double) h * Math.PI * 2), y, 1.1 });
        }
        l.tube(pts.toArray(new double[0][]), LEAF, 0.8);
        Img img = l.shade(1.0, 13);
        Layer leaves = new Layer(w, h);
        leaves.leaf(7 + 2.6 * Math.sin(8 / 40.0 * Math.PI * 2), 8, 200, 7, 2.3, LEAF);
        leaves.leaf(7 + 2.6 * Math.sin(27 / 40.0 * Math.PI * 2), 27, -20, 7, 2.3, LEAF);
        leaves.leaf(7 + 2.6 * Math.sin(17 / 40.0 * Math.PI * 2), 17, 150, 5, 1.7, LEAF);
        img.draw(leaves.shade(1.0, 14), 0, 0);
        return img;
    }

    // El emblema de la tapa de fuera: un medallón tallado con un árbol vivo
    static Img emblem() {
        int s = 46;
        Layer l = new Layer(s, s);
        double c = s / 2.0;
        // Anillo de corteza y panel hundido
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                double d = Math.hypot(x + 0.5 - c, y + 0.5 - c);
                if (d <= 22.5 && d >= 18.5) {
                    double t = (d - 18.5) / 4.0;
                    l.put(x, y, BARK, 0.5 + Math.sin(t * Math.PI) * 0.9);
                } else if (d < 18.5) {
                    l.put(x, y, WOOD, 0.1 + (18.5 - d) * 0.004);
                }
            }
        }
        // Raíces, tronco y ramas
        l.tube(curve(new double[][] { { 23, 38, 2.6 }, { 23, 31, 2.3 }, { 22.5, 25, 1.8 }, { 23, 20, 1.4 } }, 5), BARK, 1.3);
        l.tube(curve(new double[][] { { 23, 36, 1.4 }, { 18, 38, 1.0 }, { 14, 39, 0.6 } }, 5), BARK, 1.0);
        l.tube(curve(new double[][] { { 23, 36, 1.4 }, { 28, 38, 1.0 }, { 32, 38.5, 0.6 } }, 5), BARK, 1.0);
        l.tube(curve(new double[][] { { 23, 27, 1.2 }, { 18, 22, 0.9 }, { 15, 19, 0.6 } }, 5), BARK, 1.0);
        l.tube(curve(new double[][] { { 23, 25, 1.2 }, { 28, 21, 0.9 }, { 31, 18, 0.6 } }, 5), BARK, 1.0);
        // La copa: un montón de bolitas de hojas
        double[][] crown = { { 23, 15, 6.5 }, { 16, 17, 4.6 }, { 30, 17, 4.6 }, { 19, 11, 4.4 }, { 27, 11, 4.4 }, { 23, 9, 4.2 }, { 13, 20, 3.0 },
                { 33, 20, 3.0 } };
        for (double[] k : crown) {
            l.dome(k[0], k[1], k[2], k[2] * 0.9, LEAF, 1.3);
        }
        Img img = l.shade(1.2, 33);
        // Unas hojitas doradas sueltas en la copa
        int[][] gold = { { 20, 13 }, { 27, 15 }, { 23, 10 }, { 17, 18 }, { 30, 13 } };
        for (int[] k : gold) {
            img.set(k[0], k[1], LEAF_GOLD[4]);
        }
        return img;
    }

    // La cinta marcapáginas (verde, con el final cortado en V y una hojita colgando)
    static Img ribbon() {
        int w = 9;
        int h = 72;
        Img img = new Img(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 1; x <= 7; x++) {
                int c;
                if (x == 1 || x == 7) {
                    c = RIBBON[0];
                } else if (x == 2) {
                    c = RIBBON[5];
                } else if (x == 6) {
                    c = RIBBON[1];
                } else {
                    c = RIBBON[3];
                }
                // Pliegues suaves de la tela
                double fold = Math.sin(y * 0.33 + x * 0.6);
                if (x > 2 && x < 6 && fold > 0.75) {
                    c = RIBBON[4];
                } else if (x > 2 && x < 6 && fold < -0.8) {
                    c = RIBBON[2];
                }
                // Arriba sale de dentro del libro: más oscura
                if (y < 6) {
                    c = mul(c, 0.55 + y * 0.075);
                }
                img.set(x, y, c);
            }
        }
        // Corte en V abajo
        for (int k = 0; k < 4; k++) {
            int y = h - 1 - k;
            for (int x = 4 - (3 - k); x <= 4 + (3 - k); x++) {
                img.set(x, y, 0);
            }
            img.set(4 - (3 - k) - 1, y, RIBBON[0]);
            img.set(4 + (3 - k) + 1, y, RIBBON[0]);
        }
        return img;
    }

    // --- Piezas de la interfaz ------------------------------------------------------------------------------------------

    // Hueco de la cuadrícula: pergamino hundido con un borde de tinta
    static Img slot() {
        int s = 18;
        Img img = new Img(s, s);
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                int c = mix(hex(0xE2D0A2), hex(0xD8C391), hash(x, y, 3) * 0.6);
                if (x == 0 || y == 0 || x == s - 1 || y == s - 1) {
                    c = hex(0x9A7E50);
                } else if (x == 1 || y == 1) {
                    c = hex(0xC2A877);
                } else if (x == s - 2 || y == s - 2) {
                    c = hex(0xF4EAD0);
                }
                img.set(x, y, c);
            }
        }
        img.set(0, 0, 0);
        img.set(s - 1, 0, 0);
        img.set(0, s - 1, 0);
        img.set(s - 1, s - 1, 0);
        return img;
    }

    // El marco de la receta elegida: verde (como el acento de los Comfy's), con una hojita en la esquina
    static Img slotSelected() {
        int s = 22;
        Img img = new Img(s, s);
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                int d = Math.min(Math.min(x, y), Math.min(s - 1 - x, s - 1 - y));
                boolean tl = x + y < s - 1;
                int c = 0;
                if (d == 0) {
                    c = LEAF[0];
                } else if (d == 1) {
                    c = tl ? LEAF[6] : LEAF[2];
                } else if (d == 2) {
                    c = LEAF[3];
                }
                if (c != 0) {
                    img.set(x, y, c);
                }
            }
        }
        img.set(0, 0, 0);
        img.set(s - 1, 0, 0);
        img.set(0, s - 1, 0);
        img.set(s - 1, s - 1, 0);
        Layer l = new Layer(s, s);
        l.leaf(15.5, 5.5, -45, 7, 2.2, LEAF);
        img.draw(l.shade(1.1, 2), 0, 0);
        return img;
    }

    // Botón de madera en relieve (nine-slice): normal, señalado (más claro) y apagado (gris)
    static Img button(int variant) {
        int w = 24;
        int h = 18;
        Img img = new Img(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int d = Math.min(Math.min(x, y), Math.min(w - 1 - x, h - 1 - y));
                boolean tl = (x < w / 2 ? x : 99) <= (y < h / 2 ? y : 99) ? x < 4 : y < 4;
                boolean top = y < 3 || x < 3;
                int c;
                if (d == 0) {
                    c = WOOD[0];
                } else if (d == 1) {
                    c = (y == 1 || x == 1) && !(y == h - 2 || x == w - 2) ? WOOD[8] : WOOD[2];
                } else if (y == h - 3 && d == 2) {
                    c = WOOD[3];
                } else {
                    c = woodAt(x * 3, y, 11, 5);
                }
                if (variant == 1 && d > 0) {
                    c = mul(c, 1.16);
                } else if (variant == 2 && d > 0) {
                    int gray = (r(c) + g(c) + b(c)) / 3;
                    c = mix(c, rgb(gray, gray, gray), 0.65);
                    c = mul(c, 0.85);
                }
                img.set(x, y, c);
            }
        }
        img.set(0, 0, 0);
        img.set(w - 1, 0, 0);
        img.set(0, h - 1, 0);
        img.set(w - 1, h - 1, 0);
        return img;
    }

    // Caja del buscador: tallada hacia dentro, con el papel más claro
    static Img searchBox() {
        int w = 24;
        int h = 14;
        Img img = new Img(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int d = Math.min(Math.min(x, y), Math.min(w - 1 - x, h - 1 - y));
                int c;
                if (d == 0) {
                    c = WOOD[1];
                } else if (d == 1) {
                    c = (y == 1 || x == 1) && !(y == h - 2 || x == w - 2) ? hex(0xB09466) : hex(0xFFF8E4);
                } else {
                    c = mix(hex(0xF6ECD2), hex(0xEFE2C2), hash(x, y, 8) * 0.5);
                    if (y == 2) {
                        c = hex(0xE4D4AE);
                    }
                }
                img.set(x, y, c);
            }
        }
        img.set(0, 0, 0);
        img.set(w - 1, 0, 0);
        img.set(0, h - 1, 0);
        img.set(w - 1, h - 1, 0);
        return img;
    }

    // Franja de la receta elegida / señalada en la lista (nine-slice), con los extremos redondeados
    static Img rowBand(int fill, int light, int dark, int border, int alpha) {
        int w = 32;
        int h = 20;
        Img img = new Img(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int d = Math.min(Math.min(x, y), Math.min(w - 1 - x, h - 1 - y));
                int c;
                if (d == 0) {
                    c = border;
                } else if (y == 1) {
                    c = light;
                } else if (y == h - 2) {
                    c = dark;
                } else {
                    c = mix(fill, dark, (y - 1) / (double) (h - 2) * 0.35);
                }
                img.set(x, y, withAlpha(c, alpha));
            }
        }
        // Esquinas redondeadas
        int[][] corners = { { 0, 0 }, { 1, 0 }, { 0, 1 }, { w - 1, 0 }, { w - 2, 0 }, { w - 1, 1 }, { 0, h - 1 }, { 1, h - 1 }, { 0, h - 2 },
                { w - 1, h - 1 }, { w - 2, h - 1 }, { w - 1, h - 2 } };
        for (int[] k : corners) {
            img.set(k[0], k[1], 0);
        }
        img.set(1, 1, withAlpha(border, alpha));
        img.set(w - 2, 1, withAlpha(border, alpha));
        img.set(1, h - 2, withAlpha(border, alpha));
        img.set(w - 2, h - 2, withAlpha(border, alpha));
        return img;
    }

    // Pestaña marcapáginas de tela (en grises: el juego la tiñe con el color de cada categoría). "up": asoma por arriba; si no, por un lado
    static Img tab(boolean up) {
        int w = up ? 22 : 28;
        int h = up ? 28 : 18;
        Img img = new Img(w, h);
        int len = up ? h : w;
        int thick = up ? w : h;
        for (int j = 0; j < len; j++) {
            for (int i = 0; i < thick; i++) {
                // j = distancia desde la punta (la parte que asoma)
                int x = up ? i : w - 1 - j;
                int y = up ? j : i;
                int fromTip = j;
                int fromSide = Math.min(i, thick - 1 - i);
                // Punta redondeada
                if (fromTip < 3 && fromSide < 3 - fromTip) {
                    continue;
                }
                int c;
                boolean outline = fromSide == 0 || fromTip == 0 || (fromTip < 3 && fromSide == 3 - fromTip);
                if (outline) {
                    c = TINT[0];
                } else if (fromSide == 1 && i < thick / 2) {
                    c = TINT[5];
                } else if (fromSide == 1) {
                    c = TINT[1];
                } else if (fromTip == 1) {
                    c = TINT[5];
                } else {
                    c = TINT[4];
                }
                // Puntadas de costura a lo largo
                if (fromSide == 2 && fromTip > 3 && fromTip % 3 != 0) {
                    c = TINT[2];
                }
                img.set(x, y, c);
            }
        }
        return img;
    }

    // Flecha de pasar página: tallada en madera (verde al señalarla), con su palo, su punta en relieve y una hojita en la cola.
    // Apunta a la derecha (la de "atrás" se dibuja dada la vuelta)
    static Img arrow(boolean hover) {
        int w = 16;
        int h = 13;
        int[] m = hover ? LEAF : WOOD;
        Layer l = new Layer(w, h);
        double cy = 6.5;
        // El palo
        l.tube(new double[][] { { 1.5, cy, 1.5 }, { 9.0, cy, 1.5 } }, m, 0.9);
        // La punta: un triángulo con volumen (más alto en su eje)
        for (int y = 0; y < h; y++) {
            for (int x = 7; x < w; x++) {
                double half = (w - 0.5 - x) / (w - 7.5) * 5.6;
                double dy = Math.abs(y + 0.5 - cy);
                if (dy <= half && half > 0.4) {
                    l.put(x, y, m, 0.5 + 0.9 * (1 - dy / Math.max(0.6, half)));
                }
            }
        }
        Img img = l.shade(1.3, hover ? 4 : 6);
        // Una hojita en la cola
        Layer tail = new Layer(w, h);
        tail.leaf(3.0, cy, 215, 4.5, 1.6, hover ? LEAF_GOLD : LEAF);
        img.draw(tail.shade(1.0, 5), 0, 0);
        return img;
    }

    // Barra de desplazamiento: el carril (hundido) y el tirador (una clavija de madera)
    static Img scrollTrack() {
        int w = 6;
        int h = 24;
        Img img = new Img(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = x == 0 || x == w - 1 ? hex(0x9A7E50) : x == 1 ? hex(0xC2A877) : hex(0xD8C391);
                if (y == 0 || y == h - 1) {
                    c = x == 0 || x == w - 1 ? 0 : hex(0x9A7E50);
                }
                img.set(x, y, c);
            }
        }
        return img;
    }

    static Img scrollThumb(boolean hover) {
        int w = 6;
        int h = 16;
        Layer l = new Layer(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double dx = (x + 0.5 - w / 2.0) / (w / 2.0);
                double dy = Math.max(0, Math.abs(y + 0.5 - h / 2.0) - (h / 2.0 - 3)) / 3.0;
                double d = dx * dx + dy * dy;
                if (d <= 1.0) {
                    l.put(x, y, WOOD, Math.sqrt(1 - d) * 1.3);
                }
            }
        }
        Img img = l.shade(1.2, 19);
        if (hover) {
            for (int i = 0; i < img.px.length; i++) {
                if (a(img.px[i]) > 0) {
                    img.px[i] = mul(img.px[i], 1.18);
                }
            }
        }
        return img;
    }

    // Placa de madera para el nombre de la receta (nine-slice), con los extremos redondeados
    static Img plaque() {
        int w = 40;
        int h = 16;
        Img img = new Img(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int dx = Math.min(x, w - 1 - x);
                int dy = Math.min(y, h - 1 - y);
                // Extremos redondeados (radio 4)
                if (dx < 4 && dy < 4) {
                    double dist = Math.hypot(4 - dx - 0.5, 4 - dy - 0.5);
                    if (dist > 4.2) {
                        continue;
                    }
                    if (dist > 3.3) {
                        img.set(x, y, WOOD[0]);
                        continue;
                    }
                }
                int d = Math.min(dx, dy);
                int c;
                if (d == 0) {
                    c = WOOD[0];
                } else if (d == 1) {
                    c = y < h / 2 || x < 2 ? WOOD[7] : WOOD[2];
                } else {
                    c = woodAt(Math.floorMod(x - 8, w - 16) * 2, y, 23, 4);
                }
                img.set(x, y, c);
            }
        }
        return img;
    }

    // Tarjeta para los ingredientes que flotan sobre la mesa: marco de madera pequeño con pergamino dentro (nine-slice)
    static Img card() {
        int s = 24;
        Img img = new Img(s, s);
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                int d = Math.min(Math.min(x, y), Math.min(s - 1 - x, s - 1 - y));
                boolean tl = x < s / 2 && y < s / 2 ? true : x + y < s - 1;
                int c;
                if (d == 0) {
                    c = WOOD[0];
                } else if (d == 1) {
                    c = tl ? WOOD[8] : WOOD[2];
                } else if (d == 2) {
                    c = woodAt(x + y, Math.min(x, y), 4, 5);
                } else if (d == 3) {
                    c = WOOD[1];
                } else {
                    c = mix(PARCH_DARK, PARCH_LIGHT, 0.45 + (hash(x, y, 6) - 0.5) * 0.3);
                    if (d == 4 && (x == 4 || y == 4)) {
                        c = mul(c, 0.88);
                    }
                }
                img.set(x, y, c);
            }
        }
        img.set(0, 0, 0);
        img.set(s - 1, 0, 0);
        img.set(0, s - 1, 0);
        img.set(s - 1, s - 1, 0);
        return img;
    }

    // El lomo entre las dos hojas: un surco oscuro con las puntadas de la costura (se repite hacia abajo)
    static Img spine() {
        int w = 12;
        int h = 24;
        Img img = new Img(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double t = Math.abs(x + 0.5 - w / 2.0) / (w / 2.0);
                int c = mix(hex(0x1A100A), WOOD[3], t * t);
                img.set(x, y, c);
            }
        }
        for (int y = 0; y < h; y++) {
            if (y % 8 < 4) {
                img.set(w / 2 - 1, y, hex(0xC9B07A));
                img.set(w / 2, y, hex(0x9C8456));
            }
        }
        return img;
    }

    // --- Salida -----------------------------------------------------------------------------------------------------------

    public static void main(String[] args) throws IOException {
        Path out = Path.of("src/main/resources/assets/comfysworkshop/textures/gui/workshop");
        Map<String, Img> all = new LinkedHashMap<>();
        all.put("cover", cover(84, 10, false, 1));
        all.put("cover_front", cover(84, 10, true, 2));
        all.put("page_left", page(false, 40));
        all.put("page_right", page(true, 41));
        all.put("spine", spine());
        all.put("ribbon", ribbon());
        all.put("emblem", emblem());
        all.put("branch", branch());
        all.put("mushrooms", mushrooms());
        all.put("vine", vine());
        all.put("leaf_a", leafSprite(11, -45, LEAF, 1));
        all.put("leaf_b", leafSprite(9, -35, LEAF_GOLD, 2));
        all.put("leaf_c", leafSprite(10, -55, LEAF, 3));
        all.put("slot", slot());
        all.put("slot_selected", slotSelected());
        all.put("button", button(0));
        all.put("button_hover", button(1));
        all.put("button_off", button(2));
        all.put("search", searchBox());
        all.put("row_selected", rowBand(hex(0xE9C57E), hex(0xF6DFA6), hex(0xC9963E), hex(0x8A5A1C), 255));
        all.put("row_hover", rowBand(hex(0xE2CC98), hex(0xF0E2BC), hex(0xCDB27A), hex(0xA8895A), 150));
        all.put("row_missing", rowBand(hex(0xE8B9A4), hex(0xF2D2C2), hex(0xD49A84), hex(0xB07060), 110));
        all.put("tab_top", tab(true));
        all.put("tab_side", tab(false));
        all.put("arrow", arrow(false));
        all.put("arrow_hover", arrow(true));
        all.put("scroll_track", scrollTrack());
        all.put("scroll_thumb", scrollThumb(false));
        all.put("scroll_thumb_hover", scrollThumb(true));
        all.put("plaque", plaque());
        all.put("card", card());
        for (Map.Entry<String, Img> e : all.entrySet()) {
            e.getValue().save(out.resolve(e.getKey() + ".png"));
        }
        System.out.println("Texturas guardadas en " + out.toAbsolutePath() + " (" + all.size() + ")");
        if (args.length > 0) {
            sheet(all, new File(args[0]).toPath());
        }
    }

    // Hoja de muestra: todas las texturas juntas, ampliadas x4, sobre un fondo oscuro (solo para mirarlas)
    static void sheet(Map<String, Img> all, Path path) throws IOException {
        int zoom = 4;
        int width = 1400;
        int x = 8;
        int y = 8;
        int rowH = 0;
        List<int[]> places = new ArrayList<>();
        for (Img img : all.values()) {
            if (x + img.w * zoom + 8 > width) {
                x = 8;
                y += rowH + 8;
                rowH = 0;
            }
            places.add(new int[] { x, y });
            x += img.w * zoom + 8;
            rowH = Math.max(rowH, img.h * zoom);
        }
        Img sheet = new Img(width, y + rowH + 8);
        for (int i = 0; i < sheet.px.length; i++) {
            sheet.px[i] = hex(0x3A4A3A);
        }
        int i = 0;
        for (Img img : all.values()) {
            int[] p = places.get(i++);
            for (int yy = 0; yy < img.h * zoom; yy++) {
                for (int xx = 0; xx < img.w * zoom; xx++) {
                    sheet.over(p[0] + xx, p[1] + yy, img.get(xx / zoom, yy / zoom));
                }
            }
        }
        sheet.save(path);
        System.out.println("Muestra: " + path.toAbsolutePath());
    }
}
