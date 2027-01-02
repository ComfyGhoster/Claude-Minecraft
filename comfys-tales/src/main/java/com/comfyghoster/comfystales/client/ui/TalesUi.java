package com.comfyghoster.comfystales.client.ui;

import com.comfyghoster.comfystales.Races;
import com.comfyghoster.comfystales.client.TalesClientConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

// El aspecto común de las pantallas de Comfy's Tales (menú principal, ajustes, pausa, más opciones): colores, el bloque del
// título con su línea dorada, las barras de cine, los botones planos oscuros con la barra del color de tu raza y los
// interruptores. Así todas las pantallas se ven iguales y se cambia en un solo sitio.
public final class TalesUi {
    public static final int GOLD = 0xE9C873;
    public static final int TEXT = 0xE9E6DA;
    public static final int TEXT_DIM = 0xB5B4A6;
    public static final int TEXT_OFF = 0x6E6F66;
    public static final int PANEL = 0xC40C110C;
    public static final int RED = 0xE0705A;

    private TalesUi() {
    }

    // El color de la raza que tuviste la última vez: verde de elfo o dorado de humano
    public static int accent() {
        return Races.byId(TalesClientConfig.lastRace()) == Races.ELF ? 0x6BD97A : 0xE2B65A;
    }

    public static int argb(float alpha, int rgb) {
        return (Math.max(5, Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f)) << 24) | (rgb & 0xFFFFFF);
    }

    public static float smooth(float x) {
        float c = Mth.clamp(x, 0.0f, 1.0f);
        return c * c * (3.0f - 2.0f * c);
    }

    public static float easeOut(float x) {
        float c = 1.0f - Mth.clamp(x, 0.0f, 1.0f);
        return 1.0f - c * c * c;
    }

    public static float seconds() {
        return (System.currentTimeMillis() % 10000000L) / 1000.0f;
    }

    public static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    // El "tic" suave al pasar el ratón por encima de una opción
    public static void hover() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.4f));
    }

    // Una línea de 1 píxel que se apaga hacia la derecha
    public static void fadeLine(GuiGraphics g, int x, int y, int w, float alpha, int rgb) {
        for (int i = 0; i < w; i++) {
            float f = 1.0f - i / (float) w;
            g.fill(x + i, y, x + i + 1, y + 1, (Math.max(4, Math.round(f * 0xC0 * alpha)) << 24) | (rgb & 0xFFFFFF));
        }
    }

    // La oscuridad suave que entra desde la izquierda (donde va el texto), sin tapar el resto
    public static void sideShade(GuiGraphics g, int w, int h, float fraction, int maxAlpha) {
        int shade = Math.round(w * fraction);
        for (int x = 0; x < shade; x++) {
            float f = 1.0f - x / (float) shade;
            g.fill(x, 0, x + 1, h, Math.round(maxAlpha * f) << 24);
        }
    }

    public static int barHeight(int h) {
        return Math.max(12, Math.round(h * 0.07f));
    }

    // Las barras negras de cine, arriba y abajo; open = 0..1 (entran desde fuera)
    public static void bars(GuiGraphics g, int w, int h, float open) {
        int shown = Math.round(barHeight(h) * easeOut(open));
        g.fill(0, 0, w, shown, 0xFF000000);
        g.fill(0, h - shown, w, h, 0xFF000000);
    }

    // El bloque del título: una línea pequeña dorada, una palabra grande, una línea fina con un punto del color de la raza y una
    // frase debajo. Devuelve dónde acaba (y) para colocar lo de debajo
    public static int header(GuiGraphics g, Font font, int x, int y, Component top, Component main, Component tagline, float scale,
            float alpha, int rgb, int lineWidth) {
        if (alpha <= 0.0f) {
            return y + 12 + Math.round(8 * scale) + 8 + 15;
        }
        float slide = (1.0f - alpha) * 10.0f;
        g.drawString(font, top.copy().withStyle(s -> s.withBold(true)), x + 2 - Math.round(slide), y, argb(alpha, GOLD), true);
        g.pose().pushPose();
        g.pose().translate(x - slide, y + 12, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, main, 0, 0, argb(alpha, 0xFFFFFF), true);
        g.pose().popPose();
        int lineY = y + 12 + Math.round(8 * scale) + 8;
        fadeLine(g, x, lineY, lineWidth, alpha * 0.85f, 0xFFFFFF);
        g.fill(x, lineY - 1, x + 5, lineY + 2, argb(alpha, rgb));
        if (tagline != null) {
            g.drawString(font, tagline, x + 1, lineY + 6, argb(alpha * 0.9f, TEXT_DIM), true);
        }
        return lineY + 6 + 9;
    }

    // Una opción del menú en texto (como las del menú principal): la elegida se ilumina con una flechita y una línea del color de
    // la raza debajo
    public static void menuItem(GuiGraphics g, Font font, Component label, int x, int y, float scale, boolean selected, float alpha,
            int rgb, float time) {
        menuItem(g, font, label, x, y, scale, selected, alpha, rgb, time, 0);
    }

    // arrowBack: cuánto más a la izquierda va la flechita (para dejar sitio al icono)
    private static void menuItem(GuiGraphics g, Font font, Component label, int x, int y, float scale, boolean selected, float alpha,
            int rgb, float time, int arrowBack) {
        int textW = Math.round(font.width(label) * scale);
        if (selected) {
            fadeLine(g, x, y + Math.round(8 * scale) + 3, textW + 6, alpha, rgb);
            int ax = x - arrowBack - 11 + Math.round((Mth.sin(time * 5.0f) + 1.0f) * 1.2f);
            int ay = y + Math.round(4 * scale);
            for (int c = 0; c < 4; c++) {
                g.fill(ax + c, ay - 3 + c, ax + c + 1, ay + 4 - c, argb(alpha, rgb));
            }
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, label, 0, 0, argb(alpha, selected ? 0xFFFFFF : TEXT_DIM), true);
        g.pose().popPose();
    }

    // Lo mismo con su icono animado delante (icon = null: sin él). Devuelve cuánto se ha corrido el texto
    public static int menuItem(GuiGraphics g, Font font, MenuIcon icon, Component label, int x, int y, float scale, float rowH, boolean selected, boolean over,
            float alpha, int rgb, float time) {
        int shift = iconShift(icon, rowH);
        menuItem(g, font, label, x + shift, y, scale, selected, alpha, rgb, time, shift);
        if (icon != null) {
            icon.draw(g, x, y + 4 * scale, MenuIcon.size(rowH), over, alpha);
        }
        return shift;
    }

    public static int iconShift(MenuIcon icon, float rowH) {
        return icon == null ? 0 : Math.round(MenuIcon.size(rowH)) + 6;
    }

    // El panel de la derecha de los ajustes: oscuro y translúcido, con borde fino y una línea del color de la raza arriba
    public static void panel(GuiGraphics g, int x, int y, int w, int h, int rgb, float alpha) {
        g.fill(x, y, x + w, y + h, argb(alpha * (PANEL >>> 24) / 255.0f, PANEL));
        int border = argb(alpha * 0.16f, 0xFFFFFF);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        fadeLine(g, x + 1, y + 1, w - 2, alpha, rgb);
    }

    // El botón plano: fondo oscuro, borde fino, barra de color a la izquierda que se ensancha al pasar el ratón, línea abajo y un
    // brillo que respira
    // Un botón SIN caja (como las opciones de la izquierda): solo su texto. Al pasar el ratón se ilumina, salen dos flechitas del
    // color de la raza a los lados (que laten un poco) y una línea fina debajo que se apaga hacia los extremos
    public static void button(GuiGraphics g, Font font, int x, int y, int w, int h, Component label, boolean hot, boolean active, int rgb) {
        int color = !active ? TEXT_OFF : hot ? 0xFFFFFF : TEXT;
        label(g, font, label, x, y, w, h, color);
        int textW = Math.min(font.width(label), w - 22);
        int cx = x + w / 2;
        int cy = y + h / 2;
        if (hot) {
            int beat = Math.round((Mth.sin(seconds() * 5.0f) + 1.0f) * 1.2f);
            arrow(g, cx - textW / 2 - 8 - beat, cy, false, 0xFF000000 | rgb);
            arrow(g, cx + textW / 2 + 5 + beat, cy, true, 0xFF000000 | rgb);
            centerLine(g, cx, y + h - 3, textW / 2 + 6, 1.0f, rgb);
        } else if (active) {
            centerLine(g, cx, y + h - 3, textW / 2 + 2, 0.25f, 0xFFFFFF);
        }
    }

    // Un botón de VARIOS VALORES (Nubes, Gráficos, Partículas...): sin caja, el valor en el centro y dos flechitas fijas del color de
    // la raza en los bordes, ◀ para el anterior y ▶ para el siguiente. Apagadas (medio transparentes) en reposo; al pasar el ratón por
    // la fila se encienden, y la que tiene el ratón encima se ilumina en blanco y se separa un poco. zone: -1 izquierda, 1 derecha, 0 centro
    public static void cycle(GuiGraphics g, Font font, int x, int y, int w, int h, Component label, boolean hot, boolean active, int rgb,
            int zone) {
        int color = !active ? TEXT_OFF : hot ? 0xFFFFFF : TEXT;
        label(g, font, label, x + 14, y, w - 28, h, color);
        int cx = x + w / 2;
        int cy = y + h / 2;
        int textW = Math.min(font.width(label), w - 40);
        if (active) {
            float rest = hot ? 1.0f : 0.45f;
            int left = zone == -1 ? 0xFFFFFFFF : argb(rest, rgb);
            int right = zone == 1 ? 0xFFFFFFFF : argb(rest, rgb);
            arrow(g, x + 6 - (zone == -1 ? 1 : 0), cy, false, left);
            arrow(g, x + w - 10 + (zone == 1 ? 1 : 0), cy, true, right);
        } else {
            arrow(g, x + 6, cy, false, argb(0.5f, TEXT_OFF));
            arrow(g, x + w - 10, cy, true, argb(0.5f, TEXT_OFF));
        }
        if (hot) {
            centerLine(g, cx, y + h - 3, textW / 2 + 6, 1.0f, rgb);
        } else if (active) {
            centerLine(g, cx, y + h - 3, textW / 2 + 2, 0.25f, 0xFFFFFF);
        }
    }

    // Una flechita de 4 píxeles; right = apunta a la derecha
    public static void arrow(GuiGraphics g, int x, int cy, boolean right, int argb) {
        for (int c = 0; c < 4; c++) {
            int col = right ? x + c : x + 3 - c;
            g.fill(col, cy - 3 + c, col + 1, cy + 4 - c, argb);
        }
    }

    // Una línea de 1 píxel que sale del centro y se apaga hacia los dos lados
    public static void centerLine(GuiGraphics g, int cx, int y, int half, float alpha, int rgb) {
        for (int i = 0; i < half; i++) {
            float f = 1.0f - i / (float) half;
            int a = Math.max(3, Math.round(f * 0xC0 * alpha)) << 24;
            g.fill(cx + i, y, cx + i + 1, y + 1, a | (rgb & 0xFFFFFF));
            g.fill(cx - i - 1, y, cx - i, y + 1, a | (rgb & 0xFFFFFF));
        }
    }

    // La sombra suave que entra desde la derecha (detrás de las opciones del panel), sin bordes: así el texto se lee sobre el fondo
    // sin necesidad de una caja
    public static void rightShade(GuiGraphics g, int from, int w, int h, int maxAlpha) {
        int ramp = Math.max(1, Math.round((w - from) * 0.35f));
        for (int x = from; x < w; x++) {
            float f = Mth.clamp((x - from) / (float) ramp, 0.0f, 1.0f);
            g.fill(x, 0, x + 1, h, Math.round(maxAlpha * smooth(f)) << 24);
        }
    }

    // Texto centrado en una caja; si no cabe, se encoge (hasta 0,6) y si aun así no cabe, se recorta
    public static void label(GuiGraphics g, Font font, Component label, int x, int y, int w, int h, int color) {
        int textW = font.width(label);
        float scale = textW > w - 6 ? Math.max(0.6f, (w - 6) / (float) textW) : 1.0f;
        g.pose().pushPose();
        g.pose().translate(x + w / 2.0f, y + (h - 8 * scale) / 2.0f, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, label, -textW / 2, 0, 0xFF000000 | color, true);
        g.pose().popPose();
    }

    // El interruptor de Sí/No: una píldora con la bolita a la derecha (encendido, color de la raza) o a la izquierda (apagado)
    public static void toggle(GuiGraphics g, Font font, int x, int y, int w, int h, boolean on, boolean hot, boolean active, int rgb,
            Component text) {
        // Sin caja: solo la pastilla (y el texto Sí/No); al pasar el ratón, una línea fina debajo
        int pillW = Math.min(26, w - 4);
        int pillH = Math.min(10, h - 8);
        int px = x + w - pillW - 4;
        int py = y + (h - pillH) / 2;
        if (hot) {
            fadeLine(g, x + 4, y + h - 3, w - 8, 0.9f, rgb);
        }
        int track = !active ? 0x50FFFFFF : on ? 0xFF000000 | darken(rgb, 0.55f) : 0xFF2A2E2A;
        g.fill(px, py, px + pillW, py + pillH, track);
        g.fill(px, py, px + pillW, py + 1, 0x30FFFFFF);
        int knob = pillH - 2;
        int kx = on ? px + pillW - knob - 1 : px + 1;
        g.fill(kx, py + 1, kx + knob, py + 1 + knob, active ? (on ? 0xFF000000 | rgb : 0xFFB5B4A6) : 0xFF6E6F66);
        if (text != null) {
            int color = !active ? TEXT_OFF : hot ? 0xFFFFFF : TEXT;
            g.drawString(font, text, x + 8, y + (h - 8) / 2, 0xFF000000 | color, true);
        }
    }

    // El deslizador: una pista fina, la parte llena del color de la raza y una bolita; el valor escrito encima
    public static void slider(GuiGraphics g, Font font, int x, int y, int w, int h, double value, Component text, boolean hot,
            boolean active, int rgb) {
        // Sin caja: una pista de 1 píxel, la parte llena del color de la raza (más gruesa al pasar el ratón) y una bolita
        int tx = x + 6;
        int tw = w - 12;
        int ty = y + h - 5;
        g.fill(tx, ty, tx + tw, ty + 1, 0x50FFFFFF);
        int filled = (int) Math.round(tw * Mth.clamp(value, 0.0, 1.0));
        int thick = hot ? 2 : 1;
        g.fill(tx, ty - (thick - 1), tx + filled, ty + 1, active ? 0xFF000000 | rgb : 0x60FFFFFF);
        int kx = tx + filled;
        int knob = hot ? 3 : 2;
        g.fill(kx - knob, ty - knob, kx + knob, ty + knob + 1, active ? (hot ? 0xFFFFFFFF : 0xFFE9E6DA) : 0xFF6E6F66);
        label(g, font, text, x, y - 3, w, h, !active ? TEXT_OFF : hot ? 0xFFFFFF : TEXT);
    }

    public static int darken(int rgb, float f) {
        int r = Math.round(((rgb >> 16) & 255) * f);
        int gr = Math.round(((rgb >> 8) & 255) * f);
        int b = Math.round((rgb & 255) * f);
        return (r << 16) | (gr << 8) | b;
    }
}
