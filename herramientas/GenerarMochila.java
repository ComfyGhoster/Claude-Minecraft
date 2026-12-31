import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

// Dibuja el panel de la mochila de 3 x 3 (Comfy's HUD): un saco de cuero como el de la cadera, redondo y panzudo, con el cuello fruncido, un
// cordón con su nudo, una hoja y una costura que sigue su forma. Suelto: nada lo une al inventario (pedido del usuario)
// Uso (desde la carpeta del proyecto): java herramientas/GenerarMochila.java
// Medidas (las usan PackScreen y PackCreativeScreen): textura de 100 x 118; los 9 huecos (18 cada 20) empiezan en x = 21, y = 42
public class GenerarMochila {
    private static final int W = 100;
    private static final int H = 118;
    private static final int[] LEATHER = { 0x3A2010, 0x553018, 0x6E4122, 0x87552E, 0xA06B3C, 0xBC8650 };
    private static final int OUTLINE = 0x1E0F07;
    private static final int[] px = new int[W * H];

    public static void main(String[] args) throws Exception {
        body();
        neck();
        outline();
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, W, H, px, 0, W);
        ImageIO.write(img, "png", new File("comfys-hud/src/main/resources/assets/comfyshud/textures/gui/hud/pouch_panel.png"));
    }

    // Cuánto se aleja un punto del centro del saco (0 = centro, 1 = el borde): una elipse algo más llena que un círculo, y más abajo que arriba
    private static double shape(double x, double y, double shrink) {
        double dx = Math.abs(x - 49.5) / (46.0 - shrink);
        double dy = Math.abs(y - 70.5) / (45.0 - shrink);
        double n = y > 70 ? 2.7 : 2.35;
        return Math.pow(Math.pow(dx, n) + Math.pow(dy, n), 1.0 / n);
    }

    private static void body() {
        for (int y = 20; y < 117; y++) {
            for (int x = 2; x < 98; x++) {
                double d = shape(x, y, 0);
                if (d > 1.0) {
                    continue;
                }
                // Luz de arriba a la izquierda sobre una forma redonda
                double nx = (x - 49.5) / 46.0 * d;
                double ny = (y - 70.5) / 45.0 * d;
                double light = 3.1 - nx * 1.5 - ny * 1.7 + (noise(x / 9.0, y / 7.0) - 0.5) * 1.3 + (hash(x, y) - 0.5) * 0.5;
                if (d > 0.95) {
                    light -= 0.9;
                }
                // Pliegues que bajan desde el cuello
                if (y < 46) {
                    light += Math.sin((x - 49.5) / (8.0 + (y - 20) * 0.7) * 3.4) * 1.1 * (46 - y) / 26.0;
                }
                // El interior, donde van los huecos: hundido y más oscuro
                if (shape(x, y, 6) < 1.0) {
                    light -= 1.3;
                }
                set(x, y, LEATHER[clamp((int) Math.round(light))]);
            }
        }
        // La costura, a puntadas, siguiendo la forma
        int points = 210;
        for (int k = 0; k < points; k++) {
            if (k % 7 > 3) {
                continue;
            }
            double angle = k * 2 * Math.PI / points;
            double r = 1.0;
            while (shape(49.5 + Math.cos(angle) * r, 70.5 + Math.sin(angle) * r, 5) < 1.0) {
                r += 0.25;
            }
            set((int) Math.round(49.5 + Math.cos(angle) * r), (int) Math.round(70.5 + Math.sin(angle) * r), Math.sin(angle) + Math.cos(angle) < 0 ? 0xD9B47A : 0xB08A55);
        }
    }

    // El cuello fruncido, el volante de arriba, el cordón con su nudo y una hoja
    private static void neck() {
        for (int y = 5; y < 36; y++) {
            double t = y < 13 ? (13 - y) / 8.0 : (y - 13) / 14.0;
            int half = (int) Math.round(15 + 8 * t * t);
            for (int x = 50 - half; x < 50 + half; x++) {
                // El borde de arriba ondulado
                if ((y < 7 && (hash(x / 3, 7) * 3 > y - 4 || Math.abs(x - 50) > half - 3)) || (y > 29 && shape(x, y, 0) > 1.0)) {
                    continue;
                }
                double fold = Math.sin((x - 50) / (double) half * 11.0);
                set(x, y, LEATHER[clamp((int) Math.round(2.6 + fold * 1.5 + (13 - Math.abs(y - 11)) / 14.0 - (y == 15 ? 1.5 : 0)))]);
            }
        }
        for (int x = 34; x < 66; x++) {
            set(x, 12, x % 3 == 0 ? 0xA88A4C : 0xE0C382);
            set(x, 13, x % 3 == 1 ? 0x7A5F2E : 0xB89A5C);
        }
        // Nudo y las dos puntas del cordón
        for (int y = 10; y < 16; y++) {
            for (int x = 47; x < 53; x++) {
                if ((x > 47 && x < 52) || (y > 10 && y < 15)) {
                    set(x, y, x + y < 62 ? 0xF0D699 : 0xB89A5C);
                }
            }
        }
        for (int k = 0; k < 9; k++) {
            set(47 - k / 3, 16 + k, k % 2 == 0 ? 0xE0C382 : 0xB89A5C);
            set(52 + k / 4, 16 + k, k % 2 == 0 ? 0xE0C382 : 0xB89A5C);
        }
        String[] leaf = { "....LLm.", "..LLmmd.", ".Lmmmmd.", "Lmmddd..", "dddd...." };
        for (int y = 0; y < leaf.length; y++) {
            for (int x = 0; x < 8; x++) {
                char c = leaf[y].charAt(x);
                if (c != '.') {
                    set(53 + x, 7 + y, c == 'L' ? 0x84C653 : c == 'm' ? 0x4E9A3A : 0x2F6B2A);
                }
            }
        }
    }

    private static void outline() {
        int[] copy = px.clone();
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (copy[y * W + x] != 0) {
                    continue;
                }
                for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
                    int nx = x + d[0];
                    int ny = y + d[1];
                    if (nx >= 0 && ny >= 0 && nx < W && ny < H && copy[ny * W + nx] != 0) {
                        set(x, y, OUTLINE);
                    }
                }
            }
        }
    }

    private static void set(int x, int y, int rgb) {
        if (x >= 0 && y >= 0 && x < W && y < H) {
            px[y * W + x] = 0xFF000000 | rgb;
        }
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(LEATHER.length - 1, v));
    }

    private static double noise(double x, double y) {
        int ix = (int) Math.floor(x);
        int iy = (int) Math.floor(y);
        double fx = x - ix;
        double fy = y - iy;
        double a = hash(ix, iy) * (1 - fx) + hash(ix + 1, iy) * fx;
        double b = hash(ix, iy + 1) * (1 - fx) + hash(ix + 1, iy + 1) * fx;
        return a * (1 - fy) + b * fy;
    }

    private static double hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0;
    }
}
