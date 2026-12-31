package com.comfyghoster.comfysworkshop.client;

import org.joml.Matrix4f;

import com.comfyghoster.comfysworkshop.ComfysWorkshop;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;

// El "pincel" del libro de la mesa: dibuja las texturas del libro (textures/gui/workshop, hechas con herramientas/GenerarLibro.java)
// - nine(...): una textura "nine-slice": las esquinas tal cual, los bordes y el centro REPETIDOS (no estirados), así una tapa de 96 píxeles
//   vale para un libro de cualquier tamaño y el pixel art sigue nítido
// - color(...): tiñe y da transparencia a lo que se dibuje después (para los fundidos y las pestañas de colores)
// - warp(...): dobla en 3D lo que se dibuje después, girándolo alrededor del lomo (con perspectiva: lo que se levanta hacia ti se ve más
//   grande). Así se abre la tapa y se pasan las hojas. Cada trozo se parte en tiras finas para que la perspectiva quede bien
final class BookArt {
    // Una textura y sus bordes (los del nine-slice; 0 = sin borde). Las medidas tienen que ser las de GenerarLibro.java
    record Sprite(ResourceLocation id, int w, int h, int left, int top, int right, int bottom) {
    }

    private static Sprite sprite(String name, int w, int h, int left, int top, int right, int bottom) {
        return new Sprite(ResourceLocation.fromNamespaceAndPath(ComfysWorkshop.MODID, "textures/gui/workshop/" + name + ".png"), w, h, left,
                top, right, bottom);
    }

    private static Sprite sprite(String name, int w, int h) {
        return sprite(name, w, h, 0, 0, 0, 0);
    }

    static final Sprite COVER = sprite("cover", 84, 84, 10, 10, 10, 10);
    static final Sprite COVER_FRONT = sprite("cover_front", 84, 84, 10, 10, 10, 10);
    // Las hojas: el lomo lleva un borde ancho (la sombra de la curva) y el canto de fuera uno estrecho
    static final Sprite PAGE_LEFT = sprite("page_left", 112, 112, 6, 4, 18, 6);
    static final Sprite PAGE_RIGHT = sprite("page_right", 112, 112, 18, 4, 6, 6);
    static final Sprite SPINE = sprite("spine", 12, 24);
    static final Sprite RIBBON = sprite("ribbon", 9, 72);
    static final Sprite EMBLEM = sprite("emblem", 46, 46);
    static final Sprite BRANCH = sprite("branch", 60, 34);
    static final Sprite MUSHROOMS = sprite("mushrooms", 30, 22);
    static final Sprite VINE = sprite("vine", 14, 40);
    static final Sprite LEAF_A = sprite("leaf_a", 11, 11);
    static final Sprite LEAF_B = sprite("leaf_b", 9, 9);
    static final Sprite LEAF_C = sprite("leaf_c", 10, 10);
    static final Sprite SLOT = sprite("slot", 18, 18);
    static final Sprite SLOT_SELECTED = sprite("slot_selected", 22, 22);
    static final Sprite BUTTON = sprite("button", 24, 18, 5, 5, 5, 5);
    static final Sprite BUTTON_HOVER = sprite("button_hover", 24, 18, 5, 5, 5, 5);
    static final Sprite BUTTON_OFF = sprite("button_off", 24, 18, 5, 5, 5, 5);
    static final Sprite SEARCH = sprite("search", 24, 14, 4, 4, 4, 4);
    static final Sprite ROW_SELECTED = sprite("row_selected", 32, 20, 5, 4, 5, 4);
    static final Sprite ROW_HOVER = sprite("row_hover", 32, 20, 5, 4, 5, 4);
    static final Sprite ROW_MISSING = sprite("row_missing", 32, 20, 5, 4, 5, 4);
    static final Sprite TAB_TOP = sprite("tab_top", 22, 28);
    static final Sprite TAB_SIDE = sprite("tab_side", 28, 18);
    static final Sprite ARROW = sprite("arrow", 16, 13);
    static final Sprite ARROW_HOVER = sprite("arrow_hover", 16, 13);
    static final Sprite SCROLL_TRACK = sprite("scroll_track", 6, 24, 0, 2, 0, 2);
    static final Sprite SCROLL_THUMB = sprite("scroll_thumb", 6, 16, 0, 5, 0, 5);
    static final Sprite SCROLL_THUMB_HOVER = sprite("scroll_thumb_hover", 6, 16, 0, 5, 0, 5);
    static final Sprite PLAQUE = sprite("plaque", 40, 16, 8, 4, 8, 4);
    static final Sprite CARD = sprite("card", 24, 24, 5, 5, 5, 5);

