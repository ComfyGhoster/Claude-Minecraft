package com.comfyghoster.comfysmodmenu.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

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

    // Una foto con las esquinas recortadas de verdad (se ve lo que haya detrás, sea del color que sea). u, v, uw, vh = el trozo de la textura
    static void image(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, float u, float v, float uw, float vh, int texW, int texH,
            int radius) {
        int r = Math.min(radius, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            strip(g, texture, x, y, w, h, u, v, uw, vh, texW, texH, INSET[r][i], i, 1);
            strip(g, texture, x, y, w, h, u, v, uw, vh, texW, texH, INSET[r][i], h - i - 1, 1);
        }
        strip(g, texture, x, y, w, h, u, v, uw, vh, texW, texH, 0, r, h - 2 * r);
    }

    // Unas cuantas filas de la foto, metidas "inset" píxeles por cada lado
    private static void strip(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, float u, float v, float uw, float vh, int texW,
            int texH, int inset, int row, int rows) {
        if (rows <= 0 || w <= 2 * inset) {
            return;
        }
        // (blit solo admite trozos de textura enteros: todo por 1000, y así caben los decimales)
        int k = 1000;
        g.blit(texture, x + inset, y + row, w - 2 * inset, rows, (u + uw * inset / w) * k, (v + vh * row / h) * k,
                Math.max(1, Math.round(uw * (w - 2 * inset) / w * k)), Math.max(1, Math.round(vh * rows / h * k)), texW * k, texH * k);
    }

    // Llena el hueco: se recorta lo que sobra de la foto
    static void cover(GuiGraphics g, RemoteImages.Image image, int x, int y, int w, int h, int radius) {
        float k = Math.max(w / (float) image.width(), h / (float) image.height());
        float uw = Math.min(image.width(), w / k);
        float vh = Math.min(image.height(), h / k);
        image(g, image.texture(), x, y, w, h, (image.width() - uw) / 2, (image.height() - vh) / 2, uw, vh, image.width(), image.height(), radius);
    }

    // Entera, centrada en el hueco
    static void contain(GuiGraphics g, RemoteImages.Image image, int x, int y, int w, int h, int radius) {
        float k = Math.min(w / (float) image.width(), h / (float) image.height());
        int dw = Math.max(1, Math.round(image.width() * k));
        int dh = Math.max(1, Math.round(image.height() * k));
        image(g, image.texture(), x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, 0, 0, image.width(), image.height(), image.width(), image.height(), radius);
    }

    // El radio de un icono, según su tamaño
    static int ofIcon(int size) {
        return size >= 34 ? 4 : size >= 22 ? 3 : 2;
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
