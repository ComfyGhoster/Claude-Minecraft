import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

// LOS CORAZONES, MUSLOS Y ARMADURA en fila (Comfy's HUD, estilo "filas de iconos" del HUD). Iconos de 18 x 18 (el juego los dibuja a la
// mitad: ocupan como los de 9 de antes, pero con el doble de detalle), en celdas de 20 con un píxel vacío alrededor, para que al
// suavizar un tamaño que no es exacto no se cuele el icono de al lado. Diseño propio: cristal rojo engastado en un aro dorado, muslo
// asado con el corte a la vista, y peto y escudo de acero
//  Columnas: 0 hueco vacío · 1 hueco vacío ILUMINADO (parpadeo al perder vida) · 2 lleno · 3 medio · 4 silueta blanca (destellos)
//  Filas de stat_icons.png (100 x 140): 0 rojo · 1 veneno · 2 wither · 3 congelado · 4 absorción · 5 muslo · 6 muslo con hambre
//  Filas de armor_icons.png (100 x 40): 0 peto · 1 escudo
// Uso: java herramientas/GenerarIconosVida.java <carpeta textures/gui/hud>
public final class GenerarIconosVida {
    private static final int S = 18;
    private static final int CELL = 20;
    private static final int OUTLINE = 0x1E0F0A;

    // O contorno · G aro · # interior (el color sale de la luz: ver glass)
    private static final String[] HEART = {
            "...OOOO...OOOO...",
            "..OGGGGO.OGGGGO..",
            ".OG####GOG####GO.",
            "OG######G######GO",
            "OG#############GO",
            "OG#############GO",
            "OG#############GO",
            "OG#############GO",
            ".OG###########GO.",
            "..OG#########GO..",
            "...OG#######GO...",
            "....OG#####GO....",
            ".....OG###GO.....",
            "......OG#GO......",
            ".......OGO.......",
            "........O........",
    };
    // Aro: luz, medio, sombra. Cristal: destello, luz, medio, sombra, fondo
    private static final int[][] HEARTS = {
            { 0xFFE08A, 0xD9A036, 0x8A5618, 0xFFF4EA, 0xFF6A55, 0xD8202E, 0x98101F, 0x5C0A18 },
            { 0xE4EE9A, 0x9DAF45, 0x55691C, 0xF8FFDC, 0xB4E45C, 0x6FA82A, 0x426E18, 0x25450F },
            { 0x9A929C, 0x625A66, 0x38323C, 0xD8CCDA, 0x685C6C, 0x3A323E, 0x231D27, 0x130F16 },
            { 0xFFFFFF, 0xBFE2F2, 0x6D9FBE, 0xFFFFFF, 0xC4EEFF, 0x7CC6EC, 0x4590C0, 0x2A6290 },
            { 0xFFF8C8, 0xF0C850, 0xA87818, 0xFFFFF0, 0xFFE884, 0xF4BC30, 0xC08214, 0x7E500C },
    };

    // H luz · L claro · M medio · D sombra · K hendidura · Y remache dorado
    private static final String[] CHESTPLATE = {
            ".OOOO.......OOOO.",
            "OHHLLOO...OOLLMMO",
            "OHLLLMKOOOKLMMMDO",
            "OLLMMKHLLLMKMMDDO",
            "OLMMDKHHLLMKMDDDO",
            "OMDDOKHLLMMKODDDO",
            ".OOOOLHLYMMDOOOO.",
            "...OLHHYYYMMDO...",
            "...OLHLLYMMMDO...",
            "...OKLLLMMMDKO...",
            "...OLKKKKKKKDO...",
            "...OLHLLMMMMDO...",
            "...OKKKKKKKKKO...",
            "..OLHLLKMKMMDDO..",
            "..OLLMMKDKMDDDO..",
            "..OOOOOOOOOOOOO..",
    };
    private static final String[] SHIELD = {
            "......OOOOO......",
            "..OOOOHHLLMOOOO..",
            ".OHHLLLHLMMMMMDO.",
            ".OHKKKKHMKKKKKDO.",
            ".OHKHLLHMMMMDKDO.",
            ".OLKLLLHMMMMDKDO.",
            ".OLKLLLHMMMMDKDO.",
            ".OLKLLHYYDMMDKDO.",
            ".OLKLLHYYDMDDKDO.",
            ".OLKLLLHMMMDDKDO.",
            ".OMKLLLHMMMDDKDO.",
            "..OLKLLHMMDDKDO..",
            "..OMKLLHMMDDKDO..",
            "...OLKLHMDDKDO...",
            "....OLKHMDKDO....",
            ".....OLKMKDO.....",
            "......OLMDO......",
            ".......OOO.......",
    };

