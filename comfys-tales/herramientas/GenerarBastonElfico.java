import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Random;

import javax.imageio.ImageIO;

// Genera las texturas del Bastón élfico de Comfy's Tales. Se ejecuta desde la carpeta del mod, sin compilar nada:
//
//     java herramientas/GenerarBastonElfico.java [carpeta-de-vista-previa]
//
// Escribe en src/main/resources/assets/comfystales/textures/item/:
// - elf_staff.png: el icono 2D del inventario (16x16, pixel art como los objetos de Minecraft)
// - elf_staff_model.png: las texturas del modelo 3D (64x64), por zonas (cada zona es un trozo del "atlas"; el modelo,
//   models/item/elf_staff_3d.json, dice qué trozo va en cada cara):
//     corteza (x 0-7)        madera oscura con vetas para la vara
//     plata (x 8-15, y 0-7)   regatón y anillo, con un grabado
//     empuñadura (x 8-15, y 8-23)  cuero enrollado con una enredadera verde
//     cristal (x 16-31, y 0-15)    esmeralda con facetas y brillos (en el modelo, luminoso)
//     hoja 1 y hoja 2 (x 32-63, y 0-15)  con transparencia
//     madera tallada (x 16-23, y 16-47) más clara, para el collar y las ramas que sujetan el cristal
//     runas (x 24-31, y 16-47)  transparente con runas élficas que brillan (en el modelo, luminosas)
// Con una carpeta de vista previa guarda además las dos texturas ampliadas sobre fondo oscuro, para verlas
public class GenerarBastonElfico {
    private static final Random RANDOM = new Random(20261109L);

    public static void main(String[] args) throws IOException {
        File out = new File("src/main/resources/assets/comfystales/textures/item");
        out.mkdirs();
        BufferedImage icon = icon();
        BufferedImage atlas = atlas();
        ImageIO.write(icon, "png", new File(out, "elf_staff.png"));
        ImageIO.write(atlas, "png", new File(out, "elf_staff_model.png"));
        if (args.length > 0) {
            File preview = new File(args[0]);
            preview.mkdirs();
            ImageIO.write(enlarge(icon, 24), "png", new File(preview, "baston-icono.png"));
            ImageIO.write(enlarge(atlas, 8), "png", new File(preview, "baston-atlas.png"));
        }
        System.out.println("Texturas del bastón generadas en " + out.getPath());
    }

