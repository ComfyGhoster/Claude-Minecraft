package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// El "impact frame" de tu ataque giratorio, en pantalla: en cada enemigo que golpea, un fogonazo blanco y líneas de impacto que salen
// del centro hacia los bordes (como un fotograma de manga en el momento del golpe), que se apagan despacio. Va con la pausa de impacto
// del giro (más larga que la de los golpes normales). Es una capa de la interfaz: se ve igual con shaders
public final class SpinImpactFrame {
    // Lo que dura (milisegundos): el fogonazo se va en el primer tercio; las líneas, en todo
    private static final float DURATION_MS = 380.0f;
    private static final int LINES = 46;

    private static long startedAt = -1L;
    private static float power;
    private static int seed;

    private SpinImpactFrame() {
    }

    // Un golpe del giro acertó ("strength" de 0 a 3: más fuerte, más marcado)
    public static void trigger(int strength) {
        if (!Config.SPIN_IMPACT_FRAME.get()) {
            return;
        }
        startedAt = Util.getMillis();
        power = Mth.clamp(strength / 3.0f, 0.4f, 1.0f);
        seed++;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (startedAt < 0L) {
            return;
        }
        float t = (Util.getMillis() - startedAt) / DURATION_MS;
        if (t >= 1.0f) {
            startedAt = -1L;
            return;
        }
        int w = g.guiWidth();
        int h = g.guiHeight();
        RenderSystem.enableBlend();
        // 1) El fogonazo: blanco que se apaga rápido (y unos bordes algo más oscuros, para que destaque el centro)
        float flash = Math.max(0.0f, 1.0f - t * 3.0f);
        if (flash > 0.0f) {
            int a = Math.round(255 * 0.42f * power * flash * flash);
            g.fill(0, 0, w, h, (a << 24) | 0xFFFFFF);
        }
        // 2) Las líneas de impacto: del centro hacia fuera, negras y blancas alternas, que se alejan y se apagan
        PoseStack pose = g.pose();
        float cx = w / 2.0f;
        float cy = h / 2.0f;
        float reach = (float) Math.sqrt(cx * cx + cy * cy);
        float fade = (1.0f - t) * (1.0f - t);
        for (int i = 0; i < LINES; i++) {
            float angle = (i + hash(i, 1) * 0.8f) / LINES * Mth.TWO_PI;
            float start = reach * (0.32f + 0.25f * hash(i, 2) + 0.35f * t);
            float length = reach * (0.18f + 0.3f * hash(i, 3)) * (1.0f - 0.4f * t);
            int thickness = hash(i, 4) > 0.6f ? 2 : 1;
            boolean dark = hash(i, 5) > 0.55f;
            int a = Math.round(255 * (dark ? 0.5f : 0.75f) * power * fade);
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

    // Un número fijo entre 0 y 1 por línea (cambia en cada golpe)
    private static float hash(int i, int use) {
        int h = (i + seed * 7919) * 374761393 + use * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }
}
