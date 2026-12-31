package com.comfyghoster.comfysmonitor.client;

import java.util.Locale;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

// El "aspecto" del monitor: los mismos colores y piezas que la pantalla de ajustes de Comfy's HUD (estilo Minecraft Bedrock).
// Botones planos con borde oscuro y relieve (una sombra debajo que desaparece al pulsar: el botón "se hunde"), interruptores "I / O",
// títulos en MAYÚSCULAS gruesas y el verde de Bedrock (#3C8527). Dos temas: claro y noche; al cambiar, los colores se mezclan poco a poco
public final class Look {
    // ---- Los colores de un tema. "v" guarda todos en orden (para poder mezclar dos temas de golpe)
    public static final class Theme {
        final int[] v;
        public final int outline, window, panel, bar, barLine, button, buttonHover, buttonShadow, disabledFace, disabledShadow, accent,
                accentHover, accentShadow, accentSoft, accentText, tabHover, rowHover, note, header, text, subtext, disabled, separator,
                warn, toggleOff, toggleOnDisabled, track, scrollTrack, glyphOff, highlight, danger, dangerSoft, warnSoft, meterBg, cpuBar,
                graphBg, graphLine;

        Theme(int... v) {
            this.v = v;
            int i = 0;
            outline = v[i++];
            window = v[i++];
            panel = v[i++];
            bar = v[i++];
            barLine = v[i++];
            button = v[i++];
            buttonHover = v[i++];
            buttonShadow = v[i++];
            disabledFace = v[i++];
            disabledShadow = v[i++];
            accent = v[i++];
            accentHover = v[i++];
            accentShadow = v[i++];
            accentSoft = v[i++];
            accentText = v[i++];
            tabHover = v[i++];
            rowHover = v[i++];
            note = v[i++];
            header = v[i++];
            text = v[i++];
            subtext = v[i++];
            disabled = v[i++];
            separator = v[i++];
            warn = v[i++];
            toggleOff = v[i++];
            toggleOnDisabled = v[i++];
            track = v[i++];
            scrollTrack = v[i++];
            glyphOff = v[i++];
            highlight = v[i++];
            danger = v[i++];
            dangerSoft = v[i++];
            warnSoft = v[i++];
            meterBg = v[i++];
            cpuBar = v[i++];
            graphBg = v[i++];
            graphLine = v[i];
        }

        static Theme lerp(Theme a, Theme b, float t) {
            int[] out = new int[a.v.length];
            for (int i = 0; i < out.length; i++) {
                out[i] = lerpColor(a.v[i], b.v[i], t);
            }
            return new Theme(out);
        }
    }

    // Claro: piedra cálida con un punto de verde, no blanco puro, para que no canse la vista (la misma paleta en Mod Menu, HUD y Monitor)
    public static final Theme LIGHT = new Theme(0xFF23261F, 0xFFB4B8AB, 0xFFCACDC1, 0xFFBFC3B6, 0xFF8C9184, 0xFFD8DACF, 0xFFE4E6DB,
            0xFF8A8F81, 0xFFBABEB1, 0xFF9EA395, 0xFF3C8527, 0xFF4B9C34, 0xFF1D4D13, 0xFFB2CF9F, 0xFF22561A, 0xFFBBC0B1, 0xFFBDCDAF,
            0xFFBCCBAE, 0xFF383C33, 0xFF20231D, 0xFF4A4F45, 0xFF7F8577, 0xFFADB2A4, 0xFF9A5A06, 0xFFBDC1B4, 0xFF8FB07F, 0xFF55594F,
            0xFFB4B8AB, 0xFF585D52, 0x48FFFFFF, 0xFF8A2217, 0xFFDDBBB0, 0xFFDDCBA3, 0xFFB5B9AC, 0xFF70756A, 0xFFD8DACF, 0xFFA9AE9F);
    // Noche: grises casi negros, botones gris oscuro con sombra negra y el mismo verde
    public static final Theme DARK = new Theme(0xFF0C0C0D, 0xFF262728, 0xFF323334, 0xFF3B3C3D, 0xFF161617, 0xFF4A4B4D, 0xFF5B5C5E,
            0xFF1F2021, 0xFF3A3B3C, 0xFF262728, 0xFF3C8527, 0xFF4B9C34, 0xFF1D4D13, 0xFF2E4727, 0xFF8FD16E, 0xFF3D3E40, 0xFF34432F,
            0xFF2F3D2A, 0xFFD9DADC, 0xFFF2F2F2, 0xFFB1B2B5, 0xFF6A6B6E, 0xFF434446, 0xFFE3A53C, 0xFF242526, 0xFF3F5A37, 0xFF161617,
            0xFF2A2B2C, 0xFF9C9DA0, 0x30FFFFFF, 0xFFE0533F, 0xFF4A2A26, 0xFF4A3B22, 0xFF262728, 0xFF8E9095, 0xFF2A2B2C, 0xFF4A4B4D);

