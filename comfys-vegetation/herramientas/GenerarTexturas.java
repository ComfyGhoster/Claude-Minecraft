import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

// Genera las texturas pixel art de Comfy's Vegetation (píxel a píxel, con paletas a mano). Uso, desde comfys-vegetation:
//   java herramientas/GenerarTexturas.java src/main/resources/assets/comfysvegetation/textures
// Si haces tus propias texturas en Blockbench o en un editor, simplemente sustituye los PNG y no vuelvas a ejecutar esto
public class GenerarTexturas {
    // Paleta de la hoja (de oscuro a claro)
    static final int LEAF_OUT = rgb(22, 58, 30);
    static final int LEAF_DARK = rgb(40, 96, 44);
    static final int LEAF_MID = rgb(64, 138, 58);
    static final int LEAF_LIGHT = rgb(104, 178, 76);
    static final int LEAF_SHINE = rgb(168, 220, 118);
    static final int VEIN = rgb(150, 204, 112);
    static final int STEM = rgb(92, 120, 52);
    static final int STEM_DARK = rgb(58, 80, 34);
    // Paleta de la flor lanzadora (pétalos lila-rosa, centro dorado)
    static final int PET_OUT = rgb(92, 34, 88);
    static final int PET_DARK = rgb(156, 62, 142);
    static final int PET_MID = rgb(212, 104, 182);
    static final int PET_LIGHT = rgb(244, 160, 214);
    static final int PET_SHINE = rgb(255, 214, 240);
    static final int GOLD = rgb(250, 206, 86);
    static final int GOLD_DARK = rgb(196, 140, 40);

    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : ".");
        save(gliderLeaf(32), new File(root, "entity/glider_leaf.png"));
        save(itemLeaf(), new File(root, "item/great_leaf.png"));
        save(plant(), new File(root, "block/great_leaf_plant.png"));
        save(blossomOpen(), new File(root, "block/launch_blossom.png"));
        save(blossomClosed(), new File(root, "block/launch_blossom_closed.png"));
        save(petal(), new File(root, "entity/blossom_petal.png"));
        save(slotIcon(), new File(root, "slot/glider.png"));
        System.out.println("Texturas generadas en " + root.getAbsolutePath());
    }

    // ---- La hoja grande vista desde abajo (la que se lleva sobre la cabeza al planear): una hoja ancha en forma de corazón alargado,
    // con nervio central, nervios laterales, borde oscuro, brillo en un lado y una pequeña muesca (como las hojas de verdad)
    static BufferedImage gliderLeaf(int n) {
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        double c = (n - 1) / 2.0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                // Coordenadas -1..1 (y hacia la punta)
                double u = (x - c) / (n / 2.0);
                double v = (y - c) / (n / 2.0);
                if (!insideLeaf(u, v)) {
                    continue;
                }
                boolean edge = !insideLeaf(u + 2.0 / n, v) || !insideLeaf(u - 2.0 / n, v) || !insideLeaf(u, v + 2.0 / n)
                        || !insideLeaf(u, v - 2.0 / n);
                int color;
                if (edge) {
                    color = LEAF_OUT;
                } else {
                    // Luz: más clara arriba a la izquierda, más oscura abajo a la derecha
                    double light = 0.55 - 0.35 * u - 0.25 * v + 0.08 * Math.sin((x * 3 + y * 5) * 0.7);
                    color = light > 0.85 ? LEAF_SHINE : light > 0.6 ? LEAF_LIGHT : light > 0.25 ? LEAF_MID : LEAF_DARK;
                    // Nervio central
                    if (Math.abs(u) < 1.2 / n * 2 && v > -0.9 && v < 0.85) {
                        color = VEIN;
                    }
                    // Nervios laterales: rayas en diagonal desde el centro hacia el borde
                    double side = Math.abs(u);
                    double rib = (v + side * 0.9) * 5.0;
                    if (side > 0.1 && Math.abs(rib - Math.round(rib)) < 0.09 && side < 0.8) {
                        color = light > 0.5 ? LEAF_SHINE : LEAF_LIGHT;
                    }
                }
                img.setRGB(x, y, color);
            }
        }
        // El tallo (sale de la base de la hoja)
        int sx = (int) Math.round(c);
        for (int y = n - 4; y < n; y++) {
            img.setRGB(sx, y, STEM);
            img.setRGB(sx + 1, y, STEM_DARK);
        }
        return img;
    }

    // Forma de la hoja: ancha en el medio, punta arriba, base con dos lóbulos redondeados y una muesca
    static boolean insideLeaf(double u, double v) {
        // v: -1 = punta, +1 = base
        double t = (v + 1.0) / 2.0;
        if (t < 0.02 || t > 0.93) {
            return false;
        }
        double width = Math.sin(Math.PI * Math.pow(t, 1.25)) * 0.97;
        // Los lóbulos de la base
        if (t > 0.78) {
            double lobe = (t - 0.78) / 0.15;
            width *= 1.0 - lobe * lobe * 0.35;
            if (Math.abs(u) < 0.12 * lobe) {
                return false; // la muesca de la base
            }
        }
        return Math.abs(u) <= width;
    }

    // ---- El objeto "Hoja grande" (16x16): la hoja en diagonal con su tallo
    static BufferedImage itemLeaf() {
        BufferedImage big = gliderLeaf(14);
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        // Girada 45 grados (la punta arriba a la derecha)
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dx = x - 7.5;
                double dy = y - 7.5;
                double sx = (dx + dy) / Math.sqrt(2) * 1.32 + 6.5;
                double sy = (dy - dx) / Math.sqrt(2) * 1.32 + 6.5;
                int ix = (int) Math.round(sx);
                int iy = (int) Math.round(sy);
                if (ix >= 0 && iy >= 0 && ix < 14 && iy < 14) {
                    int col = big.getRGB(ix, iy);
                    if ((col >>> 24) != 0) {
                        img.setRGB(x, y, col);
                    }
                }
            }
        }
        // Tallo abajo a la izquierda
        for (int i = 0; i < 3; i++) {
            set(img, 1 + i, 14 - i, STEM_DARK);
            set(img, 2 + i, 14 - i, STEM);
        }
        return img;
    }

    // ---- La planta (16x16, modelo en cruz): dos hojas grandes sobre tallos que salen del suelo
    static BufferedImage plant() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        BufferedImage leaf = gliderLeaf(10);
        // Tallos
        for (int y = 8; y < 16; y++) {
            set(img, 7, y, STEM_DARK);
            set(img, 8, y, STEM);
        }
        set(img, 6, 11, STEM);
        set(img, 5, 10, STEM);
        set(img, 9, 9, STEM);
        set(img, 10, 8, STEM);
        // Hoja grande arriba (inclinada), y una más pequeña a la izquierda
        paste(img, leaf, 5, 0);
        BufferedImage small = gliderLeaf(7);
        paste(img, small, 0, 5);
        paste(img, small, 10, 6);
        return img;
    }

    // ---- La flor lanzadora abierta (16x16, en cruz): cuatro pétalos grandes abiertos, centro dorado, hojitas abajo
    static BufferedImage blossomOpen() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        double cx = 7.5;
        double cy = 6.5;
        for (int y = 0; y < 12; y++) {
            for (int x = 0; x < 16; x++) {
                double dx = x - cx;
                double dy = y - cy;
                double r = Math.sqrt(dx * dx + dy * dy);
                double a = Math.atan2(dy, dx);
                // Cinco pétalos redondeados
                double petal = 4.6 + 2.6 * Math.pow(Math.abs(Math.cos(a * 2.5)), 0.6);
                if (r > petal) {
                    continue;
                }
                int col;
                if (r > petal - 0.9) {
                    col = PET_OUT;
                } else if (r < 1.6) {
                    col = (x + y) % 2 == 0 ? GOLD : GOLD_DARK;
                } else {
                    double light = 0.6 - dy * 0.08 - dx * 0.04 + (r / petal) * 0.3;
                    col = light > 0.95 ? PET_SHINE : light > 0.7 ? PET_LIGHT : light > 0.45 ? PET_MID : PET_DARK;
                    // Una vena clara en cada pétalo
                    if (Math.abs(Math.sin(a * 2.5)) < 0.12 && r > 2.2) {
                        col = PET_SHINE;
                    }
                }
                img.setRGB(x, y, col);
            }
        }
        for (int y = 11; y < 16; y++) {
            set(img, 7, y, STEM_DARK);
            set(img, 8, y, STEM);
        }
        int[][] leaves = { { 4, 13 }, { 5, 14 }, { 5, 13 }, { 10, 13 }, { 11, 14 }, { 10, 14 }, { 6, 14 }, { 9, 14 } };
        for (int[] p : leaves) {
            set(img, p[0], p[1], LEAF_MID);
        }
        set(img, 4, 12, LEAF_LIGHT);
        set(img, 11, 12, LEAF_LIGHT);
        return img;
    }

    // ---- Cerrada (con alguien dentro, cargando): un capullo alto y apretado
    static BufferedImage blossomClosed() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 1; y < 13; y++) {
            double t = (y - 1) / 11.0;
            double half = Math.sin(Math.PI * Math.pow(t, 0.7)) * 5.2;
            for (int x = 0; x < 16; x++) {
                double dx = x - 7.5;
                if (Math.abs(dx) > half) {
                    continue;
                }
                int col;
                if (Math.abs(dx) > half - 1.0 || y == 1) {
                    col = PET_OUT;
                } else {
                    double light = 0.75 - dx * 0.09 - t * 0.2;
                    col = light > 0.9 ? PET_SHINE : light > 0.65 ? PET_LIGHT : light > 0.4 ? PET_MID : PET_DARK;
                    // Las juntas de los pétalos
                    if (Math.abs(dx) < 0.6 || Math.abs(Math.abs(dx) - half * 0.55) < 0.45) {
                        col = PET_DARK;
                    }
                }
                img.setRGB(x, y, col);
            }
        }
        for (int y = 13; y < 16; y++) {
            set(img, 7, y, STEM_DARK);
            set(img, 8, y, STEM);
        }
        set(img, 5, 14, LEAF_MID);
        set(img, 6, 14, LEAF_LIGHT);
        set(img, 10, 14, LEAF_MID);
        set(img, 9, 14, LEAF_LIGHT);
        return img;
    }

    // ---- Un pétalo suelto (16x16, el que se sostiene al flotar)
    static BufferedImage petal() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double u = (x - 7.5) / 7.5;
                double v = (y - 7.5) / 7.5;
                double t = (v + 1) / 2;
                double width = Math.sin(Math.PI * Math.pow(t, 0.6)) * 0.95;
                if (t < 0.03 || t > 0.97 || Math.abs(u) > width) {
                    continue;
                }
                boolean edge = Math.abs(u) > width - 0.17 || t < 0.1 || t > 0.9;
                double light = 0.7 - u * 0.3 - v * 0.2;
                int col = edge ? PET_OUT : light > 0.95 ? PET_SHINE : light > 0.7 ? PET_LIGHT : light > 0.45 ? PET_MID : PET_DARK;
                if (!edge && Math.abs(u) < 0.08 && t > 0.2) {
                    col = PET_SHINE;
                }
                img.setRGB(x, y, col);
            }
        }
        return img;
    }

    // ---- El icono del hueco vacío del planeador (silueta gris de la hoja, como los huecos de armadura)
    static BufferedImage slotIcon() {
        BufferedImage leaf = gliderLeaf(14);
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 14; y++) {
            for (int x = 0; x < 14; x++) {
                int col = leaf.getRGB(x, y);
                if ((col >>> 24) != 0) {
                    boolean outline = col == LEAF_OUT;
                    img.setRGB(x + 1, y + 1, outline ? rgba(70, 70, 70, 200) : rgba(120, 120, 120, 110));
                }
            }
        }
        return img;
    }

    static void paste(BufferedImage dst, BufferedImage src, int ox, int oy) {
        for (int y = 0; y < src.getHeight(); y++) {
            for (int x = 0; x < src.getWidth(); x++) {
                int col = src.getRGB(x, y);
                if ((col >>> 24) != 0) {
                    set(dst, ox + x, oy + y, col);
                }
            }
        }
    }

    static void set(BufferedImage img, int x, int y, int col) {
        if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) {
            img.setRGB(x, y, col);
        }
    }

    static int rgb(int r, int g, int b) {
        return rgba(r, g, b, 255);
    }

    static int rgba(int r, int g, int b, int a) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static void save(BufferedImage img, File file) throws Exception {
        file.getParentFile().mkdirs();
        ImageIO.write(img, "png", file);
    }
}
