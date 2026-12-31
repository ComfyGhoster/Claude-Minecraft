package com.comfyghoster.comfystales.client.loading;

import com.comfyghoster.comfystales.client.ui.TalesUi;
import com.mojang.math.Axis;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// Fondo parecido al del portal del End (dibujado aquí, sin texturas: así sirve incluso durante la carga del juego, cuando aún no
// hay texturas ni shaders): un fondo casi negro con un tinte verde azulado y varias capas de estrellas de colores (turquesa, verde,
// violeta) que giran y se desplazan a distinta velocidad, las de delante más grandes y rápidas, como si hubiera profundidad.
// Con "warp" (0..1) se cruza el portal: las estrellas salen disparadas hacia los bordes estirándose en rayas, el centro se llena de
// luz y unas ondas de distorsión se abren desde el centro.
// El tiempo es el del reloj del juego (no el de cada pantalla): así, al pasar de una pantalla a otra, el fondo sigue igual sin saltos.
public final class EndPortalBackdrop {
    private static final int[] COLORS = {0x2E9C8F, 0x1F7A80, 0x47B894, 0x8CE3D2, 0x2E6680, 0x6A4FA0, 0xA8F0DD, 0x3C8C6E};
    private static final int LAYERS = 8;
    private static final int PER_LAYER = 70;
    private static final long ORIGIN = Util.getMillis();

    private EndPortalBackdrop() {
    }

    private static float hash(int n) {
        float s = Mth.sin(n * 12.9898f + 78.233f) * 43758.547f;
        return s - (float) Math.floor(s);
    }

    // Cuánto se ha "acercado" la cámara al cruzar (1 = nada). Crece cada vez más rápido
    private static float zoom(float warp) {
        return 1.0f + 9.0f * warp * warp * warp;
    }

