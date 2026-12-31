package com.comfyghoster.comfystales.client.intro;

import com.comfyghoster.comfystales.client.ui.TalesUi;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// "MOJANG STUDIOS" con letras de BLOQUES, en el estilo de los títulos de Minecraft (letras pixeladas de piedra con volumen), pero
// con letras diseñadas aquí: cada letra es una cuadrícula de 5 de alto; cada casilla es un bloque con textura de piedra moteada, un
// canto 3D más oscuro hacia abajo y un contorno negro alrededor de todo.
// Animación: las letras CAEN desde arriba una a una, muy rápido (acelerando), y al tocar su sitio se aplastan un poco y dan un
// pequeño rebote. Primero MOJANG y luego STUDIOS, más pequeño.
// Se dibuja en píxeles reales (lo prepara StudioLetters).
final class BlockLetters {
    private static final int ROWS = 5;

    private BlockLetters() {
    }

    private static String[] glyph(char c) {
        return switch (c) {
            case 'M' -> new String[] {"#...#", "##.##", "#.#.#", "#...#", "#...#"};
            case 'O' -> new String[] {".###.", "#...#", "#...#", "#...#", ".###."};
            case 'J' -> new String[] {"..###", "...#.", "...#.", "#..#.", ".##.."};
            case 'A' -> new String[] {".###.", "#...#", "#####", "#...#", "#...#"};
            case 'N' -> new String[] {"#...#", "##..#", "#.#.#", "#..##", "#...#"};
            case 'G' -> new String[] {".####", "#....", "#.###", "#...#", ".###."};
            case 'S' -> new String[] {".####", "#....", ".###.", "....#", "####."};
            case 'T' -> new String[] {"#####", "..#..", "..#..", "..#..", "..#.."};
            case 'U' -> new String[] {"#...#", "#...#", "#...#", "#...#", ".###."};
            case 'D' -> new String[] {"####.", "#...#", "#...#", "#...#", "####."};
            case 'I' -> new String[] {"###", ".#.", ".#.", ".#.", "###"};
            default -> new String[] {"...", "...", "...", "...", "..."};
        };
    }

    private static boolean filled(String[] glyph, int col, int row) {
        return row >= 0 && row < ROWS && col >= 0 && col < glyph[row].length() && glyph[row].charAt(col) == '#';
    }

    private static float hash(int n) {
        float s = Mth.sin(n * 12.9898f + 4.1414f) * 43758.547f;
        return s - (float) Math.floor(s);
    }

    private static float wordCells(String word) {
        float total = 0;
        for (int i = 0; i < word.length(); i++) {
            total += glyph(word.charAt(i))[0].length() + (i < word.length() - 1 ? 1 : 0);
        }
        return total;
    }

    // Dibuja las dos palabras centradas en (cx, cy). t = segundos de animación, out = transparencia general
    static void draw(GuiGraphics g, float W, float H, float cx, float cy, float t, float out) {
        float bigCells = wordCells("MOJANG");
        float cell = Math.min(W * 0.52f / bigCells, H * 0.034f);
        float top = cy - ROWS * cell;
        // STUDIOS primero (queda DETRÁS de MOJANG mientras cae) y con una caída corta, para que no cruce por encima
        float small = cell * 0.42f;
        drawWord(g, "STUDIOS", cx, cy + cell * 1.25f, small, t, 0.95f, 0.05f, small * 4.0f, out, 0xC9C3B4, 97);
        drawWord(g, "MOJANG", cx, top, cell, t, 0.25f, 0.085f, -1.0f, out, 0xA7A7A2, 11);
    }

