package com.comfyghoster.comfystales.client.gallery;

import java.util.Locale;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;

// El estilo Bedrock de la galería, el mismo que la lista de mods y los ajustes de Comfy's HUD (copiado aquí para que Tales
// funcione sin ellos): colores de piedra (claro) y noche, acento verde, botones con relieve, esquinas redondeadas y dibujitos
final class GalleryUi {
    record Theme(int outline, int window, int panel, int bar, int barLine, int button, int buttonHover, int buttonShadow, int disabledFace,
            int disabledShadow, int accent, int accentHover, int accentShadow, int text, int subtext, int disabled, int danger, int dangerHover,
            int dangerShadow, int photo, int highlight) {
        static Theme lerp(Theme a, Theme b, float t) {
            return new Theme(mix(a.outline, b.outline, t), mix(a.window, b.window, t), mix(a.panel, b.panel, t), mix(a.bar, b.bar, t),
                    mix(a.barLine, b.barLine, t), mix(a.button, b.button, t), mix(a.buttonHover, b.buttonHover, t),
                    mix(a.buttonShadow, b.buttonShadow, t), mix(a.disabledFace, b.disabledFace, t), mix(a.disabledShadow, b.disabledShadow, t),
                    mix(a.accent, b.accent, t), mix(a.accentHover, b.accentHover, t), mix(a.accentShadow, b.accentShadow, t),
                    mix(a.text, b.text, t), mix(a.subtext, b.subtext, t), mix(a.disabled, b.disabled, t), mix(a.danger, b.danger, t),
                    mix(a.dangerHover, b.dangerHover, t), mix(a.dangerShadow, b.dangerShadow, t), mix(a.photo, b.photo, t),
                    mix(a.highlight, b.highlight, t));
        }
    }

    // (claro: piedra cálida con un punto de verde, nunca blanco)
    static final Theme LIGHT = new Theme(0xFF23261F, 0xFFB4B8AB, 0xFFCACDC1, 0xFFBFC3B6, 0xFF8C9184, 0xFFD8DACF, 0xFFE4E6DB, 0xFF8A8F81,
            0xFFBABEB1, 0xFF9EA395, 0xFF3C8527, 0xFF4B9C34, 0xFF1D4D13, 0xFF20231D, 0xFF4A4F45, 0xFF7F8577, 0xFFB03A2C, 0xFFC54A3A, 0xFF6A1C13,
            0xFFA9AD9F, 0x48FFFFFF);
    static final Theme DARK = new Theme(0xFF0C0C0D, 0xFF262728, 0xFF323334, 0xFF3B3C3D, 0xFF161617, 0xFF4A4B4D, 0xFF5B5C5E, 0xFF1F2021,
            0xFF3A3B3C, 0xFF262728, 0xFF3C8527, 0xFF4B9C34, 0xFF1D4D13, 0xFFF2F2F2, 0xFFB1B2B5, 0xFF6A6B6E, 0xFFA8382B, 0xFFC04838, 0xFF5A1810,
            0xFF1D1E1F, 0x30FFFFFF);
    static Theme T = LIGHT;

    enum Look {
        NORMAL, PRIMARY, DANGER
    }