    // El tinte de ahora (1, 1, 1, 1 = tal cual)
    private static float red = 1;
    private static float green = 1;
    private static float blue = 1;
    private static float alpha = 1;

    // El giro 3D de ahora (si está activo)
    private static boolean warp;
    private static float warpSpine;
    private static float warpCenterY;
    private static float warpCos;
    private static float warpSin;
    private static float warpDepth;
    private static boolean warpMirror;

    private BookArt() {
    }

    static void color(float r, float g, float b, float a) {
        red = r;
        green = g;
        blue = b;
        alpha = a;
    }

    // Tinte con un color 0xRRGGBB y una transparencia
    static void color(int rgb, float a) {
        color(((rgb >> 16) & 255) / 255.0F, ((rgb >> 8) & 255) / 255.0F, (rgb & 255) / 255.0F, a);
    }

    static void resetColor() {
        color(1, 1, 1, 1);
    }

    static float alpha() {
        return alpha;
    }

    // Gira lo que se dibuje después alrededor de una línea vertical (el lomo, en x = spineX), como una hoja que se levanta:
    // angle = 0: tumbada a la DERECHA del lomo (tal cual se dibuja); 90: de canto; 180: tumbada a la izquierda.
    // mirror = true: lo dibujado a la IZQUIERDA del lomo se da la vuelta (es la otra cara de la hoja)
    static void warp(float spineX, float centerY, float angleDegrees, float depth, boolean mirror) {
        warp = true;
        warpSpine = spineX;
        warpCenterY = centerY;
        warpCos = (float) Math.cos(Math.toRadians(angleDegrees));
        warpSin = (float) Math.sin(Math.toRadians(angleDegrees));
        warpDepth = Math.max(50, depth);
        warpMirror = mirror;
    }

    static void unwarp() {
        warp = false;
    }

    // Dónde cae en la pantalla un punto del dibujo plano (con el giro, si lo hay)
    private static float[] project(float x, float y) {
        if (!warp) {
            return new float[] { x, y };
        }
        float local = warpMirror ? 2 * warpSpine - x : x;
        float t = local - warpSpine;
        float lift = t * warpSin;
        float w = 1 - lift / warpDepth;
        return new float[] { warpSpine + t * warpCos / w, warpCenterY + (y - warpCenterY) / w };
    }

    // --- Dibujar ------------------------------------------------------------------------------------------------------------