    private static void drawWord(GuiGraphics g, String word, float cx, float top, float cell, float t, float start, float stagger,
            float drop, float out, int stone, int seed) {
        float x = cx - wordCells(word) * cell * 0.5f;
        float fall = 0.26f;
        for (int i = 0; i < word.length(); i++) {
            String[] glyph = glyph(word.charAt(i));
            int cols = glyph[0].length();
            float t0 = start + i * stagger;
            if (t >= t0) {
                float p = (t - t0) / fall;
                float dy;
                float squash = 0.0f;
                if (p < 1.0f) {
                    // Cayendo desde fuera de la pantalla, cada vez más rápido
                    float from = drop > 0.0f ? drop : top + ROWS * cell * 1.6f;
                    dy = -from * (1.0f - p * p);
                } else {
                    // Al tocar: se aplasta y da un saltito que se apaga
                    float q = Mth.clamp((t - t0 - fall) / 0.24f, 0.0f, 1.0f);
                    dy = -Mth.sin(q * Mth.PI) * cell * 0.55f * (1.0f - q);
                    squash = (1.0f - q) * (1.0f - q) * 0.16f;
                }
                float alpha = out * Mth.clamp((t - t0) / (drop > 0.0f ? fall : 0.06f), 0.0f, 1.0f);
                float letterH = ROWS * cell;
                g.pose().pushPose();
                // El aplastamiento, desde la base de la letra
                g.pose().translate(x + cols * cell * 0.5f, top + letterH + dy, 0.0f);
                g.pose().scale(1.0f + squash * 0.6f, 1.0f - squash, 1.0f);
                g.pose().translate(-cols * cell * 0.5f, -letterH, 0.0f);
                drawGlyph(g, glyph, cell, alpha, stone, seed + i * 31);
                g.pose().popPose();
            }
            x += (cols + 1) * cell;
        }
    }

    // Una letra en (0, 0): contorno negro, canto oscuro hacia abajo y la cara de piedra moteada
    private static void drawGlyph(GuiGraphics g, String[] glyph, float cell, float alpha, int stone, int seed) {
        int cols = glyph[0].length();
        float depth = cell * 0.62f;
        float edge = Math.max(1.0f, cell * 0.13f);
        // 1) Contorno: cada bloque (y su canto) un poco más grande, en casi negro
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < cols; c++) {
                if (filled(glyph, c, r)) {
                    rect(g, c * cell - edge, r * cell - edge, cell + edge * 2, cell + depth + edge * 2, TalesUi.argb(alpha, 0x161616));
                }
            }
        }
        // 2) El canto 3D: la parte de abajo de los bloques, más oscura cuanto más abajo
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < cols; c++) {
                if (filled(glyph, c, r) && !filled(glyph, c, r + 1)) {
                    g.fillGradient(Math.round(c * cell), Math.round((r + 1) * cell), Math.round((c + 1) * cell),
                            Math.round((r + 1) * cell + depth), TalesUi.argb(alpha, shade(stone, 0.52f)), TalesUi.argb(alpha, shade(stone, 0.36f)));
                }
            }
        }
        // 3) La cara: cada bloque en 4x4 trocitos de piedra con tonos al azar (siempre los mismos), borde de arriba más claro
        int sub = 4;
        float s = cell / sub;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < cols; c++) {
                if (!filled(glyph, c, r)) {
                    continue;
                }
                for (int sy = 0; sy < sub; sy++) {
                    for (int sx = 0; sx < sub; sx++) {
                        float n = hash(seed + (r * 8 + c) * 37 + sy * 5 + sx);
                        float tone = 0.86f + 0.22f * n;
                        if (sy == 0 && !filled(glyph, c, r - 1)) {
                            tone += 0.14f;
                        }
                        if (sx == 0 && !filled(glyph, c - 1, r)) {
                            tone += 0.06f;
                        }
                        if (sy == sub - 1 && !filled(glyph, c, r + 1)) {
                            tone -= 0.10f;
                        }
                        rect(g, c * cell + sx * s, r * cell + sy * s, s, s, TalesUi.argb(alpha, shade(stone, tone)));
                    }
                }
            }
        }
    }

    private static void rect(GuiGraphics g, float x, float y, float w, float h, int argb) {
        g.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), argb);
    }

    private static int shade(int rgb, float f) {
        int r = Mth.clamp(Math.round(((rgb >> 16) & 0xFF) * f), 0, 255);
        int gr = Mth.clamp(Math.round(((rgb >> 8) & 0xFF) * f), 0, 255);
        int b = Mth.clamp(Math.round((rgb & 0xFF) * f), 0, 255);
        return (r << 16) | (gr << 8) | b;
    }
}
