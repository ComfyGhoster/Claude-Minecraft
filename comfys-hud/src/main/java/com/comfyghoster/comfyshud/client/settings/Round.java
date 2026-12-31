package com.comfyghoster.comfyshud.client.settings;

import net.minecraft.client.gui.GuiGraphics;

// Rectángulos con las esquinas redondeadas, en escalones de un píxel (como el resto de la interfaz). El radio va de 1 a 5
final class Round {
    // Cuánto se mete cada fila, de la más pegada al borde hacia dentro
    private static final int[][] INSET = { {}, { 1 }, { 2, 1 }, { 3, 1, 1 }, { 4, 2, 1, 1 }, { 5, 3, 2, 1, 1 } };

    private Round() {
    }

    static void fill(GuiGraphics g, int x0, int y0, int x1, int y1, int radius, int color) {
        draw(g, x0, y0, x1, y1, radius, radius, color);
    }

    // Solo las esquinas de arriba
    static void top(GuiGraphics g, int x0, int y0, int x1, int y1, int radius, int color) {
        draw(g, x0, y0, x1, y1, radius, 0, color);
    }

    // Solo las esquinas de abajo
    static void bottom(GuiGraphics g, int x0, int y0, int x1, int y1, int radius, int color) {
        draw(g, x0, y0, x1, y1, 0, radius, color);
    }

    private static void draw(GuiGraphics g, int x0, int y0, int x1, int y1, int above, int below, int color) {
        // (demasiado pequeño para redondearlo)
        if (y1 - y0 < above + below || x1 - x0 < 2 * Math.max(above, below)) {
            if (x1 > x0 && y1 > y0) {
                g.fill(x0, y0, x1, y1, color);
            }
            return;
        }
        // (las filas no se pisan entre sí: así los colores transparentes salen parejos)
        for (int i = 0; i < above; i++) {
            int inset = INSET[above][i];
            g.fill(x0 + inset, y0 + i, x1 - inset, y0 + i + 1, color);
        }
        g.fill(x0, y0 + above, x1, y1 - below, color);
        for (int i = 0; i < below; i++) {
            int inset = INSET[below][i];
            g.fill(x0 + inset, y1 - i - 1, x1 - inset, y1 - i, color);
        }
    }
}
