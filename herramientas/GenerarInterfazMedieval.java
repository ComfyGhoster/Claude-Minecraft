import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import javax.imageio.ImageIO;

// Dibuja (pixel art, sin dependencias) la interfaz "medieval" de los mods Comfy's: el libro de recetas de Comfy's Workshop y los
// sprites del inventario, la barra rápida y el HUD de vida/aire de Comfy's HUD. Estilo: pergamino manchado con cubierta azul
// gastada, cuero cosido, marcos oscuros con bisel cálido y remates dorados. Se ejecuta desde la carpeta raíz del repositorio:
//
//     java herramientas/GenerarInterfazMedieval.java [carpeta-de-vista-previa]
//
// (con carpeta de vista previa guarda además cada imagen ampliada x4 para verla)
public class GenerarInterfazMedieval {
    private static final String PACK = "comfys-hud/src/main/resources/assets/comfyshud/textures/gui/sprites/";
    private static final String WORK = "comfys-workshop/src/main/resources/assets/comfysworkshop/textures/gui/";
    private static File preview;

    // Colores
    private static final int OUT = 0x120A05;       // contorno casi negro, cálido
    private static final int GOLD = 0xE9C873;
    private static final int GOLD_MID = 0xB8913C;
    private static final int GOLD_DARK = 0x7A5A22;

    public static void main(String[] args) throws IOException {
        if (args.length > 0) {
            preview = new File(args[0]);
            preview.mkdirs();
        }
        book();
        smallBook();
        workshopSlots();
        ribbons();
        tabs();
        packPanel();
        packSlots();
        packBars();
        air();
        hearts();
        System.out.println("Interfaz medieval generada");
    }

    // ================================================================ utilidades
    private static int rgb(int r, int g, int b) {
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static int shade(int c, double f) {
        return rgb((int) Math.round(((c >> 16) & 255) * f), (int) Math.round(((c >> 8) & 255) * f), (int) Math.round((c & 255) * f));
    }

    private static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return rgb(r, g, bl);
    }

    private static double hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    // Ruido suave (manchas): valor entre 0 y 1 que cambia despacio, cada "scale" píxeles
    private static double noise(double x, double y, double scale, int seed) {
        x /= scale;
        y /= scale;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        double a = hash(x0, y0, seed);
        double b = hash(x0 + 1, y0, seed);
        double c = hash(x0, y0 + 1, seed);
        double d = hash(x0 + 1, y0 + 1, seed);
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy;
    }

    private static BufferedImage image(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    private static void set(BufferedImage im, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < im.getWidth() && y < im.getHeight()) {
            // Los colores escritos como 0xRRGGBB no llevan alfa: se tratan como opacos (el 0 sigue siendo transparente)
            im.setRGB(x, y, (c >>> 24) == 0 && c != 0 ? c | 0xFF000000 : c);
        }
    }

    private static void rect(BufferedImage im, int x, int y, int w, int h, int c) {
        for (int j = y; j < y + h; j++) {
            for (int i = x; i < x + w; i++) {
                set(im, i, j, c);
            }
        }
    }

