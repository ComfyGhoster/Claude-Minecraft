package com.comfyghoster.comfysatlas.client.screen;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

// EL DIBUJO DEL LIBRO en pantalla: tapas de cuero cosidas con esquinas de latón, páginas de pergamino con el canto de las hojas, la sombra
// del lomo y el viñeteado, los marcapáginas de tela y los adornos. Todo con las texturas de herramientas/GenerarTexturas.java (que se
// repiten en mosaico) y rellenos con transparencia para los degradados
public final class BookArt {
    public static final ResourceLocation PAPER = tex("paper");
    public static final ResourceLocation LEATHER = tex("leather");
    public static final ResourceLocation CORNERS = tex("corners");
    public static final ResourceLocation RIBBON = tex("ribbon");
    public static final ResourceLocation BRANCH = tex("deco_branch");
    public static final ResourceLocation SEAL = tex("deco_seal");
    public static final ResourceLocation QUILL = tex("deco_quill");
    public static final ResourceLocation FLOURISH = tex("flourish");
    public static final ResourceLocation ICONS = tex("icons");

    // Colores de tinta
    public static final int INK = 0xFF3B2A1A;
    public static final int INK_SOFT = 0xFF6E5435;
    public static final int INK_FADED = 0xFF9A8263;
    public static final int INK_RED = 0xFF8A2A22;
    public static final int STITCH = 0xFFC9A76B;