    // El tema de este fotograma (mezcla de los dos mientras se cambia)
    public static Theme T = LIGHT;

    private Look() {
    }

    // ---- Piezas

    // Un botón: borde oscuro, cara blanca (o verde si es el principal) y un borde de relieve más oscuro abajo. Al pulsarlo se hunde (pierde
    // el relieve y la cara baja); al pasar el ratón se aclara
    public static void button(GuiGraphics g, int x, int y, int w, int h, float hover, float press, boolean primary, boolean enabled) {
        int face = !enabled ? T.disabledFace : primary ? lerpColor(T.accent, T.accentHover, hover) : lerpColor(T.button, T.buttonHover, hover);
        int shadow = !enabled ? T.disabledShadow : primary ? T.accentShadow : T.buttonShadow;
        int lip = 2 - Math.round(2 * press);
        int y0 = y + (2 - lip);
        Round.fill(g, x, y0, x + w, y + h, 2, T.outline);
        Round.fill(g, x + 1, y0 + 1, x + w - 1, y + h - 1, 1, shadow);
        Round.top(g, x + 1, y0 + 1, x + w - 1, y + h - 1 - lip, 1, face);
        g.fill(x + 1 + 1, y0 + 1, x + w - 1 - 1, y0 + 2, primary ? 0x40FFFFFF : T.highlight);
    }

    // Un botón de un color concreto (p. ej. el REC encendido, en rojo, o "Borrar"): igual que button() pero con su cara y su sombra
    public static void buttonColored(GuiGraphics g, int x, int y, int w, int h, float hover, float press, int face, int shadow) {
        int lip = 2 - Math.round(2 * press);
        int y0 = y + (2 - lip);
        Round.fill(g, x, y0, x + w, y + h, 2, T.outline);
        Round.fill(g, x + 1, y0 + 1, x + w - 1, y + h - 1, 1, shadow);
        Round.top(g, x + 1, y0 + 1, x + w - 1, y + h - 1 - lip, 1, lerpColor(face, 0xFFFFFFFF, 0.12f * hover));
        g.fill(x + 1 + 1, y0 + 1, x + w - 1 - 1, y0 + 2, 0x40FFFFFF);
    }

    // Una casilla para marcar (cuadrado con borde y una "palomita" verde si está marcada)
    public static void checkbox(GuiGraphics g, int x, int y, boolean on, float hover) {
        Round.fill(g, x, y, x + 10, y + 10, 2, T.outline);
        Round.fill(g, x + 1, y + 1, x + 9, y + 9, 1, on ? T.accent : lerpColor(T.button, T.buttonHover, hover));
        if (on) {
            icon(g, CHECK, x + 2, y + 2, 0xFFFFFFFF);
        }
    }

    public static final String[] CHECK = { ".....X", "....XX", "X..XX.", "XXXX..", ".XX...", "......" };
    public static final String[] CROSS = { "X...X", ".X.X.", "..X..", ".X.X.", "X...X" };

    public static final String[] STAR = { "...X...", "...X...", "XXXXXXX", ".XXXXX.", "..XXX..", ".XX.XX.", ".X...X." };

    public static final int TOGGLE_W = 30;
    public static final int TOGGLE_H = 14;

