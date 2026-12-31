package com.comfyghoster.comfystales.client.intro;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfystales.client.ui.TalesUi;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// Las letras del preludio de la intro ("MOJANG STUDIOS"), con una letra PROPIA geométrica: gruesa, de barras y curvas redondeadas,
// en el estilo de las intros de Minecraft Dungeons / Reimagined Intro (no es el logotipo de Mojang: las letras están diseñadas aquí).
// Cada letra está hecha de piezas (barras y cuartos de anillo) que llegan girando, una detrás de otra, y encajan en su sitio. Las
// piezas tienen un lado gris debajo, como si fueran bloques con volumen.
// Todo se dibuja en píxeles REALES de la pantalla (no en los de la interfaz, que son 2-4 veces más grandes): así las curvas salen
// suaves en vez de escalonadas.
public final class StudioLetters {
    // Una pieza de letra, en unidades de letra (una letra mide 10 de alto)
    private record Piece(boolean arc, float x, float y, float w, float h, float rOut, float rIn, int quad) {
        // Centro de la pieza (para girarla sobre sí misma)
        float centerX() {
            return arc ? x + (quad == 1 || quad == 2 ? rOut * 0.5f : -rOut * 0.5f) : x + w * 0.5f;
        }

        float centerY() {
            return arc ? y + (quad >= 2 ? rOut * 0.5f : -rOut * 0.5f) : y + h * 0.5f;
        }
    }

    private record Glyph(List<Piece> pieces, float width) {
    }

    // Para enlazar la pantalla de carga con el preludio de la intro sin saltos: cuánto llevaban las motas y en qué momento acabó
    static float motesShift;
    static float handoffTime = -1.0f;

    // La pantalla de carga avisa de que se cambia a la intro con las letras ya en pantalla (time = cuánto llevaba)
    public static void handoff(float time) {
        handoffTime = time;
    }

    private StudioLetters() {
    }

    private static Piece rect(float x, float y, float w, float h) {
        return new Piece(false, x, y, w, h, 0, 0, 0);
    }

    // Cuarto de anillo con centro (cx, cy). quad: 0 = arriba-izquierda, 1 = arriba-derecha, 2 = abajo-derecha, 3 = abajo-izquierda
    private static Piece arc(float cx, float cy, float rOut, float rIn, int quad) {
        return new Piece(true, cx, cy, 0, 0, rOut, rIn, quad);
    }