    // Contorno de 1 px alrededor de lo que no es transparente (en los píxeles de fuera... no: dentro del borde de la forma)
    private static void outline(BufferedImage im, int color) {
        int w = im.getWidth();
        int h = im.getHeight();
        boolean[][] edge = new boolean[w][h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((im.getRGB(x, y) >>> 24) == 0) {
                    continue;
                }
                edge[x][y] = opaque(im, x - 1, y) == false || opaque(im, x + 1, y) == false
                        || opaque(im, x, y - 1) == false || opaque(im, x, y + 1) == false;
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (edge[x][y]) {
                    im.setRGB(x, y, color | 0xFF000000);
                }
            }
        }
    }

    private static boolean opaque(BufferedImage im, int x, int y) {
        return x >= 0 && y >= 0 && x < im.getWidth() && y < im.getHeight() && (im.getRGB(x, y) >>> 24) != 0;
    }

    private static void save(BufferedImage im, String path, String name) throws IOException {
        File file = new File(path + name);
        file.getParentFile().mkdirs();
        ImageIO.write(im, "png", file);
        if (preview != null) {
            int k = 4;
            BufferedImage big = new BufferedImage(im.getWidth() * k, im.getHeight() * k, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < big.getHeight(); y++) {
                for (int x = 0; x < big.getWidth(); x++) {
                    big.setRGB(x, y, im.getRGB(x / k, y / k));
                }
            }
            ImageIO.write(big, "png", new File(preview, name));
        }
    }

    // ================================================================ el libro de recetas (de Comfy's Workshop)
    // Libro abierto, 360 x 232, visto desde arriba: la cubierta de cuero azul con filo dorado y remaches, dos hojas de pergamino CURVAS
    // (las esquinas de fuera redondeadas, el borde de fuera abombado y los de arriba y abajo hundidos hacia el lomo), con el grosor de
    // las páginas (la pila de hojas, en líneas) abajo y por fuera, el hueco del lomo con sombra, un marcapáginas rojo que cuelga y una
    // correa de cuero a la izquierda. El pergamino lleva manchas y el borde roto. Hoja izquierda: de x 16 a 175; derecha: de 185 a 344
    private static final int BOOK_W = 360;
    private static final int BOOK_H = 232;
    private static final int SPINE = 180;
    private static final int PAGE_TOP = 12;
    private static final int PAGE_BOTTOM = BOOK_H - 30;

    private static double hollow(int x) {
        double u = Math.min(1.0, Math.abs(SPINE - x) / 164.0);
        return (1.0 - u) * (1.0 - u);
    }

    private static double pageTopAt(int x) {
        return PAGE_TOP + 6.0 * hollow(x);
    }

    private static double pageBottomAt(int x) {
        return PAGE_BOTTOM - 6.0 * hollow(x);
    }

    private static double pageOuterAt(int y, boolean left) {
        double t = Math.max(0.0, Math.min(1.0, (y - PAGE_TOP) / (double) (PAGE_BOTTOM - PAGE_TOP)));
        double bulge = 3.0 * Math.sin(Math.PI * t);
        return left ? 17.0 - bulge : 343.0 + bulge;
    }

    // Distancia al borde de la hoja (0 = el borde mismo), o -1 si está fuera. Esquinas de fuera redondeadas (radio 9)
    private static int pageDist(int x, int y, boolean left, int shiftX, int shiftY) {
        x -= shiftX;
        y -= shiftY;
        double outer = pageOuterAt(y, left);
        double inner = left ? SPINE - 5 : SPINE + 5;
        if (left ? (x < outer || x > inner) : (x > outer || x < inner)) {
            return -1;
        }
        double top = pageTopAt(x);
        double bottom = pageBottomAt(x);
        if (y < top || y > bottom) {
            return -1;
        }
        double r = 9.0;
        double cx = left ? outer + r : outer - r;
        boolean cornerSide = left ? x < cx : x > cx;
        if (cornerSide && y < top + r && Math.hypot(x - cx, y - (top + r)) > r) {
            return -1;
        }
        if (cornerSide && y > bottom - r && Math.hypot(x - cx, y - (bottom - r)) > r) {
            return -1;
        }
        return (int) Math.min(Math.min(Math.abs(x - outer), Math.abs(x - inner)), Math.min(y - top, bottom - y));
    }

    // Distancia al borde de un rectángulo redondeado (0 = el borde), o -1 si está fuera
    private static int roundDist(int x, int y, int x0, int y0, int w, int h, int r) {
        if (x < x0 || y < y0 || x >= x0 + w || y >= y0 + h) {
            return -1;
        }
        int cx = Math.max(x0 + r, Math.min(x0 + w - 1 - r, x));
        int cy = Math.max(y0 + r, Math.min(y0 + h - 1 - r, y));
        double d = Math.hypot(x - cx, y - cy);
        if (d > r + 0.4) {
            return -1;
        }
        if (x < x0 + r || x > x0 + w - 1 - r) {
            if (y < y0 + r || y > y0 + h - 1 - r) {
                return (int) Math.max(0, Math.round(r - d));
            }
        }
        return Math.min(Math.min(x - x0, x0 + w - 1 - x), Math.min(y - y0, y0 + h - 1 - y));
    }

    private static void book() throws IOException {
        BufferedImage im = image(BOOK_W, BOOK_H);
        // ---- La cubierta: cuero azul con grano, filo dorado hundido y remaches en las esquinas
        for (int y = 0; y < BOOK_H; y++) {
            for (int x = 0; x < BOOK_W; x++) {
                int ed = roundDist(x, y, 1, 3, BOOK_W - 2, BOOK_H - 5, 18);
                if (ed < 0) {
                    continue;
                }
                double lit = 1.0 - (x / (double) BOOK_W * 0.45 + y / (double) BOOK_H * 0.55);
                int c = mix(0x3A2210, 0x7E4E26, 0.2 + 0.5 * lit + 0.25 * noise(x, y, 4, 1));
                if (hash(x, y, 2) > 0.9) {
                    c = shade(c, 0.88);
                }
                if (noise(x, y, 2.5, 8) > 0.8) {
                    c = mix(c, 0xB07A48, 0.3);
                }
                if (ed == 0) {
                    c = 0x1E1008;
                } else if (ed == 1) {
                    c = 0x9A6A3A;
                } else if (ed == 2) {
                    c = shade(c, 0.8);
                } else if (ed == 5) {
                    c = 0xD9B25A;
                } else if (ed == 6) {
                    c = 0x8A6A26;
                } else if (ed == 4) {
                    c = shade(c, 0.7);
                }
                set(im, x, y, c);
            }
        }
        // remaches dorados en las cuatro esquinas
        int[][] studs = { { 11, 14 }, { 348, 14 }, { 11, 217 }, { 348, 217 } };
        for (int[] p : studs) {
            for (int j = -3; j <= 3; j++) {
                for (int i = -3; i <= 3; i++) {
                    int d2 = i * i + j * j;
                    if (d2 <= 10) {
                        set(im, p[0] + i, p[1] + j, d2 > 7 ? 0x4A3410 : (i + j < -1 ? 0xFBE7A6 : i + j > 1 ? 0x8A6A26 : 0xD9B25A));
                    }
                }
            }
        }
        // ---- La pila de hojas (el grosor de las páginas): líneas hacia abajo y hacia fuera
        for (int pass = 0; pass < 2; pass++) {
            boolean left = pass == 0;
            for (int y = 0; y < BOOK_H; y++) {
                for (int x = 0; x < BOOK_W; x++) {
                    if (pageDist(x, y, left, 0, 0) >= 0) {
                        continue;
                    }
                    int found = 0;
                    for (int k = 1; k <= 6 && found == 0; k++) {
                        if (pageDist(x, y, left, 0, k) >= 0) {
                            found = k;
                        }
                    }
                    int side = 0;
                    for (int k = 1; k <= 3 && side == 0; k++) {
                        if (pageDist(x, y, left, left ? k : -k, 0) >= 0) {
                            side = k;
                        }
                    }
                    int above = 0;
                    for (int k = 1; k <= 3 && above == 0 && found == 0 && side == 0; k++) {
                        if (pageDist(x, y, left, 0, -k) >= 0) {
                            above = k;
                        }
                    }
                    int k = found > 0 ? found : side > 0 ? side : above;
                    if (k == 0) {
                        continue;
                    }
                    boolean outline = (found == 6) || (found == 0 && side == 3) || (found == 0 && side == 0 && above == 3);
                    int c = outline ? 0x4A331B : (k % 2 == 0 ? 0xE6D5A4 : 0xB89A62);
                    set(im, x, y, shade(c, 1.0 - 0.04 * k));
                }
            }
        }
        // ---- Las hojas de pergamino
        for (int y = 0; y < BOOK_H; y++) {
            for (int x = 0; x < BOOK_W; x++) {
                int edge = pageDist(x, y, true, 0, 0);
                if (edge < 0) {
                    edge = pageDist(x, y, false, 0, 0);
                }
                if (edge < 0) {
                    continue;
                }
                int pc = mix(0xF1E2B6, 0xE5CE98, noise(x, y, 14, 5) * 0.8);
                double pink = noise(x + 40, y, 20, 9);
                if (pink > 0.6) {
                    pc = mix(pc, 0xE4B6A0, Math.min(1.0, (pink - 0.6) * 3) * 0.5);
                }
                double dark = noise(x, y + 99, 9, 12);
                if (dark > 0.72) {
                    pc = mix(pc, 0xD6B87C, (dark - 0.72) * 2.2);
                }
                if (hash(x, y, 4) > 0.985) {
                    pc = shade(pc, 0.88);
                }
                // las hojas se curvan hacia el lomo: se oscurecen al acercarse, y algo abajo
                double toSpine = Math.abs(x - SPINE + 0.5);
                if (toSpine < 30) {
                    pc = mix(pc, 0xB08A52, Math.pow(1 - toSpine / 30.0, 1.6) * 0.8);
                }
                if (edge == 0) {
                    pc = 0x4A331B;
                } else if (edge == 1) {
                    pc = mix(pc, 0x9A7A48, 0.6);
                } else if (edge <= 3) {
                    pc = mix(pc, 0xC8A468, 0.4 * (4 - edge) / 3.0);
                }
                set(im, x, y, pc);
            }
        }
        // ---- El hueco del lomo: una sombra estrecha que se suaviza hacia las hojas (las hojas se hunden en él)
        for (int y = 8; y < BOOK_H - 24; y++) {
            double top = pageTopAt(SPINE) - 2;
            double bottom = pageBottomAt(SPINE) + 4;
            if (y < top || y > bottom) {
                continue;
            }
            for (int x = SPINE - 4; x <= SPINE + 4; x++) {
                double edgeFade = Math.min(1.0, Math.min(y - top, bottom - y) / 5.0);
                double across = Math.abs(x - SPINE + 0.5) / 4.5;
                int c = mix(0x24160A, 0x7A5A30, Math.pow(across, 1.5));
                set(im, x, y, mix(0x7A5A30, c, edgeFade));
            }
        }        // ---- El marcapáginas rojo: cuelga del lomo por la hoja derecha hasta pasar el borde de abajo
        for (int y = PAGE_BOTTOM - 70; y < BOOK_H - 4; y++) {
            int wave = (int) Math.round(1.2 * Math.sin(y * 0.18));
            int x0 = 191 + wave;
            int notch = y > BOOK_H - 14 ? (y - (BOOK_H - 14)) : 0;
            for (int i = 0; i < 9; i++) {
                int dx = i - 4;
                if (notch > 0 && Math.abs(dx) <= Math.max(0, notch - 1) && notch < 6) {
                    continue;
                }
                int c = i == 0 ? 0x7A1D14 : i == 1 ? 0xE05A48 : i == 8 ? 0x6A1810 : i == 7 ? 0x9A2A1E : 0xC0392B;
                if (i == 0 || i == 8) {
                    c = 0x5A140C;
                }
                set(im, x0 + i, y, c);
            }
        }
        // ---- La correa de cuero a la izquierda, con su hebilla
        for (int y = 98; y < 142; y++) {
            for (int x = 0; x < 14; x++) {
                if (x == 0 && (y < 100 || y > 139)) {
                    continue;
                }
                int c = mix(0xB5602A, 0xD27A38, noise(x, y, 4, 7));
                if (x == 0 || y == 98 || y == 141) {
                    c = 0x2A1206;
                } else if (x == 1 || y == 99) {
                    c = 0xE69A52;
                } else if (y >= 139) {
                    c = shade(c, 0.78);
                }
                set(im, x, y, c);
            }
        }
        for (int y = 102; y < 138; y += 2) {
            set(im, 4, y, 0x5A2A10);
        }
        for (int j = 0; j < 7; j++) {
            for (int i = 0; i < 6; i++) {
                set(im, 4 + i, 112 + j, j == 0 || j == 6 || i == 0 || i == 5 ? 0x4A3410 : (i < 3 ? 0xF3D88A : 0xB8913C));
            }
        }
        save(im, WORK, "book.png");
        modTabs();
    }

    // Las pestañas por mod, arriba (se pegan al borde de arriba del libro) y abajo (al de abajo): 26 x 28, normal a la izquierda y
    // elegida (más alta y clara) a la derecha. De cuero azul con filo dorado, redondeadas por fuera
    private static void modTabs() throws IOException {
        for (int pass = 0; pass < 2; pass++) {
            boolean top = pass == 0;
            BufferedImage im = image(52, 28);
            for (int sel = 0; sel < 2; sel++) {
                int height = sel == 1 ? 28 : 25;
                for (int y = 0; y < 28; y++) {
                    for (int x = 0; x < 26; x++) {
                        // "arriba": el redondeo mira hacia arriba; abajo, hacia abajo (se dibuja de arriba abajo y luego se vuelca)
                        int yy = 27 - y;
                        if (yy >= height) {
                            continue;
                        }
                        int ed = roundDist(x, yy, 0, 0, 26, height + 8, 6);
                        if (ed < 0) {
                            continue;
                        }
                        int c = mix(sel == 1 ? 0x7E4E26 : 0x5A3618, sel == 1 ? 0xA8764A : 0x7E4E26, 1.0 - yy / (double) height);
                        if (hash(x, yy, 3 + sel) > 0.9) {
                            c = shade(c, 0.9);
                        }
                        if (ed == 0) {
                            c = 0x1E1008;
                        } else if (ed == 1) {
                            c = sel == 1 ? 0xE9C873 : 0xB8913C;
                        } else if (ed == 2) {
                            c = sel == 1 ? 0xB8913C : shade(c, 0.8);
                        }
                        // el hueco para el icono (16 x 16): casilla oscura
                        if (x >= 5 && x < 21 && yy >= 6 && yy < 22 && sel == 0 || (sel == 1 && x >= 5 && x < 21 && yy >= 8 && yy < 24)) {
                            int dd = Math.min(Math.min(x - 5, 20 - x), Math.min(yy - (sel == 1 ? 8 : 6), (sel == 1 ? 23 : 21) - yy));
                            c = dd == 0 ? 0x1E1008 : mix(0x2A1A0C, 0x4A3018, 0.3);
                        }
                        int outY = top ? 27 - y : y;
                        set(im, sel * 26 + x, outY, c);
                    }
                }
            }
            save(im, WORK, top ? "modtab_top.png" : "modtab_bottom.png");
        }
    }
    // El libro pequeño del visor de recetas (tecla R): el libro grande reducido a la mitad (promedio de 2x2 píxeles), 196 x 128
    private static void smallBook() throws IOException {
        BufferedImage big = ImageIO.read(new File(WORK + "book.png"));
        int w = big.getWidth() / 2;
        int h = big.getHeight() / 2;
        BufferedImage im = image(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int a = 0;
                int r = 0;
                int g = 0;
                int b = 0;
                for (int j = 0; j < 2; j++) {
                    for (int i = 0; i < 2; i++) {
                        int c = big.getRGB(x * 2 + i, y * 2 + j);
                        int alpha = c >>> 24;
                        a += alpha;
                        r += ((c >> 16) & 255) * alpha;
                        g += ((c >> 8) & 255) * alpha;
                        b += (c & 255) * alpha;
                    }
                }
                if (a > 0) {
                    int alpha = Math.min(255, a / 4);
                    set(im, x, y, alpha << 24 | clamp(r / a) << 16 | clamp(g / a) << 8 | clamp(b / a));
                }
            }
        }
        save(im, WORK, "book_small.png");
    }

    // ================================================================ casillas, cintas y pestañas del libro
    // Casilla de 22x22 con marco oscuro y bisel; la elegida: un marco naranja con brillo, con el interior transparente
    private static BufferedImage slot(int n, int rimTop, int rimBottom, int inner) {
        BufferedImage im = image(n, n);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int c = mix(inner, shade(inner, 0.62), y / (double) n);
                if (x == 0 || y == 0 || x == n - 1 || y == n - 1) {
                    c = OUT | 0xFF000000;
                } else if (x == 1 || y == 1) {
                    c = rimTop;
                } else if (x == n - 2 || y == n - 2) {
                    c = rimBottom;
                } else if (x == 2 || y == 2) {
                    c = shade(c, 0.78);
                }
                set(im, x, y, c);
            }
        }
        // esquinas redondeadas
        set(im, 0, 0, 0);
        set(im, n - 1, 0, 0);
        set(im, 0, n - 1, 0);
        set(im, n - 1, n - 1, 0);
        return im;
    }

    private static BufferedImage slotSelected(int n) {
        BufferedImage im = image(n, n);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int d = Math.min(Math.min(x, y), Math.min(n - 1 - x, n - 1 - y));
                if (d == 0) {
                    set(im, x, y, 0xFF1A0E04);
                } else if (d == 1) {
                    set(im, x, y, 0xFFE0802A);
                } else if (d == 2) {
                    set(im, x, y, 0xFFF4A848);
                } else if (d == 3) {
                    set(im, x, y, 0x60E0802A);
                }
            }
        }
        return im;
    }

    private static void workshopSlots() throws IOException {
        save(slot(22, 0xFF5C4224, 0xFF0A0603, 0x3B2813), WORK, "slot.png");
        save(slot(18, 0xFF5C4224, 0xFF0A0603, 0x3B2813), WORK, "slot_small.png");
        save(slotSelected(22), WORK, "slot_selected.png");
    }

    // Cinta con las puntas en "cola de golondrina". Gris para los títulos, verde para el botón de fabricar
    private static BufferedImage ribbon(int w, int h, int light, int dark, int outline) {
        BufferedImage im = image(w, h);
        double hc = (h - 1) / 2.0;
        int notch = h / 3;
        for (int y = 0; y < h; y++) {
            int cut = (int) Math.round(notch * (1 - Math.abs(y - hc) / hc));
            for (int x = 0; x < w; x++) {
                if (x < cut || x >= w - cut) {
                    continue;
                }
                int c = mix(light, dark, y / (double) (h - 1));
                if (hash(x, y, 31) > 0.93) {
                    c = shade(c, 0.9);
                }
                set(im, x, y, c);
            }
        }
        outline(im, outline);
        // brillo de arriba
        for (int x = 0; x < w; x++) {
            if (opaque(im, x, 1) && im.getRGB(x, 1) != (outline | 0xFF000000)) {
                set(im, x, 1, mix(im.getRGB(x, 1), 0xFFFFFF, 0.22));
            }
        }
        return im;
    }

    private static void ribbons() throws IOException {
        save(ribbon(112, 20, 0x7A7A83, 0x45454D, 0x17171D), WORK, "ribbon_gray.png");
        BufferedImage green = ribbon(128, 22, 0x5C9A42, 0x2D5A26, 0x12260D);
        // Una hojita a cada lado
        int[][] leaf = { { 0, 1, 1, 0 }, { 1, 2, 2, 1 }, { 1, 2, 3, 1 }, { 0, 1, 1, 0 } };
        int[] leafColor = { 0, 0xFF1E4418, 0xFF7CC454, 0xFFB6EE84 };
        for (int j = 0; j < 4; j++) {
            for (int i = 0; i < 4; i++) {
                if (leaf[j][i] != 0) {
                    set(green, 9 + i, 9 + j, leafColor[leaf[j][i]]);
                    set(green, 128 - 13 + i, 9 + j, leafColor[leaf[j][i]]);
                }
            }
        }
        save(green, WORK, "ribbon_green.png");
    }

    // Marcadores de colores que asoman por el lado derecho del libro: 5 normales (28x24) y 5 elegidos, más largos (34x24)
    private static final int[] TAB_COLORS = { 0xF2C94C, 0x4F7BD0, 0x4FA84A, 0xD0463C, 0xC447A0 };

    private static void tab(BufferedImage im, int x0, int y0, int w, int h, int color) {
        double hc = (h - 1) / 2.0;
        BufferedImage t = image(w, h);
        for (int y = 0; y < h; y++) {
            int cut = (int) Math.round(4 * (1 - Math.abs(y - hc) / hc));
            for (int x = 0; x < w; x++) {
                if (x >= w - cut || (x == 0 && (y < 2 || y >= h - 2))) {
                    continue;
                }
                int c = mix(color, shade(color, 0.7), y / (double) (h - 1));
                if (y == 1) {
                    c = mix(color, 0xFFFFFF, 0.38);
                }
                if (hash(x, y, 55) > 0.9) {
                    c = shade(c, 0.92);
                }
                t.setRGB(x, y, c);
            }
        }
        outline(t, 0x2B1A0B);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((t.getRGB(x, y) >>> 24) != 0) {
                    im.setRGB(x0 + x, y0 + y, t.getRGB(x, y));
                }
            }
        }
    }

    private static void tabs() throws IOException {
        BufferedImage im = image(170, 48);
        for (int i = 0; i < 5; i++) {
            tab(im, i * 28, 0, 28, 24, TAB_COLORS[i]);
            tab(im, i * 34, 24, 34, 24, TAB_COLORS[i]);
        }
        save(im, WORK, "tabs.png");
    }

    // ================================================================ Comfy's HUD: inventario y barra rápida
    // Panel de 64x64 (9 trozos, borde de 16): madera oscura con un filo dorado y remaches en las esquinas. Los lados NO llevan
    // ruido a lo largo (se estiran): solo dependen de la distancia al borde
    private static void packPanel() throws IOException {
        int n = 64;
        BufferedImage im = image(n, n);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int e = Math.min(Math.min(x, y), Math.min(n - 1 - x, n - 1 - y));
                int c;
                if (e == 0) {
                    c = OUT;
                } else if (e == 1) {
                    c = 0x4A3622;
                } else if (e <= 5) {
                    c = mix(0x5A4026, 0x34230F, (e - 2) / 3.0);
                } else if (e == 6) {
                    c = GOLD_MID;
                } else if (e == 7) {
                    c = GOLD_DARK;
                } else if (e <= 9) {
                    c = 0x261A10;
                } else {
                    c = 0x17110C;
                }
                set(im, x, y, 0xFF000000 | c);
            }
        }
        // remaches de las cuatro esquinas
        int[][] corners = { { 8, 8 }, { n - 9, 8 }, { 8, n - 9 }, { n - 9, n - 9 } };
        for (int[] p : corners) {
            for (int j = -3; j <= 3; j++) {
                for (int i = -3; i <= 3; i++) {
                    int d2 = i * i + j * j;
                    if (d2 > 10) {
                        continue;
                    }
                    int c = d2 > 7 ? OUT : (i + j < -1 ? 0xF6DE9A : i + j > 1 ? GOLD_DARK : GOLD);
                    set(im, p[0] + i, p[1] + j, 0xFF000000 | c);
                }
            }
        }
        save(im, PACK, "panel.png");
    }

    private static void packSlots() throws IOException {
        save(slot(18, 0xFF5C4224, 0xFF0A0603, 0x33230F), PACK, "slot.png");
        // la de la barra rápida: biselado dorado
        save(slot(18, 0xFF9A7A3A, 0xFF241608, 0x2E1F0E), PACK, "slot_hotbar.png");
        // el resaltado al pasar el ratón: un velo claro con marco naranja
        BufferedImage hover = image(18, 18);
        for (int y = 0; y < 18; y++) {
            for (int x = 0; x < 18; x++) {
                int d = Math.min(Math.min(x, y), Math.min(17 - x, 17 - y));
                if (d == 0) {
                    set(hover, x, y, 0xFFE0802A);
                } else if (d == 1) {
                    set(hover, x, y, 0xA0F4A848);
                } else {
                    set(hover, x, y, 0x30FFE9A0);
                }
            }
        }
        save(hover, PACK, "slot_hover.png");
        // la del resultado: más grande, con marco dorado
        save(slot(26, 0xFFC9A24A, 0xFF4A3410, 0x3B2813), PACK, "slot_result.png");
    }

    // ================================================================ Comfy's HUD: barras del HUD de vida
    // Marco de barra 32x7 (9 trozos, borde de 3): hierro oscuro con tapas doradas en los extremos. El canal de dentro es de
    // y=2 a y=5 y empieza en x=2
    private static void packBars() throws IOException {
        BufferedImage im = image(32, 7);
        for (int y = 0; y < 7; y++) {
            for (int x = 0; x < 32; x++) {
                int c = 0x0A0705;
                if (y == 0 || y == 6) {
                    c = OUT;
                } else if (y == 1) {
                    c = 0x6B5230;
                }
                set(im, x, y, 0xFF000000 | c);
            }
        }
        for (int side = 0; side < 2; side++) {
            for (int y = 0; y < 7; y++) {
                int x0 = side == 0 ? 0 : 31;
                int x1 = side == 0 ? 1 : 30;
                boolean edgeRow = y == 0 || y == 6;
                set(im, x0, y, 0xFF000000 | (edgeRow ? OUT : GOLD_DARK));
                set(im, x1, y, 0xFF000000 | (edgeRow ? OUT : y == 1 ? 0xF6DE9A : GOLD));
            }
        }
        save(im, PACK, "bar_frame.png");
        fillBar("bar_health.png", 0xE8584C, 0xB82A2E, 0x701318);
        fillBar("bar_hunger.png", 0xB6DE62, 0x86B43E, 0x486A22);
        fillBar("bar_mana.png", 0x6FB0FF, 0x2F6FD8, 0x1A3E8A);
        fillBar("bar_absorb.png", 0xFFE27A, 0xE0B030, 0x8A6410);
        fillBar("bar_poison.png", 0xA6D454, 0x6C9A28, 0x3A5A12);
        fillBar("bar_wither.png", 0x6A6A70, 0x3E3E44, 0x1E1E22);
        fillBar("bar_freeze.png", 0xC8F0FF, 0x78C8EE, 0x3E86B8);
        fillBar("bar_trail.png", 0xFFE2DA, 0xF0B8AC, 0xC88C80);
        fillBar("bar_armor.png", 0xD4D8E0, 0x9AA0AC, 0x5A6070);
    }

    // Relleno de 160x5: la fila de arriba clara, el cuerpo del color y abajo oscuro; una muesca cada 8 px como los tramos de una
    // barra de cuero cosida
    private static void fillBar(String name, int light, int mid, int dark) throws IOException {
        BufferedImage im = image(160, 5);
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 160; x++) {
                // (el HUD solo dibuja las 4 primeras filas: la oscura de abajo va en la 4ª)
                int c = y == 0 ? light : y == 1 ? mix(light, mid, 0.55) : y == 2 ? mid : y == 3 ? mix(mid, dark, 0.75) : dark;
                if (x % 8 == 7 && y >= 1 && y <= 3) {
                    c = shade(c, 0.8);
                }
                set(im, x, y, 0xFF000000 | c);
            }
        }
        save(im, PACK, name);
    }

    // ================================================================ el corazón de cristal del inventario (16 x 16)
    // La forma sale de la curva del corazón; el relleno va en bandas de color de arriba-izquierda (luz) a abajo-derecha (sombra), con las
    // facetas del cristal, el borde con luz y sombra, brillos blancos en los lóbulos y destellos sueltos
    // La silueta, fila a fila (# = corazón): dos lóbulos arriba, el cuerpo y la punta de abajo
    private static final String[] HEART_ROWS = {
            "................",
            "..####....####..",
            ".######..######.",
            "################",
            "################",
            "################",
            "################",
            ".##############.",
            ".##############.",
            "..############..",
            "...##########...",
            "....########....",
            ".....######.....",
            "......####......",
            ".......##.......",
            "................" };

    private static boolean heartMask(int x, int y) {
        return x >= 0 && y >= 0 && x < 16 && y < 16 && HEART_ROWS[y].charAt(x) == '#';
    }
    private static void hearts() throws IOException {
        String gui = PACK.replace("sprites/", "");
        BufferedImage full = image(16, 16);
        BufferedImage empty = image(16, 16);
        BufferedImage cracks = image(16, 16);
        int[] ramp = { 0xFFB4C4, 0xFF6E8C, 0xE8305A, 0xC01846, 0x8E0E32, 0x5E0722 };
        int[] glass = { 0x9FB2D8, 0x6F83AE, 0x46567F, 0x303C5E, 0x222B47, 0x181F36 };
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (!heartMask(x, y)) {
                    continue;
                }
                boolean edge = !heartMask(x - 1, y) || !heartMask(x + 1, y) || !heartMask(x, y - 1) || !heartMask(x, y + 1);
                if (edge) {
                    // contorno: oscuro, con un borde de luz arriba y a la izquierda y de sombra abajo y a la derecha
                    set(full, x, y, 0xFF000000 | 0x3A0716);
                    set(empty, x, y, 0xFF000000 | 0x0E1220);
                    continue;
                }
                boolean rimLight = !heartMask(x - 1, y) || !heartMask(x, y - 1) || !heartMask(x - 1, y - 1) || !heartMask(x + 1, y - 1);
                boolean rimDark = !heartMask(x + 1, y) || !heartMask(x, y + 1) || !heartMask(x + 1, y + 1) || !heartMask(x - 1, y + 1);
                // bandas de arriba-izquierda a abajo-derecha
                double t = (x * 0.55 + y * 0.8) / (15 * 0.55 + 15 * 0.8) * 1.5 - 0.05;
                int band = (int) Math.max(1, Math.min(4, Math.round(t * 4.0) + 1));
                // el ruido de las bandas hace que parezca cristal facetado
                if (hash(x, y, 9) > 0.82 && band > 1) {
                    band--;
                }
                int c = ramp[band];
                int g = glass[band + 0];
                // facetas: líneas claras y oscuras que parten de los lóbulos hacia el centro de abajo
                if (Math.abs((x - 3) - (y - 4) * 0.55) < 0.6 && y >= 4 && y <= 11) {
                    c = ramp[Math.max(0, band - 1)];
                    g = glass[Math.max(0, band - 1)];
                }
                if (Math.abs((x - 12) + (y - 4) * 0.55) < 0.6 && y >= 4 && y <= 11) {
                    c = ramp[Math.min(5, band + 1)];
                    g = glass[Math.min(5, band + 1)];
                }
                if ((x == 7 || x == 8) && y >= 6 && y <= 13) {
                    c = x == 7 ? ramp[Math.max(0, band - 1)] : ramp[Math.min(5, band + 1)];
                    g = x == 7 ? glass[Math.max(0, band - 1)] : glass[Math.min(5, band + 1)];
                }
                if (rimLight) {
                    c = ramp[Math.max(0, band - 2)];
                    g = glass[Math.max(0, band - 2)];
                } else if (rimDark) {
                    c = ramp[Math.min(5, band + 1)];
                    g = glass[Math.min(5, band + 1)];
                }
                set(full, x, y, 0xFF000000 | c);
                set(empty, x, y, 0xFF000000 | g);
            }
        }
        // brillos blancos en los dos lóbulos, y destellos sueltos
        int[][] glints = { { 3, 2 }, { 4, 2 }, { 3, 3 }, { 11, 2 }, { 12, 3 } };
        for (int[] p : glints) {
            if (heartMask(p[0], p[1])) {
                set(full, p[0], p[1], 0xFFFFFFFF);
                set(empty, p[0], p[1], 0xFFDCE8FF);
            }
        }
        int[][] soft = { { 5, 2 }, { 2, 3 }, { 10, 2 }, { 4, 3 }, { 5, 5 }, { 6, 7 } };
        for (int[] p : soft) {
            if (heartMask(p[0], p[1])) {
                set(full, p[0], p[1], 0xFF000000 | 0xFFC6D2);
                set(empty, p[0], p[1], 0xFF000000 | 0xB4C6E8);
            }
        }
        // un destello en la parte de abajo, a la derecha (la luz que atraviesa el cristal)
        if (heartMask(10, 9)) {
            set(full, 10, 9, 0xFF000000 | 0xFF7C96);
            set(empty, 10, 9, 0xFF000000 | 0x7C90BC);
        }
        // las grietas (cuando queda poca vida): de arriba al centro, en zigzag, con un reborde oscuro
        int[][] crack = { { 7, 2 }, { 8, 3 }, { 7, 4 }, { 8, 5 }, { 7, 6 }, { 6, 7 }, { 7, 8 }, { 6, 9 }, { 7, 10 }, { 7, 11 } };
        for (int[] p : crack) {
            set(cracks, p[0] + 1, p[1], 0xFF2A0510);
            set(cracks, p[0], p[1], 0xFFFFE6EC);
        }
        int[][] branch = { { 9, 5 }, { 10, 6 }, { 11, 6 }, { 5, 5 }, { 4, 6 } };
        for (int[] p : branch) {
            set(cracks, p[0], p[1], 0xFFFFE6EC);
        }
        save(full, gui, "heart_full.png");
        save(empty, gui, "heart_empty.png");
        save(cracks, gui, "heart_cracks.png");
    }

    // ================================================================ la barra de aire (más fina) y su burbuja
    private static void air() throws IOException {
        // Marco de 24x5: bordes de 4 px a los lados (las tapas doradas) y de 1 px arriba y abajo
        BufferedImage frame = image(24, 5);
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 24; x++) {
                set(frame, x, y, 0xFF000000 | (y == 0 || y == 4 ? OUT : 0x07090C));
            }
        }
        for (int side = 0; side < 2; side++) {
            int[] xs = side == 0 ? new int[] { 0, 1, 2 } : new int[] { 23, 22, 21 };
            for (int y = 0; y < 5; y++) {
                boolean edgeRow = y == 0 || y == 4;
                set(frame, xs[0], y, 0xFF000000 | (edgeRow ? 0 : OUT));
                set(frame, xs[1], y, 0xFF000000 | (edgeRow ? OUT : GOLD_MID));
                set(frame, xs[2], y, 0xFF000000 | (edgeRow ? GOLD_DARK : y == 1 ? 0xF6DE9A : GOLD));
            }
        }
        // las puntas redondeadas
        set(frame, 0, 0, 0);
        set(frame, 0, 4, 0);
        set(frame, 23, 0, 0);
        set(frame, 23, 4, 0);
        save(frame, PACK, "air_frame.png");
        BufferedImage fill = image(160, 3);
        for (int x = 0; x < 160; x++) {
            set(fill, x, 0, 0xFF000000 | 0x9ADCFF);
            set(fill, x, 1, 0xFF000000 | (x % 13 == 5 ? 0xD8F4FF : 0x3C9AE8));
            set(fill, x, 2, 0xFF000000 | 0x1D5BA8);
        }
        save(fill, PACK, "air_fill.png");
        // La burbuja de 7x7 que va a la izquierda de la barra
        BufferedImage bubble = image(7, 7);
        for (int y = 0; y < 7; y++) {
            for (int x = 0; x < 7; x++) {
                int dx = x - 3;
                int dy = y - 3;
                int d2 = dx * dx + dy * dy;
                if (d2 > 10) {
                    continue;
                }
                set(bubble, x, y, 0xFF000000 | (d2 > 7 ? 0x1D5BA8 : (x + y < 5 ? 0xD8F4FF : 0x5CB8F0)));
            }
        }
        set(bubble, 2, 2, 0xFFFFFFFF);
        save(bubble, PACK, "air_bubble.png");
    }
}
