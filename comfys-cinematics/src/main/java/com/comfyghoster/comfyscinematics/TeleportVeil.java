package com.comfyghoster.comfyscinematics;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// Lo que el teletransporte pinta en la PANTALLA (encima del mundo): el velo de luz, el resplandor de los bordes, las rayas de viento
// y hojas que cruzan arrastradas por él. Las texturas no son archivos: se dibujan aquí con código la primera vez (un degradado
// redondo, un borde que brilla, una raya suave y una hoja pixelada), así que no hay nada copiado de nadie. Sin shaders: solo
// imágenes con transparencia, para llevarse bien con Sodium, Iris y Veil
final class TeleportVeil {
    private static ResourceLocation white;
    private static ResourceLocation glow;
    private static ResourceLocation edge;
    private static ResourceLocation streak;
    private static ResourceLocation leafTexture;
    // Tamaño (píxeles) de las texturas de luz: grandes, para que al estirarlas a toda la pantalla el degradado no haga escalones
    private static final int GLOW_SIZE = 128;
    private static final int EDGE_SIZE = 256;
    // Los colores de las hojas que cruzan la pantalla: verdes y alguna dorada (0xRRGGBB)
    private static final int[] LEAF_COLORS = { 0x5E9E3A, 0x77B348, 0x4C8A34, 0x8CC255, 0xD9B44A, 0x6FAA40 };

    private TeleportVeil() {
    }

