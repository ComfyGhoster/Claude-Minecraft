import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

// LOS ICONOS DE LOS MODS para CurseForge (400 x 400): pixel art de 40 x 40 dibujado por código y ampliado x10. Todos comparten el marco de
// madera con hojas; cambian el fondo y el emblema. Uso, desde la carpeta del proyecto: java herramientas/GenerarIconosPublicacion.java
public class GenerarIconosPublicacion {
    static final int N = 40;
    static int[][] p;

    public static void main(String[] a) throws Exception {
        icono("combat", 0x5a2430, 0x1d1020, GenerarIconosPublicacion::combat);
        icono("movements", 0x3f86a8, 0x16304e, GenerarIconosPublicacion::movements);
        icono("animations", 0xc98a4a, 0x4a2438, GenerarIconosPublicacion::animations);
        icono("hud", 0x3b4a63, 0x141a2a, GenerarIconosPublicacion::hud);
        icono("melodies", 0x4a4a8c, 0x1a1638, GenerarIconosPublicacion::melodies);
        icono("atmosphere", 0xf0a05a, 0x3a3f7a, GenerarIconosPublicacion::atmosphere);
        icono("core", 0x3d5a4c, 0x14211f, GenerarIconosPublicacion::core);
        icono("scary-monsters", 0x27394a, 0x070b14, GenerarIconosPublicacion::monsters);
        icono("modmenu", 0x4f8a4a, 0x1c3a34, GenerarIconosPublicacion::modmenu);
        icono("voice", 0xb8643c, 0x3a1a3c, GenerarIconosPublicacion::voice);
        icono("firstperson", 0x6fb0d8, 0x2c4a7a, GenerarIconosPublicacion::firstperson);
        icono("camera", 0x5a4a8a, 0x1a1a3a, GenerarIconosPublicacion::camera);
        icono("monitor", 0x3f7a5a, 0x16302e, GenerarIconosPublicacion::monitor);
        icono("thoughts", 0x7a6ab8, 0x231a44, GenerarIconosPublicacion::thoughts);
        icono("tales", 0x7a3f6a, 0x241238, GenerarIconosPublicacion::tales);
    }