    private static int[][] sheet;

    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        sheet = new int[7 * CELL][5 * CELL];
        for (int row = 0; row < HEARTS.length; row++) {
            heart(row, HEARTS[row]);
        }
        drumstick(5, new int[] { 0xFFC46A, 0xE08A34, 0xB4581E, 0x7C3414, 0x4E1E10 }, new int[] { 0xF6B9A4, 0xDE5A52, 0xA82A34 });
        drumstick(6, new int[] { 0xDDE07A, 0xA2AC40, 0x74802A, 0x4C5A1C, 0x2E3A14 }, new int[] { 0xD6DCA0, 0x98A650, 0x66783A });
        save(dir, "stat_icons");
        sheet = new int[2 * CELL][5 * CELL];
        steel(0, CHESTPLATE);
        steel(1, SHIELD);
        save(dir, "armor_icons");
        System.out.println("ok");
    }

    // ---- Corazón: un cristal engastado. La luz viene de arriba a la izquierda
    private static void heart(int row, int[] c) {
        for (int y = 0; y < HEART.length; y++) {
            for (int x = 0; x < 17; x++) {
                char k = HEART[y].charAt(x);
                if (k == '.') {
                    continue;
                }
                if (k == 'O') {
                    pixel(row, x, y, OUTLINE, OUTLINE, true, x <= 8);
                } else if (k == 'G') {
                    int gold = y <= 2 || x <= 1 ? c[0] : x >= 14 || y >= 9 && x > 8 ? c[2] : c[1];
                    pixel(row, x, y, gold, mix(gold, 0x2A1A12, 0.55), true, x <= 8);
                } else {
                    pixel(row, x, y, glass(x, y, c), y <= 4 ? 0x1C0C0C : x + y > 17 ? 0x46282A : 0x301A1C, false, x <= 8);
                }
            }
        }
    }

    private static int glass(int x, int y, int[] c) {
        // Dos destellos (uno por lóbulo) y sombra en curva hacia la punta de la derecha
        if (y == 3 && (x == 4 || x == 5) || y == 4 && x == 4 || y == 3 && x == 11) {
            return c[3];
        }
        double left = Math.hypot(x - 5.0, y - 5.0);
        double right = Math.hypot(x - 11.2, y - 4.8);
        if (left < 2.7 || right < 1.9) {
            return c[4];
        }
        double shade = Math.hypot((x - 7.0) * 0.95, (y - 4.5) * 0.9);
        return shade < 5.0 ? c[5] : shade < 7.2 ? c[6] : c[7];
    }

    // ---- Muslo: la carne se afina hacia el hueso (abajo a la izquierda) y arriba a la derecha se ve el corte
    private static void drumstick(int row, int[] m, int[] cut) {
        int[][] full = new int[S][S];
        boolean[][] bone = new boolean[S][S];
        for (int y = 0; y < S; y++) {
            for (int x = 0; x < S; x++) {
                full[y][x] = -1;
                // a: a lo largo del muslo (0 en el corte, crece hacia el hueso); b: a lo ancho (positivo hacia abajo a la derecha)
                double a = ((13.0 - x) + (y - 4.0)) / Math.sqrt(2);
                double b = ((x - 13.0) + (y - 4.0)) / Math.sqrt(2);
                double half = a < 0 ? -1 : a < 6.5 ? 5.0 + 0.7 * Math.sin(a / 6.5 * Math.PI) : 5.0 - (a - 6.5) * 1.05;
                if (a < 11.0 && Math.abs(b) <= half) {
                    double light = b / Math.max(1.0, half) + (a - 4.0) * 0.07;
                    full[y][x] = light < -0.62 ? m[1] : light < -0.15 ? m[0] : light < 0.25 ? m[1] : light < 0.62 ? m[2] : m[3];
                    // Marcas de la parrilla
                    if ((int) Math.round(a) % 4 == 3 && light > -0.35 && light < 0.6) {
                        full[y][x] = m[3];
                    }
                }
                // El corte: una elipse de lado, con la grasa, la carne y el huesito
                double e = Math.hypot((a - 0.6) / 2.4, b / 5.2);
                if (e <= 1.0) {
                    full[y][x] = e > 0.74 ? cut[0] : e > 0.32 ? (b > 1.0 ? cut[2] : cut[1]) : 0xF8EEDA;
                }
                boolean knobs = Math.hypot(x - 1.9, y - 13.4) < 1.55 || Math.hypot(x - 3.9, y - 15.4) < 1.55;
                if (full[y][x] < 0 && (knobs || a >= 9.5 && a < 14.5 && Math.abs(b) < 1.15)) {
                    full[y][x] = b > 0.4 ? 0xC8B492 : 0xF8EEDA;
                    bone[y][x] = true;
                }
            }
        }
        for (int y = 0; y < S; y++) {
            for (int x = 0; x < S; x++) {
                if (full[y][x] >= 0) {
                    pixel(row, x, y, full[y][x], bone[y][x] ? 0x6E6052 : mix(full[y][x], 0x2A1712, 0.82), bone[y][x], x <= 8);
                } else if (near(full, x, y)) {
                    pixel(row, x, y, OUTLINE, OUTLINE, true, x <= 8);
                }
            }
        }
    }

    private static boolean near(int[][] full, int x, int y) {
        for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
            int nx = x + d[0];
            int ny = y + d[1];
            if (nx >= 0 && ny >= 0 && nx < S && ny < S && full[ny][nx] >= 0) {
                return true;
            }
        }
        return false;
    }

    // ---- Peto y escudo de acero
    private static void steel(int row, String[] shape) {
        for (int y = 0; y < shape.length; y++) {
            for (int x = 0; x < shape[y].length(); x++) {
                int color = switch (shape[y].charAt(x)) {
                    case 'O' -> OUTLINE;
                    case 'H' -> 0xF4F8FC;
                    case 'L' -> 0xC2CCD8;
                    case 'M' -> 0x8E9BAC;
                    case 'D' -> 0x5E6A7C;
                    case 'K' -> 0x3C4554;
                    case 'Y' -> 0xE8B84C;
                    default -> -1;
                };
                if (color >= 0) {
                    boolean outline = color == OUTLINE;
                    pixel(row, x, y, color, outline ? OUTLINE : mix(color, 0x241814, 0.78), outline, x <= 8);
                }
            }
        }
    }

    // Pone un píxel en las cinco versiones del icono. solid: en el hueco vacío también se ve entero (contorno, aro, hueso)
    private static void pixel(int row, int x, int y, int full, int empty, boolean solid, boolean leftHalf) {
        int alpha = solid ? 255 : 205;
        put(row, 0, x, y, empty, alpha);
        put(row, 1, x, y, solid && full != OUTLINE ? 0xFFF6DC : full == OUTLINE ? 0xF4E6CC : empty, alpha);
        put(row, 2, x, y, full, 255);
        put(row, 3, x, y, leftHalf ? full : empty, leftHalf ? 255 : alpha);
        put(row, 4, x, y, 0xFFFFFF, 255);
    }

    private static void put(int row, int col, int x, int y, int rgb, int a) {
        sheet[row * CELL + 1 + y][col * CELL + 1 + x] = (a << 24) | (rgb & 0xFFFFFF);
    }

    private static void save(File dir, String name) throws Exception {
        BufferedImage img = new BufferedImage(sheet[0].length, sheet.length, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < sheet.length; y++) {
            for (int x = 0; x < sheet[0].length; x++) {
                img.setRGB(x, y, sheet[y][x]);
            }
        }
        ImageIO.write(img, "png", new File(dir, name + ".png"));
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
