package com.comfyghoster.comfysmodmenu.client;

import java.util.LinkedHashMap;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.T;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.clamp01;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.clip;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.easeOut;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.withAlpha;

// EL FONDO DE LA CABECERA: el icono del mod, ampliado y difuminado EN PIXELES: cuadros de color de CELL píxeles de la interfaz, que se apagan hacia abajo
// por escalones (un degradado suave desentona con el resto, que es pixel art). Se calcula una vez por icono y tamaño: se encoge a 64 píxeles, se difumina
// y se toma un color por cuadro. Se guardan los últimos usados: el del mod elegido, el del recomendado de la tienda y los de sus secciones (ShopIcons)
final class Backdrop {
    private static final int SIZE = 64;
    private static final int RADIUS = 2;
    private static final int PASSES = 3;
    // Al mezclar los colores vecinos se apagan: se avivan un poco
    private static final float VIVID = 1.25f;
    private static final float ZOOM = 1.35f;
    // Cuánto se sale por debajo de la línea
    private static final int FADE = 48;
    // El lado de cada cuadro
    private static final int CELL = 4;
    private static final int KEEP = 20;

    private record Key(ResourceLocation icon, int width, int height) {
    }

    // brightness = su brillo medio, de 0 (negro) a 1 (blanco)
    private record Blurred(ResourceLocation texture, int cols, int rows, long madeAt, float brightness) {
    }

    // (en orden de uso: al pasarse, se va el que más tiempo lleva sin verse)
    private static final LinkedHashMap<Key, Blurred> MADE = new LinkedHashMap<>(16, 0.75f, true);
    private static int counter;

    private Backdrop() {
    }