    static void icono(String nombre, int arriba, int abajo, Runnable emblema) throws Exception {
        p = new int[N][N];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                // Degradado en bandas, con tramado en los bordes de cada banda
                double t = y / (double) N + ((x + y) % 2 == 0 ? 0.02 : -0.02);
                p[y][x] = mix(arriba, abajo, Math.max(0, Math.min(1, Math.round(t * 7) / 7.0)));
            }
        }
        emblema.run();
        marco(nombre.hashCode());
        BufferedImage img = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 400; y++) {
            for (int x = 0; x < 400; x++) {
                img.setRGB(x, y, p[y / 10][x / 10]);
            }
        }
        ImageIO.write(img, "png", new File("publicacion/iconos/comfys-" + nombre + ".png"));
    }

    // ---- piezas
    static int mix(int a, int b, double t) {
        int r = 0;
        for (int s = 16; s >= 0; s -= 8) {
            int x = a >> s & 255, y = b >> s & 255;
            r |= (int) Math.round(x + (y - x) * t) << s;
        }
        return r;
    }

    static void px(int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < N && y < N) {
            p[y][x] = c;
        }
    }

    static void rect(int x0, int y0, int x1, int y1, int c) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                px(x, y, c);
            }
        }
    }

    static void disco(double cx, double cy, double r, int c) {
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (Math.hypot(x - cx, y - cy) <= r) {
                    p[y][x] = c;
                }
            }
        }
    }

    // Un dibujo hecho con letras; cada letra es un color de la paleta ("a0xRRGGBB")
    static void dibujo(int x0, int y0, String[] filas, String letras, int... colores) {
        for (int y = 0; y < filas.length; y++) {
            for (int x = 0; x < filas[y].length(); x++) {
                int i = letras.indexOf(filas[y].charAt(x));
                if (i >= 0) {
                    px(x0 + x, y0 + y, colores[i]);
                }
            }
        }
    }

    // Arco grueso (estelas): de "desde" a "hasta" grados, más fino en la cola
    static void estela(double cx, double cy, double r, double desde, double hasta, double grosor, int claro, int oscuro) {
        for (double g = desde; g <= hasta; g += 0.5) {
            double t = (g - desde) / (hasta - desde);
            for (double d = 0; d <= grosor * t; d += 0.4) {
                double rr = r - d;
                px((int) Math.round(cx + Math.cos(Math.toRadians(g)) * rr), (int) Math.round(cy + Math.sin(Math.toRadians(g)) * rr),
                        d < 1 ? claro : mix(claro, oscuro, Math.min(1, d / grosor + (1 - t) * 0.5)));
            }
        }
    }

    static void marco(int semilla) {
        Random r = new Random(semilla);
        int[] madera = { 0x2a1a12, 0x6b4527, 0x8a5c34, 0x4a2e1b };
        for (int i = 0; i < N; i++) {
            for (int k = 0; k < 4; k++) {
                int c = k == 0 || k == 3 ? madera[0] : mix(madera[k], madera[3], r.nextInt(4) == 0 ? 0.6 : r.nextDouble() * 0.25);
                px(i, k, c);
                px(i, N - 1 - k, mix(c, 0, 0.2));
                if (i >= k && i < N - k) {
                    px(k, i, c);
                    px(N - 1 - k, i, mix(c, 0, 0.15));
                }
            }
        }
        String[] hojas = { "..ab....", ".abbc.ab", "abbcaabc", "bbcabbc.", ".cabbc..", "ab.cc...", "bbc.....", ".c......" };
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int i = "abc".indexOf(hojas[y].charAt(x));
                if (i >= 0) {
                    int c = new int[] { 0xa8c95a, 0x6d9a3c, 0x3f6128 }[i];
                    px(x, y, c);
                    px(N - 1 - x, N - 1 - y, mix(c, 0x20301a, 0.25));
                }
            }
        }
    }

    // ---- emblemas
    static void combat() {
        estela(20, 20, 14, 150, 330, 5, 0xfff4d8, 0xd8663c);
        int[] hoja = { 0xf4f8ff, 0xb9c6d8, 0x76859c, 0x2b2333 };
        for (int i = 0; i < 19; i++) {
            int x = 11 + i, y = 28 - i;
            px(x - 1, y - 1, hoja[3]);
            px(x, y - 1, hoja[0]);
            px(x, y, hoja[1]);
            px(x + 1, y, hoja[2]);
            px(x + 1, y + 1, hoja[3]);
        }
        px(30, 8, hoja[0]);
        for (int i = -4; i <= 4; i++) {
            px(13 + i, 26 + i, 0xe8b84a);
            px(12 + i, 26 + i, 0x9a6a24);
        }
        for (int i = 0; i < 4; i++) {
            px(11 - i, 28 + i, 0x7a4a2a);
            px(10 - i, 28 + i, 0x4c2c1a);
        }
        rect(6, 31, 8, 33, 0xe8b84a);
        px(7, 32, 0xc0402f);
    }

    static void figura(int x, int y, int piel, int ropa, int pantalon, String[] f) {
        dibujo(x, y, f, "pPrRjJk", piel, mix(piel, 0, 0.25), ropa, mix(ropa, 0, 0.3), pantalon, mix(pantalon, 0, 0.3), 0x4a2e1b);
    }

    static final String[] SALTO = { "......kkkk......", "......kkkk....pp", "......pppp...rr.", "......pppP..rr..", "..rrrrrrrrrrr...", ".rr.rrrrRR......",
            "pp..rrrrRR......", "p....rrrRR......", ".....jjjjjjjj...", "....jjjj..JJjj..", "...jjj......jj..", "..jjj.......kk..", ".jjj............",
            "kk.............." };

    static void movements() {
        for (int k = 0; k < 4; k++) {
            int y = 13 + k * 5;
            rect(5, y, 11 + (k * 5) % 7, y, 0xd8f4ff);
            rect(5, y + 1, 8 + (k * 3) % 5, y + 1, 0x86c4dc);
        }
        figura(16, 11, 0xe8b48a, 0xd8703c, 0x3a4a78, SALTO);
        rect(4, 32, 35, 35, 0x4f8a3c);
        rect(4, 32, 35, 32, 0x86c050);
        for (int x = 5; x < 35; x += 4) {
            px(x, 33, 0x86c050);
        }
        rect(16, 28, 20, 28, 0xeaf6ff);
        rect(13, 29, 18, 29, 0xb8dcec);
    }

    static void animations() {
        // La misma figura en tres tiempos: dos sombras y la de verdad
        int[][] s = { { 5, 13, 0x7a4a48 }, { 10, 12, 0x9c6448 } };
        for (int[] q : s) {
            for (int y = 0; y < SALTO.length; y++) {
                for (int x = 0; x < SALTO[y].length(); x++) {
                    if (SALTO[y].charAt(x) != '.') {
                        px(q[0] + x, q[1] + y, q[2]);
                    }
                }
            }
        }
        figura(17, 11, 0xf0c096, 0x3f9a8c, 0x3a3560, SALTO);
        // La línea de tiempo con sus fotogramas clave
        rect(7, 31, 32, 31, 0xf6dca8);
        for (int k = 0; k < 4; k++) {
            int x = 8 + k * 8;
            dibujo(x - 2, 29, new String[] { "..a..", ".aaa.", "aabaa", ".aaa.", "..a.." }, "ab", k == 3 ? 0xffe27a : 0xd8a860, 0x6a3a24);
        }
    }

    static final String[] CORAZON = { "..aaa...aaa..", ".abbba.abbba.", "abwbbbabbbbba", "abwbbbbbbbbca", "abbbbbbbbbbca", "abbbbbbbbbcca", ".abbbbbbbcca.",
            "..abbbbbcca..", "...abbbcca...", "....abcca....", ".....aca.....", "......a......" };

    static void hud() {
        dibujo(13, 7, CORAZON, "abcw", 0x2a0c14, 0xe03a3f, 0x9a1f32, 0xffc0b8);
        // Las barras
        int[][] b = { { 21, 0xd8a03c, 0x7a5016, 15 }, { 25, 0x4a9ade, 0x1f4a86, 11 } };
        for (int[] q : b) {
            rect(9, q[0], 30, q[0] + 2, 0x120c10);
            rect(10, q[0] + 1, 29, q[0] + 1, 0x33404f);
            rect(10, q[0] + 1, 10 + q[3], q[0] + 1, q[1]);
        }
        for (int k = 0; k < 4; k++) {
            int x = 7 + k * 7;
            rect(x - (k == 1 ? 1 : 0), 29 - (k == 1 ? 1 : 0), x + 5 + (k == 1 ? 1 : 0), 34 + (k == 1 ? 1 : 0), k == 1 ? 0xf0cc6a : 0x6b4527);
            rect(x + 1, 30, x + 4, 33, 0x1c1620);
        }
        rect(16, 31, 17, 32, 0x7ad0c0);
        rect(9, 31, 10, 32, 0xc05a3c);
        rect(30, 31, 31, 32, 0xa8c95a);
    }

    static void melodies() {
        for (int k = 0; k < 5; k++) {
            for (int x = 4; x < 36; x++) {
                px(x, (int) Math.round(12 + k * 4 + Math.sin(x * 0.28) * 2), 0x7c78c8);
            }
        }
        int[] oro = { 0xffe9a0, 0xe8b84a, 0x8a5a20 };
        nota(11, 25, oro);
        nota(23, 22, oro);
        for (int x = 14; x <= 27; x++) {
            int y = 11 - (x - 14) * 3 / 13;
            rect(x, y, x, y + 2, x % 5 == 0 ? oro[0] : oro[1]);
            px(x, y + 3, oro[2]);
        }
        int[][] e = { { 8, 9 }, { 31, 28 }, { 30, 12 }, { 8, 32 } };
        for (int[] q : e) {
            dibujo(q[0] - 1, q[1] - 1, new String[] { ".a.", "aba", ".a." }, "ab", 0xb8b4ff, 0xffffff);
        }
    }

    static void nota(int x, int y, int[] oro) {
        rect(x + 3, y - 14, x + 4, y + 2, oro[1]);
        rect(x + 4, y - 14, x + 4, y + 2, oro[2]);
        dibujo(x - 2, y, new String[] { "..bbbb.", ".babbbc", "babbbbc", "bbbbbcc", ".bbccc." }, "abc", oro);
    }

    static void atmosphere() {
        for (int k = 0; k < 9; k++) {
            double g = Math.toRadians(20 + k * 17.5 + 180);
            for (double d = 9; d < 26; d += 0.3) {
                int x = (int) Math.round(20 + Math.cos(g) * d), y = (int) Math.round(21 + Math.sin(g) * d);
                if (x >= 0 && y >= 0 && x < N && y < N) {
                    px(x, y, mix(p[y][x], 0xffe6a0, 0.45 * (1 - d / 28)));
                }
            }
        }
        disco(20, 21, 7.6, 0xffc85a);
        disco(20, 21, 6, 0xffe9a0);
        String[] nube = { "....aaaa......", "..aaaaaaaa.aa.", ".aaaaaaaaaaaaa", "aaabbbaaabbbaa", ".bbbbbbbbbbbb." };
        dibujo(5, 10, nube, "ab", 0xfff2e0, 0xe0a890);
        dibujo(22, 15, nube, "ab", 0xffe6d0, 0xc88c90);
        // El mar con el reflejo del sol
        for (int y = 24; y < 36; y++) {
            for (int x = 4; x < 36; x++) {
                px(x, y, mix(0x3f78a8, 0x1c2f5e, (y - 24) / 12.0));
            }
        }
        for (int y = 24; y < 36; y++) {
            int w = 7 - (y - 24) / 2 - (y % 2) * 2;
            rect(20 - w, y, 20 + w, y, y % 2 == 0 ? 0xffd884 : 0xe89a5c);
        }
        for (int k = 0; k < 6; k++) {
            int x = 6 + (k * 13) % 27, y = 26 + (k * 5) % 9;
            rect(x, y, x + 2, y, 0x9ad0e0);
        }
    }

    static void core() {
        disco(20, 20, 13, 0x1c2c28);
        // Un cristal rodeado de raíces: lo que sostiene a los demás
        for (int k = 0; k < 6; k++) {
            double g = Math.toRadians(k * 60 + 30);
            for (double d = 7; d < 15; d += 0.3) {
                double t = g + Math.sin(d * 0.6) * 0.18;
                int x = (int) Math.round(20 + Math.cos(t) * d), y = (int) Math.round(20 + Math.sin(t) * d);
                px(x, y, 0x8a5c34);
                px(x + 1, y, 0x5a3a20);
            }
            int x = (int) Math.round(20 + Math.cos(g) * 14.5), y = (int) Math.round(20 + Math.sin(g) * 14.5);
            rect(x - 1, y - 1, x + 1, y + 1, 0xe8b84a);
            px(x, y, 0xfff0b0);
        }
        String[] c = { "....a....", "...abc...", "..aabcc..", ".aaabccc.", ".awabcdc.", ".awabcdc.", ".awabcdc.", ".aaabccc.", ".aaabccc.", "..aabcc..", "...abc...",
                "....a...." };
        dibujo(16, 14, c, "abcdw", 0x9af0d0, 0x5ac8a8, 0x2f8a7c, 0x1f6660, 0xf0fff8);
    }

    static void monsters() {
        disco(29, 11, 5, 0xe8e4c0);
        disco(27, 10, 1, 0xc0bc98);
        disco(31, 13, 0.8, 0xc0bc98);
        // La cabeza del zombi asomando, con los ojos encendidos
        rect(11, 15, 28, 32, 0x0a1410);
        rect(12, 16, 27, 31, 0x3f6b3a);
        rect(12, 16, 27, 18, 0x2c4c2c);
        for (int k = 0; k < 14; k++) {
            int x = 12 + (k * 7) % 16, y = 18 + (k * 5) % 13;
            px(x, y, k % 2 == 0 ? 0x5a8a4a : 0x2c4c2c);
        }
        rect(14, 22, 17, 24, 0x0c1410);
        rect(22, 22, 25, 24, 0x0c1410);
        rect(15, 23, 16, 23, 0xff5a3c);
        rect(23, 23, 24, 23, 0xff5a3c);
        px(16, 23, 0xffd0a0);
        px(23, 23, 0xffd0a0);
        rect(18, 25, 21, 26, 0x2c4c2c);
        rect(16, 28, 23, 29, 0x101a12);
        px(17, 28, 0xd8d8b8);
        px(20, 28, 0xd8d8b8);
        px(22, 29, 0xd8d8b8);
        // Los dedos agarrados al borde de abajo
        for (int k = 0; k < 4; k++) {
            rect(6 + k * 2, 31 + k % 2, 6 + k * 2, 35, k % 2 == 0 ? 0x5a8a4a : 0x3f6b3a);
            rect(27 + k * 2, 31 + (k + 1) % 2, 27 + k * 2, 35, k % 2 == 0 ? 0x5a8a4a : 0x3f6b3a);
        }
    }

    // Un puesto de mercado: toldo a rayas, mostrador y tres mods (bloques) a la venta
    static void modmenu() {
        rect(4, 32, 35, 35, 0x3f6128);
        rect(4, 32, 35, 32, 0x6d9a3c);
        rect(8, 17, 9, 33, 0x6b4527);
        rect(30, 17, 31, 33, 0x4a2e1b);
        rect(10, 17, 29, 26, 0x1c1620);
        rect(8, 26, 31, 32, 0x8a5c34);
        rect(8, 26, 31, 26, 0xc08a50);
        for (int x = 9; x < 31; x += 5) {
            rect(x, 28, x, 32, 0x5a3a20);
        }
        int[][] m = { { 11, 0xe03a3f, 0x8a1f2a }, { 18, 0x5ac8a8, 0x2f7a6c }, { 25, 0xe8b84a, 0x9a6a24 } };
        for (int[] q : m) {
            rect(q[0], 21, q[0] + 4, 25, q[2]);
            rect(q[0], 21, q[0] + 3, 24, q[1]);
            px(q[0], 21, mix(q[1], 0xffffff, 0.6));
        }
        for (int x = 6; x < 34; x++) {
            boolean blanca = (x - 6) / 4 % 2 == 1;
            int c = blanca ? 0xf6f0dc : 0x3c9a3a;
            int curva = (x - 6) % 4 == 0 || (x - 6) % 4 == 3 ? 0 : 1;
            rect(x, 9, x, 17 + curva, c);
            px(x, 17 + curva, mix(c, 0, 0.3));
            px(x, 9, mix(c, 0xffffff, 0.35));
        }
    }

    // Una cara de perfil gritando y las ondas de su voz
    static void voice() {
        rect(7, 11, 19, 30, 0xe8b48a);
        rect(7, 9, 19, 14, 0x4a2e1b);
        rect(7, 14, 10, 24, 0x4a2e1b);
        rect(19, 18, 21, 21, 0xe8b48a);
        rect(19, 21, 21, 21, 0xb07c58);
        rect(15, 17, 17, 19, 0xffffff);
        rect(16, 17, 17, 19, 0x3a4a78);
        rect(14, 15, 18, 15, 0x33200f);
        rect(14, 24, 19, 28, 0x5a1420);
        rect(15, 24, 19, 24, 0xfff4e8);
        rect(15, 27, 18, 28, 0xd8566a);
        rect(7, 31, 17, 35, 0x3f9a8c);
        rect(7, 31, 17, 31, 0x6ac8b8);
        for (int k = 0; k < 3; k++) {
            double r = 6 + k * 4.5;
            for (double g = -48; g <= 48; g += 1.5) {
                int x = (int) Math.round(19 + Math.cos(Math.toRadians(g)) * r), y = (int) Math.round(26 + Math.sin(Math.toRadians(g)) * r);
                if (x < 36 && y < 36) {
                    px(x, y, k == 0 ? 0xfff4c0 : k == 1 ? 0xffd070 : 0xe89a4c);
                    px(x + 1, y, k == 0 ? 0xffe08a : k == 1 ? 0xd89a40 : 0xb8683a);
                }
            }
        }
    }

    // Lo que ven tus ojos: el campo, la mira y tus dos brazos
    static void firstperson() {
        rect(4, 21, 35, 35, 0x4f8a3c);
        rect(4, 21, 35, 21, 0x86c050);
        for (int k = 0; k < 16; k++) {
            px(5 + (k * 11) % 30, 23 + (k * 7) % 12, k % 2 == 0 ? 0x86c050 : 0x3f6b30);
        }
        dibujo(22, 8, new String[] { "...aaa...", ".aaaaaaa.", "aaaaaaaaa", ".bbbbbbb." }, "ab", 0xffffff, 0xc8dcec);
        rect(8, 14, 12, 18, 0x3f6b30);
        rect(7, 15, 13, 17, 0x4f8a3c);
        rect(10, 19, 10, 21, 0x5a3a20);
        for (int i = 0; i < 13; i++) {
            int c = i < 4 ? 0xe8b48a : 0xd8703c;
            rect(24 + i, 23 + i, 29 + i, 23 + i, c);
            px(24 + i, 23 + i, mix(c, 0, 0.35));
            px(29 + i, 23 + i, mix(c, 0xffffff, 0.25));
            rect(10 - i, 23 + i, 15 - i, 23 + i, c);
            px(15 - i, 23 + i, mix(c, 0, 0.35));
            px(10 - i, 23 + i, mix(c, 0xffffff, 0.25));
        }
        rect(17, 19, 23, 19, 0xffffff);
        rect(20, 16, 20, 22, 0xffffff);
    }

    // Una cámara de cine, con su objetivo y la luz de grabar
    static void camera() {
        disco(14, 13, 5, 0x14121c);
        disco(14, 13, 4, 0x8a8496);
        disco(14, 13, 1.3, 0x2a2634);
        disco(24, 12, 6, 0x14121c);
        disco(24, 12, 5, 0xa8a2b4);
        disco(24, 12, 1.6, 0x2a2634);
        rect(7, 17, 28, 30, 0x14121c);
        rect(8, 18, 27, 29, 0x5c566c);
        rect(8, 18, 27, 19, 0x8a8496);
        rect(8, 28, 27, 29, 0x3a3548);
        for (int i = 0; i < 6; i++) {
            rect(28 + i, 22 - i, 28 + i, 25 + i, i == 5 ? 0x14121c : 0x7a7488);
        }
        rect(33, 18, 34, 29, 0x9ad8f0);
        disco(14, 23.5, 3.4, 0x14121c);
        disco(14, 23.5, 2.4, 0x5ac8e8);
        px(13, 22, 0xffffff);
        rect(22, 21, 24, 23, 0xff4a3c);
        px(22, 21, 0xffc0b0);
        for (int i = 0; i < 5; i++) {
            px(14 - i, 31 + i, 0xc08a50);
            px(18, 31 + i, 0x8a5c34);
            px(22 + i, 31 + i, 0xc08a50);
        }
    }

    // Una pantalla con la gráfica de los fotogramas: todos verdes menos un tirón en rojo, que una lupa ha pillado
    static void monitor() {
        rect(6, 7, 33, 28, 0x101418);
        rect(7, 8, 32, 27, 0x6c7466);
        rect(7, 8, 32, 8, 0xa4ac9a);
        rect(8, 9, 31, 26, 0x101418);
        rect(9, 10, 30, 25, 0x1c2a24);
        for (int x = 9; x <= 30; x += 2) {
            px(x, 18, 0x4a6a54);
        }
        int[] alto = { 4, 6, 5, 7, 15, 5, 6 };
        for (int k = 0; k < alto.length; k++) {
            int x = 10 + k * 3;
            boolean tiron = k == 4;
            rect(x, 26 - alto[k], x + 1, 25, tiron ? 0xe0533f : 0x4b9c34);
            rect(x, 26 - alto[k], x, 25, tiron ? 0xff8a6a : 0x8fd16e);
        }
        rect(17, 29, 22, 31, 0x3a4038);
        rect(12, 32, 27, 33, 0x101418);
        rect(12, 32, 27, 32, 0x6c7466);
        // La lupa, alrededor del tirón
        for (int i = 0; i < 8; i++) {
            rect(28 + i, 22 + i, 30 + i, 23 + i, i < 2 ? 0x2a1a12 : 0x8a5c34);
            px(30 + i, 22 + i, i < 2 ? 0x2a1a12 : 0xc08a50);
            px(28 + i, 23 + i, 0x2a1a12);
        }
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                double d = Math.hypot(x - 22.5, y - 16);
                if (d <= 8.6 && d > 7.6) {
                    p[y][x] = 0x2a1a12;
                } else if (d <= 7.6 && d > 5.9) {
                    p[y][x] = x + y < 38 ? 0xffe9a0 : 0xe8b84a;
                } else if (d <= 5.9) {
                    p[y][x] = mix(p[y][x], 0xbfe8ff, 0.09);
                }
            }
        }
        rect(18, 13, 18, 14, 0xf0fbff);
        px(19, 12, 0xf0fbff);
    }

    // Comfy's Thoughts: el mismo personaje de Voice, mirando arriba, con una nube de pensamiento y un diamante dentro
    static void thoughts() {
        int[] sombra = { 0x6f7fb4, 0xf4f7ff, 0xc9d4f2 };
        double[][] nube = { { 20, 12, 4 }, { 25, 10, 5 }, { 30, 12.5, 4.2 }, { 22.5, 15.5, 4 }, { 28, 16, 4 } };
        for (double[] n : nube) {
            disco(n[0], n[1], n[2] + 1, sombra[0]);
        }
        for (double[] n : nube) {
            disco(n[0], n[1] + 0.6, n[2], sombra[2]);
        }
        for (double[] n : nube) {
            disco(n[0], n[1] - 0.6, n[2] - 0.6, sombra[1]);
        }
        disco(16, 19, 1.9, sombra[0]);
        disco(16, 19, 1.1, sombra[1]);
        rect(11, 18, 12, 19, sombra[1]);
        dibujo(21, 9, new String[] { "..ooooo..", ".owaabbo.", "owaabbbco", "obbbbbcco", ".obbbcco.", "..obcco..", "...oco...", "....o...." },
                "owabc", 0x14506a, 0xffffff, 0xa8f4f0, 0x4fd0d8, 0x2a93b0);
        rect(6, 22, 16, 34, 0xe8b48a);
        rect(6, 21, 16, 24, 0x4a2e1b);
        rect(6, 24, 8, 31, 0x4a2e1b);
        rect(7, 21, 14, 21, 0x6b4527);
        rect(17, 28, 17, 30, 0xe8b48a);
        rect(17, 30, 17, 30, 0xb07c58);
        rect(12, 26, 15, 28, 0xffffff);
        rect(14, 26, 15, 27, 0x3a4a78);
        rect(12, 25, 15, 25, 0x33200f);
        rect(13, 32, 16, 32, 0x9a5a48);
        rect(6, 35, 17, 35, 0x3f9a8c);
    }

    // Tales: un libro de cuentos abierto del que salen un árbol, la luna y chispas
    static void tales() {
        int[] tapa = { 0x2b1420, 0x8c3b34, 0xb8553f };
        // el resplandor que sale de las páginas
        for (int y = 9; y <= 25; y++) {
            int m = 4 + (25 - y) / 2;
            for (int x = 20 - m; x <= 19 + m; x++) {
                double t = 0.42 * (y - 7) / 18.0 * (1 - Math.abs(x - 19.5) / (m + 2.0)) + ((x + y) % 2 == 0 ? 0.03 : 0);
                px(x, y, mix(p[y][x], 0xffd98a, Math.round(t * 6) / 6.0));
            }
        }
        // la tapa, por debajo de las hojas
        for (int i = 0; i < 14; i++) {
            int alto = i < 3 ? 1 : i < 9 ? 0 : 1;
            for (int s = 0; s < 2; s++) {
                int x = s == 0 ? 19 - i : 20 + i;
                rect(x, 23 + alto, x, 34 - (i < 2 ? 0 : 1), tapa[0]);
                rect(x, 24 + alto, x, 33 - (i < 2 ? 0 : 1), i == 13 ? tapa[0] : i > 10 ? tapa[2] : tapa[1]);
            }
        }
        // las hojas, curvadas hacia el lomo
        int[] papel = { 0xfff3d2, 0xf0d9a8, 0xcfae78, 0x9a7a52 };
        int[] curva = { 3, 2, 1, 0, 0, 0, 0, 0, 1, 1, 2 };
        for (int i = 0; i < 11; i++) {
            for (int s = 0; s < 2; s++) {
                int x = s == 0 ? 19 - i : 20 + i;
                int arriba = 21 + curva[i];
                rect(x, arriba, x, arriba + 9, i == 0 ? papel[2] : i == 1 ? papel[1] : papel[0]);
                px(x, arriba + 9, papel[2]);
                px(x, arriba + 10, papel[3]);
                // renglones escritos
                if (i >= 3 && i <= 9 && !(s == 1 && i > 7)) {
                    px(x, 25, 0xb0895c);
                    px(x, 27, i == 6 ? papel[0] : 0xb0895c);
                    if (i < 8) {
                        px(x, 29, 0xb0895c);
                    }
                }
            }
        }
        // la cinta para marcar la página
        rect(25, 31, 26, 34, 0x5fae5a);
        px(25, 35, 0x3f7a42);
        // el árbol del cuento
        rect(19, 18, 20, 23, 0x5a3a26);
        rect(20, 18, 20, 23, 0x3e2619);
        dibujo(13, 6, new String[] {
                "......aa......", ".....abbc.....", "....aabbcd....", "....abbccd....", "...abbbccdd...", "..aabbbccccd..",
                "...abbcccdd...", ".aabbbbcccddd.", "aabbbbccccccdd", ".abbbcccccddd.", "...bbccccdd...", "......dd......" }, "abcd", 0xc6e27a,
                0x86bd4e, 0x4f8f42, 0x2c5a38);
        // la luna y las chispas
        disco(30, 10, 3.2, 0xfff0c0);
        disco(31.4, 9, 2.6, p[5][33]);
        int[][] chispas = { { 8, 9 }, { 10, 17 }, { 30, 18 } };
        for (int[] c : chispas) {
            px(c[0], c[1], 0xfffbe6);
            px(c[0] - 1, c[1], 0xffc95e);
            px(c[0] + 1, c[1], 0xffc95e);
            px(c[0], c[1] - 1, 0xffc95e);
            px(c[0], c[1] + 1, 0xffc95e);
        }
        px(12, 12, 0xffd98a);
        px(28, 15, 0xffd98a);
        px(7, 19, 0xffd98a);
        px(33, 16, 0xffd98a);
    }
}
