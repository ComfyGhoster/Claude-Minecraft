package com.comfyghoster.comfysatlas.client.screen;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

// EL DIBUJO DEL LIBRO en pantalla: sube a la tarjeta gráfica lo que pinta AtlasArt (el libro entero, la enredadera, los marcapáginas, el sello...) y lo
// coloca. El libro se pinta al tamaño de la ventana, una sola vez, y en otro hilo (prepare) para que abrirlo no dé un tirón
public final class BookArt {
    public static final ResourceLocation PAPER = tex("paper");
    public static final ResourceLocation ICONS = tex("icons");

    // Colores de tinta
    public static final int INK = 0xFF3B2A1A;
    public static final int INK_SOFT = 0xFF6E5435;
    public static final int INK_FADED = 0xFF8F7450;
    public static final int INK_RED = 0xFF8A2A22;

    private record Sprite(ResourceLocation texture, int w, int h) {
    }

    // Las medidas del libro abierto
    public record Size(int width, int height, int pageX, int pageY, int pageH) {
    }

    private record Painted(AtlasArt.Canvas book, AtlasArt.Canvas foliage, AtlasArt.Canvas front) {
    }

    private static final Map<String, Sprite> SPRITES = new HashMap<>();
    private static Size size;
    private static CompletableFuture<Painted> painting;
    private static Sprite book;
    private static Sprite foliage;
    private static Sprite front;
    private static int counter;