    // El fondo de un icono ya cargado, para un hueco de w x h (null = no se puede hacer). Siempre desde el hilo de dibujo
    private static Blurred of(RemoteImages.Image icon, int w, int h) {
        if (icon.texture() == null) {
            return null;
        }
        Key key = new Key(icon.texture(), w, h);
        Blurred blurred = MADE.get(key);
        if (blurred != null) {
            return blurred;
        }
        if (Minecraft.getInstance().getTextureManager().getTexture(icon.texture()) instanceof DynamicTexture texture && texture.getPixels() != null) {
            float[] brightness = new float[1];
            NativeImage cells;
            try (NativeImage soft = blur(texture.getPixels(), brightness)) {
                cells = cells(soft, w, h);
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("comfysmodmenu", "backdrop/" + counter++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(cells));
            blurred = new Blurred(id, cells.getWidth(), cells.getHeight(), Util.getMillis(), brightness[0]);
            MADE.put(key, blurred);
            if (MADE.size() > KEEP) {
                var oldest = MADE.entrySet().iterator();
                Minecraft.getInstance().getTextureManager().release(oldest.next().getValue().texture());
                oldest.remove();
            }
        }
        return blurred;
    }

    // Un color por cuadro: el del centro del icono difuminado que cae ahí (cuanto más pequeño el icono, más ampliado)
    private static NativeImage cells(NativeImage soft, int w, int h) {
        int cols = Mth.positiveCeilDiv(w, CELL);
        int rows = Mth.positiveCeilDiv(h, CELL);
        float k = Math.max(w / (float) soft.getWidth(), h / (float) soft.getHeight()) * ZOOM;
        NativeImage cells = new NativeImage(cols, rows, false);
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                int sx = Mth.clamp((int) (soft.getWidth() / 2.0f + ((x + 0.5f) * CELL - w / 2.0f) / k), 0, soft.getWidth() - 1);
                int sy = Mth.clamp((int) (soft.getHeight() / 2.0f + ((y + 0.5f) * CELL - h / 2.0f) / k), 0, soft.getHeight() - 1);
                cells.setPixelRGBA(x, y, soft.getPixelRGBA(sx, sy));
            }
        }
        return cells;
    }

    // Dibuja el fondo de una cabecera, de top a line, bajo un velo del color del panel (para que el texto se lea siempre). Por abajo rebasa
    // la línea y se va deshaciendo sobre el panel. night = de 0 (modo claro) a 1 (modo noche).
    // Devuelve si había icono que dibujar (si no, la cabecera queda lisa y lleva su línea)
    static boolean draw(GuiGraphics g, RemoteImages.Image icon, int x0, int top, int x1, int line, float night) {
        return draw(g, icon, x0, top, x1, line, FADE, T.panel(), 2, night);
    }

    // Solo desde el borde de arriba: ahí se ve más, y hacia abajo se va deshaciendo hasta desaparecer a "height" píxeles
    static boolean fromTop(GuiGraphics g, RemoteImages.Image icon, int x0, int top, int x1, int height, int base, int radius, float night) {
        return draw(g, icon, x0, top, x1, top + radius, height - radius, base, radius, night);
    }

    // Lo mismo eligiendo cuánto tarda en deshacerse (fade), sobre qué color (base) y lo redondas que son sus esquinas de arriba
    private static boolean draw(GuiGraphics g, RemoteImages.Image icon, int x0, int top, int x1, int line, int fade, int base, int radius, float night) {
        int w = x1 - x0;
        int y1 = line + fade;
        int h = y1 - top;
        // (2 píxeles más de alto, que no se ven: así solo se redondean las esquinas de arriba, como las del panel)
        Blurred blurred = of(icon, w, h + 2);
        if (blurred == null) {
            return false;
        }
        clip(g, x0, top, x1, y1);
        Round.image(g, blurred.texture(), x0, top, w, h + 2, 0, 0, w / (float) CELL, (h + 2) / (float) CELL, blurred.cols(), blurred.rows(), radius);
        // Un icono claro se oscurece de noche, y uno oscuro se aclara de día: si no, las letras se perderían
        Round.top(g, x0, top, x1, y1, radius, withAlpha(0xFF000000, 0.6f * blurred.brightness() * night));
        Round.top(g, x0, top, x1, y1, radius, withAlpha(0xFFFFFFFF, 0.5f * (1.0f - blurred.brightness()) * (1.0f - night)));
        // Aparece poco a poco: el velo empieza tapándolo del todo
        float shown = easeOut(clamp01((Util.getMillis() - blurred.madeAt()) / 350.0f));
        // El velo, un escalón por fila de cuadros. Por encima de la línea se ve del 50 al 70 %, y por debajo se va hasta nada
        boolean onlyFade = line <= top + radius;
        for (int y = top; y < y1; y += CELL) {
            float middle = y + CELL / 2.0f;
            float seen;
            if (middle < line) {
                seen = onlyFade ? 0.5f : 0.5f + 0.2f * (middle - top) / (line - top);
            } else {
                float t = clamp01((middle - line) / fade);
                seen = (onlyFade ? 0.5f : 0.7f) * (1.0f - t * t * (3.0f - 2.0f * t));
            }
            int veil = withAlpha(base, 1.0f - seen * shown);
            if (y == top) {
                Round.top(g, x0, y, x1, y + CELL, radius, veil);
            } else {
                g.fill(x0, y, x1, Math.min(y + CELL, y1), veil);
            }
        }
        // (el recorte se redondea hacia fuera: sin esta línea asomaría un hilo del difuminado por debajo)
        g.fill(x0, y1, x1, y1 + 1, base);
        g.disableScissor();
        return true;
    }

    static void release() {
        MADE.values().forEach(b -> Minecraft.getInstance().getTextureManager().release(b.texture()));
        MADE.clear();
    }

    private static NativeImage blur(NativeImage image, float[] brightness) {
        float k = Math.min(1.0f, SIZE / (float) Math.max(image.getWidth(), image.getHeight()));
        int w = Math.max(1, Math.round(image.getWidth() * k));
        int h = Math.max(1, Math.round(image.getHeight() * k));
        // Cada píxel: rojo, verde, azul y opacidad. Los colores van multiplicados por la opacidad, para que lo transparente no manche
        float[] pixels = new float[w * h * 4];
        float[] total = new float[4];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int x0 = x * image.getWidth() / w;
                int x1 = Math.max(x0 + 1, (x + 1) * image.getWidth() / w);
                int y0 = y * image.getHeight() / h;
                int y1 = Math.max(y0 + 1, (y + 1) * image.getHeight() / h);
                int at = (y * w + x) * 4;
                for (int sy = y0; sy < y1; sy++) {
                    for (int sx = x0; sx < x1; sx++) {
                        // (Minecraft guarda el color al revés: opacidad, azul, verde, rojo)
                        int c = image.getPixelRGBA(sx, sy);
                        float a = (c >>> 24) / 255.0f / ((x1 - x0) * (y1 - y0));
                        pixels[at] += (c & 255) * a;
                        pixels[at + 1] += (c >> 8 & 255) * a;
                        pixels[at + 2] += (c >> 16 & 255) * a;
                        pixels[at + 3] += a;
                    }
                }
                for (int i = 0; i < 4; i++) {
                    total[i] += pixels[at + i];
                }
            }
        }
        for (int pass = 0; pass < PASSES; pass++) {
            pixels = average(pixels, w, h, 1, 0);
            pixels = average(pixels, w, h, 0, 1);
        }
        NativeImage result = new NativeImage(w, h, false);
        float all = Math.max(0.001f, total[3]);
        brightness[0] = Mth.clamp((total[0] * 0.3f + total[1] * 0.59f + total[2] * 0.11f) / all / 255.0f, 0.0f, 1.0f);
        for (int i = 0; i < w * h; i++) {
            // Los huecos transparentes del icono se rellenan con su color medio
            float gap = 1.0f - Math.min(1.0f, pixels[i * 4 + 3]);
            float r = pixels[i * 4] + total[0] / all * gap;
            float gr = pixels[i * 4 + 1] + total[1] / all * gap;
            float b = pixels[i * 4 + 2] + total[2] / all * gap;
            float gray = r * 0.3f + gr * 0.59f + b * 0.11f;
            result.setPixelRGBA(i % w, i / w, 0xFF000000 | vivid(b, gray) << 16 | vivid(gr, gray) << 8 | vivid(r, gray));
        }
        return result;
    }

    private static int vivid(float value, float gray) {
        return Mth.clamp(Math.round(gray + (value - gray) * VIVID), 0, 255);
    }

    // Cada píxel pasa a ser la media de sus vecinos en una dirección
    private static float[] average(float[] in, int w, int h, int dx, int dy) {
        float[] out = new float[in.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                for (int d = -RADIUS; d <= RADIUS; d++) {
                    int from = (Mth.clamp(y + d * dy, 0, h - 1) * w + Mth.clamp(x + d * dx, 0, w - 1)) * 4;
                    for (int i = 0; i < 4; i++) {
                        out[(y * w + x) * 4 + i] += in[from + i] / (2 * RADIUS + 1);
                    }
                }
            }
        }
        return out;
    }
}