    // La forma de cada letra. s = grosor del trazo, r = radio de las esquinas redondeadas
    private static Glyph glyph(char c, float s, float r) {
        List<Piece> p = new ArrayList<>();
        float ri = r - s;
        float w;
        switch (c) {
            case 'M' -> {
                w = 12.5f;
                p.add(arc(r, r, r, ri, 0));
                p.add(rect(0, r, s, 10 - r));
                p.add(rect(r, 0, w - 2 * r, s));
                p.add(arc(w - r, r, r, ri, 1));
                p.add(rect(w - s, r, s, 10 - r));
                p.add(rect((w - s) * 0.5f, s, s, 10 - s));
            }
            case 'O' -> {
                w = 10;
                float h = 5;
                p.add(arc(h, h, h, h - s, 0));
                p.add(arc(h, h, h, h - s, 1));
                p.add(arc(h, h, h, h - s, 2));
                p.add(arc(h, h, h, h - s, 3));
            }
            case 'J' -> {
                w = 9;
                p.add(rect(2.5f, 0, w - 2.5f, s));
                p.add(rect(w - s, s, s, 10 - s - r));
                p.add(arc(w - r, 10 - r, r, ri, 2));
                p.add(rect(0, 10 - s, w - r, s));
                p.add(rect(0, 10 - s - 1.6f, s, 1.6f));
            }
            case 'A' -> {
                w = 10;
                p.add(arc(r, r, r, ri, 0));
                p.add(rect(r, 0, w - 2 * r, s));
                p.add(arc(w - r, r, r, ri, 1));
                p.add(rect(0, r, s, 10 - r));
                p.add(rect(w - s, r, s, 10 - r));
                p.add(rect(s, 5.4f, w - 2 * s, s * 0.85f));
            }
            case 'N' -> {
                w = 10;
                p.add(rect(0, 0, s, 10));
                p.add(rect(s, 0, w - s - r, s));
                p.add(arc(w - r, r, r, ri, 1));
                p.add(rect(w - s, r, s, 10 - r));
            }
            case 'G' -> {
                w = 10;
                p.add(arc(r, r, r, ri, 0));
                p.add(rect(r, 0, w - r, s));
                p.add(rect(0, r, s, 10 - 2 * r));
                p.add(arc(r, 10 - r, r, ri, 3));
                p.add(rect(r, 10 - s, w - 2 * r, s));
                p.add(arc(w - r, 10 - r, r, ri, 2));
                p.add(rect(w - s, 4.6f, s, 10 - r - 4.6f));
                p.add(rect(w * 0.48f, 4.6f, w * 0.52f - s, s * 0.85f));
            }
            case 'S' -> {
                w = 9;
                float mid = 5 - s * 0.5f;
                p.add(arc(r, r, r, ri, 0));
                p.add(rect(r, 0, w - r, s));
                p.add(rect(0, r, s, Math.max(0, mid + s - 2 * r)));
                p.add(arc(r, mid + s - r, r, ri, 3));
                p.add(rect(r, mid, w - 2 * r, s));
                p.add(arc(w - r, mid + r, r, ri, 1));
                p.add(rect(w - s, mid + r, s, Math.max(0, 10 - mid - 2 * r)));
                p.add(arc(w - r, 10 - r, r, ri, 2));
                p.add(rect(0, 10 - s, w - r, s));
            }
            case 'T' -> {
                w = 9;
                p.add(rect(0, 0, w, s));
                p.add(rect((w - s) * 0.5f, s, s, 10 - s));
            }
            case 'U' -> {
                w = 10;
                p.add(rect(0, 0, s, 10 - r));
                p.add(arc(r, 10 - r, r, ri, 3));
                p.add(rect(r, 10 - s, w - 2 * r, s));
                p.add(arc(w - r, 10 - r, r, ri, 2));
                p.add(rect(w - s, 0, s, 10 - r));
            }
            case 'D' -> {
                w = 10;
                p.add(rect(0, 0, s, 10));
                p.add(rect(s, 0, w - s - r, s));
                p.add(arc(w - r, r, r, ri, 1));
                p.add(rect(w - s, r, s, 10 - 2 * r));
                p.add(arc(w - r, 10 - r, r, ri, 2));
                p.add(rect(s, 10 - s, w - s - r, s));
            }
            case 'I' -> {
                w = s;
                p.add(rect(0, 0, s, 10));
            }
            default -> w = 6;
        }
        return new Glyph(p, w);
    }

    private static float wordWidth(String word, float s, float r, float gap) {
        float total = 0;
        for (int i = 0; i < word.length(); i++) {
            total += glyph(word.charAt(i), s, r).width() + (i < word.length() - 1 ? gap : 0);
        }
        return total;
    }

    // Dibuja todo el preludio. t = segundos desde que empezó; out = 1 visible, 0 desvanecido (al final)
    public static void draw(GuiGraphics g, int guiW, int guiH, float time, float out) {
        // Las letras se montan en 3 segundos y luego se quedan quietas (la pantalla de carga puede durar mucho); las motas siguen
        float t = Math.min(time, 3.0f);
        float mt = time + motesShift;
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        float W = (float) (guiW * guiScale);
        float H = (float) (guiH * guiScale);
        g.pose().pushPose();
        // A píxeles reales
        g.pose().scale((float) (1.0 / guiScale), (float) (1.0 / guiScale), 1.0f);
        float grow = 1.0f + 0.04f * (1.0f - out);
        float cx = W * 0.5f;
        float cy = H * 0.46f;
        g.pose().translate(cx, cy, 0.0f);
        g.pose().scale(grow, grow, 1.0f);
        g.pose().translate(-cx, -cy, 0.0f);

        // Motas de luz que suben despacio
        float dot = Math.max(2.0f, H / 360.0f);
        for (int i = 0; i < 30; i++) {
            float seed = i * 12.9898f;
            float fx = Mth.sin(seed) * 0.5f + 0.5f;
            float speed = H * (0.012f + 0.018f * (Mth.sin(seed * 1.7f) * 0.5f + 0.5f));
            float py = H * 0.88f - ((mt * speed + i * H * 0.07f) % (H * 0.8f));
            float px = W * (0.18f + 0.64f * fx) + H * 0.01f * Mth.sin(mt * 0.8f + i);
            float a = TalesUi.smooth(mt / 1.2f) * out * (0.22f + 0.22f * Mth.sin(mt * 2.0f + i));
            if (a > 0.01f) {
                float size = i % 3 == 0 ? dot * 1.5f : dot;
                g.fill(Math.round(px), Math.round(py), Math.round(px + size), Math.round(py + size), TalesUi.argb(a, 0xF3D9A0));
            }
        }

        // Las letras de bloques (BlockLetters), que caen una a una
        BlockLetters.draw(g, W, H, cx, cy, t, out);
        g.pose().popPose();
    }