    // El interruptor "I / O": encendido, la parte izquierda verde con una "I" y la bolita a la derecha; apagado, la bolita a la izquierda y
    // una "O" a la derecha. "t" (0 a 1) es la posición de la bolita, que se desliza
    public static void toggle(GuiGraphics g, int x, int y, float t, boolean editable, float hover) {
        float e = t * t * (3.0f - 2.0f * t);
        Round.fill(g, x, y, x + TOGGLE_W, y + TOGGLE_H, 2, T.outline);
        int on = editable ? T.accent : T.toggleOnDisabled;
        Round.fill(g, x + 1, y + 1, x + TOGGLE_W - 1, y + TOGGLE_H - 1, 1, lerpColor(T.toggleOff, on, e));
        int iAlpha = Math.round(255 * e);
        if (iAlpha > 4) {
            g.fill(x + 7, y + 4, x + 8, y + TOGGLE_H - 4, iAlpha << 24 | 0xFFFFFF);
        }
        int oAlpha = Math.round(255 * (1.0f - e));
        if (oAlpha > 4) {
            int ox = x + TOGGLE_W - 10;
            int color = oAlpha << 24 | (T.glyphOff & 0xFFFFFF);
            g.fill(ox, y + 4, ox + 4, y + 5, color);
            g.fill(ox, y + TOGGLE_H - 5, ox + 4, y + TOGGLE_H - 4, color);
            g.fill(ox - 1, y + 5, ox, y + TOGGLE_H - 5, color);
            g.fill(ox + 4, y + 5, ox + 5, y + TOGGLE_H - 5, color);
        }
        int kx = x + Math.round((TOGGLE_W - TOGGLE_H) * e);
        Round.fill(g, kx, y, kx + TOGGLE_H, y + TOGGLE_H, 2, T.outline);
        Round.fill(g, kx + 1, y + 1, kx + TOGGLE_H - 1, y + TOGGLE_H - 1, 1, T.buttonShadow);
        Round.top(g, kx + 1, y + 1, kx + TOGGLE_H - 1, y + TOGGLE_H - 3, 1, editable ? lerpColor(T.button, T.buttonHover, hover) : T.disabledFace);
    }

