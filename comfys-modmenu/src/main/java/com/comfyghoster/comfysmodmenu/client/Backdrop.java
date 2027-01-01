package com.comfyghoster.comfysmodmenu.client;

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
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.lerpColor;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.withAlpha;

// EL FONDO DE LA CABECERA: el icono del mod, ampliado y difuminado. Se calcula una sola vez, al elegir el mod, con el icono que ya se
// descargó: se encoge a 64 píxeles, se difumina y la tarjeta gráfica lo estira suavizándolo. Solo se guarda el del mod elegido
final class Backdrop {
    private static final int SIZE = 64;
    private static final int RADIUS = 2;
    private static final int PASSES = 3;
    // Al mezclar los colores vecinos se apagan: se avivan un poco
    private static final float VIVID = 1.25f;
    private static final float ZOOM = 1.35f;
    // Cuánto se sale por debajo de la línea, y en cuántos tramos se desvanece
    private static final int FADE = 48;
    private static final int FADE_STEPS = 8;

    private static ResourceLocation source;
    private static RemoteImages.Image blurred;
    private static long madeAt;
    // Su brillo medio, de 0 (negro) a 1 (blanco)
    private static float brightness;
    private static int counter;

    private Backdrop() {
    }

    // El fondo de un icono ya cargado (null = no se puede hacer). Siempre desde el hilo de dibujo
    private static RemoteImages.Image of(RemoteImages.Image icon) {
        if (icon.texture() == null) {
            return null;
        }
        if (icon.texture().equals(source)) {
            return blurred;
        }
        release();
        source = icon.texture();
        if (Minecraft.getInstance().getTextureManager().getTexture(source) instanceof DynamicTexture texture && texture.getPixels() != null) {
            NativeImage image = blur(texture.getPixels());
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("comfysmodmenu", "backdrop/" + counter++);
            DynamicTexture result = new DynamicTexture(image);
            // (suavizada al estirarla: sin esto se verían cuadros enormes)
            result.setFilter(true, false);
            Minecraft.getInstance().getTextureManager().register(id, result);
            blurred = new RemoteImages.Image(id, image.getWidth(), image.getHeight());
            madeAt = Util.getMillis();
        }
        return blurred;
    }

    // Dibuja el fondo de una cabecera, de top a line, bajo un velo del color del panel (para que el texto se lea siempre). Por abajo rebasa
    // la línea y se va deshaciendo sobre el panel. night = de 0 (modo claro) a 1 (modo noche).
    // Devuelve si había icono que dibujar (si no, la cabecera queda lisa y lleva su línea)
    static boolean draw(GuiGraphics g, RemoteImages.Image icon, int x0, int top, int x1, int line, float night) {
        RemoteImages.Image image = of(icon);
        if (image == null) {
            return false;
        }
        int w = x1 - x0;
        int y1 = line + FADE;
        int h = y1 - top;
        // El trozo del centro del icono que se ve: cuanto más pequeño, más zoom
        float k = Math.max(w / (float) image.width(), h / (float) image.height()) * ZOOM;
        float uw = w / k;
        float vh = h / k;
        clip(g, x0, top, x1, y1);
        // (2 píxeles más de alto, que no se ven: así solo se redondean las esquinas de arriba, como las del panel)
        Round.image(g, image.texture(), x0, top, w, h + 2, (image.width() - uw) / 2, (image.height() - vh) / 2, uw, vh, image.width(),
                image.height(), 2);
        // Un icono claro se oscurece de noche, y uno oscuro se aclara de día: si no, las letras se perderían
        Round.top(g, x0, top, x1, y1, 2, withAlpha(0xFF000000, 0.6f * brightness * night));
        Round.top(g, x0, top, x1, y1, 2, withAlpha(0xFFFFFFFF, 0.5f * (1.0f - brightness) * (1.0f - night)));
        // Aparece poco a poco: el velo empieza tapándolo del todo
        float shown = easeOut(clamp01((Util.getMillis() - madeAt) / 350.0f));
        int above = withAlpha(T.panel(), 1.0f - 0.5f * shown);
        int below = withAlpha(T.panel(), 1.0f - 0.3f * shown);
        Round.top(g, x0, top, x1, top + 2, 2, above);
        g.fillGradient(x0, top + 2, x1, line, above, below);
        // (en tramos, para que empiece y acabe suave: con uno solo se notaría dónde termina)
        int from = below;
        for (int i = 1; i <= FADE_STEPS; i++) {
            float t = i / (float) FADE_STEPS;
            int to = lerpColor(below, T.panel(), t * t * (3.0f - 2.0f * t));
            g.fillGradient(x0, line + FADE * (i - 1) / FADE_STEPS, x1, line + FADE * i / FADE_STEPS, from, to);
            from = to;
        }
        g.disableScissor();
        return true;
    }

    static void release() {
        if (blurred != null) {
            Minecraft.getInstance().getTextureManager().release(blurred.texture());
        }
        blurred = null;
        source = null;
    }

    private static NativeImage blur(NativeImage image) {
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
        brightness = Mth.clamp((total[0] * 0.3f + total[1] * 0.59f + total[2] * 0.11f) / all / 255.0f, 0.0f, 1.0f);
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