    // Una pieza en su momento de la animación: llega desde un lado, girada y más pequeña, y encaja. motion = cuánto se mueve
    private static void drawPiece(GuiGraphics g, Piece piece, float originX, float originY, float unit, float appear, float out,
            int index, boolean depth, float shine, float motion) {
        if (appear <= 0.0f || out <= 0.0f) {
            return;
        }
        float rest = 1.0f - appear;
        // Cada pieza llega desde una dirección distinta (siempre la misma para cada pieza)
        float dirX = Mth.sin(index * 2.399f);
        float dirY = Mth.cos(index * 2.399f);
        float spin = (index % 2 == 0 ? 1.0f : -1.0f) * (35.0f + 25.0f * Math.abs(Mth.sin(index * 1.3f)));
        float pcx = originX + piece.centerX() * unit;
        float pcy = originY + piece.centerY() * unit;
        g.pose().pushPose();
        g.pose().translate(pcx + dirX * rest * unit * 4.0f * motion, pcy + dirY * rest * unit * 4.0f * motion, 0.0f);
        g.pose().mulPose(Axis.ZP.rotationDegrees(spin * rest * rest * motion));
        float sc = 1.0f - 0.35f * rest * motion;
        g.pose().scale(sc, sc, 1.0f);
        float alpha = Mth.clamp(appear * 1.6f, 0.0f, 1.0f) * out;
        float lx = -piece.centerX() * unit;
        float ly = -piece.centerY() * unit;
        if (depth) {
            // El lado gris (el "volumen" del bloque), un poco abajo a la derecha. Se dibujan todos los lados antes que las caras: si
            // no, el lado de una pieza taparía el borde de la cara de la pieza de al lado (se verían costuras grises)
            float off = unit * 0.32f;
            fillPiece(g, piece, lx + off, ly + off, unit, TalesUi.argb(alpha, 0x8E877B));
            g.pose().popPose();
            return;
        }
        int base = 0xEDE8DE;
        int r = Math.round(((base >> 16) & 0xFF) + (255 - ((base >> 16) & 0xFF)) * shine);
        int gr = Math.round(((base >> 8) & 0xFF) + (255 - ((base >> 8) & 0xFF)) * shine);
        int b = Math.round((base & 0xFF) + (255 - (base & 0xFF)) * shine);
        fillPiece(g, piece, lx, ly, unit, TalesUi.argb(alpha, (r << 16) | (gr << 8) | b));
        g.pose().popPose();
    }

    // Rellena la pieza: una barra es un rectángulo; un cuarto de anillo se rellena fila a fila (píxel real a píxel real)
    private static void fillPiece(GuiGraphics g, Piece piece, float ox, float oy, float unit, int argb) {
        if (!piece.arc()) {
            g.fill(Math.round(ox + piece.x() * unit), Math.round(oy + piece.y() * unit), Math.round(ox + (piece.x() + piece.w()) * unit),
                    Math.round(oy + (piece.y() + piece.h()) * unit), argb);
            return;
        }
        float cx = ox + piece.x() * unit;
        float cy = oy + piece.y() * unit;
        float ro = piece.rOut() * unit;
        float rin = Math.max(0.0f, piece.rIn() * unit);
        boolean upper = piece.quad() <= 1;
        boolean left = piece.quad() == 0 || piece.quad() == 3;
        int yStart = Math.round(upper ? cy - ro : cy);
        int yEnd = Math.round(upper ? cy : cy + ro);
        for (int y = yStart; y < yEnd; y++) {
            float dy = y + 0.5f - cy;
            float outer = (float) Math.sqrt(Math.max(0.0f, ro * ro - dy * dy));
            float inner = Math.abs(dy) < rin ? (float) Math.sqrt(rin * rin - dy * dy) : 0.0f;
            if (outer <= inner) {
                continue;
            }
            if (left) {
                g.fill(Math.round(cx - outer), y, Math.round(cx - inner), y + 1, argb);
            } else {
                g.fill(Math.round(cx + inner), y, Math.round(cx + outer), y + 1, argb);
            }
        }
    }
}
