package com.comfyghoster.comfyscombat.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// Un ESCUDITO MONOCROMO pixelado (9x11 píxeles de la interfaz), con el mismo lenguaje que los círculos de cooldown del dash y la esquiva
// de Comfy's Movements (CooldownHud): solo grises translúcidos, cada píxel un cuadradito de la cuadrícula de la interfaz.
//  - fondo: gris oscuro translúcido (60, a media opacidad), como la parte vacía del arco del dash
//  - relleno: gris claro (190) que sube de ABAJO ARRIBA; al quedar lleno brilla en blanco (245) un momento, como el dash al quedar listo
//  - el borde del escudo va algo más oscuro que su interior lleno, para que se lea la forma sin usar colores
//  - "marcas": muescas de 1 píxel en los lados donde acaba cada carga (si hay más de una)
//  - grietas: líneas finas que se abren en el relleno (la guardia del rival)
// Lo usan tus cargas de parry (ParryChargesHud, bajo la mira) y la guardia del rival (FencingClient, encima de la mira)
final class ShieldIcon {
    static final int W = 9;
    static final int H = 11;

    // # = escudo, . = nada
    private static final String[] SHAPE = {
            "#########",
            "#########",
            "#########",
            "#########",
            "#########",
            "#########",
            ".#######.",
            ".#######.",
            "..#####..",
            "...###...",
            "....#....",
    };
    // Las grietas: un píxel con el número N se abre desde el grado de grieta N
    private static final String[] CRACKS = {
            ".........",
            ".....1...",
            "....1....",
            "....12...",
            "...2..2..",
            "..2...3..",
            "...3..3..",
            "....3....",
            ".........",
            ".........",
            ".........",
    };
    // La misma opacidad de serie que los círculos del dash (hudOpacity de Movements)
    static final float OPACITY = 0.85f;

    private ShieldIcon() {
    }

    // Dibuja el escudo en (x, y). fill = cuánto está lleno (0..1, de abajo arriba); charges = cuántas cargas (las muescas; 1 = ninguna);
    // cracks = 0..3; flash = brillo blanco del relleno (0..1, al quedar lleno); bright = el fondo se aclara (0..1, al temblar);
    // red = tinte rojo de alerta (0..1, solo en un parpadeo); alpha = visibilidad (0..1)
    static void draw(GuiGraphics g, int x, int y, float fill, int charges, int cracks, float flash, float bright, float red, float alpha) {
        float opacity = OPACITY * alpha;
        int fillValue = Math.round(Mth.lerp(flash, 190.0f, 245.0f));
        for (int row = 0; row < H; row++) {
            String line = SHAPE[row];
            // Fila desde abajo (0 = la de abajo) y si está llena (la fila se llena cuando el relleno pasa por su mitad)
            int fromBottom = H - 1 - row;
            boolean filled = (fromBottom + 0.5f) / H <= fill;
            for (int col = 0; col < W; col++) {
                if (line.charAt(col) != '#') {
                    continue;
                }
                boolean edge = col == 0 || col == W - 1 || line.charAt(col - 1) != '#' || line.charAt(col + 1) != '#'
                        || row == 0 || SHAPE[row + (row < H - 1 ? 1 : 0)].charAt(col) != '#';
                // Las muescas de las cargas: en los dos lados, en la fila donde acaba cada una
                if (edge && charges > 1 && isNotch(row, col, line, charges)) {
                    continue;
                }
                int value;
                float a;
                if (filled) {
                    value = edge ? Math.round(fillValue * 0.8f) : fillValue;
                    a = opacity;
                    char k = CRACKS[row].charAt(col);
                    if (k != '.' && k - '0' <= cracks) {
                        // (la grieta: un hueco por el que se ve el fondo)
                        value = 60;
                        a = opacity * 0.5f;
                    }
                } else {
                    value = Math.round(Mth.lerp(bright, 60.0f, 150.0f));
                    a = opacity * (0.5f + 0.25f * bright);
                }
                int rgb = (value << 16) | (value << 8) | value;
                if (red > 0.0f) {
                    rgb = mix(rgb, 0xE0402E, red);
                }
                px(g, x + col, y + row, rgb, a);
            }
        }
    }

    // ¿Es este píxel del borde una muesca? (el primero y el último de su fila, en la fila donde termina una carga)
    private static boolean isNotch(int row, int col, String line, int charges) {
        int first = line.indexOf('#');
        int last = line.lastIndexOf('#');
        if (col != first && col != last) {
            return false;
        }
        for (int k = 1; k < charges; k++) {
            int boundary = H - Math.round(H * k / (float) charges);
            if (row == boundary) {
                return true;
            }
        }
        return false;
    }

    static void px(GuiGraphics g, int x, int y, int rgb, float alpha) {
        if (alpha <= 0.003f) {
            return;
        }
        int a = Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f);
        g.fill(x, y, x + 1, y + 1, (a << 24) | (rgb & 0xFFFFFF));
    }

    static int mix(int from, int to, float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        int r = Math.round(Mth.lerp(t, (from >> 16) & 255, (to >> 16) & 255));
        int gr = Math.round(Mth.lerp(t, (from >> 8) & 255, (to >> 8) & 255));
        int b = Math.round(Mth.lerp(t, from & 255, to & 255));
        return (r << 16) | (gr << 8) | b;
    }
}
