package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfystales.client.ui.TalesUi;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

// La lista de canciones de Comfy's Melodies, abierta desde el "Está sonando" de la pausa. Mismo estilo que la pausa: el título a la
// izquierda y debajo las canciones en texto (sin cajas), agrupadas (Día, Bosque, Desierto, Combate...). Al pulsar una suena ya y se
// vuelve al juego; al acabar, la música sigue su rumbo normal (Melodies se encarga). En multijugador solo puede elegir el
// administrador: a los demás se les avisa abajo
public final class TalesMusicScreen extends Screen {
    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private final long openedAt = Util.getMillis();
    private float scroll;
    private float scrollTarget;
    private int headerX;
    private int listX;
    private int listTop;
    private int listBottom;
    private int listW;
    private int itemH;
    private float textScale;
    private int contentHeight;
    private int backY;
    private long deniedAt = -100000L;
    private Row hoveredRow;
    private boolean hoveredBack;
    // El botón Pausar/Reanudar la música (debajo de Volver)
    private boolean hoveredPause;

    // Una fila: un título de grupo (id == null) o una canción
    private record Row(String group, String id, Component title) {
    }

    public TalesMusicScreen(Screen parent) {
        super(Component.translatable("comfysmelodies.picker.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        rows.clear();
        String last = null;
        for (String[] t : MelodiesBridge.library()) {
            if (!t[0].equals(last)) {
                last = t[0];
                rows.add(new Row(t[0], null, Component.literal(t[0])));
            }
            rows.add(new Row(t[0], t[1], Component.literal(t[2])));
        }
        int h = height;
        textScale = Mth.clamp(h / 255.0f, 1.0f, 1.3f);
        itemH = Math.round(13 * textScale);
        headerX = Math.max(22, Math.round(width * 0.075f));
        // La lista va a la derecha, a toda altura (el título y "Volver" a la izquierda, como en la pausa)
        listX = Math.round(width * 0.50f);
        listW = Math.round(width * 0.40f);
        listTop = headerY(h) - 4;
        listBottom = h - TalesUi.barHeight(h) - 10;
        backY = headerBottom(h) + 8;
        contentHeight = 0;
        for (Row row : rows) {
            contentHeight += rowHeight(row);
        }
        // Al abrir, la que suena queda a la vista
        String playing = MelodiesBridge.currentId();
        if (playing != null && scrollTarget == 0.0f) {
            int at = 0;
            for (Row row : rows) {
                if (playing.equals(row.id)) {
                    scrollTarget = at - (listBottom - listTop) / 2.0f;
                    break;
                }
                at += rowHeight(row);
            }
        }
        scrollTarget = Mth.clamp(scrollTarget, 0.0f, maxScroll());
        scroll = scrollTarget;
    }

    private int rowHeight(Row row) {
        return row.id == null ? 18 : itemH;
    }

    private float maxScroll() {
        return Math.max(0, contentHeight - (listBottom - listTop));
    }

    private static int headerY(int h) {
        return TalesUi.barHeight(h) + Math.round(h * 0.09f);
    }

    private static float titleScale(int h) {
        return Math.max(2.0f, h / 85.0f);
    }

    private static int headerBottom(int h) {
        return headerY(h) + 12 + Math.round(8 * titleScale(h)) + 8 + 15;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Lo dibujo yo en render (sin el desenfoque de Minecraft)
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float t = (Util.getMillis() - openedAt) / 1000.0f;
        float time = TalesUi.seconds();
        int rgb = TalesUi.accent();
        // Fondo: el juego oscurecido hacia la izquierda, como en la pausa
        g.fillGradient(0, 0, width, height, 0xA8101410, 0xD0101410);
        TalesUi.sideShade(g, width, height, 0.45f, 0xB0);
        TalesUi.rightShade(g, listX - Math.round(width * 0.08f), width, height, 0x9A);
        float appear = TalesUi.smooth(t / 0.45f);
        TalesUi.header(g, font, headerX, headerY(height), Component.translatable("comfysmelodies.picker.top"),
                Component.translatable("comfysmelodies.picker.title"), Component.translatable("comfysmelodies.picker.tagline"),
                titleScale(height), appear, rgb, Math.round(width * 0.26f));

        String playing = MelodiesBridge.currentId();
        scroll = Mth.lerp(0.35f, scroll, scrollTarget);
        if (Math.abs(scroll - scrollTarget) < 0.5f) {
            scroll = scrollTarget;
        }
        Row over = null;
        boolean inList = mouseX >= listX - 12 && mouseX < listX + listW && mouseY >= listTop && mouseY < listBottom;
        g.enableScissor(listX - 20, listTop, listX + listW + 20, listBottom);
        int y = listTop - Math.round(scroll);
        int index = 0;
        for (Row row : rows) {
            int rh = rowHeight(row);
            if (y + rh > listTop && y < listBottom) {
                float a = TalesUi.easeOut(Mth.clamp((t - 0.15f - Math.min(index, 16) * 0.03f) / 0.35f, 0.0f, 1.0f));
                int x = listX + Math.round((1.0f - a) * -12.0f);
                if (row.id == null) {
                    Component text = row.title.copy().withStyle(s -> s.withBold(true));
                    g.drawString(font, text, x, y + 6, TalesUi.argb(a, TalesUi.GOLD), true);
                    int tw = font.width(text) + 6;
                    TalesUi.fadeLine(g, x + tw, y + 10, Math.max(0, listW - tw - 20), a * 0.5f, 0xFFFFFF);
                } else {
                    boolean hot = inList && mouseY >= y && mouseY < y + rh;
                    if (hot) {
                        over = row;
                    }
                    boolean isPlaying = row.id.equals(playing);
                    Component label = row.title;
                    if (isPlaying) {
                        label = label.copy().withStyle(s -> s.withColor(rgb)).append(Component.literal("  · ")
                                .append(Component.translatable("comfysmelodies.picker.playing")).withStyle(s -> s.withColor(TalesUi.TEXT_DIM)));
                    }
                    TalesUi.menuItem(g, font, label, x + 14, y + 2, textScale * 0.9f, hot, a * (hot || isPlaying ? 1.0f : 0.85f), rgb, time);
                }
            }
            y += rh;
            index++;
        }
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("comfysmelodies.picker.empty"), listX, listTop + 6, TalesUi.argb(appear, TalesUi.TEXT_DIM), true);
        }
        g.disableScissor();
        // La barra de desplazamiento: una línea fina
        float max = maxScroll();
        if (max > 0.0f) {
            int trackX = listX + listW + 6;
            int trackH = listBottom - listTop;
            int thumbH = Math.max(16, Math.round(trackH * (trackH / (float) contentHeight)));
            int thumbY = listTop + Math.round((trackH - thumbH) * (scroll / max));
            g.fill(trackX, listTop, trackX + 1, listBottom, TalesUi.argb(0.14f * appear, 0xFFFFFF));
            g.fill(trackX - 1, thumbY, trackX + 2, thumbY + thumbH, TalesUi.argb(0.85f * appear, rgb));
        }
        // "Volver", abajo
        float backA = TalesUi.easeOut(Mth.clamp((t - 0.3f) / 0.35f, 0.0f, 1.0f));
        Component back = Component.translatable("comfysmelodies.picker.back");
        float backScale = Mth.clamp(height / 255.0f, 1.0f, 1.45f);
        boolean backHot = mouseX >= headerX - 10 && mouseX < headerX + 10 + font.width(back) * backScale + 10 && mouseY >= backY - 2
                && mouseY < backY + Math.round(17 * backScale);
        TalesUi.menuItem(g, font, back, headerX + Math.round((1.0f - backA) * -12.0f), backY, backScale, backHot, backA, rgb, time);

        // "Pausar / Reanudar la música", debajo de Volver (solo si suena algo)
        boolean pauseHot = false;
        if (playing != null) {
            float pauseA = TalesUi.easeOut(Mth.clamp((t - 0.38f) / 0.35f, 0.0f, 1.0f));
            Component pause = Component.translatable(MelodiesBridge.musicPaused() ? "comfysmelodies.picker.resume" : "comfysmelodies.picker.pause");
            int pauseY = backY + Math.round(19 * backScale);
            pauseHot = mouseX >= headerX - 10 && mouseX < headerX + 10 + font.width(pause) * backScale + 10 && mouseY >= pauseY - 2
                    && mouseY < pauseY + Math.round(17 * backScale);
            TalesUi.menuItem(g, font, pause, headerX + Math.round((1.0f - pauseA) * -12.0f), pauseY, backScale, pauseHot, pauseA, rgb, time);
        }
        if (pauseHot && !hoveredPause) {
            TalesUi.hover();
        }
        hoveredPause = pauseHot;
        if ((over != null && over != hoveredRow) || (backHot && !hoveredBack)) {
            TalesUi.hover();
        }
        hoveredRow = over;
        hoveredBack = backHot;

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 400.0f);
        TalesUi.bars(g, width, height, t / 0.35f);
        // El aviso de que solo el trovador (el administrador) cambia la música: en la barra de abajo, unos segundos
        float since = (Util.getMillis() - deniedAt) / 1000.0f;
        if (since < 3.5f) {
            float a = Mth.clamp(since / 0.2f, 0.0f, 1.0f) * Mth.clamp((3.5f - since) / 0.5f, 0.0f, 1.0f);
            Component hint = Component.translatable("comfysmelodies.picker.denied");
            int bar = TalesUi.barHeight(height);
            g.drawString(font, hint, (width - font.width(hint)) / 2, height - bar + (bar - 8) / 2, TalesUi.argb(a, TalesUi.GOLD), true);
        }
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (hoveredPause) {
                TalesUi.click();
                MelodiesBridge.togglePause();
                return true;
            }
            if (hoveredBack) {
                TalesUi.click();
                onClose();
                return true;
            }
            if (hoveredRow != null && hoveredRow.id != null) {
                if (!MelodiesBridge.canChoose()) {
                    TalesUi.click();
                    deniedAt = Util.getMillis();
                    return true;
                }
                if (MelodiesBridge.choose(hoveredRow.id)) {
                    TalesUi.click();
                    // De vuelta al juego: con el juego en pausa la música no avanza (ni su fundido)
                    Minecraft.getInstance().setScreen(null);
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollTarget = Mth.clamp(scrollTarget - (float) scrollY * itemH * 2.0f, 0.0f, maxScroll());
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