    // ---- El icono 2D: la vara en diagonal (abajo a la izquierda -> arriba a la derecha) como un palo de Minecraft, con el
    // regatón de plata, la empuñadura verde, el anillo de plata y arriba las ramas que sujetan el cristal, con dos hojas
    private static BufferedImage icon() {
        String[] rows = {
                "..........g.....",
                ".........gGkh...",
                "..........kcCk..",
                ".........bkcCCkg",
                ".........bkCCkgG",
                "..........bkkbG.",
                "..........lb....",
                ".........sS.....",
                "........lb......",
                ".......lb.......",
                "......VG........",
                ".....GV.........",
                "....lb..........",
                "...lb...........",
                "..lb............",
                ".sS.............",
        };
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int color = switch (rows[y].charAt(x)) {
                    case 'l' -> rgb(176, 120, 64);   // madera clara (cara iluminada)
                    case 'b' -> rgb(101, 63, 32);    // madera oscura
                    case 'k' -> rgb(70, 43, 22);     // ramas, más oscuras
                    case 's' -> rgb(222, 228, 234);  // plata
                    case 'S' -> rgb(140, 150, 162);  // plata en sombra
                    case 'G' -> rgb(56, 142, 60);    // verde
                    case 'g' -> rgb(124, 200, 92);   // verde claro
                    case 'V' -> rgb(88, 58, 36);     // cuero de la empuñadura
                    case 'c' -> rgb(126, 255, 214);  // cristal
                    case 'C' -> rgb(32, 178, 140);   // cristal en sombra
                    case 'h' -> rgb(240, 255, 250);  // destello del cristal
                    default -> 0;
                };
                image.setRGB(x, y, color);
            }
        }
        return image;
    }

    // ---- El atlas del modelo 3D
    private static BufferedImage atlas() {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        bark(image, 0, 0, 8, 64);
        silver(image, 8, 0, 8, 8);
        grip(image, 8, 8, 8, 16);
        crystal(image, 16, 0, 16, 16);
        leaf(image, 32, 0, 16, 16, rgb(52, 140, 62), rgb(132, 206, 96));
        leaf(image, 48, 0, 16, 16, rgb(84, 156, 54), rgb(196, 222, 104));
        carved(image, 16, 16, 8, 32);
        runes(image, 24, 16, 8, 32);
        return image;
    }

    // Corteza: vetas verticales onduladas, más oscuras entre ellas, y algún nudo
    private static void bark(BufferedImage image, int x0, int y0, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double wave = Math.sin((y + x0) * 0.35 + x * 1.7) * 0.5 + Math.sin(y * 0.13 + x * 0.9) * 0.5;
                double grain = 0.5 + 0.5 * Math.sin(x * 2.4 + wave * 1.6);
                double n = noise(x, y, 3) * 0.25;
                double t = clamp(grain * 0.75 + n);
                int[] dark = { 66, 40, 20 };
                int[] light = { 128, 84, 44 };
                image.setRGB(x0 + x, y0 + y, mix(dark, light, t));
            }
        }
        // Nudos: un óvalo oscuro con un anillo más claro
        for (int[] knot : new int[][] { { 2, 14 }, { 5, 37 }, { 2, 55 } }) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int px = x0 + knot[0] + dx;
                    int py = y0 + knot[1] + dy;
                    if (px < x0 || px >= x0 + w || py < y0 || py >= y0 + h) {
                        continue;
                    }
                    boolean ring = Math.abs(dy) == 2 || Math.abs(dx) == 1;
                    image.setRGB(px, py, ring ? rgb(112, 74, 40) : rgb(48, 28, 14));
                }
            }
        }
    }

    // Plata: degradado con un brillo arriba y un grabado de hojitas en medio
    private static void silver(BufferedImage image, int x0, int y0, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double t = 1.0 - (double) y / (h - 1);
                int[] c = mix3(new int[] { 120, 130, 142 }, new int[] { 206, 214, 222 }, new int[] { 248, 250, 252 }, t);
                // Grabado: una línea en zigzag
                boolean engraved = y == 3 + ((x / 2) % 2) || y == 4 + ((x / 2) % 2);
                if (engraved && x > 0 && x < w - 1) {
                    c = new int[] { 110, 118, 130 };
                }
                image.setRGB(x0 + x, y0 + y, argb(255, c));
            }
        }
    }

    // Empuñadura: cuero marrón enrollado en diagonal (bandas) y una enredadera verde que da la vuelta
    private static void grip(BufferedImage image, int x0, int y0, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int band = Math.floorMod(x + y, 4);
                int[] c = band == 0 ? new int[] { 52, 33, 22 } : band == 1 ? new int[] { 104, 70, 46 } : new int[] { 86, 57, 37 };
                // La enredadera: una diagonal en el otro sentido, cada 7 píxeles
                int vine = Math.floorMod(y - x * 2, 9);
                if (vine == 0) {
                    c = new int[] { 46, 122, 52 };
                } else if (vine == 1) {
                    c = new int[] { 92, 176, 78 };
                }
                image.setRGB(x0 + x, y0 + y, argb(255, c));
            }
        }
    }

    // Cristal: esmeralda luminosa, clara en el centro y más oscura en los bordes, con líneas de facetas y destellos
    private static void crystal(BufferedImage image, int x0, int y0, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double cx = (x - (w - 1) / 2.0) / (w / 2.0);
                double cy = (y - (h - 1) / 2.0) / (h / 2.0);
                double d = Math.min(1.0, Math.sqrt(cx * cx * 0.8 + cy * cy * 0.6));
                int[] c = mix3(new int[] { 214, 255, 238 }, new int[] { 72, 222, 176 }, new int[] { 18, 132, 104 }, d);
                // Facetas: dos diagonales y una línea vertical un poco más oscuras
                if (Math.abs(x - y) <= 0 || Math.abs(x + y - (w - 1)) <= 0 || x == w / 2) {
                    c = mixArray(c, new int[] { 24, 150, 120 }, 0.45);
                }
                image.setRGB(x0 + x, y0 + y, argb(255, c));
            }
        }
        // Destellos
        for (int[] p : new int[][] { { 4, 3 }, { 5, 3 }, { 4, 4 }, { 11, 9 }, { 10, 12 } }) {
            image.setRGB(x0 + p[0], y0 + p[1], argb(255, new int[] { 250, 255, 252 }));
        }
    }

    // Una hoja: forma de almendra con el nervio central y los bordes más oscuros, y transparente fuera
    private static void leaf(BufferedImage image, int x0, int y0, int w, int h, int base, int tip) {
        int[] baseColor = unpack(base);
        int[] tipColor = unpack(tip);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                // La hoja va del pie (abajo a la izquierda) a la punta (arriba a la derecha)
                double u = (x + (h - 1 - y)) / (double) (w + h - 2);
                double v = (x - (h - 1 - y)) / (double) (w - 1);
                double half = Math.sin(Math.PI * Math.min(1.0, Math.max(0.0, u))) * 0.36;
                double edge = Math.abs(v);
                if (u < 0.04 || u > 0.98 || edge > half) {
                    image.setRGB(x0 + x, y0 + y, 0);
                    continue;
                }
                int[] c = mixArray(baseColor, tipColor, u);
                if (edge < 0.04) {
                    c = mixArray(c, new int[] { 40, 96, 40 }, 0.6);
                } else if (edge > half - 0.07) {
                    c = mixArray(c, new int[] { 30, 80, 34 }, 0.5);
                } else if (Math.floorMod((int) Math.round(u * 20) - (int) Math.round(edge * 20), 5) == 0) {
                    c = mixArray(c, new int[] { 46, 110, 46 }, 0.25);
                }
                image.setRGB(x0 + x, y0 + y, argb(255, c));
            }
        }
    }

    // Madera tallada: más clara, con vetas suaves
    private static void carved(BufferedImage image, int x0, int y0, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double grain = 0.5 + 0.5 * Math.sin(x * 1.9 + Math.sin(y * 0.4) * 1.3);
                double t = clamp(grain * 0.6 + noise(x + 40, y, 2) * 0.4);
                image.setRGB(x0 + x, y0 + y, mix(new int[] { 110, 72, 38 }, new int[] { 186, 134, 78 }, t));
            }
        }
    }

    // Runas élficas: trazos verdes luminosos sobre fondo transparente. Sin halo semitransparente: el modelo usa transparencia
    // "recortada" (cada píxel se ve entero o no se ve) y el halo saldría como un bloque verde
    private static void runes(BufferedImage image, int x0, int y0, int w, int h) {
        boolean[][] glyph = new boolean[w][h];
        // Formas inventadas, que recuerdan a runas (rombos, ramas, espirales), no letras
        String[] shapes = {
                "..X.." + ".X.X." + "X.X.X" + ".X.X." + "..X..",
                "X...X" + ".X.X." + "..X.." + "..X.." + ".XXX.",
                "X.X.." + "XX..." + "X.XX." + "X...X" + "X....",
                "..XX." + ".X..." + "XXXX." + "...X." + "XX...",
        };
        int top = 1;
        for (int i = 0; top + 5 <= h; i++) {
            String shape = shapes[i % shapes.length];
            for (int dy = 0; dy < 5; dy++) {
                for (int dx = 0; dx < 5; dx++) {
                    if (shape.charAt(dy * 5 + dx) == 'X') {
                        glyph[1 + dx][top + dy] = true;
                    }
                }
            }
            top += 8;
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                image.setRGB(x0 + x, y0 + y, glyph[x][y] ? argb(255, new int[] { 150, 255, 200 }) : 0);
            }
        }
    }

    // ---- Utilidades

    // Ruido suave entre 0 y 1 (valores al azar en una cuadrícula, interpolados)
    private static double noise(int x, int y, int cell) {
        int gx = Math.floorDiv(x, cell);
        int gy = Math.floorDiv(y, cell);
        double fx = (x - gx * cell) / (double) cell;
        double fy = (y - gy * cell) / (double) cell;
        double a = hash(gx, gy);
        double b = hash(gx + 1, gy);
        double c = hash(gx, gy + 1);
        double d = hash(gx + 1, gy + 1);
        double top = a + (b - a) * fx;
        double bottom = c + (d - c) * fx;
        return top + (bottom - top) * fy;
    }

    private static double hash(int x, int y) {
        long h = x * 374761393L + y * 668265263L + 1442695040888963407L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0;
    }

    private static double clamp(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    private static int rgb(int r, int g, int b) {
        return argb(255, new int[] { r, g, b });
    }

    private static int argb(int a, int[] c) {
        return (a << 24) | (clamp255(c[0]) << 16) | (clamp255(c[1]) << 8) | clamp255(c[2]);
    }

    private static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static int[] unpack(int color) {
        return new int[] { (color >> 16) & 255, (color >> 8) & 255, color & 255 };
    }

    private static int mix(int[] a, int[] b, double t) {
        return argb(255, mixArray(a, b, t));
    }

    private static int[] mixArray(int[] a, int[] b, double t) {
        return new int[] { (int) Math.round(a[0] + (b[0] - a[0]) * t), (int) Math.round(a[1] + (b[1] - a[1]) * t),
                (int) Math.round(a[2] + (b[2] - a[2]) * t) };
    }

    private static int[] mix3(int[] a, int[] b, int[] c, double t) {
        return t < 0.5 ? mixArray(a, b, t * 2.0) : mixArray(b, c, (t - 0.5) * 2.0);
    }

    private static BufferedImage enlarge(BufferedImage image, int factor) {
        BufferedImage big = new BufferedImage(image.getWidth() * factor, image.getHeight() * factor, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < big.getHeight(); y++) {
            for (int x = 0; x < big.getWidth(); x++) {
                int c = image.getRGB(x / factor, y / factor);
                int alpha = (c >>> 24) & 255;
                // Fondo gris oscuro debajo de lo transparente
                int bg = ((x / factor + y / factor) % 2 == 0) ? 0x2A2A2A : 0x333333;
                int r = (((c >> 16) & 255) * alpha + ((bg >> 16) & 255) * (255 - alpha)) / 255;
                int g = (((c >> 8) & 255) * alpha + ((bg >> 8) & 255) * (255 - alpha)) / 255;
                int b = ((c & 255) * alpha + (bg & 255) * (255 - alpha)) / 255;
                big.setRGB(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
            }
        }
        return big;
    }
}
