package com.comfyghoster.comfyscombat.client;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

// EL "IMPACT FRAME" del arco en el aire (como en el anime): justo al soltar la flecha, durante unas décimas de segundo:
//  1) la imagen se INVIERTE (negativo) y salen LÍNEAS DE VELOCIDAD negras desde los bordes hacia la mira
//  2) después, un DESTELLO blanco que se desvanece
// Se dibuja encima de todo (también de la interfaz), sin tocar el mundo: es solo un efecto de pantalla de quien dispara
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class BowImpactFrame {
    // Duración de cada fase (milisegundos)
    private static final long INVERT_MS = 70L;
    private static final long TOTAL_MS = 170L;
    // Cuántas líneas de velocidad
    private static final int LINES = 36;

    private static long startedAt = -1L;
    private static float power;
    // Las líneas cambian un poco cada vez (su ángulo y largo), pero se quedan quietas durante el efecto
    private static long seed;

    private BowImpactFrame() {
    }

    // Al disparar en el aire (lo llama AirBowController). strength: lo tensado que estaba el arco (0 a 1)
    public static void trigger(float strength) {
        if (!Config.AIR_BOW_IMPACT_FRAME.get()) {
            return;
        }
        startedAt = System.currentTimeMillis();
        power = Mth.clamp(strength, 0.3f, 1.0f);
        seed = startedAt;
    }

    @SubscribeEvent
    static void onRenderGui(RenderGuiEvent.Post event) {
        if (startedAt < 0L) {
            return;
        }
        long elapsed = System.currentTimeMillis() - startedAt;
        if (elapsed > TOTAL_MS) {
            startedAt = -1L;
            return;
        }
        GuiGraphics gui = event.getGuiGraphics();
        int w = gui.guiWidth();
        int h = gui.guiHeight();
        Matrix4f matrix = gui.pose().last().pose();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        if (elapsed < INVERT_MS) {
            // 1) Negativo: un rectángulo blanco con la mezcla "1 - lo que hay debajo" invierte los colores de toda la pantalla
            RenderSystem.blendFunc(GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_ZERO);
            quad(matrix, 0, 0, w, h, 1.0f, 1.0f, 1.0f, 1.0f);
            // Las líneas de velocidad, negras, hacia el centro (dejando libre un círculo alrededor de la mira)
            RenderSystem.defaultBlendFunc();
            speedLines(matrix, w, h);
        } else {
            // 2) Destello blanco que se apaga
            float t = (elapsed - INVERT_MS) / (float) (TOTAL_MS - INVERT_MS);
            float alpha = (1.0f - t) * (1.0f - t) * 0.55f * power;
            RenderSystem.defaultBlendFunc();
            quad(matrix, 0, 0, w, h, 1.0f, 1.0f, 1.0f, alpha);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    private static void quad(Matrix4f m, float x0, float y0, float x1, float y1, float r, float g, float b, float a) {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(m, x0, y1, 0.0f).setColor(r, g, b, a);
        buf.addVertex(m, x1, y1, 0.0f).setColor(r, g, b, a);
        buf.addVertex(m, x1, y0, 0.0f).setColor(r, g, b, a);
        buf.addVertex(m, x0, y0, 0.0f).setColor(r, g, b, a);
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    // Cuñas finas desde fuera de la pantalla hacia la mira: anchas por fuera, en punta por dentro
    private static void speedLines(Matrix4f m, int w, int h) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float outer = (float) Math.sqrt(cx * cx + cy * cy) * 1.1f;
        float clear = Math.min(w, h) * (0.32f - 0.1f * power);
        java.util.Random random = new java.util.Random(seed);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < LINES; i++) {
            float angle = (i + random.nextFloat() * 0.8f) * (Mth.TWO_PI / LINES);
            float inner = clear * (0.8f + random.nextFloat() * 0.7f);
            float half = (0.008f + random.nextFloat() * 0.014f) * (0.6f + 0.4f * power);
            float ax = cx + Mth.cos(angle) * inner;
            float ay = cy + Mth.sin(angle) * inner;
            float bx = cx + Mth.cos(angle - half) * outer;
            float by = cy + Mth.sin(angle - half) * outer;
            float dx = cx + Mth.cos(angle + half) * outer;
            float dy = cy + Mth.sin(angle + half) * outer;
            buf.addVertex(m, ax, ay, 0.0f).setColor(0.0f, 0.0f, 0.0f, 0.95f);
            buf.addVertex(m, bx, by, 0.0f).setColor(0.0f, 0.0f, 0.0f, 0.95f);
            buf.addVertex(m, dx, dy, 0.0f).setColor(0.0f, 0.0f, 0.0f, 0.95f);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }
}
