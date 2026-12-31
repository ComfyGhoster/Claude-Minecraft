import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

// GENERADOR DE TEXTURAS de Comfy's Atlas (pixel art hecho con código, sin copiar nada de otros mods).
// Se ejecuta desde la carpeta comfys-atlas con:   java herramientas/GenerarTexturas.java
// (Java 21 puede ejecutar un archivo .java suelto sin compilarlo antes). Escribe los PNG en src/main/resources/assets/comfysatlas/textures
public class GenerarTexturas {
    static final String OUT = "src/main/resources/assets/comfysatlas/textures/";

    // Paleta: cuero, latón, pergamino y tinta
    static final int LEATHER = 0xFF6B3F22, LEATHER_D = 0xFF4A2914, LEATHER_DD = 0xFF331B0C, LEATHER_L = 0xFF86532E, STITCH = 0xFFC9A76B;
    static final int BRASS = 0xFFC89B3C, BRASS_L = 0xFFF0D27A, BRASS_D = 0xFF7A5A1E;
    static final int PAPER = 0xFFEAD9B0, PAPER_L = 0xFFF3E6C4, PAPER_D = 0xFFD8C291, PAPER_DD = 0xFFC2A974;
    static final int INK = 0xFF3B2A1A, INK_L = 0xFF6E5435, RED = 0xFFA8322A, RED_D = 0xFF6E1C17, RED_L = 0xFFD0574A;
    static final int GREEN = 0xFF5E7F35, GREEN_D = 0xFF3D5522, GREEN_L = 0xFF86A84E, WOOD = 0xFF7A5232, WOOD_D = 0xFF4F331C, WOOD_L = 0xFFA3764A;

    public static void main(String[] args) throws Exception {
        new File(OUT + "item").mkdirs();
        new File(OUT + "gui").mkdirs();
        new File(OUT + "entity").mkdirs();
        item();
        paper();
        leather();
        corners();
        ribbon();
        branch();
        seal();
        quill();
        flourish();
        icons();
        toast();
        bookModel();
        System.out.println("Texturas escritas en " + new File(OUT).getAbsolutePath());
    }

    // ---------- utilidades ----------
    static int hash(int x, int y, int s) {
        int h = x * 374761393 + y * 668265263 + s * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }

    static float noise(int x, int y, int s) {
        return (hash(x, y, s) & 0xFFFF) / 65535f;
    }

    static int shade(int c, float f) {
        int a = c >>> 24, r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        r = clamp((int) (r * f));
        g = clamp((int) (g * f));
        b = clamp((int) (b * f));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static int mix(int c1, int c2, float t) {
        int a = (int) ((c1 >>> 24) * (1 - t) + (c2 >>> 24) * t);
        int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static int alpha(int c, int a) {
        return (a << 24) | (c & 0xFFFFFF);
    }

    static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    static void px(BufferedImage im, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < im.getWidth() && y < im.getHeight()) {
            im.setRGB(x, y, c);
        }
    }

    static void rect(BufferedImage im, int x, int y, int w, int h, int c) {
        for (int j = y; j < y + h; j++) {
            for (int i = x; i < x + w; i++) {
                px(im, i, j, c);
            }
        }
    }

    static void line(BufferedImage im, int x0, int y0, int x1, int y1, int c) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            px(im, x0, y0, c);
            if (x0 == x1 && y0 == y1) {
                break;
            }
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    static void disc(BufferedImage im, float cx, float cy, float r, int c) {
        for (int y = (int) (cy - r - 1); y <= cy + r + 1; y++) {
            for (int x = (int) (cx - r - 1); x <= cx + r + 1; x++) {
                float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
                if (dx * dx + dy * dy <= r * r) {
                    px(im, x, y, c);
                }
            }
        }
    }

    static int get(BufferedImage im, int x, int y) {
        if (x < 0 || y < 0 || x >= im.getWidth() || y >= im.getHeight()) {
            return 0;
        }
        return im.getRGB(x, y);
    }

    // Contorno oscuro de 1 px alrededor de lo pintado (pixel art legible)
    static void outline(BufferedImage im, int c) {
        BufferedImage copy = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_INT_ARGB);
        copy.setData(im.getData());
        for (int y = 0; y < im.getHeight(); y++) {
            for (int x = 0; x < im.getWidth(); x++) {
                if ((get(copy, x, y) >>> 24) == 0 && ((get(copy, x + 1, y) >>> 24) > 0 || (get(copy, x - 1, y) >>> 24) > 0
                        || (get(copy, x, y + 1) >>> 24) > 0 || (get(copy, x, y - 1) >>> 24) > 0)) {
                    im.setRGB(x, y, c);
                }
            }
        }
    }