    public static void draw(GuiGraphics g, int guiW, int guiH, float alpha, float warp) {
        if (alpha <= 0.0f) {
            return;
        }
        float time = (Util.getMillis() - ORIGIN) / 1000.0f;
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        float W = (float) (guiW * guiScale);
        float H = (float) (guiH * guiScale);
        float cx = W * 0.5f;
        float cy = H * 0.5f;
        g.pose().pushPose();
        g.pose().scale((float) (1.0 / guiScale), (float) (1.0 / guiScale), 1.0f);

        // Fondo: casi negro, con un poco de verde azulado que respira despacio
        int base = TalesUi.argb(alpha, 0x03080A);
        g.fill(0, 0, Math.round(W) + 1, Math.round(H) + 1, base);
        float breathe = 0.5f + 0.5f * Mth.sin(time * 0.4f);
        g.fillGradient(0, 0, Math.round(W) + 1, Math.round(H) + 1, TalesUi.argb(alpha * (0.10f + 0.05f * breathe), 0x0E3A3A),
                TalesUi.argb(alpha * 0.18f, 0x071A22));

        float side = (float) Math.sqrt(W * W + H * H) * 1.05f;
        float zNow = zoom(warp);
        float zBefore = zoom(Math.max(0.0f, warp - 0.07f));
        float unit = Math.max(1.0f, H / 540.0f);
        for (int l = 0; l < LAYERS; l++) {
            float depth = (l + 1) / (float) LAYERS;
            float angle = l * 0.7f + time * (l % 2 == 0 ? 1.0f : -1.0f) * (0.015f + 0.01f * l);
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            float driftX = (0.006f + 0.004f * l) * time;
            float driftY = (0.004f + 0.003f * (LAYERS - l)) * time;
            int color = COLORS[l % COLORS.length];
            float size = unit * (1.0f + depth * 2.2f);
            for (int i = 0; i < PER_LAYER; i++) {
                int n = l * 1000 + i;
                float u = hash(n) + driftX;
                float v = hash(n + 500) + driftY;
                u -= (float) Math.floor(u);
                v -= (float) Math.floor(v);
                float lx = (u - 0.5f) * side;
                float ly = (v - 0.5f) * side;
                float dx = lx * cos - ly * sin;
                float dy = lx * sin + ly * cos;
                float twinkle = 0.45f + 0.55f * (0.5f + 0.5f * Mth.sin(time * (1.2f + hash(n + 9) * 2.5f) + n));
                float a = alpha * twinkle * (0.25f + 0.6f * depth);
                if (warp <= 0.0f) {
                    float px = cx + dx;
                    float py = cy + dy;
                    if (px < -size || py < -size || px > W + size || py > H + size) {
                        continue;
                    }
                    g.fill(Math.round(px), Math.round(py), Math.round(px + size), Math.round(py + size), TalesUi.argb(a, color));
                } else {
                    // Cruzando: cada estrella se aleja del centro (más deprisa las de delante) dejando una raya detrás
                    float k = 1.0f + (zNow - 1.0f) * (0.5f + depth);
                    float kb = 1.0f + (zBefore - 1.0f) * (0.5f + depth);
                    float x0 = cx + dx * kb;
                    float y0 = cy + dy * kb;
                    float x1 = cx + dx * k;
                    float y1 = cy + dy * k;
                    float len = (float) Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0));
                    if (Math.min(x0, x1) > W || Math.max(x0, x1) < 0 || Math.min(y0, y1) > H || Math.max(y0, y1) < 0) {
                        continue;
                    }
                    int bright = TalesUi.argb(Math.min(1.0f, a * (1.0f + warp * 1.5f)), lighten(color, warp * 0.6f));
                    g.pose().pushPose();
                    g.pose().translate(x0, y0, 0.0f);
                    g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(y1 - y0, x1 - x0)));
                    float thick = size * (1.0f + warp);
                    g.fill(0, Math.round(-thick * 0.5f), Math.max(Math.round(size), Math.round(len)), Math.max(1, Math.round(thick * 0.5f)), bright);
                    g.pose().popPose();
                }
            }
        }

        if (warp > 0.0f) {
            // Ondas de distorsión que se abren desde el centro
            for (int r = 0; r < 3; r++) {
                float phase = warp * 1.6f - r * 0.22f;
                if (phase <= 0.0f || phase >= 1.0f) {
                    continue;
                }
                float radius = side * 0.6f * phase * phase;
                float ringAlpha = alpha * (1.0f - phase) * 0.55f;
                ring(g, cx, cy, radius, Math.max(2.0f, unit * 3.0f * (1.0f - phase) + unit), TalesUi.argb(ringAlpha, 0xBFFCEF));
            }
            // La luz del centro, que crece hasta llenarlo todo
            float core = warp * warp;
            for (int c = 0; c < 18; c++) {
                float f = (float) Math.pow(1.0f - c / 18.0f, 0.8f);
                float radius = side * 0.5f * core * f + unit * 6.0f * warp;
                disc(g, cx, cy, radius, TalesUi.argb(alpha * 0.055f * warp, 0xE6FFF8));
            }
        }
        g.pose().popPose();
    }

    private static int lighten(int rgb, float f) {
        int r = (rgb >> 16) & 0xFF;
        int gr = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        r = Math.round(r + (255 - r) * f);
        gr = Math.round(gr + (255 - gr) * f);
        b = Math.round(b + (255 - b) * f);
        return (r << 16) | (gr << 8) | b;
    }

    // Círculo relleno, fila a fila (filas de 2 píxeles para que no cueste demasiado)
    private static void disc(GuiGraphics g, float cx, float cy, float radius, int argb) {
        if (radius < 1.0f) {
            return;
        }
        for (float y = -radius; y < radius; y += 2.0f) {
            float half = (float) Math.sqrt(Math.max(0.0f, radius * radius - (y + 1.0f) * (y + 1.0f)));
            g.fill(Math.round(cx - half), Math.round(cy + y), Math.round(cx + half), Math.round(cy + y + 2.0f), argb);
        }
    }

    // Anillo de grosor "thick", fila a fila
    private static void ring(GuiGraphics g, float cx, float cy, float radius, float thick, int argb) {
        float inner = Math.max(0.0f, radius - thick);
        for (float y = -radius; y < radius; y += 2.0f) {
            float yy = y + 1.0f;
            float outer = (float) Math.sqrt(Math.max(0.0f, radius * radius - yy * yy));
            float in = Math.abs(yy) < inner ? (float) Math.sqrt(inner * inner - yy * yy) : 0.0f;
            if (outer <= in) {
                continue;
            }
            g.fill(Math.round(cx - outer), Math.round(cy + y), Math.round(cx - in), Math.round(cy + y + 2.0f), argb);
            g.fill(Math.round(cx + in), Math.round(cy + y), Math.round(cx + outer), Math.round(cy + y + 2.0f), argb);
        }
    }
}
