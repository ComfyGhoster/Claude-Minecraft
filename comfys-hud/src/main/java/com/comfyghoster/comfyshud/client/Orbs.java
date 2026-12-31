package com.comfyghoster.comfyshud.client;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;

import com.comfyghoster.comfyshud.ComfysHud;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// Los ORBES del HUD (y el estómago): recipientes de madera con cristal y un líquido marmolado que fluye dentro. El arte está en
// textures/gui/hud (lo genera herramientas/GenerarHud.java). Cada recipiente tiene dos capas del mismo tamaño: el fondo del cristal
// (*_back, que también dice por dónde puede ir el líquido: su "máscara") y el marco (*_frame: la madera y los brillos del cristal).
// Se dibuja: fondo -> líquido(s) -> burbujas y brillo de la superficie -> marco -> número
public final class Orbs {
    private static final int LIQUID_SIZE = 32;

    // Por dónde va el cristal: en cada columna, su primera y su última fila (-1 si en esa columna no hay); y lo más alto y lo más bajo
    public record Mask(int width, int height, int[] top, int[] bottom, int minX, int maxX, int minY, int maxY) {
    }

    private static final Map<ResourceLocation, Mask> MASKS = new HashMap<>();

    private Orbs() {
    }

    public static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "textures/gui/hud/" + name + ".png");
    }

    public static Mask mask(ResourceLocation back) {
        return MASKS.computeIfAbsent(back, Orbs::load);
    }

    // Al recargar los recursos (un paquete de texturas puede cambiar la forma): se vuelven a leer
    public static void clear() {
        MASKS.clear();
    }

    private static Mask load(ResourceLocation back) {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(back); NativeImage img = NativeImage.read(in)) {
            int w = img.getWidth();
            int h = img.getHeight();
            int[] top = new int[w];
            int[] bottom = new int[w];
            int minX = w;
            int maxX = -1;
            int minY = h;
            int maxY = -1;
            for (int x = 0; x < w; x++) {
                top[x] = -1;
                bottom[x] = -1;
                for (int y = 0; y < h; y++) {
                    if ((img.getPixelRGBA(x, y) >>> 24) != 0) {
                        if (top[x] < 0) {
                            top[x] = y;
                        }
                        bottom[x] = y;
                    }
                }
                if (top[x] >= 0) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, top[x]);
                    maxY = Math.max(maxY, bottom[x]);
                }
            }
            return new Mask(w, h, top, bottom, minX, maxX, minY, maxY);
        } catch (Exception e) {
            ComfysHud.LOGGER.warn("Could not read the HUD glass mask {}", back, e);
            return new Mask(1, 1, new int[] { -1 }, new int[] { -1 }, 0, -1, 0, -1);
        }
    }

    // Una textura del HUD entera, a su tamaño
    public static void blit(GuiGraphics g, ResourceLocation texture, int x, int y, int width, int height) {
        HudLayout.sample(texture, 1);
        g.blit(texture, x, y, 0.0f, 0.0f, width, height, width, height);
    }

    // La fila (dentro del recipiente) de la superficie del líquido en una columna, para un nivel de 0 (vacío) a 1 (lleno). Si no está ni
    // vacío ni lleno, la superficie ondula
    public static float surface(Mask m, float level, int column, float time, int seed) {
        float y = m.maxY() + 1 - level * (m.maxY() - m.minY() + 1);
        if (level > 0.001f && level < 0.999f) {
            y += 0.9f * Mth.sin(time * 2.6f + column * 0.55f + seed);
        }
        return y;
    }

    // El líquido entre los niveles "from" y "to" (de 0 a 1), con la textura marmolada "liquid" fluyendo despacio y teñida de "argb".
    // Se dibuja columna a columna (de 1 píxel) siguiendo la máscara, todo de una vez
    public static void liquid(GuiGraphics g, Mask m, int x, int y, float from, float to, ResourceLocation liquid, float time, int seed,
            int argb) {
        from = Mth.clamp(from, 0.0f, 1.0f);
        to = Mth.clamp(to, 0.0f, 1.0f);
        if (to <= from + 0.001f || m.maxX() < 0) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, liquid);
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        // Fluye: la textura se desplaza a píxeles enteros (sin difuminarse)
        float offU = time * 2.2f + seed * 7.0f;
        float offV = time * 1.3f + seed * 3.0f;
        for (int column = m.minX(); column <= m.maxX(); column++) {
            if (m.top()[column] < 0) {
                continue;
            }
            int y0 = Math.max(m.top()[column], Math.round(surface(m, to, column, time, seed)));
            int y1 = Math.min(m.bottom()[column] + 1, from <= 0.0f ? m.bottom()[column] + 1 : Math.round(surface(m, from, column, time, seed)));
            if (y1 <= y0) {
                continue;
            }
            int u = Math.floorMod((int) Math.floor(column + offU), LIQUID_SIZE);
            int row = y0;
            while (row < y1) {
                int v = Math.floorMod((int) Math.floor(row + offV), LIQUID_SIZE);
                int run = Math.min(y1 - row, LIQUID_SIZE - v);
                quad(buffer, pose, x + column, y + row, x + column + 1, y + row + run, u / (float) LIQUID_SIZE, v / (float) LIQUID_SIZE,
                        (u + 1) / (float) LIQUID_SIZE, (v + run) / (float) LIQUID_SIZE, argb);
                row += run;
            }
        }
        MeshData mesh = buffer.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static void quad(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1,
            int argb) {
        b.addVertex(m, x0, y1, 0.0f).setUv(u0, v1).setColor(argb);
        b.addVertex(m, x1, y1, 0.0f).setUv(u1, v1).setColor(argb);
        b.addVertex(m, x1, y0, 0.0f).setUv(u1, v0).setColor(argb);
        b.addVertex(m, x0, y0, 0.0f).setUv(u0, v0).setColor(argb);
    }

    // Una línea clara en la superficie del líquido (no si está vacío o lleno del todo)
    public static void glint(GuiGraphics g, Mask m, int x, int y, float level, float time, int seed, int argb) {
        if (level <= 0.01f || level >= 0.99f) {
            return;
        }
        for (int column = m.minX(); column <= m.maxX(); column++) {
            if (m.top()[column] < 0) {
                continue;
            }
            int row = Math.round(surface(m, level, column, time, seed));
            if (row >= m.top()[column] && row <= m.bottom()[column]) {
                g.fill(x + column, y + row, x + column + 1, y + row + 1, argb);
            }
        }
    }

    // Burbujas que suben por el líquido (de 1 píxel), cada una por su columna y a su ritmo
    public static void bubbles(GuiGraphics g, Mask m, int x, int y, float level, float time, int count, int seed, int argb) {
        if (level <= 0.02f || m.maxX() < 0) {
            return;
        }
        int width = m.maxX() - m.minX() + 1;
        for (int i = 0; i < count; i++) {
            float speed = 0.35f + ((i * 37 + seed * 11) % 7) * 0.06f;
            float phase = (time * speed + i * 0.37f + seed * 0.13f) % 1.0f;
            int column = m.minX() + 2 + Math.floorMod(i * 7 + seed * 5, Math.max(1, width - 4));
            column = Mth.clamp(column + Math.round(Mth.sin(time * 3.0f + i) * 0.8f), m.minX(), m.maxX());
            if (m.top()[column] < 0) {
                continue;
            }
            float top = Math.max(m.top()[column], surface(m, level, column, time, seed) + 1.0f);
            float bottom = m.bottom()[column];
            if (bottom <= top) {
                continue;
            }
            int row = Math.round(bottom - phase * (bottom - top));
            g.fill(x + column, y + row, x + column + 1, y + row + 1, argb);
        }
    }

    // Un número centrado (en (cx, cy)), pequeño, con contorno oscuro (para leerse sobre el líquido y los brillos del cristal)
    public static void number(GuiGraphics g, Font font, String text, float cx, float cy, float scale, int argb) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        int x = -font.width(text) / 2;
        for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
            g.drawString(font, text, x + d[0], -4 + d[1], 0xE0140C07, false);
        }
        g.drawString(font, text, x, -4, argb, false);
        g.pose().popPose();
    }
}