    private BookArt() {
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "textures/gui/" + name + ".png");
    }

    // Una textura repetida en mosaico (u/v pueden pasar de su tamaño: se repite)
    public static void tile(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, int texSize) {
        if (w <= 0 || h <= 0) {
            return;
        }
        g.blit(texture, x, y, x % texSize, y % texSize, w, h, texSize, texSize);
    }

    // Las tapas: cuero, borde oscuro, costura y esquinas de latón
    public static void cover(GuiGraphics g, int x, int y, int w, int h) {
        // Sombra en la mesa
        g.fill(x + 3, y + 5, x + w + 3, y + h + 5, 0x55000000);
        g.fill(x + 1, y + 2, x + w + 1, y + h + 2, 0x44000000);
        tile(g, LEATHER, x, y, w, h, 64);
        g.renderOutline(x, y, w, h, 0xFF2A160A);
        g.renderOutline(x + 1, y + 1, w - 2, h - 2, 0x40FFFFFF & 0x40C08050);
        // Costura punteada
        for (int i = x + 6; i < x + w - 6; i += 4) {
            g.fill(i, y + 3, i + 2, y + 4, STITCH);
            g.fill(i, y + h - 4, i + 2, y + h - 3, STITCH);
        }
        for (int j = y + 6; j < y + h - 6; j += 4) {
            g.fill(x + 3, j, x + 4, j + 2, STITCH);
            g.fill(x + w - 4, j, x + w - 3, j + 2, STITCH);
        }
        RenderSystem.enableBlend();
        g.blit(CORNERS, x - 2, y - 2, 0, 0, 16, 16, 32, 32);
        g.blit(CORNERS, x + w - 14, y - 2, 16, 0, 16, 16, 32, 32);
        g.blit(CORNERS, x - 2, y + h - 14, 0, 16, 16, 16, 32, 32);
        g.blit(CORNERS, x + w - 14, y + h - 14, 16, 16, 16, 16, 32, 32);
    }

    // Una página. spineRight: el lomo está a su derecha (página izquierda)
    public static void page(GuiGraphics g, int x, int y, int w, int h, boolean spineRight) {
        // Canto de las hojas: unas líneas debajo y por el lado de fuera (el libro tiene grosor)
        for (int k = 3; k >= 1; k--) {
            int c = (k % 2 == 0) ? 0xFFD8C291 : 0xFFC2A974;
            int ox = spineRight ? -k : k;
            g.fill(x + ox, y + k, x + w + ox, y + h + k, c);
        }
        tile(g, PAPER, x, y, w, h, 64);
        // Sombra del lomo (degradado de 14 px)
        for (int i = 0; i < 14; i++) {
            float t = 1 - i / 14f;
            int a = (int) (t * t * 110);
            int px = spineRight ? x + w - 1 - i : x + i;
            g.fill(px, y, px + 1, y + h, a << 24 | 0x3A2410);
        }
        // Viñeteado suave por los otros bordes
        for (int i = 0; i < 6; i++) {
            int a = (int) ((1 - i / 6f) * (1 - i / 6f) * 55);
            int c = a << 24 | 0x5A3E1E;
            g.fill(x, y + i, x + w, y + i + 1, c);
            g.fill(x, y + h - 1 - i, x + w, y + h - i, c);
            int ex = spineRight ? x + i : x + w - 1 - i;
            g.fill(ex, y, ex + 1, y + h, c);
        }
    }

    // Una hoja que pasa (durante el cambio de pestaña): un rectángulo de papel más oscuro según lo levantada que está
    public static void turningSheet(GuiGraphics g, int x, int y, int w, int h, float lift, boolean spineRight) {
        if (w <= 0) {
            return;
        }
        tile(g, PAPER, x, y, w, h, 64);
        int a = (int) (lift * 90);
        g.fill(x, y, x + w, y + h, a << 24 | 0x4A3018);
        // El borde que se levanta, más claro, y su sombra
        int edge = spineRight ? x : x + w - 1;
        g.fill(edge, y, edge + 1, y + h, 0x90FFF6DC);
        int sx = spineRight ? x - 4 : x + w;
        g.fill(sx, y + 2, sx + 4, y + h, (int) (lift * 70) << 24);
    }

    // Marcapáginas de tela que sale por el borde derecho de la tapa, teñido de color, con su nombre
    public static void ribbon(GuiGraphics g, Font font, int x, int y, int w, int color, Component label, boolean active, boolean enabled) {
        float r = ((color >> 16) & 255) / 255f, gr = ((color >> 8) & 255) / 255f, b = (color & 255) / 255f;
        float dim = enabled ? (active ? 1f : 0.78f) : 0.55f;
        RenderSystem.enableBlend();
        g.setColor(r * dim, gr * dim, b * dim, 1f);
        // La textura mide 64x16: el cuerpo se estira y la punta en V se dibuja al final
        int body = Math.max(0, w - 10);
        g.blit(RIBBON, x, y, body, 16, 0, 0, 54, 16, 64, 16);
        g.blit(RIBBON, x + body, y, 54, 0, 10, 16, 64, 16);
        g.setColor(1, 1, 1, 1);
        int textColor = enabled ? 0xFFFFF4E0 : 0xFFD8CCB8;
        g.drawString(font, label, x + 8, y + 4, textColor, true);
    }

    // Línea de adorno centrada (96 px de la textura, escalada al ancho)
    public static void flourish(GuiGraphics g, int cx, int y, int w) {
        RenderSystem.enableBlend();
        g.blit(FLOURISH, cx - w / 2, y, w, 7, 0, 0, 96, 7, 96, 7);
    }

    // Texto a tinta, cortado en líneas; devuelve la altura usada
    public static int wrapped(GuiGraphics g, Font font, Component text, int x, int y, int width, int color, int lineHeight) {
        int yy = y;
        for (FormattedCharSequence line : font.split(text, width)) {
            g.drawString(font, line, x, yy, color, false);
            yy += lineHeight;
        }
        return yy - y;
    }

    // Una textura de adorno, opcionalmente volteada (flipX)
    public static void deco(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, boolean flipX, float alpha) {
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        if (flipX) {
            // (volteada cambiando el orden de las coordenadas de textura: escalar por -1 haría que no se viera, por el "culling")
            g.blit(texture, x, y, w, h, w, 0, -w, h, w, h);
        } else {
            g.blit(texture, x, y, 0, 0, w, h, w, h);
        }
        g.setColor(1, 1, 1, 1);
    }

    // Un icono de icons.png (64x64)
    public static void icon(GuiGraphics g, int x, int y, int u, int v, int w, int h) {
        RenderSystem.enableBlend();
        g.blit(ICONS, x, y, u, v, w, h, 64, 64);
    }
}
