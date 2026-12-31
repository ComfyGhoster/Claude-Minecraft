import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

// LA GRAN PUERTA de Comfy's Spawn: genera, píxel a píxel, sus texturas.
//  - gran_puerta_hoja (40 x 112): UNA hoja de la puerta (2,5 bloques de ancho x 7 de alto, a 16 píxeles por bloque): tablones de roble
//    oscuro, marco tallado, dos travesaños de madera, un panel hundido con un árbol tallado en relieve, raíces que trepan desde abajo,
//    musgo y una aldaba de madera. La otra hoja usa la misma imagen dada la vuelta (espejo)
//  - gran_puerta_canto (16 x 16): el canto de la hoja (la madera vista de lado)
//  - gran_puerta_icono (16 x 16): el dibujo del objeto en el inventario
// Uso: java herramientas/GenerarPuertaSpawn.java <carpeta textures/block>
public final class GenerarPuertaSpawn {
    private static final int W = 40;
    private static final int H = 112;

    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        dir.mkdirs();
        ImageIO.write(leaf(), "png", new File(dir, "gran_puerta_hoja.png"));
        ImageIO.write(edge(), "png", new File(dir, "gran_puerta_canto.png"));
        ImageIO.write(icon(), "png", new File(dir, "gran_puerta_icono.png"));
        System.out.println("ok");
    }

    // Ruido "pseudoaleatorio" fijo: el mismo píxel da siempre el mismo valor (así la textura sale igual cada vez)
    private static double hash(int x, int y, int salt) {
        long h = x * 374761393L + y * 668265263L + salt * 2147483647L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535.0;
    }

    // Ruido suave (interpolado entre puntos de una rejilla): sirve para manchas de musgo y vetas
    private static double smooth(double x, double y, int cell, int salt) {
        int x0 = (int) Math.floor(x / cell);
        int y0 = (int) Math.floor(y / cell);
        double fx = x / cell - x0;
        double fy = y / cell - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        double a = hash(x0, y0, salt);
        double b = hash(x0 + 1, y0, salt);
        double c = hash(x0, y0 + 1, salt);
        double d = hash(x0 + 1, y0 + 1, salt);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
    }

    private static int rgb(double r, double g, double b) {
        int ri = (int) Math.max(0, Math.min(255, r));
        int gi = (int) Math.max(0, Math.min(255, g));
        int bi = (int) Math.max(0, Math.min(255, b));
        return 0xFF000000 | ri << 16 | gi << 8 | bi;
    }

    // La madera base: roble oscuro con vetas verticales (el color sube o baja según "shade")
    private static int wood(int x, int y, double shade, int plank) {
        double grain = Math.sin((x * 1.7 + smooth(x, y, 6, 3 + plank) * 6.0)) * 0.5 + 0.5;
        double n = hash(x, y, 7) * 0.12 + grain * 0.18 + (hash(plank, 0, 11) - 0.5) * 0.15;
        double k = (0.78 + n) * shade;
        return rgb(84 * k, 57 * k, 36 * k);
    }

    // El musgo: verdes apagados (nada de brillos), con algo de variación
    private static int moss(int x, int y) {
        double n = hash(x, y, 21);
        double k = 0.8 + n * 0.35;
        return rgb(62 * k, 92 * k, 38 * k);
    }

    private static BufferedImage leaf() {
        int[] px = new int[W * H];
        // 1) Tablones verticales (4 de 10 píxeles) con la juntura más oscura
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int plank = x / 10;
                double shade = (x % 10 == 0) ? 0.55 : (x % 10 == 1 ? 0.85 : 1.0);
                px[y * W + x] = wood(x, y, shade, plank);
            }
        }
        // 2) El marco tallado (3 px) y los dos travesaños: madera algo más oscura con bisel (luz arriba-izquierda, sombra abajo-derecha)
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean frame = x < 3 || x >= W - 3 || y < 3 || y >= H - 3;
                boolean brace = (y >= 17 && y < 24) || (y >= 88 && y < 95);
                if (frame || brace) {
                    double shade = 0.78;
                    if (frame) {
                        if (x == 0 || y == 0) {
                            shade = 1.05;
                        } else if (x == W - 1 || y == H - 1) {
                            shade = 0.45;
                        } else if (x == 2 || y == 2) {
                            shade = 0.62;
                        }
                    } else {
                        int by = y < 50 ? y - 17 : y - 88;
                        shade = by == 0 ? 1.08 : (by == 6 ? 0.45 : 0.8);
                        // muescas talladas en el travesaño
                        if (by >= 2 && by <= 4 && x % 8 == 4) {
                            shade = 0.5;
                        }
                    }
                    // la veta va de lado en los travesaños
                    px[y * W + x] = wood(y, x, shade, 9);
                }
            }
        }
        // 3) El panel hundido entre los travesaños (más oscuro, con sombra en su borde de arriba e izquierda)
        int pl = 6;
        int pr = W - 7;
        int pt = 28;
        int pb = 83;
        for (int y = pt; y <= pb; y++) {
            for (int x = pl; x <= pr; x++) {
                double shade = 0.72;
                if (x == pl || y == pt) {
                    shade = 0.42;
                } else if (x == pr || y == pb) {
                    shade = 1.0;
                }
                px[y * W + x] = wood(x, y, shade, 5);
            }
        }
        // 4) El árbol tallado en relieve: un tronco que serpentea hacia arriba y hojas a los lados
        double[] stem = new double[H];
        for (int y = pt + 2; y <= pb - 2; y++) {
            stem[y] = 19.5 + 3.5 * Math.sin((y - pt) / 8.0);
            for (int x = pl + 1; x < pr; x++) {
                double d = Math.abs(x - stem[y]);
                double width = 1.2 + (pb - y) * 0.035;
                if (d <= width) {
                    double shade = x < stem[y] ? 1.15 : 0.92;
                    px[y * W + x] = wood(x, y, shade, 2);
                }
            }
        }
        for (int i = 0; i < 7; i++) {
            int ly = pt + 6 + i * 7;
            double side = (i % 2 == 0) ? 1 : -1;
            double cx = stem[ly] + side * 6.0;
            double cy = ly - 2;
            for (int y = ly - 6; y <= ly + 3; y++) {
                for (int x = pl + 1; x < pr; x++) {
                    double u = (x - cx) / 4.2;
                    double v = (y - cy) / 2.3;
                    // hoja = elipse inclinada
                    double ru = u * 0.9 + v * 0.45 * side;
                    double rv = v * 0.9 - u * 0.45 * side;
                    double e = ru * ru + rv * rv;
                    if (e <= 1.0 && y > pt && y < pb) {
                        double shade = (rv < -0.3) ? 1.2 : (rv > 0.4 ? 0.7 : 1.0);
                        if (Math.abs(rv) < 0.12) {
                            shade = 0.6; // nervio central de la hoja
                        }
                        px[y * W + x] = wood(x, y, shade, 4);
                    }
                }
            }
        }
        // 5) Raíces que trepan desde abajo (más claras y grisáceas, con su brillo suave arriba)
        int[][] roots = { { 4, 70, 0 }, { 12, 45, 1 }, { 30, 30, 2 } };
        for (int[] r : roots) {
            double x0 = r[0];
            int top = H - r[1];
            for (int y = H - 1; y >= top; y--) {
                double t = (H - 1 - y) / (double) r[1];
                double cx = x0 + Math.sin(t * 5.0 + r[2]) * 3.0 + t * (r[2] == 2 ? -4 : 3);
                double w = 2.3 * (1.0 - t * 0.7);
                for (int x = 0; x < W; x++) {
                    double d = x - cx;
                    if (Math.abs(d) <= w) {
                        double k = 0.85 + hash(x, y, 31) * 0.2 + (d < 0 ? 0.18 : -0.1);
                        px[y * W + x] = rgb(98 * k, 80 * k, 60 * k);
                    }
                }
            }
        }
        // 6) La aldaba: un aro de madera tallada cerca del centro de la puerta (el borde derecho de esta hoja)
        double kx = 33.5;
        double ky = 58;
        for (int y = 50; y < 68; y++) {
            for (int x = 26; x < W - 1; x++) {
                double d = Math.hypot(x - kx, (y - ky) * 0.9);
                if (d >= 3.0 && d <= 4.6) {
                    double shade = (y < ky) ? 1.2 : 0.75;
                    px[y * W + x] = wood(x, y, shade, 8);
                } else if (Math.abs(x - kx) <= 1.2 && y >= ky - 7 && y <= ky - 4) {
                    px[y * W + x] = wood(x, y, 0.55, 8);
                }
            }
        }
        // 7) Musgo: mucho abajo, menos al subir, y encima de los travesaños y del marco de arriba
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                double n = smooth(x, y, 4, 41);
                double fromBottom = (H - 1 - y) / 26.0;
                double chance = 0.85 - fromBottom * 0.9;
                boolean onBrace = (y == 17 || y == 18 || y == 88 || y == 89 || y == 3) && n > 0.5;
                if (n < chance || onBrace || (smooth(x, y, 3, 55) > 0.93 && hash(x, y, 2) > 0.4)) {
                    px[y * W + x] = moss(x, y);
                }
            }
        }
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, W, H, px, 0, W);
        return img;
    }

    private static BufferedImage edge() {
        int[] px = new int[256];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double shade = (x == 0 || x == 15) ? 0.6 : 0.9;
                px[y * 16 + x] = wood(x, y, shade, 6);
                if (y >= 12 && smooth(x, y, 3, 77) > 0.45) {
                    px[y * 16 + x] = moss(x, y);
                }
            }
        }
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, 16, 16, px, 0, 16);
        return img;
    }

    private static BufferedImage icon() {
        int[] px = new int[256];
        for (int y = 1; y < 16; y++) {
            for (int x = 2; x < 14; x++) {
                // arco redondeado arriba
                double dx = x - 7.5;
                if (y < 5 && Math.hypot(dx, (5 - y) * 1.3) > 6.2) {
                    continue;
                }
                boolean border = x == 2 || x == 13 || y == 15 || (y < 5 && Math.hypot(dx, (5 - y) * 1.3) > 5.0);
                boolean seam = x == 7 || x == 8;
                double shade = border ? 0.55 : (seam ? 0.45 : 1.0);
                if (y == 5 || y == 11) {
                    shade = 0.7;
                }
                px[y * 16 + x] = wood(x, y, shade, 1);
                if (y >= 13 && hash(x, y, 5) > 0.35 && !border) {
                    px[y * 16 + x] = moss(x, y);
                }
            }
        }
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, 16, 16, px, 0, 16);
        return img;
    }
}
