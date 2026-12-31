package com.comfyghoster.comfystales.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// El fondo de la pantalla de creación de personaje: un salón oscuro de piedra, como los de crear personaje de un MMORPG. Todo dibujado
// con rectángulos (sin texturas): la pared con sus columnas y arcos, dos antorchas que parpadean con su resplandor cálido, el suelo con
// sus losas en perspectiva, un foco de luz que cae del techo sobre el personaje (y su círculo de luz en el suelo), motas de polvo que
// flotan en el haz y los bordes de la pantalla oscurecidos
final class CharacterSalon {
    private CharacterSalon() {
    }

    static void render(GuiGraphics g, int w, int h, float time) {
        int floorY = (int) (h * 0.66f);
        // Pared: de un violeta muy oscuro arriba a casi negro
        g.fillGradient(0, 0, w, floorY, 0xFF17121D, 0xFF0C0A10);
        // Suelo
        g.fillGradient(0, floorY, w, h, 0xFF15111A, 0xFF060508);
        // Las juntas de las losas: líneas horizontales cada vez más separadas y líneas que convergen hacia el centro
        for (int i = 1; i < 7; i++) {
            int y = floorY + (int) ((h - floorY) * (i * i) / 49.0f);
            g.fill(0, y, w, y + 1, 0x18000000);
        }
        int cx = w / 2;
        for (int i = -6; i <= 6; i++) {
            int top = cx + i * 22;
            int bottom = cx + i * 90;
            line(g, top, floorY, bottom, h, 0x16000000);
        }
        // Zócalo
        g.fill(0, floorY - 3, w, floorY, 0xFF1E1824);
        g.fill(0, floorY, w, floorY + 1, 0xFF2A2230);
        // Columnas y arcos al fondo
        int columns = 6;
        for (int i = 0; i <= columns; i++) {
            int x = (int) (w * (i / (float) columns));
            int colW = Math.max(10, w / 40);
            g.fill(x - colW / 2, 0, x + colW / 2, floorY - 3, 0xFF100D14);
            g.fill(x - colW / 2, 0, x - colW / 2 + 1, floorY - 3, 0xFF221B28);
            g.fill(x + colW / 2 - 1, 0, x + colW / 2, floorY - 3, 0xFF09070B);
            // Capitel y basa
            g.fill(x - colW / 2 - 2, (int) (h * 0.12f), x + colW / 2 + 2, (int) (h * 0.12f) + 3, 0xFF1C1622);
            g.fill(x - colW / 2 - 2, floorY - 7, x + colW / 2 + 2, floorY - 3, 0xFF1C1622);
        }
        // Las antorchas: en la segunda columna por cada lado, con su resplandor que parpadea
        for (int side = -1; side <= 1; side += 2) {
            int tx = cx + side * (int) (w * (2.0f / columns));
            int ty = (int) (h * 0.34f);
            float flicker = 0.85f + 0.15f * Mth.sin(time * 0.35f + side) * Mth.sin(time * 0.13f + side * 2.0f);
            glow(g, tx, ty, (int) (h * 0.22f * flicker), 0xFF9A3C, 0.16f * flicker);
            glow(g, tx, ty, (int) (h * 0.07f * flicker), 0xFFC25A, 0.35f * flicker);
            // El soporte y la llama
            g.fill(tx - 1, ty + 2, tx + 1, ty + 10, 0xFF3A2A1C);
            g.fill(tx - 2, ty - 3, tx + 2, ty + 2, 0xFFFFB347);
            g.fill(tx - 1, ty - 6 + (int) (flicker * 2), tx + 1, ty - 2, 0xFFFFE08A);
        }
        // El foco: un haz que cae del techo sobre el centro
        int beamTop = 0;
        int beamBottom = floorY + (h - floorY) / 3;
        for (int y = beamTop; y < beamBottom; y += 2) {
            float t = (y - beamTop) / (float) (beamBottom - beamTop);
            int half = (int) (18 + t * (w * 0.11f));
            int alpha = (int) (24 * (0.35f + 0.65f * t));
            g.fill(cx - half, y, cx + half, y + 2, alpha << 24 | 0xFFEFD0);
        }
        // Su círculo de luz en el suelo
        int poolY = floorY + (h - floorY) / 3;
        for (int ring = 0; ring < 6; ring++) {
            float k = 1.0f - ring / 6.0f;
            ellipse(g, cx, poolY, (int) (w * 0.16f * k + 6), (int) (h * 0.05f * k + 2), (int) (14 + ring * 6) << 24 | 0xFFE6B8);
        }
        // Motas de polvo en el haz, subiendo despacio
        for (int i = 0; i < 40; i++) {
            float seed = i * 12.9898f;
            float px = cx + (frac(Mth.sin(seed) * 437.585f) - 0.5f) * w * 0.22f;
            float speed = 0.15f + frac(Mth.sin(seed * 1.7f) * 912.3f) * 0.25f;
            float py = beamBottom - frac((time * speed * 0.01f) + frac(Mth.sin(seed * 2.3f) * 172.1f)) * beamBottom;
            px += Mth.sin(time * 0.03f + i) * 3.0f;
            int alpha = (int) (60 + 80 * frac(Mth.sin(seed * 3.1f) * 53.7f));
            g.fill((int) px, (int) py, (int) px + 1, (int) py + 1, alpha << 24 | 0xFFF2D6);
        }
        // Bordes oscurecidos (viñeta)
        int edge = Math.max(30, w / 8);
        g.fillGradient(0, 0, w, h / 5, 0xA0000000, 0x00000000);
        g.fillGradient(0, h - h / 5, w, h, 0x00000000, 0xB0000000);
        for (int x = 0; x < edge; x += 2) {
            int alpha = (int) (150 * (1.0f - x / (float) edge) * (1.0f - x / (float) edge));
            g.fill(x, 0, x + 2, h, alpha << 24);
            g.fill(w - x - 2, 0, w - x, h, alpha << 24);
        }
    }

    // Un resplandor redondo y suave (círculos cada vez más pequeños y opacos)
    private static void glow(GuiGraphics g, int cx, int cy, int radius, int rgb, float strength) {
        for (int r = radius; r > 0; r -= Math.max(1, radius / 8)) {
            int alpha = (int) (255 * strength * 0.18f);
            ellipse(g, cx, cy, r, r, alpha << 24 | rgb);
        }
    }

    private static void ellipse(GuiGraphics g, int cx, int cy, int rx, int ry, int argb) {
        for (int dy = -ry; dy <= ry; dy++) {
            float t = dy / (float) Math.max(1, ry);
            int half = (int) (rx * Math.sqrt(Math.max(0.0f, 1.0f - t * t)));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, argb);
        }
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int argb) {
        int steps = Math.max(1, y1 - y0);
        for (int i = 0; i < steps; i += 2) {
            float t = i / (float) steps;
            int x = (int) Mth.lerp(t, x0, x1);
            g.fill(x, y0 + i, x + 1, y0 + i + 2, argb);
        }
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }
}