    // Pinta una capa del efecto. Todos los valores van de 0 a 1:
    // wash = la luz que tapa toda la pantalla, edges = el resplandor de los bordes, wind = las rayas de viento y las hojas,
    // time = ticks (para moverlo todo), direction = hacia dónde sopla (1 = a la derecha, -1 = a la izquierda)
    static void draw(GuiGraphics g, double wash, double edges, double wind, double time, int direction) {
        if (wash <= 0.003 && edges <= 0.003 && wind <= 0.003) {
            return;
        }
        ensureTextures();
        int w = g.guiWidth();
        int h = g.guiHeight();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // 1. El velo: una luz color crema que lo tapa todo, con el marco más dorado y el corazón casi blanco (así tiene fondo y
        // volumen, y sobre él se ven el viento y las hojas)
        if (wash > 0.003) {
            g.setColor(0.95f, 0.89f, 0.75f, (float) wash);
            g.blit(white, 0, 0, w, h, 0, 0, 4, 4, 4, 4);
            g.setColor(0.82f, 0.64f, 0.36f, (float) (wash * 0.7));
            g.blit(edge, -w / 10, -h / 10, w + w / 5, h + h / 5, 0, 0, EDGE_SIZE, EDGE_SIZE, EDGE_SIZE, EDGE_SIZE);
            additive();
            // el corazón de luz, que late despacio mientras dura el velo (sin pasarse: si no, todo queda blanco y plano)
            double pulse = 0.9 + 0.1 * Math.sin(time * 0.25);
            int size = (int) (Math.max(w, h) * 0.95 * pulse);
            g.setColor(1.0f, 0.96f, 0.86f, (float) (wash * 0.4));
            g.blit(glow, w / 2 - size / 2, h / 2 - size / 2, size, size, 0, 0, GLOW_SIZE, GLOW_SIZE, GLOW_SIZE, GLOW_SIZE);
            RenderSystem.defaultBlendFunc();
        }
        // 2. El resplandor de los bordes (suma luz: no oscurece nada)
        if (edges > 0.003) {
            additive();
            g.setColor(1.0f, 0.93f, 0.78f, (float) Math.min(1.0, edges));
            g.blit(edge, 0, 0, w, h, 0, 0, EDGE_SIZE, EDGE_SIZE, EDGE_SIZE, EDGE_SIZE);
            RenderSystem.defaultBlendFunc();
        }
        // 3. Jirones de viento: bandas anchas y muy suaves que cruzan despacio (dan volumen al aire)
        if (wind > 0.003) {
            for (int i = 0; i < 7; i++) {
                double length = w * (0.55 + 0.4 * frac(i * 0.41 + 0.3));
                double speed = w * (0.012 + 0.012 * frac(i * 0.67 + 0.2));
                double span = w + length * 2.0;
                double x = (time * speed + i * w * 0.29) % span - length;
                if (direction < 0) {
                    x = w - x;
                }
                double y = h * (0.1 + 0.8 * frac(i * 0.53 + 0.17)) + Math.sin(time * 0.07 + i * 2.1) * h * 0.04;
                int thick = (int) (h * (0.05 + 0.06 * frac(i * 0.83)));
                g.setColor(1.0f, 1.0f, 1.0f, (float) (wind * (0.22 + 0.18 * frac(i * 0.37))));
                g.pose().pushPose();
                g.pose().translate(x, y, 0.0);
                g.pose().mulPose(Axis.ZP.rotationDegrees(direction > 0 ? -5.0f : 5.0f));
                g.blit(streak, (int) (-length / 2), -thick / 2, (int) length, thick, 0, 0, 64, 8, 64, 8);
                g.pose().popPose();
            }
        }
        // 4. Las rayas de viento, finas y rápidas: cada una en su carril, a su velocidad, algo inclinadas (suman luz)
        additive();
        if (wind > 0.003) {
            int count = 18;
            for (int i = 0; i < count; i++) {
                double lane = frac(i * 0.618 + 0.13);
                double length = w * (0.16 + 0.24 * frac(i * 0.37 + 0.2));
                double speed = w * (0.045 + 0.05 * frac(i * 0.71 + 0.4));
                double span = w + length * 2.0;
                double x = (time * speed + i * w * 0.37) % span - length;
                if (direction < 0) {
                    x = w - x;
                }
                double y = h * (0.04 + 0.92 * lane) + Math.sin(time * 0.15 + i) * 6.0;
                float alpha = (float) (wind * (0.22 + 0.35 * frac(i * 0.53 + 0.7)));
                int thick = 2 + (int) (3 * frac(i * 0.29));
                g.setColor(1.0f, 1.0f, 0.97f, alpha);
                g.pose().pushPose();
                g.pose().translate(x, y, 0.0);
                g.pose().mulPose(Axis.ZP.rotationDegrees(direction > 0 ? -6.0f : 6.0f));
                g.blit(streak, (int) (-length / 2), -thick / 2, (int) length, thick, 0, 0, 64, 8, 64, 8);
                g.pose().popPose();
            }
        }
        RenderSystem.defaultBlendFunc();
        // 5. Hojas arrastradas por el viento, girando (con mezcla normal: se ven también sobre la luz)
        if (wind > 0.003) {
            int count = 11;
            for (int i = 0; i < count; i++) {
                double speed = w * (0.018 + 0.02 * frac(i * 0.43 + 0.1));
                double span = w + 60.0;
                double x = (time * speed + i * w * 0.53) % span - 30.0;
                if (direction < 0) {
                    x = w - x;
                }
                double y = h * (0.08 + 0.84 * frac(i * 0.381 + 0.55)) + Math.sin(time * 0.12 + i * 1.7) * h * 0.06;
                int size = 7 + (int) (8 * frac(i * 0.77 + 0.3));
                int color = LEAF_COLORS[i % LEAF_COLORS.length];
                g.setColor((color >> 16 & 255) / 255.0f, (color >> 8 & 255) / 255.0f, (color & 255) / 255.0f, (float) Math.min(1.0, wind));
                g.pose().pushPose();
                g.pose().translate(x, y, 0.0);
                g.pose().mulPose(Axis.ZP.rotationDegrees((float) (time * (8.0 + 10.0 * frac(i * 0.9)) * direction + i * 40.0)));
                g.blit(leafTexture, -size / 2, -size / 2, size, size, 0, 0, 16, 16, 16, 16);
                g.pose().popPose();
            }
        }
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    // Mezcla "sumando luz": lo que se pinta ilumina lo de debajo en vez de taparlo
    private static void additive() {
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
    }

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    // ---- Las texturas, dibujadas con código la primera vez que hacen falta
    private static void ensureTextures() {
        if (white != null) {
            return;
        }
        white = make("teleport_white", 4, 4, false, (u, v) -> 1.0, (u, v) -> 255);
        // un círculo de luz que se difumina hacia fuera
        glow = make("teleport_glow", GLOW_SIZE, GLOW_SIZE, true, (u, v) -> {
            double r = Math.min(1.0, Math.sqrt((u - 0.5) * (u - 0.5) + (v - 0.5) * (v - 0.5)) * 2.0);
            return Math.pow(1.0 - r, 2.2);
        }, (u, v) -> 255);
        // el borde que brilla: transparente en el centro, más luz hacia las esquinas
        edge = make("teleport_edge", EDGE_SIZE, EDGE_SIZE, true, (u, v) -> {
            double r = Math.sqrt((u - 0.5) * (u - 0.5) + (v - 0.5) * (v - 0.5)) * 2.0;
            double s = Mth.clamp((r - 0.45) / 0.9, 0.0, 1.0);
            return s * s * (3.0 - 2.0 * s);
        }, (u, v) -> 255);
        // la raya de viento: fina, con las puntas que se desvanecen y la cabeza (derecha) más brillante
        streak = make("teleport_streak", 64, 8, true, (u, v) -> {
            double along = Math.pow(Math.sin(Math.PI * u), 1.5) * (0.35 + 0.65 * u);
            double across = Math.exp(-Math.pow((v - 0.5) / 0.22, 2.0));
            return along * across;
        }, (u, v) -> 255);
        // la hoja pixelada (en grises: se tiñe al pintarla): una hoja en punta por los dos lados, con su nervio central más oscuro
        leafTexture = make("teleport_leaf", 16, 16, false, (u, v) -> {
            double x = (u - 0.5) * 2.0;
            double y = (v - 0.5) * 2.0;
            // girada 45 grados, para que vaya en diagonal como una hoja de verdad
            double a = (x + y) * 0.7071;
            double b = (x - y) * 0.7071;
            double halfWidth = 0.42 * (1.0 - a * a);
            return Math.abs(b) <= halfWidth && Math.abs(a) <= 0.95 ? 1.0 : 0.0;
        }, (u, v) -> {
            double x = (u - 0.5) * 2.0;
            double y = (v - 0.5) * 2.0;
            double a = (x + y) * 0.7071;
            double b = (x - y) * 0.7071;
            if (Math.abs(b) < 0.09) {
                return 150;
            }
            // un poco más clara por un lado que por el otro, para que tenga volumen
            return b > 0 ? 255 : 215;
        });
    }

    private interface Pixel {
        double value(double u, double v);
    }

    private interface Gray {
        int value(double u, double v);
    }

    // Crea una textura de w x h: "alpha" da la opacidad de cada píxel (0..1) y "gray", su gris (0..255). "smooth" = que se
    // difumine al agrandarla (la luz); sin él queda pixelada (la hoja, como todo en Minecraft)
    private static ResourceLocation make(String name, int w, int h, boolean smooth, Pixel alpha, Gray gray) {
        NativeImage image = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w;
                double v = (y + 0.5) / h;
                int a = (int) Math.round(Mth.clamp(alpha.value(u, v), 0.0, 1.0) * 255.0);
                int c = Mth.clamp(gray.value(u, v), 0, 255);
                // (NativeImage guarda los colores al revés: alfa, azul, verde, rojo)
                image.setPixelRGBA(x, y, a << 24 | c << 16 | c << 8 | c);
            }
        }
        DynamicTexture texture = new DynamicTexture(image);
        if (smooth) {
            texture.setFilter(true, false);
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ComfysCinematics.MODID, "dynamic/" + name);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return id;
    }
}
