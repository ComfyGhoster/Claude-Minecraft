import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

import javax.imageio.ImageIO;

// Pinta la textura de las partes de ciervo del Elfo (textures/entity/elf_deer.png, 64x64): patas con pelo, pezuñas, mechones de pelo,
// cuernos, cola, cinturón y los dos paños del taparrabos. Las zonas siguen el reparto de cubos de client/ElfDeer.java (texOffs).
// Uso, desde comfys-tales:  java herramientas/GenerarCiervo.java
public class GenerarCiervo {
    static final int FUR = 0x9C6640;
    static final int FUR_DARK = 0x744A2C;
    static final int FUR_LIGHT = 0xA9764F;
    static final int CREAM = 0xE7D4B2;
    static final int WHITE = 0xF3EFE6;
    static final int HOOF = 0x2E2622;
    static final int HOOF_LIGHT = 0x4C4039;
    static final int HOOF_CLEFT = 0x15100D;
    static final int ANTLER = 0xCDB58C;
    static final int ANTLER_DARK = 0x9C8360;
    static final int ANTLER_TIP = 0xF0E5CB;
    static final int LEATHER = 0x5B3A22;
    static final int LEATHER_DARK = 0x40281A;
    static final int STITCH = 0xC9A46A;
    static final int BUCKLE = 0xB7B6A4;
    static final int CLOTH = 0x3F6234;
    static final int CLOTH_DARK = 0x2C4626;
    static final int CLOTH_LIGHT = 0x557A44;

    static BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
    static Random random = new Random(1234);

    public static void main(String[] args) throws Exception {
        // Muslo (5x7x5 en 0,0), caña (3x4x3 en 0,12), mechón sobre la pezuña (4x1x4 en 0,19), pezuña (4x2x4 en 0,24)
        fur(0, 0, 20, 12, FUR, 0.0);
        // El anca (5x5x6 en 0,48), la parte baja del muslo (5x3x5 en 22,48) y el corvejón (4x1x4 en 42,48)
        fur(0, 48, 22, 11, FUR, 0.03);
        fur(22, 48, 20, 8, FUR, 0.0);
        fur(42, 48, 16, 5, FUR_DARK, 0.0);
        lighter(5, 5, 5, 7, 0.12); // la cara de delante del muslo, algo más clara
        fur(0, 12, 12, 7, FUR_DARK, 0.0);
        fur(0, 19, 16, 5, CREAM, 0.0);
        hoof(0, 24);
        // Mechones de pelo (láminas): detrás del muslo (5x8 en 20,0, dos caras) y en el costado (5x8 en 30,5, dos caras)
        fringe(20, 0, 5, 8);
        fringe(25, 0, 5, 8);
        fringe(30, 5, 5, 8);
        fringe(35, 5, 5, 8);
        // Cuernos en espiral: seis segmentos (ver ElfDeer.HORN_SEGMENTS), de la base clara a la punta oscura, con anillos
        horn(0, 40, 12, 6, 0.0);
        horn(12, 40, 12, 6, 0.2);
        horn(24, 40, 8, 5, 0.42);
        horn(32, 40, 8, 4, 0.6);
        horn(40, 40, 4, 3, 0.8);
        horn(44, 40, 4, 3, 1.0);
        // Cola pequeña de conejo (ElfTail), acabada en punta: base 3x3x2 (40,0), centro 2x2x2 (52,0) y la puntita 1x1x2 (40,8). Marrón por
        // encima y blanca por debajo; la punta, clara
        fur(40, 0, 12, 5, FUR, 0.0);
        fur(43, 2, 3, 3, WHITE, 0.0);
        fur(52, 0, 8, 4, FUR, 0.04);
        fur(54, 2, 2, 2, WHITE, 0.0);
        fur(40, 8, 4, 3, CREAM, 0.0);
        // Cinturón (9x2x5 en 0,32) con su costura y la hebilla delante
        belt(0, 32, 28, 7);
        // Paños del taparrabos: delante (12x18 en 32,16) y detrás (12x18 en 48,16)
        cloth(32, 16, 12, 18, true);
        cloth(48, 16, 12, 18, false);
        File out = new File("src/main/resources/assets/comfystales/textures/entity/elf_deer.png");
        ImageIO.write(img, "png", out);
        System.out.println("ok " + out.getAbsolutePath());
    }

    static void set(int x, int y, int rgb) {
        img.setRGB(x, y, 0xFF000000 | rgb);
    }

