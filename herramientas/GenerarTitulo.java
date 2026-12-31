import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

// Genera el título "COMFY'S TALES" en pixel art para la introducción de Comfy's Tales (textures/gui de Tales), con letras de MADERA VIVA:
// corteza con vetas (que siguen el trazo: verticales en los palos, horizontales en los brazos), nudos, bultos, ramitas rotas que
// asoman, musgo encima, una enredadera que se enrosca entre las letras (por delante y por detrás), zarcillos rizados a los lados,
// hierba y setas al pie. Saca dos capas del mismo tamaño:
// - title_comfys_tales.png: la madera, la enredadera, la hierba y las setas (con contorno y sombra)
// - title_comfys_tales_hojas.png: las hojas y las flores (con su contorno), aparte para que se agiten con el viento
// Uso: java herramientas/GenerarTitulo.java <carpeta textures/gui>
public class GenerarTitulo {
    private static final int W = 300;
    private static final int H = 120;

    // Madera (de oscura a clara) y su contorno
    private static final int BARK_DEEP = 0x3A2213;
    private static final int BARK_DARK = 0x573420;
    private static final int BARK_MID = 0x7A4B2B;
    private static final int BARK_LIGHT = 0x9C673B;
    private static final int BARK_HIGH = 0xC08E57;
    private static final int OUTLINE = 0x1C110A;
    // Verdes
    private static final int VINE = 0x3F7F30;
    private static final int VINE_LIGHT = 0x5C9F3E;
    private static final int LEAF_DARK = 0x2F6B2A;
    private static final int LEAF_MID = 0x4E9A3A;
    private static final int LEAF_LIGHT = 0x84C653;
    private static final int LEAF_OUTLINE = 0x14290E;
    private static final int MOSS = 0x6A9A3C;

    private static final boolean[][] wood = new boolean[W][H];
    private static final boolean[][] twig = new boolean[W][H];
    // La cara de los lados (el grosor de las letras, hacia abajo y un poco a la derecha) y a qué profundidad está cada píxel
    private static final int DEPTH = 5;
    private static final boolean[][] side = new boolean[W][H];
    private static final int[][] sideDepth = new int[W][H];
    // La madera de delante, de oscura a clara
    private static final int[] RAMP = { 0x2E1A0E, 0x46291A, 0x603A22, 0x7E4E2D, 0x9E6A3E, 0xC4925A };
    private static final int[][] word = new int[W][H];
    private static final int[][] base = new int[W][H];
    private static final int[][] leaves = new int[W][H];

