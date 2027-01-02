package com.comfyghoster.comfysmodmenu.client;

import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.drawButton;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.drawIcon;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.sound;

import java.util.List;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

// "BUY ME A COFFEE": al final de la ficha de cada mod (en la tienda y en la lista de mods), apoyar y seguir a quien lo hizo. También su botón del pie, que
// lleva hasta aquí, y el destello pixelado con el que se enseña al llegar. Cada pantalla guarda uno de estos
final class CreatorSection {
    static final String TITLE = "Buy me a Coffee";
    private static final float FLASH_MS = 1100.0f;
    // Un destello de cuatro puntas, creciendo y apagándose
    private static final String[][] SPARK = {
            { "X" },
            { ".X.", "XXX", ".X." },
            { "...X...", "...X...", "..XXX..", "XXXXXXX", "..XXX..", "...X...", "...X..." },
            { "..X..", "..X..", "XX.XX", "..X..", "..X.." },
            { ".X.", "X.X", ".X." } };

    // Lo que cada pantalla sabe hacer: apuntar lo que se puede pulsar y animarlo
    interface Ui {
        boolean over(String key, int x0, int y0, int x1, int y1, int mouseX, int mouseY);

        float hover(String key, boolean over);

        float pressed(String key);
    }

    private final Ui ui;
    // Dónde empieza, contado desde lo alto de la ficha (-1 = esta ficha no la tiene)
    private int offset = -1;
    private boolean going;
    private long flashAt = -10000L;

    CreatorSection(Ui ui) {
        this.ui = ui;
    }

    // ---- El botón del pie. right: su borde derecho; devuelve el izquierdo

    int button(GuiGraphics g, Font font, int right, int y, int h, int mouseX, int mouseY) {
        int w = ShopIcons.SIZE + 15 + font.width(TITLE);
        int x = right - w;
        float sink = ui.pressed("coffee");
        drawButton(g, x, y, w, h, ui.hover("coffee", ui.over("coffee", x, y, right, y + h, mouseX, mouseY)), sink, false, true);
        int down = Math.round(2 * sink);
        ShopIcons.CUP.draw(g, x + 5, y + 3 + down);
        g.drawString(font, TITLE, x + 21, y + 6 + down, ModMenuScreen.T.text(), false);
        return x;
    }

    void go() {
        going = true;
    }