    static int shade(int rgb, double amount) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        if (amount >= 0) {
            r += (int) ((255 - r) * amount);
            g += (int) ((255 - g) * amount);
            b += (int) ((255 - b) * amount);
        } else {
            r = (int) (r * (1 + amount));
            g = (int) (g * (1 + amount));
            b = (int) (b * (1 + amount));
        }
        return (Math.max(0, Math.min(255, r)) << 16) | (Math.max(0, Math.min(255, g)) << 8) | Math.max(0, Math.min(255, b));
    }

    // Pelo: color base con mechas verticales (cada columna su tono, que va cambiando cada 2-3 filas) y algo de ruido
    static void fur(int u, int v, int w, int h, int base, double extra) {
        for (int x = u; x < u + w; x++) {
            double column = (random.nextDouble() - 0.5) * 0.16;
            for (int y = v; y < v + h; y++) {
                if ((y - v) % (2 + random.nextInt(2)) == 0) {
                    column = (random.nextDouble() - 0.5) * 0.16;
                }
                double noise = (random.nextDouble() - 0.5) * 0.08;
                set(x, y, shade(base, column + noise + extra));
            }
        }
    }

    static void lighter(int u, int v, int w, int h, double amount) {
        for (int x = u; x < u + w; x++) {
            for (int y = v; y < v + h; y++) {
                set(x, y, shade(img.getRGB(x, y) & 0xFFFFFF, amount));
            }
        }
    }

    // Pezuña: casco oscuro con brillo arriba y la hendidura en medio de cada cara
    static void hoof(int u, int v) {
        for (int x = u; x < u + 16; x++) {
            for (int y = v; y < v + 6; y++) {
                int c = HOOF;
                if (y == v + 4) {
                    c = HOOF_LIGHT;
                }
                set(x, y, shade(c, (random.nextDouble() - 0.5) * 0.08));
            }
        }
        // Las cuatro caras de los lados (4 de ancho cada una, en la fila de abajo): la hendidura en el centro de la de delante y la de atrás
        for (int y = v + 4; y < v + 6; y++) {
            set(u + 4 + 2, y, HOOF_CLEFT);
            set(u + 12 + 2, y, HOOF_CLEFT);
        }
    }

    // Mechón de pelo: cuelga en puntas irregulares (abajo transparente a trozos)
    static void fringe(int u, int v, int w, int h) {
        for (int x = u; x < u + w; x++) {
            int length = h - random.nextInt(3) - ((x - u) % 2 == 0 ? 0 : 1);
            double column = (random.nextDouble() - 0.5) * 0.18;
            for (int y = v; y < v + h; y++) {
                if (y - v >= length) {
                    img.setRGB(x, y, 0);
                } else {
                    double toTip = (double) (y - v) / Math.max(1, length);
                    set(x, y, shade(FUR, column - 0.05 + toTip * 0.12 + (random.nextDouble() - 0.5) * 0.06));
                }
            }
        }
    }

    // Segmento de cuerno en espiral: de hueso claro (t = 0, la base) a casi negro (t = 1, la punta), con anillos (una fila más oscura
    // cada dos) como los cuernos de carnero
    static void horn(int u, int v, int w, int h, double t) {
        int light = 0xDCCBA6;
        int dark = 0x2B211B;
        int base = mix(light, dark, t);
        for (int x = u; x < u + w; x++) {
            for (int y = v; y < v + h; y++) {
                double ring = (y - v) % 2 == 0 ? -0.12 : 0.04;
                set(x, y, shade(base, ring + (random.nextDouble() - 0.5) * 0.06));
            }
        }
    }

    static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }

    // Cuerno: hueso con vetas oscuras y la punta más clara
    static void antler(int u, int v, int w, int h) {
        for (int x = u; x < u + w; x++) {
            for (int y = v; y < v + h; y++) {
                int c = y - v <= 1 ? ANTLER_TIP : (random.nextInt(4) == 0 ? ANTLER_DARK : ANTLER);
                set(x, y, shade(c, (random.nextDouble() - 0.5) * 0.06));
            }
        }
    }

    static void belt(int u, int v, int w, int h) {
        for (int x = u; x < u + w; x++) {
            for (int y = v; y < v + h; y++) {
                set(x, y, shade(LEATHER, (random.nextDouble() - 0.5) * 0.08));
            }
        }
        // Costura de puntos en la fila de en medio de las caras de los lados (que empiezan en v+5)
        for (int x = u; x < u + w; x += 2) {
            set(x, v + 5, STITCH);
        }
        for (int x = u; x < u + w; x++) {
            set(x, v + 6, LEATHER_DARK);
        }
        // Hebilla en el centro de la cara de delante (que va de u+5 a u+14)
        for (int y = v + 5; y < v + 7; y++) {
            set(u + 8, y, BUCKLE);
            set(u + 9, y, shade(BUCKLE, -0.25));
            set(u + 10, y, BUCKLE);
        }
    }

    // Paño de cuero suave: borde cosido arriba y a los lados, una hoja bordada en el de delante y el bajo deshilachado (transparente)
    static void cloth(int u, int v, int w, int h, boolean front) {
        for (int x = u; x < u + w; x++) {
            double column = (random.nextDouble() - 0.5) * 0.08;
            int frayed = h - 1 - random.nextInt(3);
            for (int y = v; y < v + h; y++) {
                int lx = x - u;
                int ly = y - v;
                if (ly > frayed) {
                    img.setRGB(x, y, 0);
                    continue;
                }
                int c = CLOTH;
                if (ly <= 1) {
                    c = CLOTH_DARK;
                } else if (lx == 0 || lx == w - 1) {
                    c = CLOTH_DARK;
                } else if (ly >= frayed - 1) {
                    c = CLOTH_LIGHT;
                }
                set(x, y, shade(c, column + (random.nextDouble() - 0.5) * 0.06));
                if (ly == 2 && lx % 2 == 1 && lx < w - 1) {
                    set(x, y, STITCH);
                }
            }
        }
        if (front) {
            // Una hoja bordada: tallo y dos mitades
            int cx = u + w / 2;
            int cy = v + 7;
            for (int i = 0; i < 5; i++) {
                set(cx, cy + i, 0xD9B45A);
            }
            for (int i = 1; i < 4; i++) {
                set(cx - 1, cy + i, 0xC9A04A);
                set(cx + 1, cy + i, 0xC9A04A);
            }
            set(cx - 2, cy + 2, 0xC9A04A);
            set(cx + 2, cy + 2, 0xC9A04A);
        }
    }
}
