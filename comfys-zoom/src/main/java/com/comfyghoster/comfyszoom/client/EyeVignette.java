package com.comfyghoster.comfyszoom.client;

import org.joml.Matrix4f;

import com.comfyghoster.comfyszoom.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;

// LOS OJOS ENTRECERRADOS: lo que no se ve queda a oscuras fuera de una ALMENDRA (dos arcos que se juntan en punta a los lados), con el
// borde algo difuminado. Cuanto más zoom, más cerrada. En los bordes de arriba y de abajo, PESTAÑAS finas que tiemblan un poco. Al empezar,
// un parpadeo corto. Se dibuja antes de la interfaz: la barra de objetos, el chat, etc. quedan por encima
final class EyeVignette {
    // Columnas en que se divide la almendra (más = más suave)
    private static final int COLUMNS = 64;
    private static final int UPPER_LASHES = 30;
    private static final int LOWER_LASHES = 18;
    private static final long BLINK_MS = 260L;

    private EyeVignette() {
    }

    static void draw(GuiGraphics gui) {
        float engage = Zoom.engage();
        if (engage <= 0.004f || !Config.ALMOND_VIGNETTE.get()) {
            return;
        }
        int w = gui.guiWidth();
        int h = gui.guiHeight();
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float squint = Zoom.squint();
        // Lo abiertos que están: AL REVÉS que entrecerrar más: con poco zoom (x1,5) una rendija ancha; cuanto más zoom con la rueda, MÁS
        // se abren (la viñeta se reduce): al máximo, la almendra apenas asoma en los bordes
        float open = Mth.lerp(squint, 0.55f, 0.97f);
        // Al empezar a entrecerrarlos, la almendra viene desde fuera de la pantalla
        open = Mth.lerp(engage, 1.9f, open);
        if (Config.BLINK.get() && Zoom.engageStart() > 0L) {
            long t = System.currentTimeMillis() - Zoom.engageStart();
            if (t < BLINK_MS) {
                open *= 1.0f - 0.65f * Mth.sin(Mth.PI * t / (float) BLINK_MS);
            }
        }
        float a = w * Mth.lerp(squint, 0.56f, 0.64f);
        float b = h * 0.5f * open;
        float soft = h * 0.055f;
        float dark = 0.985f * Mth.clamp(engage * 1.6f, 0.0f, 1.0f);

        Matrix4f m = gui.pose().last().pose();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < COLUMNS; i++) {
            float x0 = w * i / (float) COLUMNS;
            float x1 = w * (i + 1) / (float) COLUMNS;
            float y0 = edge(x0 - cx, a, b);
            float y1 = edge(x1 - cx, a, b);
            // Arriba: oscuro del borde de la pantalla al de la almendra, y luego un degradado hacia dentro
            quad(buf, m, x0, 0.0f, x1, 0.0f, x1, cy - y1, x0, cy - y0, dark, dark, dark, dark);
            float s0 = Math.min(soft, y0);
            float s1 = Math.min(soft, y1);
            quad(buf, m, x0, cy - y0, x1, cy - y1, x1, cy - y1 + s1, x0, cy - y0 + s0, dark, dark, 0.0f, 0.0f);
            // Abajo, igual
            quad(buf, m, x0, cy + y0, x1, cy + y1, x1, h, x0, h, dark, dark, dark, dark);
            quad(buf, m, x0, cy + y0 - s0, x1, cy + y1 - s1, x1, cy + y1, x0, cy + y0, 0.0f, 0.0f, dark, dark);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());

        if (Config.EYELASHES.get()) {
            lashes(m, cx, cy, a, b, h, engage);
        }
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    // La mitad de la altura de la almendra a una distancia x del centro: dos arcos (una parábola por lado) que se juntan en punta
    private static float edge(float x, float a, float b) {
        float u = x / a;
        return b * Math.max(0.0f, 1.0f - u * u);
    }