    public static void main(String[] args) throws Exception {
        // 1) Las letras: cada palabra recortada a su tamaño y centradas una encima de otra
        boolean[][] top = text("COMFY'S", pick(25));
        boolean[][] bottom = dilate(text("TALES", pick(44)));
        int topX = (W - top.length) / 2;
        int topY = 16;
        int botX = (W - bottom.length) / 2;
        int botY = topY + top[0].length + 4;
        stamp(top, topX, topY, 1);
        stamp(bottom, botX, botY, 2);
        int botX1 = botX + bottom.length - 1;
        int botY1 = botY + bottom[0].length - 1;
        int botH = bottom[0].length;

        // 2) Bultos de corteza en los bordes (que no sean rectas perfectas)
        List<int[]> bumps = new ArrayList<>();
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                if (!wood[x][y] && near4(wood, x, y) && hash(x, y, 1) < (y < botY ? 0.035 : 0.09) && y < botY1) {
                    bumps.add(new int[] { x, y, wordNear(x, y) });
                }
            }
        }
        for (int[] b : bumps) {
            wood[b[0]][b[1]] = true;
            word[b[0]][b[1]] = b[2];
        }

        // 3) Ramitas rotas que asoman por arriba y por los lados, con hojas en la punta
        List<int[]> tips = new ArrayList<>();
        List<int[]> twigs = new ArrayList<>();
        for (int y = 2; y < H - 2; y++) {
            for (int x = 2; x < W - 2; x++) {
                if (!wood[x][y] || wood[x][y - 1] || hash(x, y, 2) > 0.06 || y > botY + botH / 2) {
                    continue;
                }
                boolean far = true;
                for (int[] t : twigs) {
                    far &= Math.abs(t[0] - x) + Math.abs(t[1] - y) > 13;
                }
                if (far) {
                    twigs.add(new int[] { x, y });
                }
            }
        }
        for (int i = 0; i < twigs.size(); i++) {
            int[] t = twigs.get(i);
            if (hash(t[0], t[1], 3) < 0.35) {
                continue;
            }
            int lean = (i % 2 == 0) ? 1 : -1;
            int length = 2 + (int) (hash(t[0], t[1], 4) * 3);
            int x = t[0];
            int y = t[1];
            for (int k = 1; k <= length; k++) {
                y--;
                if (k % 2 == 0) {
                    x += lean;
                }
                set(wood, x, y);
                twig[x][y] = true;
                word[x][y] = word[t[0]][t[1]];
            }
            tips.add(new int[] { x, y, lean });
        }

        // 4) El GROSOR: las letras se extruyen hacia abajo (y algo a la derecha), como bloques de madera tallada; esa cara de los
        // lados es más oscura cuanto más al fondo, con las vetas a lo largo
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (!wood[x][y] || twig[x][y]) {
                    continue;
                }
                // (la palabra pequeña, menos honda: si no, el grosor le tapa los huecos de las letras)
                int depth = word[x][y] == 1 ? 2 : DEPTH;
                for (int d = 1; d <= depth; d++) {
                    int sx = x + (int) Math.round(d * 0.45);
                    int sy = y + d;
                    if (sx < W && sy < H && !wood[sx][sy] && (!side[sx][sy] || sideDepth[sx][sy] > d)) {
                        side[sx][sy] = true;
                        sideDepth[sx][sy] = d;
                    }
                }
            }
        }
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (!side[x][y]) {
                    continue;
                }
                double t = (sideDepth[x][y] - 1) / (double) (DEPTH - 1);
                int c = mix(0x5A341D, 0x24130A, t);
                if (Math.floorMod(x + (int) Math.round(noise(y * 0.3, 21) * 1.5), 3) == 0) {
                    c = mix(c, 0x000000, 0.22);
                }
                // El canto de arriba, justo bajo la cara de delante, recoge algo de luz
                if (sideDepth[x][y] == 1) {
                    c = mix(c, 0x8A5A33, 0.35);
                }
                base[x][y] = c;
            }
        }
        // 5) La cara de delante, con VOLUMEN: cada trazo sombreado como un tronco redondo (luz a un tercio, sombra hacia el otro
        // borde), con sus vetas a lo largo, y en tonos sueltos (sin degradados: pixel art)
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (!wood[x][y]) {
                    continue;
                }
                int c;
                if (twig[x][y]) {
                    c = in(wood, x - 1, y) ? RAMP[3] : RAMP[4];
                } else {
                    int left = run1(x, y, -1, 0);
                    int right = run1(x, y, 1, 0);
                    int up = run1(x, y, 0, -1);
                    int down = run1(x, y, 0, 1);
                    boolean horizontal = left + right > (up + down) * 1.3;
                    double across = horizontal ? up / (double) Math.max(1, up + down) : left / (double) Math.max(1, left + right);
                    double light = Math.cos((across - 0.3) * Math.PI * 0.95);
                    double along = horizontal ? y + 1.4 * noise(x * 0.18, 7) : x + 1.4 * noise(y * 0.18, 11);
                    int stripe = Math.floorMod((int) Math.floor(along), 4);
                    int index = stripe == 0 ? 2 : stripe == 2 ? 4 : 3;
                    index += light > 0.85 ? 1 : light < -0.3 ? -2 : light < 0.15 ? -1 : 0;
                    if (hash(x, y, 5) < 0.05) {
                        index++;
                    }
                    if (!in(wood, x, y - 1)) {
                        index = 5;
                    } else if (!in(wood, x - 1, y)) {
                        index = Math.max(index, 4);
                    } else if (!in(wood, x + 1, y)) {
                        index--;
                    }
                    c = RAMP[Math.max(0, Math.min(RAMP.length - 1, index))];
                }
                // La palabra de arriba, de una madera algo más clara (como de abedul tostado)
                if (word[x][y] == 1) {
                    c = mix(c, 0xE0B784, 0.18);
                }
                base[x][y] = c;
            }
        }
        knots();

        // 6) Musgo encima de las letras grandes
        for (int x = botX; x <= botX1; x++) {
            for (int y = botY - 3; y < botY1; y++) {
                if (in(wood, x, y) && !in(wood, x, y - 1) && word[x][y] == 2 && !twig[x][y] && noise(x * 0.35, 3) > 0.15) {
                    base[x][y] = MOSS;
                    if (hash(x, y, 6) < 0.4 && !in(wood, x, y - 1)) {
                        base[x][y - 1] = hash(x, y, 7) < 0.5 ? MOSS : LEAF_MID;
                    }
                    break;
                }
            }
        }

        // 6) La enredadera: ondula a lo largo de TALES; por delante de las letras cuando baja, por detrás cuando sube
        double period = bottom.length / 2.3;
        int prevY = Integer.MIN_VALUE;
        List<int[]> vinePoints = new ArrayList<>();
        for (int x = botX - 4; x <= botX1 + 4; x++) {
            double phase = (x - botX) * 2.0 * Math.PI / period + 0.6;
            int y = (int) Math.round(botY + botH * 0.66 + botH * 0.2 * Math.sin(phase));
            boolean front = Math.cos(phase) < 0.15;
            int from = prevY == Integer.MIN_VALUE ? y : prevY;
            for (int yy = Math.min(from, y); yy <= Math.max(from, y); yy++) {
                if (front || !solid(x, yy)) {
                    base[x][yy] = (x + yy) % 3 == 0 ? VINE_LIGHT : VINE;
                    vinePoints.add(new int[] { x, yy, front ? 1 : 0 });
                }
            }
            prevY = y;
        }
        // Hojas a lo largo, una arriba y otra abajo
        int count = 0;
        for (int i = 0; i < vinePoints.size(); i += 8) {
            int[] p = vinePoints.get(i);
            if (wood[p[0]][p[1]] && p[2] == 0) {
                continue;
            }
            leaf(p[0], p[1], count++ % 2 == 0);
        }
        // Florecitas en la enredadera
        int[] flowerAt = { vinePoints.size() / 5, vinePoints.size() / 2, vinePoints.size() * 4 / 5 };
        for (int k = 0; k < flowerAt.length; k++) {
            int[] p = vinePoints.get(Math.min(vinePoints.size() - 1, flowerAt[k]));
            flower(p[0], p[1] - 1, k == 1 ? 0xFFF1C9 : 0xF4A6C8);
        }

        // 7) Zarcillos rizados a los dos lados de TALES, con alguna hoja
        tendril(botX - 2, botY + botH / 3, -1);
        tendril(botX1 + 2, botY + botH / 3, 1);

        // 8) Hojas en las puntas de las ramitas
        for (int[] t : tips) {
            sprout(t[0], t[1], t[2]);
        }

        // 9) Setas al pie de TALES
        mushroom(botX - 7, botY1 + DEPTH);
        mushroom(botX1 + 7, botY1 + DEPTH);

        // 10) Contornos y sombra, y recortar
        int[][] outBase = new int[W][H];
        int[][] outLeaves = new int[W][H];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (base[x][y] != 0) {
                    outBase[x][y] = 0xFF000000 | base[x][y];
                } else if (near8(base, x, y)) {
                    outBase[x][y] = 0xFF000000 | OUTLINE;
                }
                if (leaves[x][y] != 0) {
                    outLeaves[x][y] = 0xFF000000 | leaves[x][y];
                } else if (near8(leaves, x, y)) {
                    outLeaves[x][y] = 0xFF000000 | LEAF_OUTLINE;
                }
            }
        }
        for (int y = H - 1; y >= 2; y--) {
            for (int x = W - 1; x >= 1; x--) {
                if (outBase[x][y] == 0 && (outBase[x - 1][y - 2] >>> 24) == 0xFF) {
                    outBase[x][y] = 0x99000000;
                }
            }
        }
        int x0 = W;
        int y0 = H;
        int x1 = -1;
        int y1 = -1;
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (outBase[x][y] != 0 || outLeaves[x][y] != 0) {
                    x0 = Math.min(x0, x);
                    y0 = Math.min(y0, y);
                    x1 = Math.max(x1, x);
                    y1 = Math.max(y1, y);
                }
            }
        }
        x0 = Math.max(0, x0 - 1);
        y0 = Math.max(0, y0 - 1);
        x1 = Math.min(W - 1, x1 + 1);
        y1 = Math.min(H - 1, y1 + 1);
        write(outBase, x0, y0, x1, y1, new File(args[0], "title_comfys_tales.png"));
        write(outLeaves, x0, y0, x1, y1, new File(args[0], "title_comfys_tales_hojas.png"));
        System.out.println("ok " + (x1 - x0 + 1) + "x" + (y1 - y0 + 1));
    }

    // ---- Piezas

    // Una hoja pequeña junto a la enredadera: arriba a la derecha, o abajo a la izquierda
    private static void leaf(int x, int y, boolean up) {
        if (up) {
            put(x, y - 1, LEAF_MID);
            put(x + 1, y - 1, LEAF_LIGHT);
            put(x + 1, y - 2, LEAF_LIGHT);
            put(x + 2, y - 2, LEAF_MID);
        } else {
            put(x, y + 1, LEAF_MID);
            put(x - 1, y + 1, LEAF_DARK);
            put(x - 1, y + 2, LEAF_MID);
            put(x - 2, y + 2, LEAF_DARK);
        }
    }

    // Brote en la punta de una ramita: dos hojitas en V
    private static void sprout(int x, int y, int lean) {
        put(x - 1, y - 1, LEAF_MID);
        put(x - 2, y - 1, LEAF_LIGHT);
        put(x + 1, y - 1, LEAF_LIGHT);
        put(x + 2, y - 2, LEAF_MID);
        put(x + lean, y - 2, LEAF_LIGHT);
    }

    private static void flower(int x, int y, int petal) {
        put(x, y, 0xF2C94C);
        put(x - 1, y, petal);
        put(x + 1, y, petal);
        put(x, y - 1, mix(petal, 0xFFFFFF, 0.35));
        put(x, y + 1, mix(petal, 0x000000, 0.15));
    }

    // Un zarcillo: sale de la letra hacia fuera, sube y se enrolla en espiral
    private static void tendril(int x, int y, int dir) {
        int px = x;
        int py = y;
        int steps = 70;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double angle = Math.PI * 0.5 + t * Math.PI * 2.2;
            double r = 7.0 * (1.0 - 0.75 * t);
            double cx = x + dir * 7.0;
            double cy = y - 6.0;
            int nx = (int) Math.round(cx - dir * Math.cos(angle) * r);
            int ny = (int) Math.round(cy + Math.sin(angle) * r);
            if (i == 0) {
                // Tramo recto de la letra al principio de la espiral
                for (int k = 0; k <= Math.abs(nx - x); k++) {
                    int lx = x + dir * k;
                    int ly = y + (int) Math.round((ny - y) * k / (double) Math.max(1, Math.abs(nx - x)));
                    if (!solid(lx, ly)) {
                        base[lx][ly] = VINE;
                    }
                }
            }
            if (!solid(nx, ny)) {
                base[nx][ny] = (nx + ny) % 3 == 0 ? VINE_LIGHT : VINE;
            }
            if (i == 18) {
                leaf(nx, ny, dir > 0);
            } else if (i == 40) {
                leaf(nx, ny, dir < 0);
            }
            px = nx;
            py = ny;
        }
        put(px, py - 1, LEAF_LIGHT);
    }

    // Una seta roja con motas al pie de las letras
    private static void mushroom(int x, int ground) {
        int red = 0xD8413A;
        int dark = 0x9E2A22;
        int[][] cap = { { -1, -3 }, { 0, -3 }, { 1, -3 }, { -2, -2 }, { -1, -2 }, { 0, -2 }, { 1, -2 }, { 2, -2 } };
        for (int[] p : cap) {
            base[x + p[0]][ground + p[1]] = red;
        }
        base[x - 1][ground - 2] = 0xFFF6E8;
        base[x + 1][ground - 3] = 0xFFF6E8;
        for (int k = -2; k <= 2; k++) {
            base[x + k][ground - 1] = dark;
        }
        base[x][ground - 1] = 0xEFE6CF;
        base[x][ground] = 0xEFE6CF;
        base[x - 1][ground] = LEAF_MID;
        base[x + 1][ground] = LEAF_LIGHT;
    }

    // Nudos de la madera: donde el trazo es ancho, un anillo oscuro con el centro más oscuro
    private static void knots() {
        List<int[]> placed = new ArrayList<>();
        for (int y = 3; y < H - 3; y++) {
            for (int x = 3; x < W - 3; x++) {
                boolean solid = true;
                for (int dy = -2; dy <= 2 && solid; dy++) {
                    for (int dx = -2; dx <= 2 && solid; dx++) {
                        solid = wood[x + dx][y + dy] && !twig[x + dx][y + dy];
                    }
                }
                if (!solid || hash(x, y, 12) > 0.08 || word[x][y] != 2) {
                    continue;
                }
                boolean far = true;
                for (int[] p : placed) {
                    far &= Math.abs(p[0] - x) + Math.abs(p[1] - y) > 16;
                }
                if (!far) {
                    continue;
                }
                placed.add(new int[] { x, y });
                base[x][y] = BARK_DEEP;
                base[x - 1][y] = BARK_DARK;
                base[x + 1][y] = BARK_DARK;
                base[x][y - 1] = BARK_DARK;
                base[x][y + 1] = BARK_DARK;
                base[x - 1][y - 1] = BARK_LIGHT;
            }
        }
    }

    // ---- Ayudas

    private static void put(int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < W && y < H) {
            leaves[x][y] = c;
        }
    }

    private static void set(boolean[][] m, int x, int y) {
        if (x >= 0 && y >= 0 && x < W && y < H) {
            m[x][y] = true;
        }
    }

    private static void stamp(boolean[][] m, int ox, int oy, int id) {
        for (int x = 0; x < m.length; x++) {
            for (int y = 0; y < m[0].length; y++) {
                if (m[x][y]) {
                    wood[ox + x][oy + y] = true;
                    word[ox + x][oy + y] = id;
                }
            }
        }
    }

    private static int wordNear(int x, int y) {
        for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
            if (in(wood, x + d[0], y + d[1]) && word[x + d[0]][y + d[1]] != 0) {
                return word[x + d[0]][y + d[1]];
            }
        }
        return 2;
    }

    // Las letras de una palabra, sin suavizado y recortadas a lo pintado
    private static boolean[][] text(String s, Font font) {
        BufferedImage img = new BufferedImage(260, 90, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setColor(Color.WHITE);
        g.setFont(font);
        g.drawString(s, 4, 70);
        g.dispose();
        int x0 = 999;
        int y0 = 999;
        int x1 = -1;
        int y1 = -1;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) >>> 24) != 0) {
                    x0 = Math.min(x0, x);
                    y0 = Math.min(y0, y);
                    x1 = Math.max(x1, x);
                    y1 = Math.max(y1, y);
                }
            }
        }
        boolean[][] m = new boolean[x1 - x0 + 1][y1 - y0 + 1];
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                m[x - x0][y - y0] = (img.getRGB(x, y) >>> 24) != 0;
            }
        }
        return m;
    }

    // Una letra con remates y peso: la primera que haya de estas
    private static Font pick(int size) {
        for (String name : new String[] { "Constantia", "Georgia", "Cambria", "Book Antiqua" }) {
            Font f = new Font(name, Font.BOLD, size);
            if (f.getFamily().equalsIgnoreCase(name)) {
                return f;
            }
        }
        return new Font("Serif", Font.BOLD, size);
    }

    // Engordar las letras un píxel por todos lados (trazos más gruesos, con más cuerpo)
    private static boolean[][] dilate(boolean[][] m) {
        boolean[][] out = new boolean[m.length + 2][m[0].length + 2];
        for (int x = 0; x < m.length; x++) {
            for (int y = 0; y < m[0].length; y++) {
                if (!m[x][y]) {
                    continue;
                }
                for (int dx = 0; dx <= 2; dx++) {
                    for (int dy = 0; dy <= 2; dy++) {
                        out[x + dx][y + dy] = true;
                    }
                }
            }
        }
        return out;
    }

    // Cuántos píxeles de letra seguidos hay desde (x, y) hacia un lado (sin contarlo a él)
    private static int run1(int x, int y, int dx, int dy) {
        int n = 0;
        while (in(wood, x + dx * (n + 1), y + dy * (n + 1))) {
            n++;
        }
        return n;
    }

    // Hay letra (por delante o su grosor)
    private static boolean solid(int x, int y) {
        return in(wood, x, y) || in(side, x, y);
    }

    private static int run(int x, int y, int dx, int dy) {
        int n = 1;
        for (int k = 1; in(wood, x + dx * k, y + dy * k); k++) {
            n++;
        }
        for (int k = 1; in(wood, x - dx * k, y - dy * k); k++) {
            n++;
        }
        return n;
    }

    private static boolean in(boolean[][] m, int x, int y) {
        return x >= 0 && y >= 0 && x < W && y < H && m[x][y];
    }

    private static boolean near4(boolean[][] m, int x, int y) {
        return in(m, x + 1, y) || in(m, x - 1, y) || in(m, x, y + 1) || in(m, x, y - 1);
    }

    private static boolean near8(int[][] m, int x, int y) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx;
                int ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < W && ny < H && m[nx][ny] != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void write(int[][] m, int x0, int y0, int x1, int y1, File file) throws Exception {
        BufferedImage img = new BufferedImage(x1 - x0 + 1, y1 - y0 + 1, BufferedImage.TYPE_INT_ARGB);
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                img.setRGB(x - x0, y - y0, m[x][y]);
            }
        }
        ImageIO.write(img, "png", file);
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    // Ruido suave de una dimensión (entre -1 y 1)
    private static double noise(double x, int seed) {
        int i = (int) Math.floor(x);
        double f = x - i;
        double a = hash(i, seed, 99) * 2 - 1;
        double b = hash(i + 1, seed, 99) * 2 - 1;
        double s = f * f * (3 - 2 * f);
        return a + (b - a) * s;
    }

    private static double hash(int x, int y, int seed) {
        long h = x * 73856093L ^ y * 19349663L ^ seed * 83492791L;
        h ^= h >>> 13;
        h *= 0x5bd1e995L;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65535.0;
    }
}