    // Cada fotograma, con la ficha ya dibujada: hasta dónde hay que bajar para verla, o "target" si no se va a ella
    double steer(double target, double scroll, double max) {
        if (!going || offset < 0) {
            return target;
        }
        double wanted = Mth.clamp(offset - 8, 0, Math.max(0.0, max));
        if (Math.abs(scroll - wanted) < 3.0) {
            going = false;
            flashAt = Util.getMillis();
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6f, 1.0f);
        }
        return wanted;
    }

    void none() {
        offset = -1;
    }

    // ---- La sección. El encabezado abre el primer sitio donde apoyarle (si tiene alguno); debajo, un botón por red. Devuelve dónde acaba

    int draw(GuiGraphics g, Font font, List<CreatorLinks.Link> links, String author, int x0, int x1, int y, int start, int clip0, int clip1, int mouseX, int mouseY,
            float night) {
        offset = y - start;
        boolean support = links.get(0).network().support;
        header(g, font, ui, "social:0:top", ShopIcons.CUP, Component.literal(TITLE),
                Component.translatable(support ? "comfysmodmenu.creator.support" : "comfysmodmenu.creator.follow", author), support, x0, x1, y, clip0, clip1, mouseX,
                mouseY, night);
        int top = y;
        y += 29;
        int w = (x1 - x0 - 4) / 2;
        for (int i = 0; i < links.size(); i++) {
            CreatorLinks.Network network = links.get(i).network();
            int bx = x0 + i % 2 * (w + 4);
            int by = y + i / 2 * 23;
            int hy0 = Math.max(by, clip0);
            int hy1 = Math.min(by + 20, clip1);
            if (hy1 <= hy0) {
                continue;
            }
            String key = "social:" + i;
            float h = ui.hover(key, ui.over(key, bx, hy0, bx + w, hy1, mouseX, mouseY));
            float sink = ui.pressed(key);
            drawButton(g, bx, by, w, 20, h, sink, false, true);
            int down = Math.round(2 * sink);
            network.draw(g, bx + 5, by + 3 + down);
            String name = network.label.isEmpty() ? Component.translatable("comfysmodmenu.creator." + network.name().toLowerCase(Locale.ROOT)).getString() : network.label;
            g.drawString(font, font.plainSubstrByWidth(name, w - 28), bx + 22, by + 5 + down, ModMenuScreen.T.text(), false);
        }
        flash(g, x0, x1, top - 4);
        return y + (links.size() + 1) / 2 * 23;
    }

    // EL DESTELLO al llegar: una banda de luz a cuadros cruza el encabezado y saltan chispas de cuatro puntas a su alrededor
    private void flash(GuiGraphics g, int x0, int x1, int y) {
        float t = (Util.getMillis() - flashAt) / FLASH_MS;
        if (t < 0.0f || t >= 1.0f) {
            return;
        }
        int w = x1 - x0;
        int cell = 3;
        float band = Mth.clamp(t / 0.55f, 0.0f, 1.0f) * (w + 50) - 25;
        for (int j = 0; j < 9; j++) {
            for (int i = 0; i < w / cell; i++) {
                // (inclinada, a escalones)
                float away = Math.abs(i * cell - (band - j * cell));
                float light = away < 6 ? 0.75f : away < 13 ? 0.35f : 0.0f;
                if (light > 0.0f) {
                    g.fill(x0 + i * cell, y + j * cell, Math.min(x1, x0 + (i + 1) * cell), y + (j + 1) * cell, Math.round(light * 255) << 24 | 0xFFF6D8);
                }
            }
        }
        // El borde, encendido, parpadeando dos veces
        if (t < 0.25f || t > 0.4f && t < 0.65f) {
            int gold = 0xFFFFD34A;
            g.fill(x0 + 3, y - 1, x1 - 3, y + 1, gold);
            g.fill(x0 + 3, y + 26, x1 - 3, y + 28, gold);
            g.fill(x0 - 1, y + 3, x0 + 1, y + 24, gold);
            g.fill(x1 - 1, y + 3, x1 + 1, y + 24, gold);
        }
        float[][] sparks = { { 0.04f, 0.1f, 0.0f }, { 0.97f, 0.15f, 0.12f }, { 0.55f, -0.1f, 0.25f }, { 0.25f, 1.0f, 0.3f }, { 0.8f, 0.95f, 0.42f } };
        for (float[] spark : sparks) {
            int frame = (int) ((t - spark[2]) / 0.5f * SPARK.length);
            if (t < spark[2] || frame >= SPARK.length) {
                continue;
            }
            String[] art = SPARK[frame];
            int sx = x0 + Math.round(spark[0] * w) - art.length / 2;
            int sy = y + Math.round(spark[1] * 27) - art.length / 2;
            drawIcon(g, art, sx, sy, 0xFFFFFFFF);
        }
    }

    // ---- El encabezado de una sección: un recuadro con su icono y, detrás, ese mismo icono difuminado. Si se puede pulsar ("opens"), al pasar el ratón se
    // levanta, se ilumina, el icono da un saltito y la flecha se desliza

    static void header(GuiGraphics g, Font font, Ui ui, String key, ShopIcons icon, Component title, Component why, boolean opens, int x0, int x1, int y, int clip0,
            int clip1, int mouseX, int mouseY, float night) {
        ModMenuScreen.Theme theme = ModMenuScreen.T;
        int hy0 = Math.max(y - 4, clip0);
        int hy1 = Math.min(y + 23, clip1);
        boolean on = opens && hy1 > hy0 && ui.over(key, x0, hy0, x1, hy1, mouseX, mouseY);
        float h = ui.hover(key, on);
        float sink = ui.pressed(key);
        int top = y - 4 - Math.round(2 * h * (1.0f - sink));
        Round.fill(g, x0, y - 2, x1, y + 24, 4, theme.buttonShadow());
        Round.fill(g, x0, top, x1, top + 27, 4, h > 0.5f ? theme.accent() : theme.outline());
        Round.fill(g, x0 + 1, top + 1, x1 - 1, top + 26, 3, theme.button());
        Backdrop.fromTop(g, icon.image(), x0 + 1, top + 1, x1 - 1, 22, theme.button(), 3, night);
        Round.fill(g, x0 + 1, top + 1, x1 - 1, top + 26, 3, ModMenuScreen.withAlpha(0xFFFFFFFF, 0.16f * h));
        // (el saltito: dos botes cada vez más pequeños mientras el ratón esté encima)
        float beat = (Util.getMillis() % 900L) / 900.0f;
        int hop = Math.round(h * 2.4f * Math.abs(Mth.sin(beat * Mth.TWO_PI)) * (1.0f - beat));
        icon.draw(g, x0 + 6, top + 7 - hop);
        int tx = x0 + 23 + Math.round(2 * h);
        g.drawString(font, title.copy().withStyle(ChatFormatting.BOLD), tx, top + 5, theme.text(), false);
        g.drawString(font, font.plainSubstrByWidth(why.getString(), x1 - x0 - 48), tx, top + 15, ModMenuScreen.lerpColor(theme.subtext(), theme.text(), 0.4f), false);
        if (opens) {
            int slide = Math.round(h * (2.0f + 1.5f * Mth.sin(Util.getMillis() / 130.0f)));
            drawIcon(g, ModMenuScreen.ARROW_RIGHT, x1 - 18 + slide, top + 10, ModMenuScreen.lerpColor(theme.subtext(), theme.accentText(), h));
        }
    }
}
