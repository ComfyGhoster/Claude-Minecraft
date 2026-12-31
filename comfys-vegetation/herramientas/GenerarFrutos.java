import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

// Genera las texturas pixel art de los FRUTOS de Comfy's Vegetation (manzanas colgantes, caídas y en montón; arbustos de bayas).
// Uso, desde comfys-vegetation:
//   java herramientas/GenerarFrutos.java src/main/resources/assets/comfysvegetation/textures
// Solo escribe archivos de frutos (apple_*, berry_*, wild_berry_*, *_berries): no toca las texturas de la flor ni de la hoja
public class GenerarFrutos {
    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : ".");
        save(appleSheet(false), new File(root, "block/apple_red.png"));
        save(appleSheet(true), new File(root, "block/apple_green.png"));
        save(appleItem(true), new File(root, "item/green_apple.png"));
        save(bush(false), new File(root, "block/wild_berry_bush.png"));
        save(bush(true), new File(root, "block/wild_berry_bush_young.png"));
        save(berrySheet(rgb(70, 20, 70), rgb(128, 40, 120), rgb(178, 82, 170), rgb(230, 160, 222)), new File(root, "block/berry_purple.png"));
        save(berrySheet(rgb(20, 30, 80), rgb(40, 70, 150), rgb(84, 120, 206), rgb(176, 206, 250)), new File(root, "block/berry_blue.png"));
        save(berryItem(rgb(70, 20, 70), rgb(128, 40, 120), rgb(178, 82, 170), rgb(230, 160, 222)), new File(root, "item/purple_berries.png"));
        save(berryItem(rgb(20, 30, 80), rgb(40, 70, 150), rgb(84, 120, 206), rgb(176, 206, 250)), new File(root, "item/blue_berries.png"));
        System.out.println("Texturas de frutos generadas en " + root.getAbsolutePath());
    }

    // Hoja de la manzana (16x16): (0,0)-(4,4) un lado de la manzana; (4,0)-(8,4) la tapa con el hoyuelo; (8,0)-(9,4) el rabito;
    // (10,0)-(15,4) la hojita
    static BufferedImage appleSheet(boolean green) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int dark = green ? rgb(70, 120, 30) : rgb(120, 18, 22);
        int mid = green ? rgb(118, 176, 52) : rgb(186, 34, 34);
        int light = green ? rgb(170, 214, 92) : rgb(228, 70, 60);
        int shine = green ? rgb(222, 244, 170) : rgb(255, 170, 150);
        int[][] side = {
                { mid, light, light, mid },
                { light, shine, light, mid },
                { mid, light, mid, dark },
                { dark, mid, dark, dark } };
        int[][] top = {
                { mid, light, light, mid },
                { light, dark, dark, light },
                { light, dark, dark, mid },
                { mid, mid, mid, dark } };
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                img.setRGB(x, y, side[y][x]);
                img.setRGB(4 + x, y, top[y][x]);
            }
        }
        int stem = rgb(96, 64, 34);
        int stemDark = rgb(64, 42, 22);
        for (int y = 0; y < 4; y++) {
            img.setRGB(8, y, y % 2 == 0 ? stem : stemDark);
        }
        int leafDark = rgb(40, 100, 40);
        int leaf = rgb(76, 150, 56);
        int leafLight = rgb(124, 196, 84);
        int[][] lf = {
                { 0, leaf, leafLight, leaf, 0 },
                { leafDark, leafLight, leaf, leafLight, leaf },
                { 0, leafDark, leaf, leafDark, 0 },
                { 0, 0, leafDark, 0, 0 } };
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 5; x++) {
                if (lf[y][x] != 0) {
                    img.setRGB(10 + x, y, lf[y][x]);
                }
            }
        }
        return img;
    }

    // Icono de la manzana verde (como la manzana de siempre, pero verde)
    static BufferedImage appleItem(boolean green) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int out = green ? rgb(44, 78, 20) : rgb(80, 10, 14);
        int dark = green ? rgb(80, 132, 34) : rgb(130, 20, 24);
        int mid = green ? rgb(124, 182, 56) : rgb(190, 36, 36);
        int light = green ? rgb(176, 218, 98) : rgb(230, 72, 62);
        int shine = rgb(240, 250, 210);
        String[] shape = {
                "................",
                "........s.......",
                ".......s.ll.....",
                "......sllll.....",
                "....oooooooo....",
                "...oMMLLLMMMo...",
                "..oMLLSLLMMMDo..",
                "..oMLSLLMMMMDo..",
                "..oMLLLMMMMMDo..",
                "..oMMLMMMMMDDo..",
                "..oMMMMMMMMDDo..",
                "...oMMMMMMDDo...",
                "...oDMMMMDDDo...",
                "....oDDDDDDo....",
                ".....oooooo.....",
                "................" };
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                char c = shape[y].charAt(x);
                int col = switch (c) {
                    case 'o' -> out;
                    case 'D' -> dark;
                    case 'M' -> mid;
                    case 'L' -> light;
                    case 'S' -> shine;
                    case 's' -> rgb(96, 64, 34);
                    case 'l' -> rgb(76, 150, 56);
                    default -> 0;
                };
                if (col != 0) {
                    img.setRGB(x, y, col);
                }
            }
        }
        return img;
    }

    // Follaje del arbusto (16x16): hojitas con huecos transparentes (se ve como un arbusto frondoso en cruz)
    static BufferedImage bush(boolean young) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int[] pal = { rgb(30, 70, 34), rgb(46, 104, 44), rgb(70, 140, 58), rgb(110, 180, 80) };
        long seed = young ? 77L : 1234L;
        java.util.Random r = new java.util.Random(seed);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (young && (y < 7 || Math.abs(x - 7.5) > 1.5 + (y - 7) * 0.7)) {
                    continue;
                }
                // Huecos: más en los bordes de arriba
                double holeChance = young ? 0.15 : (y < 3 ? 0.55 : y < 6 ? 0.3 : 0.12);
                if (r.nextDouble() < holeChance) {
                    continue;
                }
                double shade = (16 - y) / 16.0 * 0.6 + r.nextDouble() * 0.6;
                int idx = Math.min(3, (int) (shade * 3.2));
                img.setRGB(x, y, pal[idx]);
            }
        }
        // Tallos abajo
        int stem = rgb(84, 60, 34);
        img.setRGB(7, 15, stem);
        img.setRGB(8, 15, stem);
        img.setRGB(7, 14, stem);
        return img;
    }

    // Hoja de las bayas (16x16): toda la textura con el sombreado de una baya (las bayas son cubitos que usan (0,0)-(2,2))
    static BufferedImage berrySheet(int out, int dark, int mid, int shine) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int cx = x % 2;
                int cy = y % 2;
                int col = cx == 0 && cy == 0 ? shine : cx == 1 && cy == 1 ? dark : mid;
                img.setRGB(x, y, col);
            }
        }
        img.setRGB(15, 15, out);
        return img;
    }

    // Icono de un puñado de bayas
    static BufferedImage berryItem(int out, int dark, int mid, int shine) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int[][] centers = { { 5, 6 }, { 9, 5 }, { 7, 9 }, { 11, 9 }, { 4, 10 }, { 8, 12 } };
        for (int[] c : centers) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    double d = Math.sqrt(dx * dx + dy * dy);
                    if (d > 2.2) {
                        continue;
                    }
                    int x = c[0] + dx;
                    int y = c[1] + dy;
                    int col = d > 1.6 ? out : (dx < 0 && dy < 0) ? shine : (dx > 0 || dy > 0) ? dark : mid;
                    img.setRGB(x, y, col);
                }
            }
        }
        // Una hojita
        img.setRGB(9, 2, rgb(76, 150, 56));
        img.setRGB(10, 2, rgb(76, 150, 56));
        img.setRGB(10, 1, rgb(46, 104, 44));
        return img;
    }

    static int rgb(int r, int g, int b) {
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static void save(BufferedImage img, File file) throws Exception {
        file.getParentFile().mkdirs();
        ImageIO.write(img, "png", file);
    }
}