    private static void quad(BufferBuilder buf, Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy,
            float aa, float ab, float ac, float ad) {
        buf.addVertex(m, ax, ay, 0.0f).setColor(0.0f, 0.0f, 0.0f, aa);
        buf.addVertex(m, dx, dy, 0.0f).setColor(0.0f, 0.0f, 0.0f, ad);
        buf.addVertex(m, cx, cy, 0.0f).setColor(0.0f, 0.0f, 0.0f, ac);
        buf.addVertex(m, bx, by, 0.0f).setColor(0.0f, 0.0f, 0.0f, ab);
    }

    // Pestañas PIXELADAS (al estilo de Minecraft): cada una es una fila de cuadrados alineados a una rejilla de "píxeles grandes", que sale
    // del borde de la almendra hacia dentro (se ven contra lo iluminado), más larga en el centro y abierta hacia los lados. La base lleva
    // dos cuadrados de grueso y la punta uno. Tiemblan un poco (se mueve la punta, siempre encajada en la rejilla)
    private static void lashes(Matrix4f m, float cx, float cy, float a, float b, int h, float engage) {
        float time = (System.currentTimeMillis() % 100000L) / 1000.0f;
        float alpha = 0.95f * Math.min(1.0f, engage * 1.3f);
        // El tamaño de cada "píxel" (en unidades de interfaz): unos 70 por alto de pantalla
        float px = Math.max(1.0f, Math.round(h / 70.0f));
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int side = 0; side < 2; side++) {
            boolean upper = side == 0;
            int count = upper ? UPPER_LASHES : LOWER_LASHES;
            float sign = upper ? -1.0f : 1.0f;
            for (int i = 0; i < count; i++) {
                float u = -0.82f + 1.64f * (i + 0.5f) / count;
                float x = cx + u * a;
                float y = cy + sign * edge(u * a, a, b);
                float tremble = Mth.sin(time * 6.0f + i * 1.7f + side * 3.0f) * 0.08f;
                float angle = (float) Math.atan2(-sign, u * 0.8f) + tremble;
                float hash = Mth.frac(Mth.sin(i * 12.9898f + side * 78.233f) * 43758.547f);
                float length = h * (upper ? 0.05f : 0.028f) * (1.0f - 0.55f * u * u) * (0.7f + 0.5f * hash) * Math.min(1.0f, engage * 1.5f);
                int steps = Math.max(1, Math.round(length / px));
                // Empieza un poco por fuera del borde (dentro de lo oscuro) para que la pestaña nazca del párpado
                float sx = x - Mth.cos(angle) * px;
                float sy = y - Mth.sin(angle) * px;
                int lastGx = Integer.MIN_VALUE;
                int lastGy = Integer.MIN_VALUE;
                for (int s = 0; s <= steps; s++) {
                    float t = s * px;
                    int gx = Mth.floor((sx + Mth.cos(angle) * t) / px);
                    int gy = Mth.floor((sy + Mth.sin(angle) * t) / px);
                    if (gx == lastGx && gy == lastGy) {
                        continue;
                    }
                    lastGx = gx;
                    lastGy = gy;
                    float a2 = alpha * (s > steps * 0.7f ? 0.75f : 1.0f);
                    square(buf, m, gx * px, gy * px, px, a2);
                    // La base, más gruesa
                    if (s < 2) {
                        square(buf, m, (gx + 1) * px, gy * px, px, a2);
                    }
                }
            }
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void square(BufferBuilder buf, Matrix4f m, float x, float y, float size, float alpha) {
        buf.addVertex(m, x, y + size, 0.0f).setColor(0.02f, 0.01f, 0.01f, alpha);
        buf.addVertex(m, x + size, y + size, 0.0f).setColor(0.02f, 0.01f, 0.01f, alpha);
        buf.addVertex(m, x + size, y, 0.0f).setColor(0.02f, 0.01f, 0.01f, alpha);
        buf.addVertex(m, x, y, 0.0f).setColor(0.02f, 0.01f, 0.01f, alpha);
    }
}