    private BookArt() {
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "textures/gui/" + name + ".png");
    }

    // ---------- el libro ----------

    // Empieza a pintar el libro de ese tamaño, si no es el que ya hay
    static void prepare(Size wanted) {
        if (wanted.equals(size)) {
            return;
        }
        size = wanted;
        painting = CompletableFuture.supplyAsync(() -> new Painted(
                AtlasArt.book(wanted.width, wanted.height, wanted.pageX, wanted.pageY, wanted.pageH), AtlasArt.foliage(wanted.width, wanted.height),
                AtlasArt.front(wanted.width / 2 + 4, wanted.height + 8)), Util.backgroundExecutor());
    }

    private static void ready() {
        if (painting != null) {
            Painted painted = painting.join();
            painting = null;
            for (Sprite old : new Sprite[] { book, foliage, front }) {
                if (old != null) {
                    Minecraft.getInstance().getTextureManager().release(old.texture);
                }
            }
            book = upload(painted.book);
            foliage = upload(painted.foliage);
            front = upload(painted.front);
        }
    }

    // Un lienzo de AtlasArt, como imagen de Minecraft
    public static NativeImage image(AtlasArt.Canvas canvas) {
        NativeImage image = new NativeImage(canvas.w, canvas.h, false);
        for (int y = 0; y < canvas.h; y++) {
            for (int x = 0; x < canvas.w; x++) {
                int c = canvas.px[y * canvas.w + x];
                // (Minecraft guarda el color al revés: opacidad, azul, verde, rojo)
                image.setPixelRGBA(x, y, c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255);
            }
        }
        return image;
    }

    private static Sprite upload(AtlasArt.Canvas canvas) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "art/" + counter++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image(canvas)));
        return new Sprite(id, canvas.w, canvas.h);
    }

    // Media imagen del libro (o de su enredadera), la izquierda o la derecha del lomo. (x, y) = la esquina del libro
    private static void half(GuiGraphics g, Sprite sprite, int x, int y, boolean left) {
        int cut = AtlasArt.MARGIN + size.width / 2;
        int from = left ? 0 : cut;
        RenderSystem.enableBlend();
        g.blit(sprite.texture, x - AtlasArt.MARGIN + from, y - AtlasArt.MARGIN, from, 0, left ? cut : sprite.w - cut, sprite.h, sprite.w, sprite.h);
    }

    public static void book(GuiGraphics g, int x, int y, boolean left) {
        ready();
        half(g, book, x, y, left);
    }

    // La enredadera va encima de todo lo que haya en las páginas (también del mapa)
    public static void foliage(GuiGraphics g, int x, int y, boolean left) {
        ready();
        half(g, foliage, x, y, left);
    }

    // La tapa de fuera, girando sobre el lomo: cada vez más estrecha
    public static void front(GuiGraphics g, int spine, int y, int w) {
        ready();
        RenderSystem.enableBlend();
        g.blit(front.texture, spine, y - 4, w, front.h, 0, 0, front.w, front.h, front.w, front.h);
    }

    // Una hoja que pasa (al cambiar de sección): la página encogida, más oscura cuanto más levantada, con su filo claro y su sombra
    public static void turningSheet(GuiGraphics g, int x, int y, int w, int h, float lift, boolean left) {
        if (w <= 0) {
            return;
        }
        ready();
        int pageW = size.width / 2 - size.pageX;
        int u = AtlasArt.MARGIN + (left ? size.pageX : size.width / 2);
        g.blit(book.texture, x, y, w, h, u, AtlasArt.MARGIN + size.pageY, pageW, size.pageH, book.w, book.h);
        g.fill(x, y, x + w, y + h, (int) (lift * 90) << 24 | 0x4A3018);
        int edge = left ? x : x + w - 1;
        g.fill(edge, y, edge + 1, y + h, 0x90FFF6DC);
        int sx = left ? x - 4 : x + w;
        g.fill(sx, y + 2, sx + 4, y + h, (int) (lift * 70) << 24);
    }

    // ---------- lo suelto: se pinta la primera vez que hace falta ----------

    private static Sprite sprite(String key, java.util.function.Supplier<AtlasArt.Canvas> painter) {
        return SPRITES.computeIfAbsent(key, k -> upload(painter.get()));
    }

    private static void draw(GuiGraphics g, Sprite sprite, int x, int y) {
        RenderSystem.enableBlend();
        g.blit(sprite.texture, x, y, 0, 0, sprite.w, sprite.h, sprite.w, sprite.h);
    }

    // Marcapáginas de tela que sale por el borde derecho de la tapa, con su nombre
    public static void ribbon(GuiGraphics g, Font font, int x, int y, int w, int color, Component label, boolean active, boolean enabled) {
        float light = enabled ? (active ? 0.1f : -0.06f) : -0.22f;
        // (siempre la misma tela: si se ve más corta, es que está más metida en el libro, que se dibuja encima)
        int full = 72;
        Sprite sprite = sprite("ribbon:" + color + ":" + light, () -> AtlasArt.ribbon(full, color, light));
        draw(g, sprite, x + w - full, y - 2);
        if (w < 54) {
            return;
        }
        g.drawString(font, label, x + 14, y + 3, enabled ? 0xFFFFF4E0 : 0xFFD8CCB8, true);
    }

    // Línea de adorno a tinta, centrada
    public static void flourish(GuiGraphics g, int cx, int y, int w) {
        draw(g, sprite("flourish:" + w, () -> AtlasArt.flourish(w)), cx - w / 2, y - 2);
    }

    // El marco del mapa grande, que ocupa (x0, y0)-(x1, y1) sobre el libro de esquina (bx, by). Las puntas del mapa se tapan con el propio papel de debajo
    public static void mapFrame(GuiGraphics g, int bx, int by, int x0, int y0, int x1, int y1) {
        ready();
        for (int i = 0; i < AtlasArt.MAP_RADIUS; i++) {
            int w = AtlasArt.inset(i, AtlasArt.MAP_RADIUS);
            if (w > 0) {
                paper(g, bx, by, x0, y0 + i, w);
                paper(g, bx, by, x1 - w, y0 + i, w);
                paper(g, bx, by, x0, y1 - 1 - i, w);
                paper(g, bx, by, x1 - w, y1 - 1 - i, w);
            }
        }
        draw(g, sprite("map:" + (x1 - x0) + "x" + (y1 - y0), () -> AtlasArt.mapFrame(x1 - x0, y1 - y0)), x0 - 3, y0 - 3);
    }

    private static void paper(GuiGraphics g, int bx, int by, int x, int y, int w) {
        g.blit(book.texture, x, y, x - bx + AtlasArt.MARGIN, y - by + AtlasArt.MARGIN, w, 1, book.w, book.h);
    }

    // Los dibujos a tinta del pie de las páginas (x, y = la esquina de la página)
    public static void sketch(GuiGraphics g, int x, int y, int w, int h, boolean left) {
        draw(g, sprite("sketch:" + w + "x" + h + left, () -> AtlasArt.sketch(w, h, left)), x, y);
    }

    public static void toast(GuiGraphics g, int w, int h) {
        draw(g, sprite("toast:" + w + "x" + h, () -> AtlasArt.toast(w, h)), 0, 0);
    }

    public static void seal(GuiGraphics g, int x, int y) {
        draw(g, sprite("seal", AtlasArt::seal), x, y);
    }

    public static void frame(GuiGraphics g, int x, int y) {
        draw(g, sprite("frame", AtlasArt::frame), x, y);
    }

    // La medalla de un logro: shape 0 = cuadrada, 1 = redonda, 2 = de estrella; de latón si se tiene y de madera si falta
    public static void medal(GuiGraphics g, int x, int y, int size, int shape, boolean done) {
        draw(g, sprite("medal:" + size + ":" + shape + done, () -> AtlasArt.medal(size, shape, done)), x, y);
    }

    // Una opción escrita a tinta; la elegida, subrayada en rojo
    public static void filter(GuiGraphics g, Font font, Component text, int x, int y, boolean on, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + font.width(text) && mouseY >= y - 1 && mouseY < y + 10;
        g.drawString(font, text, x, y, on ? INK : hover ? INK_SOFT : INK_FADED, false);
        if (on) {
            g.fill(x, y + 9, x + font.width(text), y + 10, INK_RED);
        }
    }

    public static void quill(GuiGraphics g, int x, int y) {
        draw(g, sprite("quill", AtlasArt::quill), x, y);
    }

    // El marco del minimapa, encima de él (w x h = el minimapa con su borde de "inner" píxeles)
    public static void hudFrame(GuiGraphics g, int w, int h, int inner) {
        // (pintado al doble y dibujado a la mitad: un marco fino y con más detalle que no le quita sitio a la pantalla)
        g.pose().pushPose();
        g.pose().scale(0.5f, 0.5f, 1.0f);
        draw(g, sprite("hud:" + w + "x" + h, () -> AtlasArt.hudFrame(w * 2, h * 2, inner * 2)), -AtlasArt.HUD_MARGIN, -AtlasArt.HUD_MARGIN);
        g.pose().popPose();
    }

    public static void note(GuiGraphics g, int x, int y, int w, int h) {
        draw(g, sprite("note:" + w + "x" + h, () -> AtlasArt.note(w, h)), x, y);
    }

    // Una textura repetida en mosaico (u/v pueden pasar de su tamaño: se repite)
    public static void tile(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, int texSize) {
        if (w > 0 && h > 0) {
            g.blit(texture, x, y, Mth.positiveModulo(x, texSize), Mth.positiveModulo(y, texSize), w, h, texSize, texSize);
        }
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

    // Un icono de icons.png (64x64)
    public static void icon(GuiGraphics g, int x, int y, int u, int v, int w, int h) {
        RenderSystem.enableBlend();
        g.blit(ICONS, x, y, u, v, w, h, 64, 64);
    }
}