    static final String[] SUN = { "X..X..X.", ".X.X.X..", "..XXX...", "XXXXXXX.", "..XXX...", ".X.X.X..", "X..X..X.", "........" };
    static final String[] MOON = { "..XXX...", ".XX.....", "XX......", "XX......", "XX......", ".XX.....", "..XXX...", "........" };
    static final String[] ARROW_LEFT = { "...X....", "..XX....", ".XXXXXX.", "XXXXXXX.", ".XXXXXX.", "..XX....", "...X....", "........" };
    static final String[] ARROW_RIGHT = { "...X....", "...XX...", "XXXXXX..", "XXXXXXX.", "XXXXXX..", "...XX...", "...X....", "........" };
    static final String[] FOLDER = { ".XXX....", "X...XXXX", "X......X", "XXXXXXXX", "X......X", "X......X", "X......X", "XXXXXXXX" };
    static final String[] COPY = { "XXXXX...", "X...X...", "X.XXXXXX", "X.X....X", "XXX....X", "..X....X", "..X....X", "..XXXXXX" };
    static final String[] TRASH = { "..XXXX..", "XXXXXXXX", "........", ".XXXXXX.", ".X.XX.X.", ".X.XX.X.", ".X.XX.X.", ".XXXXXX." };
    static final String[] RESTORE = { "...X....", "..XX....", ".XXXXX..", "..XX..X.", "...X...X", ".......X", "......X.", "..XXXX.." };
    static final String[] PENCIL = { ".....XX.", "....X..X", "...X..X.", "..X..X..", ".X..X...", "X..X....", "X.X.....", "XX......" };
    static final String[] CAMERA = { "....XXXXX....", "...X.....X...", "XXXX.....XXXX", "X....XXX..X.X", "X...X...X...X", "X...X...X...X",
            "X...X...X...X", "X....XXX....X", "X...........X", "XXXXXXXXXXXXX" };
    static final String[] BROKEN = { "XXXXXX.XXXXXX", "X....X..X...X", "X.XX..X..X..X", "X.XX...X..X.X", "X.....X..X..X", "X....X..X...X", "X.X...X..XX.X",
            "XXXX...X..XXX", "XXXXX.X..XXXX", "XXXXXX.XXXXXX" };

    // Cuánto se mete cada fila, de la más pegada al borde hacia dentro (radio de 1 a 5)
    private static final int[][] INSET = { {}, { 1 }, { 2, 1 }, { 3, 1, 1 }, { 4, 2, 1, 1 }, { 5, 3, 2, 1, 1 } };

    private GalleryUi() {
    }

    // ---- Cuentas

    static float clamp01(float v) {
        return Mth.clamp(v, 0.0f, 1.0f);
    }

    static float easeOut(float t) {
        float q = 1.0f - clamp01(t);
        return 1.0f - q * q * q;
    }

    static float easeOutBack(float t) {
        float q = clamp01(t) - 1.0f;
        return 1.0f + 2.4f * q * q * q + 1.4f * q * q;
    }