    private static BufferBuilder begin(GuiGraphics g, ResourceLocation texture) {
        g.flush();
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static void end(BufferBuilder buffer) {
        var mesh = buffer.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // Un trozo de la textura (u, v, uw, vh en píxeles de la textura) en un rectángulo de la pantalla (estirado si hace falta)
    private static void piece(BufferBuilder buffer, Matrix4f m, Sprite s, float x, float y, float w, float h, float u, float v, float uw,
            float vh) {
        if (w == 0 || h == 0) {
            return;
        }
        int strips = warp ? Math.max(1, (int) Math.ceil(Math.abs(w) / 3.0F)) : 1;
        float v0 = v / s.h();
        float v1 = (v + vh) / s.h();
        for (int i = 0; i < strips; i++) {
            float xa = x + w * i / strips;
            float xb = x + w * (i + 1) / strips;
            float ua = (u + uw * i / strips) / s.w();
            float ub = (u + uw * (i + 1) / strips) / s.w();
            float[] p1 = project(xa, y);
            float[] p2 = project(xa, y + h);
            float[] p3 = project(xb, y + h);
            float[] p4 = project(xb, y);
            buffer.addVertex(m, p1[0], p1[1], 0).setUv(ua, v0).setColor(red, green, blue, alpha);
            buffer.addVertex(m, p2[0], p2[1], 0).setUv(ua, v1).setColor(red, green, blue, alpha);
            buffer.addVertex(m, p3[0], p3[1], 0).setUv(ub, v1).setColor(red, green, blue, alpha);
            buffer.addVertex(m, p4[0], p4[1], 0).setUv(ub, v0).setColor(red, green, blue, alpha);
        }
    }

    // La textura entera, a su tamaño
    static void blit(GuiGraphics g, Sprite s, float x, float y) {
        blit(g, s, x, y, s.w(), s.h(), 0, 0, s.w(), s.h());
    }

    // La textura entera, dada la vuelta de izquierda a derecha (para las flechas de "atrás", la rama de la otra esquina...)
    static void blitFlipped(GuiGraphics g, Sprite s, float x, float y) {
        blit(g, s, x, y, s.w(), s.h(), s.w(), 0, -s.w(), s.h());
    }

    // Un trozo de la textura en un rectángulo (uw negativo = dado la vuelta)
    static void blit(GuiGraphics g, Sprite s, float x, float y, float w, float h, float u, float v, float uw, float vh) {
        if (alpha <= 0.004F) {
            return;
        }
        BufferBuilder buffer = begin(g, s.id());
        piece(buffer, g.pose().last().pose(), s, x, y, w, h, u, v, uw, vh);
        end(buffer);
    }

    // Nine-slice: esquinas fijas, bordes y centro repetidos
    static void nine(GuiGraphics g, Sprite s, float x, float y, float w, float h) {
        if (alpha <= 0.004F || w <= 0 || h <= 0) {
            return;
        }
        float left = Math.min(s.left(), w / 2);
        float right = Math.min(s.right(), w / 2);
        float top = Math.min(s.top(), h / 2);
        float bottom = Math.min(s.bottom(), h / 2);
        float midW = s.w() - s.left() - s.right();
        float midH = s.h() - s.top() - s.bottom();
        BufferBuilder buffer = begin(g, s.id());
        Matrix4f m = g.pose().last().pose();
        // Las tres filas (arriba, en medio repetida, abajo) por las tres columnas (izquierda, en medio repetida, derecha)
        float[][] rows = { { y, top, 0, top }, { y + top, h - top - bottom, s.top(), midH }, { y + h - bottom, bottom, s.h() - bottom, bottom } };
        float[][] cols = { { x, left, 0, left }, { x + left, w - left - right, s.left(), midW }, { x + w - right, right, s.w() - right, right } };
        for (int r = 0; r < 3; r++) {
            float rowY = rows[r][0];
            float rowH = rows[r][1];
            if (rowH <= 0) {
                continue;
            }
            boolean tileY = r == 1 && midH > 0;
            for (int c = 0; c < 3; c++) {
                float colX = cols[c][0];
                float colW = cols[c][1];
                if (colW <= 0) {
                    continue;
                }
                boolean tileX = c == 1 && midW > 0;
                float stepY = tileY ? midH : rowH;
                for (float py = 0; py < rowH - 0.001F; py += stepY) {
                    float ph = Math.min(stepY, rowH - py);
                    float vh = tileY ? ph : rows[r][3];
                    float stepX = tileX ? midW : colW;
                    for (float px = 0; px < colW - 0.001F; px += stepX) {
                        float pw = Math.min(stepX, colW - px);
                        float uw = tileX ? pw : cols[c][3];
                        piece(buffer, m, s, colX + px, rowY + py, pw, ph, cols[c][2], rows[r][2], uw, vh);
                    }
                }
            }
        }
        end(buffer);
    }

    // Un rectángulo de color (con el tinte de ahora y el giro, si lo hay)
    static void fill(GuiGraphics g, float x1, float y1, float x2, float y2, int argb) {
        float a = ((argb >>> 24) / 255.0F) * alpha;
        if (a <= 0.004F) {
            return;
        }
        float r = ((argb >> 16) & 255) / 255.0F * red;
        float gg = ((argb >> 8) & 255) / 255.0F * green;
        float b = (argb & 255) / 255.0F * blue;
        g.flush();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        float w = x2 - x1;
        int strips = warp ? Math.max(1, (int) Math.ceil(Math.abs(w) / 3.0F)) : 1;
        for (int i = 0; i < strips; i++) {
            float xa = x1 + w * i / strips;
            float xb = x1 + w * (i + 1) / strips;
            float[] p1 = project(xa, y1);
            float[] p2 = project(xa, y2);
            float[] p3 = project(xb, y2);
            float[] p4 = project(xb, y1);
            buffer.addVertex(m, p1[0], p1[1], 0).setColor(r, gg, b, a);
            buffer.addVertex(m, p2[0], p2[1], 0).setColor(r, gg, b, a);
            buffer.addVertex(m, p3[0], p3[1], 0).setColor(r, gg, b, a);
            buffer.addVertex(m, p4[0], p4[1], 0).setColor(r, gg, b, a);
        }
        end(buffer);
    }

    // Un degradado de izquierda a derecha (para sombras suaves junto al lomo)
    static void fillHorizontal(GuiGraphics g, float x1, float y1, float x2, float y2, int argbLeft, int argbRight) {
        int steps = Math.max(1, Math.round(Math.abs(x2 - x1)));
        for (int i = 0; i < steps; i++) {
            float t = (i + 0.5F) / steps;
            fill(g, x1 + (x2 - x1) * i / steps, y1, x1 + (x2 - x1) * (i + 1) / steps, y2, lerpArgb(argbLeft, argbRight, t));
        }
    }

    static int lerpArgb(int a, int b, float t) {
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }
}