    // Un panel hundido (columnas de la ventana): borde fino y fondo
    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Round.fill(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, 3, T.barLine);
        Round.fill(g, x0, y0, x1, y1, 2, T.panel);
    }

    // Una "tarjeta" (los recuadros con un número grande): como un botón plano que no se pulsa
    public static void card(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Round.fill(g, x0, y0, x1, y1, 2, T.barLine);
        Round.fill(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, 1, T.bar);
        Round.bottom(g, x0 + 1, y1 - 3, x1 - 1, y1 - 1, 1, T.separator);
    }

    // Una barra de medida: carril hundido y lo lleno del color pedido (0 a 1)
    public static void meter(GuiGraphics g, int x, int y, int w, int h, float fraction, int color) {
        g.fill(x, y, x + w, y + h, T.meterBg);
        int fill = Math.round((w) * Mth.clamp(fraction, 0.0f, 1.0f));
        if (fill > 0) {
            g.fill(x, y, x + fill, y + h, color);
        }
    }

    // Texto en mayúsculas y negrita, a la escala que se pida (los títulos)
    public static void heading(GuiGraphics g, Font font, String text, int x, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, Component.literal(text.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD), 0, 0, color, false);
        g.pose().popPose();
    }

    public static int headingWidth(Font font, String text) {
        return font.width(Component.literal(text.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD));
    }

    // Texto normal a otra escala (números grandes)
    public static void scaled(GuiGraphics g, Font font, String text, int x, int y, float scale, int color, boolean bold) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        if (bold) {
            g.drawString(font, Component.literal(text).withStyle(ChatFormatting.BOLD), 0, 0, color, false);
        } else {
            g.drawString(font, text, 0, 0, color, false);
        }
        g.pose().popPose();
    }

    public static void textRight(GuiGraphics g, Font font, String text, int right, int y, int color) {
        g.drawString(font, text, right - font.width(text), y, color, false);
    }

    // Recorta un texto para que quepa (con "..." al final)
    public static String fit(Font font, String text, int width) {
        if (text == null) {
            return "";
        }
        if (font.width(text) <= width) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    // La letra de un botón PEQUEÑO (16 de alto), centrada y recortada si no cabe. "sunk" = el botón está hundido (el elegido)
    public static void smallLabel(GuiGraphics g, Font font, String text, int x, int y, int w, boolean sunk, int color) {
        String label = fit(font, text, w - 4);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + (sunk ? 5 : 4), color, false);
    }

    // Como fit(), pero para un texto que se va a dibujar en NEGRITA (cada letra ocupa un píxel más)
    public static Component fitBold(Font font, String text, int width) {
        Component bold = Component.literal(text).withStyle(ChatFormatting.BOLD);
        if (font.width(bold) <= width) {
            return bold;
        }
        Component dots = Component.literal("...").withStyle(ChatFormatting.BOLD);
        String cut = font.getSplitter().plainHeadByWidth(text, Math.max(0, width - font.width(dots)), bold.getStyle());
        return Component.literal(cut + "...").withStyle(ChatFormatting.BOLD);
    }

    // Recorta un texto largo por el MEDIO ("C:/Users/.../informe.txt"): así se ven el principio y el final de una ruta
    public static String fitMiddle(Font font, String text, int width) {
        if (text == null) {
            return "";
        }
        if (font.width(text) <= width) {
            return text;
        }
        int dots = font.width("...");
        int half = Math.max(0, (width - dots) / 2);
        String start = font.plainSubstrByWidth(text, half);
        // (el final: se van quitando letras del principio hasta que quepa)
        int from = text.length();
        while (from > 0 && font.width(text.substring(from - 1)) <= half) {
            from--;
        }
        return start + "..." + text.substring(from);
    }

    // ---- Iconos en pixel art (la fuente de Minecraft no los tiene a buen tamaño)

    public static final String[] SUN = { "X..X..X.", ".X.X.X..", "..XXX...", "XXXXXXX.", "..XXX...", ".X.X.X..", "X..X..X.", "........" };
    public static final String[] MOON = { "..XXX...", ".XX.....", "XX......", "XX......", "XX......", ".XX.....", "..XXX...", "........" };
    public static final String[] PAUSE = { "XX..XX..", "XX..XX..", "XX..XX..", "XX..XX..", "XX..XX..", "XX..XX..", "XX..XX..", "........" };
    public static final String[] PLAY = { "X.......", "XXX.....", "XXXXX...", "XXXXXX..", "XXXXX...", "XXX.....", "X.......", "........" };
    public static final String[] ARROW_DOWN = { "XXXXXXX.", ".XXXXX..", "..XXX...", "...X....", "........" };
    public static final String[] ARROW_RIGHT = { "X....", "XX...", "XXX..", "XX...", "X....", "....." };
    public static final String[] ARROW_LEFT = { "..X..", ".XX..", "XXX..", ".XX..", "..X..", "....." };
    public static final String[] ARROW_OPEN = { "XXXXX", ".XXX.", "..X..", ".....", "....." };

    public static void icon(GuiGraphics g, String[] icon, int x, int y, int color) {
        for (int row = 0; row < icon.length; row++) {
            String line = icon[row];
            int start = -1;
            for (int col = 0; col <= line.length(); col++) {
                boolean on = col < line.length() && line.charAt(col) == 'X';
                if (on && start < 0) {
                    start = col;
                } else if (!on && start >= 0) {
                    g.fill(x + start, y + row, x + col, y + row + 1, color);
                    start = -1;
                }
            }
        }
    }

    // ---- Ayudas

    // Recorta el dibujo a un rectángulo (el recorte de Minecraft no sigue la escala de la ventana: se la aplicamos aquí)
    public static void clip(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Matrix4f m = g.pose().last().pose();
        Vector3f a = m.transformPosition(x0, y0, 0.0f, new Vector3f());
        Vector3f b = m.transformPosition(x1, y1, 0.0f, new Vector3f());
        g.enableScissor((int) Math.floor(Math.min(a.x, b.x)), (int) Math.floor(Math.min(a.y, b.y)), (int) Math.ceil(Math.max(a.x, b.x)),
                (int) Math.ceil(Math.max(a.y, b.y)));
    }

    public static int lerpColor(int a, int b, float t) {
        int aa = (a >>> 24) & 255, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = (b >>> 24) & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    public static int withAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 255) * Mth.clamp(alpha, 0.0f, 1.0f));
        return a << 24 | (color & 0xFFFFFF);
    }

    // El color según lo bueno o malo que es un valor: verde, ámbar o rojo
    public static int quality(float value, float good, float bad, boolean higherIsBetter) {
        if (higherIsBetter) {
            return value >= good ? T.accentText : value >= bad ? T.warn : T.danger;
        }
        return value <= good ? T.accentText : value <= bad ? T.warn : T.danger;
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }
}