    static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int x = a >>> shift & 255;
            int y = b >>> shift & 255;
            out |= Math.round(x + (y - x) * t) << shift;
        }
        return out;
    }

    static int fade(int color, float alpha) {
        return Math.round((color >>> 24) * clamp01(alpha)) << 24 | color & 0xFFFFFF;
    }

    static void sound(SoundEvent event, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    // ---- Formas

    static void round(GuiGraphics g, int x0, int y0, int x1, int y1, int radius, int color) {
        round(g, x0, y0, x1, y1, radius, radius, color);
    }

    // Esquinas redondeadas en escalones de un píxel; el radio de arriba y el de abajo pueden ser distintos
    static void round(GuiGraphics g, int x0, int y0, int x1, int y1, int above, int below, int color) {
        if (y1 - y0 < above + below || x1 - x0 < 2 * Math.max(above, below)) {
            if (x1 > x0 && y1 > y0) {
                g.fill(x0, y0, x1, y1, color);
            }
            return;
        }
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

    static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        round(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, 3, T.barLine());
        round(g, x0, y0, x1, y1, 2, T.panel());
    }

    // El botón de Bedrock: borde oscuro, cara con brillo arriba y sombra abajo, que se hunde al pulsarlo
    static void button(GuiGraphics g, int x, int y, int w, int h, float hover, float press, Look look, boolean enabled) {
        int face = !enabled ? T.disabledFace() : switch (look) {
            case PRIMARY -> mix(T.accent(), T.accentHover(), hover);
            case DANGER -> mix(T.danger(), T.dangerHover(), hover);
            default -> mix(T.button(), T.buttonHover(), hover);
        };
        int shadow = !enabled ? T.disabledShadow() : look == Look.PRIMARY ? T.accentShadow() : look == Look.DANGER ? T.dangerShadow() : T.buttonShadow();
        int lip = 2 - Math.round(2 * press);
        int y0 = y + 2 - lip;
        round(g, x, y0, x + w, y + h, 2, T.outline());
        round(g, x + 1, y0 + 1, x + w - 1, y + h - 1, 1, shadow);
        round(g, x + 1, y0 + 1, x + w - 1, y + h - 1 - lip, 1, 0, face);
        g.fill(x + 2, y0 + 1, x + w - 2, y0 + 2, look != Look.NORMAL && enabled ? 0x40FFFFFF : T.highlight());
    }

    static void icon(GuiGraphics g, String[] icon, int x, int y, int color) {
        g.drawManaged(() -> {
            for (int row = 0; row < icon.length; row++) {
                String line = icon[row];
                for (int from = 0; from < line.length(); from++) {
                    if (line.charAt(from) == 'X') {
                        int to = from;
                        while (to < line.length() && line.charAt(to) == 'X') {
                            to++;
                        }
                        g.fill(x + from, y + row, x + to, y + row + 1, color);
                        from = to;
                    }
                }
            }
        });
    }

    static void heading(GuiGraphics g, Font font, String text, int x, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, Component.literal(text.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD), 0, 0, color, false);
        g.pose().popPose();
    }

    // El texto, con puntos suspensivos si no cabe
    static String fit(Font font, String text, int room) {
        return font.width(text) <= room ? text : font.plainSubstrByWidth(text, Math.max(0, room - font.width("..."))) + "...";
    }

    // Recorta lo que se dibuje a esta zona (contando con que la ventana puede estar encogida)
    static void clip(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Matrix4f m = g.pose().last().pose();
        Vector3f a = m.transformPosition(x0, y0, 0.0f, new Vector3f());
        Vector3f b = m.transformPosition(x1, y1, 0.0f, new Vector3f());
        g.enableScissor((int) Math.floor(a.x), (int) Math.floor(a.y), (int) Math.ceil(b.x), (int) Math.ceil(b.y));
    }

    // ---- Fotos

    // Llena el hueco: se recorta lo que sobra
    static void cover(GuiGraphics g, ScreenshotStore.Picture picture, int x, int y, int w, int h, int radius, float alpha) {
        float k = Math.max(w / (float) picture.width(), h / (float) picture.height());
        float du = (1.0f - w / k / picture.width()) / 2.0f;
        float dv = (1.0f - h / k / picture.height()) / 2.0f;
        photo(g, picture.texture(), x, y, w, h, du, dv, 1.0f - du, 1.0f - dv, radius, alpha);
    }

    // Una foto con las esquinas recortadas de verdad (se ve lo que haya detrás): unas tiras que se van metiendo, en un solo envío
    static void photo(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, float u0, float v0, float u1, float v1, int radius,
            float alpha) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = Math.min(radius, Math.min(w, h) / 2);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < r; i++) {
            strip(buffer, m, x, y, w, h, u0, v0, u1, v1, INSET[r][i], i, i + 1, alpha);
            strip(buffer, m, x, y, w, h, u0, v0, u1, v1, INSET[r][i], h - i - 1, h - i, alpha);
        }
        if (h > 2 * r) {
            strip(buffer, m, x, y, w, h, u0, v0, u1, v1, 0, r, h - r, alpha);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void strip(BufferBuilder buffer, Matrix4f m, int x, int y, int w, int h, float u0, float v0, float u1, float v1, int inset, int from,
            int to, float alpha) {
        float ul = Mth.lerp(inset / (float) w, u0, u1);
        float ur = Mth.lerp(1.0f - inset / (float) w, u0, u1);
        float va = Mth.lerp(from / (float) h, v0, v1);
        float vb = Mth.lerp(to / (float) h, v0, v1);
        buffer.addVertex(m, x + inset, y + from, 0.0f).setUv(ul, va).setColor(1.0f, 1.0f, 1.0f, alpha);
        buffer.addVertex(m, x + inset, y + to, 0.0f).setUv(ul, vb).setColor(1.0f, 1.0f, 1.0f, alpha);
        buffer.addVertex(m, x + w - inset, y + to, 0.0f).setUv(ur, vb).setColor(1.0f, 1.0f, 1.0f, alpha);
        buffer.addVertex(m, x + w - inset, y + from, 0.0f).setUv(ur, va).setColor(1.0f, 1.0f, 1.0f, alpha);
    }
}
