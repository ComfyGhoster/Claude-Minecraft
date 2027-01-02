package com.comfyghoster.comfyscore.api.client;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;

// UNA VIÑETA: los bordes de la pantalla se tiñen poco a poco, redondeados y sin ninguna línea que los separe del centro (un marco hecho con rectángulos se
// ve como un cuadro). No usa textura: son anillos que se van haciendo opacos hacia las esquinas
public final class ScreenVignette {
    private static final int RAYS = 48;
    private static final int RINGS = 8;

    private ScreenVignette() {
    }

    // rgb: el color; alpha: lo opaco que llega a ser en las esquinas (0 a 1); inner: dónde empieza (0 = el centro, 1 = las esquinas; 0,5 va bien)
    public static void draw(GuiGraphics g, int rgb, float alpha, float inner) {
        if (alpha <= 0.004f) {
            return;
        }
        float cx = g.guiWidth() / 2.0f;
        float cy = g.guiHeight() / 2.0f;
        float red = (rgb >> 16 & 0xFF) / 255.0f;
        float green = (rgb >> 8 & 0xFF) / 255.0f;
        float blue = (rgb & 0xFF) / 255.0f;
        // (lo que ya estaba en cola se dibuja antes)
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f matrix = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int ring = 0; ring < RINGS; ring++) {
            float k0 = Mth.lerp(ring / (float) RINGS, inner, 1.0f);
            float k1 = Mth.lerp((ring + 1) / (float) RINGS, inner, 1.0f);
            float a0 = alpha * smooth(ring / (float) RINGS);
            float a1 = alpha * smooth((ring + 1) / (float) RINGS);
            for (int ray = 0; ray < RAYS; ray++) {
                float from = ray * Mth.TWO_PI / RAYS;
                float to = (ray + 1) * Mth.TWO_PI / RAYS;
                point(buffer, matrix, cx, cy, from, k0, red, green, blue, a0);
                point(buffer, matrix, cx, cy, from, k1, red, green, blue, a1);
                point(buffer, matrix, cx, cy, to, k1, red, green, blue, a1);
                point(buffer, matrix, cx, cy, to, k0, red, green, blue, a0);
            }
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    // (k = 1 es la elipse que pasa por las cuatro esquinas; un pelín más, para que los lados rectos entre rayos no dejen hueco)
    private static void point(BufferBuilder buffer, Matrix4f matrix, float cx, float cy, float angle, float k, float red, float green, float blue, float alpha) {
        float reach = k * Mth.SQRT_OF_TWO * 1.01f;
        buffer.addVertex(matrix, cx + Mth.cos(angle) * cx * reach, cy + Mth.sin(angle) * cy * reach, 0.0f).setColor(red, green, blue, alpha);
    }

    private static float smooth(float x) {
        return x * x * (3.0f - 2.0f * x);
    }
}
