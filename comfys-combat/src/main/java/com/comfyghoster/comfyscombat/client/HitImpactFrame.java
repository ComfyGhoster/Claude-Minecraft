package com.comfyghoster.comfyscombat.client;

import org.lwjgl.opengl.GL11;

import com.comfyghoster.comfyscombat.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// EL IMPACT FRAME DE CADA GOLPE QUE DAS (no solo del giro): justo cuando tu golpe acierta, en tu pantalla, más marcado cuanto más fuerte es
//  - golpe flojo: unas líneas de impacto finas y un parpadeo blanco suave
//  - golpe fuerte o crítico (fuerza 2-3): además, un fotograma en NEGATIVO (colores invertidos) muy corto, bordes que se oscurecen de golpe
//    y más líneas, más gruesas (como un fotograma de anime en el instante del golpe)
// Va con la pausa de impacto (hit stop). Es una capa de la interfaz, así que se ve igual con shaders. Se puede apagar o cambiar de fuerza
public final class HitImpactFrame {
    private static final int LINES = 40;

    private static long startedAt = -1L;
    private static float power;
    private static int level;
    private static float durationMs;
    private static int seed;

    private HitImpactFrame() {
    }

    // Tu golpe acertó ("strength" de 0 a 3)
    // El último golpe tuyo que acertó (para Comfy's First Person: sacudida y retroceso de las manos), aunque el impact frame esté apagado
    public static volatile long lastHitMs = -1L;
    public static volatile int lastHitLevel;

    public static void trigger(int strength) {
        lastHitMs = Util.getMillis();
        lastHitLevel = Mth.clamp(strength, 0, 3);
        float intensity = Config.HIT_IMPACT_FRAME.get().floatValue();
        if (intensity <= 0.0f) {
            return;
        }
        long now = Util.getMillis();
        // (varios golpeados a la vez = un solo impact frame; uno más fuerte sí reinicia)
        int lvl = Mth.clamp(strength, 0, 3);
        if (startedAt >= 0L && now - startedAt < 70L && lvl <= level) {
            return;
        }
        startedAt = now;
        level = lvl;
        power = Mth.clamp((0.45f + 0.18f * lvl) * intensity, 0.0f, 1.5f);
        durationMs = 170.0f + 60.0f * lvl;
        seed++;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (startedAt < 0L) {
            return;
        }
        float elapsed = Util.getMillis() - startedAt;
        float t = elapsed / durationMs;
        if (t >= 1.0f) {
            startedAt = -1L;
            return;
        }
        int w = g.guiWidth();
        int h = g.guiHeight();
        RenderSystem.enableBlend();
        // 1) Golpes fuertes: un fotograma en negativo (blanco con la mezcla "1 - lo de debajo")
        if (level >= 2 && elapsed < 45.0f + 15.0f * level) {
            // (con su propio cuadro: g.fill pone la mezcla normal y salía la pantalla en BLANCO en vez de en negativo)
            invertScreen(g, w, h);
        } else {
            // 2) Parpadeo blanco que se apaga rápido
            float flash = Math.max(0.0f, 1.0f - t * 3.5f);
            int a = Math.round(255 * Math.min(0.6f, 0.22f * power) * flash * flash);
            if (a > 0) {
                g.fill(0, 0, w, h, (a << 24) | 0xFFFFFF);
            }
        }
        // 3) Bordes que se oscurecen de golpe (marco del impacto)
        float frame = (1.0f - t) * (1.0f - t) * Math.min(1.0f, power);
        int fa = Math.round(255 * 0.55f * frame);
        if (fa > 3) {
            int bw = Math.round(w * 0.06f);
            int bh = Math.round(h * 0.08f);
            int c = (fa << 24) | 0x05050A;
            g.fill(0, 0, w, bh, c);
            g.fill(0, h - bh, w, h, c);
            g.fill(0, bh, bw, h - bh, c);
            g.fill(w - bw, bh, w, h - bh, c);
        }
        // 4) Líneas de impacto desde el centro hacia fuera
        PoseStack pose = g.pose();
        float cx = w / 2.0f;
        float cy = h / 2.0f;
        float reach = (float) Math.sqrt(cx * cx + cy * cy);
        float fade = (1.0f - t) * (1.0f - t);
        int lines = 16 + 8 * level;
        for (int i = 0; i < Math.min(lines, LINES); i++) {
            float angle = (i + hash(i, 1) * 0.8f) / lines * Mth.TWO_PI;
            float start = reach * (0.36f + 0.22f * hash(i, 2) + 0.3f * t);
            float length = reach * (0.14f + 0.28f * hash(i, 3)) * (1.0f - 0.4f * t);
            int thickness = level >= 2 && hash(i, 4) > 0.45f ? 2 : 1;
            boolean dark = hash(i, 5) > 0.5f;
            int a = Math.round(255 * Math.min(1.0f, (dark ? 0.6f : 0.85f) * power) * fade);
            if (a <= 3) {
                continue;
            }
            pose.pushPose();
            pose.translate(cx, cy, 0.0f);
            pose.mulPose(com.mojang.math.Axis.ZP.rotation(angle));
            g.fill(Math.round(start), -thickness, Math.round(start + length), thickness - 1, (a << 24) | (dark ? 0x101018 : 0xFFFFFF));
            pose.popPose();
        }
        RenderSystem.disableBlend();
    }

    // Invierte los colores de toda la pantalla: un cuadro blanco con la mezcla "1 - lo que hay debajo"
    private static void invertScreen(GuiGraphics g, int w, int h) {
        org.joml.Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        RenderSystem.blendFunc(GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_ZERO);
        com.mojang.blaze3d.vertex.BufferBuilder buf = com.mojang.blaze3d.vertex.Tesselator.getInstance()
                .begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(m, 0, h, 0).setColor(1.0f, 1.0f, 1.0f, 1.0f);
        buf.addVertex(m, w, h, 0).setColor(1.0f, 1.0f, 1.0f, 1.0f);
        buf.addVertex(m, w, 0, 0).setColor(1.0f, 1.0f, 1.0f, 1.0f);
        buf.addVertex(m, 0, 0, 0).setColor(1.0f, 1.0f, 1.0f, 1.0f);
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    // Un número fijo entre 0 y 1 por línea (cambia en cada golpe)
    private static float hash(int i, int k) {
        int x = i * 374761393 + k * 668265263 + seed * 1274126177;
        x = (x ^ (x >>> 13)) * 1274126177;
        return ((x ^ (x >>> 16)) & 0xFFFF) / 65535.0f;
    }
}