    static BufferedImage img(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    static void save(BufferedImage im, String path) throws Exception {
        ImageIO.write(im, "png", new File(OUT + path));
    }

    // ---------- el objeto: un libro de cuero con una rosa de los vientos de latón ----------
    static void item() throws Exception {
        BufferedImage im = img(16, 16);
        // Tapa (x 3..13, y 1..14), lomo a la izquierda (x 2..3), hojas asomando a la derecha
        rect(im, 4, 2, 9, 12, LEATHER);
        for (int y = 2; y < 14; y++) {
            for (int x = 4; x < 13; x++) {
                if (noise(x, y, 1) > 0.78f) {
                    px(im, x, y, LEATHER_L);
                } else if (noise(x, y, 2) > 0.85f) {
                    px(im, x, y, LEATHER_D);
                }
            }
        }
        rect(im, 2, 2, 2, 12, LEATHER_D);
        rect(im, 2, 4, 2, 1, BRASS_D);
        rect(im, 2, 11, 2, 1, BRASS_D);
        // Hojas (borde derecho y de abajo)
        rect(im, 13, 3, 1, 11, PAPER);
        px(im, 13, 5, PAPER_D);
        px(im, 13, 8, PAPER_D);
        px(im, 13, 11, PAPER_D);
        rect(im, 4, 14, 9, 1, PAPER_D);
        // Costura dorada
        for (int x = 5; x < 12; x += 2) {
            px(im, x, 3, STITCH);
            px(im, x, 12, STITCH);
        }
        // Rosa de los vientos (centro 8,7.5)
        int cx = 8, cy = 7;
        px(im, cx, cy - 3, RED_L);
        px(im, cx, cy - 2, RED);
        px(im, cx, cy + 2, BRASS);
        px(im, cx, cy + 3, BRASS_D);
        px(im, cx - 2, cy, BRASS);
        px(im, cx - 3, cy, BRASS_D);
        px(im, cx + 2, cy, BRASS);
        px(im, cx + 3, cy, BRASS_D);
        px(im, cx - 1, cy, BRASS_L);
        px(im, cx + 1, cy, BRASS);
        px(im, cx, cy - 1, BRASS_L);
        px(im, cx, cy + 1, BRASS);
        px(im, cx, cy, 0xFFFFF4C0);
        px(im, cx - 1, cy - 1, BRASS_D);
        px(im, cx + 1, cy + 1, BRASS_D);
        px(im, cx + 1, cy - 1, BRASS_D);
        px(im, cx - 1, cy + 1, BRASS_D);
        // Esquinas de latón
        px(im, 12, 2, BRASS_L);
        px(im, 12, 13, BRASS);
        px(im, 4, 2, BRASS);
        px(im, 4, 13, BRASS_D);
        outline(im, LEATHER_DD);
        save(im, "item/atlas.png");
    }

    // ---------- pergamino (se repite en mosaico) ----------
    static void paper() throws Exception {
        BufferedImage im = img(64, 64);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                // Ruido suave (de 3 escalas) que se repite sin cortes cada 64 px
                float n = 0;
                n += smooth(x, y, 16, 3) * 0.5f;
                n += smooth(x, y, 8, 4) * 0.3f;
                n += noise(x, y, 5) * 0.2f;
                int c = mix(PAPER_D, PAPER_L, n);
                if (noise(x, y, 9) > 0.985f) {
                    c = PAPER_DD;
                }
                // Fibras horizontales muy finas
                if (noise(x / 5, y, 11) > 0.93f) {
                    c = shade(c, 0.96f);
                }
                im.setRGB(x, y, c);
            }
        }
        save(im, "gui/paper.png");
    }

    // Ruido "suave" que se repite cada 64 px (interpolación entre puntos de una rejilla)
    static float smooth(int x, int y, int cell, int s) {
        int n = 64 / cell;
        int gx = x / cell, gy = y / cell;
        float fx = (x % cell) / (float) cell, fy = (y % cell) / (float) cell;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = noise(gx % n, gy % n, s), b = noise((gx + 1) % n, gy % n, s);
        float c = noise(gx % n, (gy + 1) % n, s), d = noise((gx + 1) % n, (gy + 1) % n, s);
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy;
    }

    // ---------- cuero de la tapa (mosaico) ----------
    static void leather() throws Exception {
        BufferedImage im = img(64, 64);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                float n = smooth(x, y, 16, 21) * 0.45f + smooth(x, y, 4, 22) * 0.35f + noise(x, y, 23) * 0.2f;
                int c = mix(LEATHER_D, LEATHER_L, n);
                // Poros del cuero
                if (noise(x, y, 24) > 0.94f) {
                    c = shade(c, 0.8f);
                }
                im.setRGB(x, y, c);
            }
        }
        save(im, "gui/leather.png");
    }

    // ---------- esquinas de latón (4 cuartos de 16x16: arriba-izq, arriba-der, abajo-izq, abajo-der) ----------
    static void corners() throws Exception {
        BufferedImage base = img(16, 16);
        // Una escuadra con una curva y un remache
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                boolean in = (x < 5 || y < 5) && x + y < 22 && x < 15 && y < 15;
                if (x >= 5 && y >= 5) {
                    float dx = x - 5, dy = y - 5;
                    in = dx * dx + dy * dy < 9;
                }
                if (in) {
                    float t = (x + y) / 30f;
                    int c = mix(BRASS_L, BRASS_D, t);
                    if (noise(x, y, 31) > 0.9f) {
                        c = shade(c, 0.9f);
                    }
                    base.setRGB(x, y, c);
                }
            }
        }
        disc(base, 3.5f, 3.5f, 1.6f, BRASS_D);
        px(base, 3, 3, BRASS_L);
        outline(base, 0xFF4A3410);
        BufferedImage im = img(32, 32);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int c = base.getRGB(x, y);
                im.setRGB(x, y, c);
                im.setRGB(31 - x, y, c);
                im.setRGB(x, 31 - y, c);
                im.setRGB(31 - x, 31 - y, c);
            }
        }
        save(im, "gui/corners.png");
    }

    // ---------- marcapáginas de tela (gris, se tiñe al dibujarlo): 64x16 con la punta en V a la derecha ----------
    static void ribbon() throws Exception {
        BufferedImage im = img(64, 16);
        for (int y = 1; y < 15; y++) {
            for (int x = 0; x < 64; x++) {
                int notch = Math.abs(y - 7) < 1 ? 7 : 7 - Math.abs(y - 7) / 1;
                int end = 63 - Math.max(0, 6 - Math.abs(y - 7));
                if (x > end) {
                    continue;
                }
                float v = 0.82f + 0.18f * (float) Math.sin((y - 1) / 13.0 * Math.PI);
                // Tejido: líneas finas
                if ((x + y) % 3 == 0) {
                    v *= 0.94f;
                }
                if (y == 2 || y == 13) {
                    v *= 0.85f;
                }
                int g = clamp((int) (235 * v));
                im.setRGB(x, y, 0xFF000000 | (g << 16) | (g << 8) | g);
            }
        }
        // Costura clara a lo largo
        for (int x = 1; x < 54; x += 3) {
            px(im, x, 3, 0xFFFFFFFF);
            px(im, x, 12, 0xFFFFFFFF);
        }
        outline(im, 0xFF505050);
        save(im, "gui/ribbon.png");
    }

    // ---------- adornos de las esquinas de las páginas ----------
    // Una rama con hojas que sale de la esquina (arriba-izquierda; se voltea al dibujarla)
    static void branch() throws Exception {
        BufferedImage im = img(48, 48);
        // Rama curva
        float px0 = 0, py0 = 2;
        for (int i = 0; i <= 40; i++) {
            float t = i / 40f;
            float x = t * 42, y = 2 + t * t * 26 + (float) Math.sin(t * 3) * 3;
            disc(im, x, y, Math.max(0.6f, 1.6f - t * 1.2f), mix(WOOD_D, WOOD, t));
            // Hojas cada cierto tramo, alternando a un lado y a otro
            if (i % 7 == 3) {
                boolean up = (i / 7) % 2 == 0;
                leaf(im, x, y, up ? -0.9f : 1.9f, 6 - t * 2);
            }
            px0 = x;
            py0 = y;
        }
        leaf(im, px0, py0, 0.4f, 5);
        // Bayas
        disc(im, 18, 20, 1.6f, RED);
        px(im, 17, 19, RED_L);
        disc(im, 21, 22, 1.4f, RED_D);
        outline(im, 0xFF2E2414);
        save(im, "gui/deco_branch.png");
    }

    static void leaf(BufferedImage im, float x, float y, float ang, float len) {
        float dx = (float) Math.cos(ang), dy = (float) Math.sin(ang);
        for (float s = 0; s <= len; s += 0.5f) {
            float w = (float) Math.sin(s / len * Math.PI) * len * 0.33f;
            float cx = x + dx * s, cy = y + dy * s;
            for (float k = -w; k <= w; k += 0.5f) {
                int c = k < 0 ? GREEN_L : GREEN;
                if (Math.abs(k) < 0.4f) {
                    c = GREEN_D;
                }
                px(im, Math.round(cx - dy * k), Math.round(cy + dx * k), c);
            }
        }
    }

    // Un sello de lacre rojo con una estrella de cuatro puntas
    static void seal() throws Exception {
        BufferedImage im = img(24, 24);
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 24; x++) {
                float dx = x + 0.5f - 12, dy = y + 0.5f - 12;
                float ang = (float) Math.atan2(dy, dx);
                float r = 9.5f + (float) Math.sin(ang * 7) * 0.9f + noise(x, y, 41) * 0.6f;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < r) {
                    float light = 1.1f - (dx + dy) / 30f;
                    int c = shade(RED, light);
                    if (d > r - 1.5f) {
                        c = shade(RED_D, 1.05f);
                    }
                    if (d < 6.5f && d > 5.5f) {
                        c = RED_D;
                    }
                    im.setRGB(x, y, c);
                }
            }
        }
        // Estrella (rosa de los vientos) en relieve
        for (int i = -4; i <= 4; i++) {
            int a = Math.abs(i);
            px(im, 12 + i, 12, a < 4 ? RED_L : RED);
            px(im, 12, 12 + i, a < 4 ? RED_L : RED);
        }
        px(im, 11, 11, RED_L);
        px(im, 13, 13, RED_D);
        px(im, 13, 11, RED_D);
        px(im, 11, 13, RED_L);
        outline(im, 0xFF3A0D0A);
        save(im, "gui/deco_seal.png");
    }

    // Una pluma de escribir, inclinada
    static void quill() throws Exception {
        BufferedImage im = img(24, 48);
        for (int i = 0; i < 44; i++) {
            float t = i / 44f;
            float x = 19 - t * 14, y = 2 + t * 42;
            // Barbas de la pluma (más anchas en el centro)
            float w = t < 0.75f ? (float) Math.sin(t / 0.75f * Math.PI) * 5.5f : 0;
            for (float k = -w; k <= w * 0.7f; k += 0.5f) {
                int c = k < 0 ? 0xFFF4F0E6 : 0xFFD9D3C4;
                if (noise(i, Math.round(k * 2), 51) > 0.8f) {
                    c = 0xFFBFB6A3;
                }
                px(im, Math.round(x + k * 0.85f), Math.round(y + k * 0.3f), c);
            }
            // Cañón
            px(im, Math.round(x), Math.round(y), t < 0.9f ? 0xFFB8AE98 : INK);
        }
        outline(im, 0xFF4A4034);
        save(im, "gui/deco_quill.png");
    }

    // Una línea de adorno (separador) dibujada a tinta: 96x7
    static void flourish() throws Exception {
        BufferedImage im = img(96, 7);
        for (int x = 6; x < 90; x++) {
            float d = Math.abs(x - 48) / 42f;
            px(im, x, 3, alpha(INK, (int) (255 * (1 - d * 0.7f))));
        }
        // Rombo central y volutas
        for (int i = -3; i <= 3; i++) {
            int h = 3 - Math.abs(i);
            for (int j = -h; j <= h; j++) {
                px(im, 48 + i, 3 + j, Math.abs(j) == h ? INK : RED_D);
            }
        }
        for (int s = -1; s <= 1; s += 2) {
            int bx = 48 + s * 9;
            px(im, bx, 2, INK);
            px(im, bx + s, 1, INK);
            px(im, bx + 2 * s, 1, INK);
            px(im, bx + 3 * s, 2, INK);
            px(im, bx, 4, INK);
            px(im, bx + s, 5, INK);
            px(im, bx + 2 * s, 5, INK);
            px(im, bx + 3 * s, 4, INK);
            disc(im, s < 0 ? 5 : 90, 3, 1.5f, INK);
        }
        save(im, "gui/flourish.png");
    }

    // ---------- iconos pequeños (64x64) ----------
    static void icons() throws Exception {
        BufferedImage im = img(64, 64);
        // (0,0) casilla vacía 9x9 y (9,0) casilla marcada: dibujadas a tinta
        box(im, 0, 0);
        box(im, 9, 0);
        line(im, 11, 4, 13, 6, RED_D);
        line(im, 13, 6, 17, 1, RED_D);
        line(im, 11, 5, 13, 7, RED);
        line(im, 13, 7, 17, 2, RED);
        // (18,0) lupa 9x9
        disc(im, 21.5f, 3.5f, 3, INK);
        disc(im, 21.5f, 3.5f, 2, 0x00000000);
        line(im, 24, 6, 26, 8, INK);
        // (27,0) flecha plegada ▸ y (34,0) desplegada ▾ (7x7)
        for (int i = 0; i < 4; i++) {
            line(im, 29 + i, i, 29 + i, 6 - i, INK);
        }
        for (int i = 0; i < 4; i++) {
            line(im, 34 + i, 2 + i, 40 - i, 2 + i, INK);
        }
        // (0,16) marco de madera para recompensas 22x22
        for (int y = 0; y < 22; y++) {
            for (int x = 0; x < 22; x++) {
                boolean edge = x < 3 || y < 3 || x > 18 || y > 18;
                if (edge) {
                    int c = mix(WOOD_L, WOOD_D, (x + y) / 44f);
                    if (noise(x, y, 61) > 0.8f) {
                        c = shade(c, 0.85f);
                    }
                    px(im, x, 16 + y, c);
                } else {
                    px(im, x, 16 + y, alpha(PAPER_DD, 120));
                }
            }
        }
        rect(im, 0, 16, 22, 1, WOOD_D);
        rect(im, 0, 37, 22, 1, WOOD_D);
        rect(im, 0, 16, 1, 22, WOOD_D);
        rect(im, 21, 16, 1, 22, WOOD_D);
        px(im, 1, 17, BRASS_L);
        px(im, 20, 17, BRASS_L);
        px(im, 1, 36, BRASS);
        px(im, 20, 36, BRASS);
        // (24,16) orbe de experiencia 16x16 (verde, con brillo)
        disc(im, 32, 24, 6, 0xFF2F6B1A);
        disc(im, 32, 24, 5, 0xFF6FCB2E);
        disc(im, 31, 23, 3, 0xFFB8F05A);
        px(im, 30, 21, 0xFFFFFFFF);
        px(im, 29, 22, 0xFFEFFFD0);
        // (0,40) flecha del jugador 16x16 (apunta hacia arriba = adonde mira)
        for (int y = 0; y < 14; y++) {
            int half = y / 2;
            for (int x = -half; x <= half; x++) {
                int yy = 41 + y;
                if (y > 9 && Math.abs(x) < (y - 9) * 2) {
                    continue;
                }
                px(im, 8 + x, yy, x < 0 ? RED_L : RED);
            }
        }
        outlineRegion(im, 0, 40, 16, 16, 0xFF2A0A06);
        // (16,40) marcador de misión: una banderita
        line(im, 20, 42, 20, 55, INK);
        line(im, 21, 42, 21, 55, INK_L);
        for (int y = 0; y < 6; y++) {
            for (int x = 0; x < 8 - Math.abs(y - 3); x++) {
                px(im, 22 + x, 42 + y, y < 3 ? 0xFFE0B43A : 0xFFB8892A);
            }
        }
        outlineRegion(im, 16, 40, 16, 16, 0xFF2A1A08);
        // (32,40) calavera pequeña (punto de muerte)
        disc(im, 40, 46, 5, 0xFFEDE6D6);
        rect(im, 37, 50, 7, 3, 0xFFEDE6D6);
        rect(im, 37, 46, 2, 2, INK);
        rect(im, 41, 46, 2, 2, INK);
        px(im, 40, 49, INK);
        px(im, 38, 52, INK);
        px(im, 40, 52, INK);
        px(im, 42, 52, INK);
        outlineRegion(im, 32, 40, 16, 16, 0xFF2A2218);
        // (48,40) chincheta (marca del jugador)
        disc(im, 56, 45, 4, 0xFF3F6FB0);
        disc(im, 55, 44, 2, 0xFF8AB4E8);
        line(im, 56, 49, 56, 54, 0xFF7A7A7A);
        outlineRegion(im, 48, 40, 16, 16, 0xFF141E30);
        save(im, "gui/icons.png");
    }

    static void box(BufferedImage im, int x, int y) {
        for (int i = 0; i < 9; i++) {
            px(im, x + i, y, INK);
            px(im, x + i, y + 8, INK);
            px(im, x, y + i, INK);
            px(im, x + 8, y + i, INK);
        }
        rect(im, x + 1, y + 1, 7, 7, alpha(PAPER_L, 200));
        px(im, x, y, alpha(INK, 120));
        px(im, x + 8, y + 8, alpha(INK, 160));
    }

    static void outlineRegion(BufferedImage im, int rx, int ry, int w, int h, int c) {
        BufferedImage sub = img(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                sub.setRGB(x, y, im.getRGB(rx + x, ry + y));
            }
        }
        outline(sub, c);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                im.setRGB(rx + x, ry + y, sub.getRGB(x, y));
            }
        }
    }

    // ---------- fondo del aviso (toast): una hoja de pergamino con borde de cuero, 160x32 ----------
    static void toast() throws Exception {
        BufferedImage im = img(160, 32);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 160; x++) {
                boolean border = x < 3 || y < 3 || x > 156 || y > 28;
                int c;
                if (border) {
                    c = mix(LEATHER_L, LEATHER_D, noise(x, y, 71) * 0.6f + (y > 16 ? 0.3f : 0));
                } else {
                    float n = smooth(x % 64, y, 8, 72) * 0.6f + noise(x, y, 73) * 0.4f;
                    c = mix(PAPER_D, PAPER_L, n);
                    // Viñeteado suave
                    float ex = Math.min(x - 3, 156 - x) / 12f, ey = Math.min(y - 3, 28 - y) / 6f;
                    float v = Math.min(1, Math.min(ex, ey));
                    c = mix(PAPER_DD, c, 0.5f + v * 0.5f);
                }
                im.setRGB(x, y, c);
            }
        }
        for (int x = 4; x < 156; x += 3) {
            px(im, x, 1, STITCH);
            px(im, x, 30, STITCH);
        }
        // Esquinas redondeadas
        int[][] cut = { { 0, 0 }, { 159, 0 }, { 0, 31 }, { 159, 31 } };
        for (int[] k : cut) {
            px(im, k[0], k[1], 0);
        }
        save(im, "gui/toast.png");
    }

    // ---------- textura del libro 3D (en la mano): 64x32 ----------
    // (0,0)-(32,32): cuero de la tapa con costura y esquinas; (32,0)-(64,8): el canto de las hojas; (32,8)-(48,24): el lomo
    static void bookModel() throws Exception {
        BufferedImage im = img(64, 32);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                float n = smooth(x, y, 8, 81) * 0.5f + noise(x, y, 82) * 0.5f;
                im.setRGB(x, y, mix(LEATHER_D, LEATHER_L, n * 0.8f));
            }
        }
        for (int i = 2; i < 30; i += 2) {
            px(im, i, 2, STITCH);
            px(im, i, 29, STITCH);
            px(im, 2, i, STITCH);
            px(im, 29, i, STITCH);
        }
        rect(im, 0, 0, 3, 3, BRASS);
        rect(im, 29, 0, 3, 3, BRASS);
        rect(im, 0, 29, 3, 3, BRASS_D);
        rect(im, 29, 29, 3, 3, BRASS_D);
        // Rosa de los vientos en el centro de la tapa
        for (int i = -5; i <= 5; i++) {
            px(im, 16 + i, 16, Math.abs(i) < 2 ? BRASS_L : BRASS);
            px(im, 16, 16 + i, i < -2 ? RED : (Math.abs(i) < 2 ? BRASS_L : BRASS));
        }
        // Canto de las hojas (líneas finas)
        for (int y = 0; y < 8; y++) {
            for (int x = 32; x < 64; x++) {
                im.setRGB(x, y, (y % 2 == 0) ? PAPER : PAPER_D);
            }
        }
        // Lomo
        for (int y = 8; y < 24; y++) {
            for (int x = 32; x < 48; x++) {
                int c = mix(LEATHER_DD, LEATHER_D, noise(x, y, 83));
                if (y == 11 || y == 20) {
                    c = BRASS_D;
                }
                im.setRGB(x, y, c);
            }
        }
        save(im, "entity/book_model.png");
    }
}
