package com.comfyghoster.comfysterrain.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

// El aspecto de las pantallas de Comfy's Terrain, acorde con la serie: fondo de madera oscura y cálida, letras crema y doradas,
// opciones SIN cajas (solo texto con una línea que se apaga a los lados) y el mapa dentro de un marco de madera tallada
public final class TerrainUi {
    public static final int GOLD = 0xE9C873;
    public static final int TEXT = 0xEDE3CF;
    public static final int TEXT_DIM = 0xB9AC92;
    public static final int TEXT_OFF = 0x766C5C;
    public static final int ACCENT = 0x9CCB6A;   // verde hoja
    public static final int WOOD_DARK = 0x2A1C11;
    public static final int WOOD = 0x5B3B22;
    public static final int WOOD_LIGHT = 0x8A5D36;

    private TerrainUi() {
    }

    public static int argb(float alpha, int rgb) {
        return (Math.max(4, Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f)) << 24) | (rgb & 0xFFFFFF);
    }

    public static float seconds() {
        return (System.currentTimeMillis() % 10000000L) / 1000.0f;
    }

    public static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    public static void tick() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.7f, 0.25f));
    }

    // Fondo: madera oscura con vetas suaves que se mueven muy despacio, y viñeta negra en los bordes
    public static void background(GuiGraphics g, int w, int h) {
        g.fillGradient(0, 0, w, h, 0xFF2B1D12, 0xFF120C07);
        float t = seconds() * 0.15f;
        for (int x = 0; x < w; x += 3) {
            double v = Math.sin(x * 0.045 + Math.sin(x * 0.011) * 3.0 + t) * 0.5 + Math.sin(x * 0.17 + 1.3) * 0.3;
            int a = (int) Math.round(10 + 9 * v);
            if (a > 0) {
                g.fill(x, 0, x + 1, h, (a << 24) | 0x8A5D36);
            }
        }
        // Viñeta
        int edge = Math.max(20, w / 10);
        for (int i = 0; i < edge; i++) {
            float f = 1.0f - i / (float) edge;
            int a = Math.round(f * f * 150);
            g.fill(i, 0, i + 1, h, a << 24);
            g.fill(w - i - 1, 0, w - i, h, a << 24);
        }
        int edgeY = Math.max(14, h / 10);
        for (int i = 0; i < edgeY; i++) {
            float f = 1.0f - i / (float) edgeY;
            int a = Math.round(f * f * 140);
            g.fill(0, i, w, i + 1, a << 24);
            g.fill(0, h - i - 1, w, h - i, a << 24);
        }
    }

    public static void fadeLine(GuiGraphics g, int x, int y, int w, float alpha, int rgb) {
        for (int i = 0; i < w; i++) {
            float f = 1.0f - i / (float) w;
            g.fill(x + i, y, x + i + 1, y + 1, (Math.max(4, Math.round(f * 0xC0 * alpha)) << 24) | (rgb & 0xFFFFFF));
        }
    }

    public static void centerLine(GuiGraphics g, int cx, int y, int half, float alpha, int rgb) {
        for (int i = 0; i < half; i++) {
            float f = 1.0f - i / (float) half;
            int a = Math.max(3, Math.round(f * 0xC0 * alpha)) << 24;
            g.fill(cx + i, y, cx + i + 1, y + 1, a | (rgb & 0xFFFFFF));
            g.fill(cx - i - 1, y, cx - i, y + 1, a | (rgb & 0xFFFFFF));
        }
    }

    public static void arrow(GuiGraphics g, int x, int cy, boolean right, int argb) {
        for (int c = 0; c < 4; c++) {
            int col = right ? x + c : x + 3 - c;
            g.fill(col, cy - 3 + c, col + 1, cy + 4 - c, argb);
        }
    }

    // Una hojita (rombo con nervio) para marcar lo elegido
    public static void leaf(GuiGraphics g, int x, int cy, int argb) {
        g.fill(x + 1, cy - 1, x + 5, cy + 2, argb);
        g.fill(x + 2, cy - 2, x + 4, cy + 3, argb);
        g.fill(x, cy, x + 1, cy + 1, argb);
        g.fill(x + 5, cy, x + 7, cy + 1, argb & 0xAAFFFFFF);
    }

    // Botón de texto sin caja: al pasar el ratón se ilumina, salen dos flechitas verdes que laten y una línea debajo
    public static void button(GuiGraphics g, Font font, int x, int y, int w, int h, Component label, boolean hot, boolean active) {
        int color = !active ? TEXT_OFF : hot ? 0xFFFFFF : TEXT;
        int textW = Math.min(font.width(label), w - 16);
        int cx = x + w / 2;
        int cy = y + h / 2;
        label(g, font, label, x, y, w, h, color);
        if (hot && active) {
            int beat = Math.round((Mth.sin(seconds() * 5.0f) + 1.0f) * 1.2f);
            arrow(g, cx - textW / 2 - 8 - beat, cy, false, 0xFF000000 | ACCENT);
            arrow(g, cx + textW / 2 + 5 + beat, cy, true, 0xFF000000 | ACCENT);
            centerLine(g, cx, y + h - 2, textW / 2 + 6, 1.0f, GOLD);
        } else if (active) {
            centerLine(g, cx, y + h - 2, textW / 2 + 2, 0.3f, 0xFFFFFF);
        }
    }

    public static void label(GuiGraphics g, Font font, Component label, int x, int y, int w, int h, int color) {
        int textW = font.width(label);
        float scale = textW > w - 4 ? Math.max(0.6f, (w - 4) / (float) textW) : 1.0f;
        g.pose().pushPose();
        g.pose().translate(x + w / 2.0f, y + (h - 8 * scale) / 2.0f, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, label, -textW / 2, 0, 0xFF000000 | color, true);
        g.pose().popPose();
    }

    // Texto escalado (para títulos)
    public static void text(GuiGraphics g, Font font, Component c, float x, float y, float scale, int argb) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, c, 0, 0, argb, true);
        g.pose().popPose();
    }

    // Deslizador: pista fina tallada, parte llena dorada-verde y un nudo de madera
    public static void slider(GuiGraphics g, int x, int y, int w, double value, double defValue, boolean hot) {
        int ty = y;
        g.fill(x, ty, x + w, ty + 1, 0x60000000);
        g.fill(x, ty + 1, x + w, ty + 2, 0x30FFFFFF);
        // Marca del valor por defecto
        int dx = x + (int) Math.round(w * Mth.clamp(defValue, 0.0, 1.0));
        g.fill(dx, ty - 2, dx + 1, ty + 4, 0x50FFFFFF);
        int filled = (int) Math.round(w * Mth.clamp(value, 0.0, 1.0));
        int thick = hot ? 2 : 1;
        g.fillGradient(x, ty - thick + 1, x + filled, ty + 1, 0xFF000000 | GOLD, 0xFF000000 | ACCENT);
        int kx = x + filled;
        int k = hot ? 4 : 3;
        g.fill(kx - k, ty - k, kx + k, ty + k + 1, 0xFF000000 | WOOD_DARK);
        g.fill(kx - k + 1, ty - k + 1, kx + k - 1, ty + k, 0xFF000000 | (hot ? WOOD_LIGHT : WOOD));
        g.fill(kx - k + 1, ty - k + 1, kx + k - 1, ty - k + 2, 0x60FFFFFF);
    }

    // Marco de madera tallada alrededor del mapa, con clavos dorados en las esquinas
    public static void frame(GuiGraphics g, int x, int y, int w, int h) {
        int b = 6;
        g.fill(x - b - 2, y - b - 2, x + w + b + 2, y + h + b + 2, 0x90000000);
        g.fill(x - b, y - b, x + w + b, y + h + b, 0xFF000000 | WOOD_DARK);
        g.fill(x - b + 1, y - b + 1, x + w + b - 1, y + h + b - 1, 0xFF000000 | WOOD);
        // vetas
        for (int i = 0; i < w + 2 * b; i += 5) {
            int a = 40 + (int) (25 * Math.sin(i * 0.7));
            g.fill(x - b + i, y - b + 2, x - b + i + 2, y - b + 3, (a << 24) | WOOD_LIGHT);
            g.fill(x - b + i, y + h + b - 3, x - b + i + 2, y + h + b - 2, (a << 24) | WOOD_DARK);
        }
        g.fill(x - b + 1, y - b + 1, x + w + b - 1, y - b + 2, 0x50FFFFFF);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFF000000 | WOOD_DARK);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF1A120A);
        int[][] corners = { { x - b + 1, y - b + 1 }, { x + w + b - 4, y - b + 1 }, { x - b + 1, y + h + b - 4 }, { x + w + b - 4, y + h + b - 4 } };
        for (int[] c : corners) {
            g.fill(c[0], c[1], c[0] + 3, c[1] + 3, 0xFF000000 | GOLD);
            g.fill(c[0], c[1], c[0] + 1, c[1] + 1, 0xFFFFF4C0);
        }
    }
}
