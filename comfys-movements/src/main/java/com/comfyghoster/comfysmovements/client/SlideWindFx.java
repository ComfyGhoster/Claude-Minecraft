package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// El viento del deslizamiento, como parte de la interfaz (igual que la viñeta de los diálogos de Comfy's Thoughts; no son las estelas
// de los ataques, que están en el mundo): una viñeta clara en los bordes de la pantalla y líneas de velocidad que salen disparadas
// desde el centro hacia fuera. Entra y sale con un fundido y es más fuerte cuanta más velocidad se lleva. Es una capa de la
// interfaz, no un shader, así que funciona igual con shaders puestos
public final class SlideWindFx {
    // Cuánto tarda en aparecer y en irse (por segundo de reloj de pantalla)
    private static final float FADE_IN_PER_SECOND = 5.0f;
    private static final float FADE_OUT_PER_SECOND = 3.0f;
    private static final int STREAKS = 34;
    // Cada línea tarda esto en cruzar la pantalla (segundos)
    private static final float STREAK_SECONDS = 0.42f;
    private static final int WIND_RGB = 0xE6F3FF;

    // Volando la viñeta clara es más suave que deslizándose (se vuela mucho rato seguido)
    private static final float FLIGHT_VIGNETTE = 0.35f;

    private static float strength;
    private static float vignette = 1.0f;
    // El reloj de las líneas: con más viento corre más deprisa
    private static float clock;
    private static long lastMillis = Util.getMillis();

    private SlideWindFx() {
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - lastMillis) / 1000.0f);
        lastMillis = now;
        boolean on = Config.SLIDE_WIND_HUD.get() && mc.player != null && MovementController.isSliding();
        // Con más velocidad, más viento (andando despacio casi no se nota; a toda velocidad, al máximo)
        float target = on ? Mth.clamp((float) MovementController.slideSpeedNow() / 0.6f, 0.0f, 1.0f) : 0.0f;
        // Volando en creativo: lo mismo, según la velocidad (FlyMoves)
        float flight = FlyMoves.screenWind();
        if (on || flight > 0.0f) {
            vignette = on ? 1.0f : FLIGHT_VIGNETTE;
        }
        target = Math.max(target, flight);
        strength = strength < target ? Math.min(target, strength + FADE_IN_PER_SECOND * dt)
                : Math.max(target, strength - FADE_OUT_PER_SECOND * dt);
        if (strength <= 0.01f) {
            return;
        }
        int w = g.guiWidth();
        int h = g.guiHeight();
        RenderSystem.enableBlend();

        // La viñeta: bandas claras en los cuatro bordes que se desvanecen hacia dentro (a tramos, para que sea un degradado)
        int steps = 18;
        int depthX = Math.round(w * 0.16f);
        int depthY = Math.round(h * 0.22f);
        for (int i = 0; i < steps; i++) {
            float t = 1.0f - i / (float) steps;
            int alpha = Math.round(255 * 0.32f * vignette * strength * t * t);
            if (alpha <= 0) {
                continue;
            }
            int color = (alpha << 24) | WIND_RGB;
            int x0 = depthX * i / steps;
            int x1 = depthX * (i + 1) / steps;
            int y0 = depthY * i / steps;
            int y1 = depthY * (i + 1) / steps;
            g.fill(x0, 0, x1, h, color);
            g.fill(w - x1, 0, w - x0, h, color);
            g.fill(x1, y0, w - x1, y1, color);
            g.fill(x1, h - y1, w - x1, h - y0, color);
        }

        // Las líneas de velocidad: cada una tiene su ángulo y su ritmo; nacen lejos del centro, crecen hacia los bordes y se apagan
        PoseStack pose = g.pose();
        clock = (clock + dt * (on ? 1.0f : 0.55f + 0.75f * strength)) % 1000.0f;
        float time = clock;
        float cx = w / 2.0f;
        float cy = h / 2.0f;
        float reach = (float) Math.sqrt(cx * cx + cy * cy);
        for (int i = 0; i < STREAKS; i++) {
            float seed = hash(i, 1);
            float phase = (time / STREAK_SECONDS + hash(i, 2) * 3.0f) % 1.0f;
            // En cada vuelta de su ciclo cambia un poco de sitio (así no son siempre las mismas rayas)
            float cycle = (float) Math.floor(time / STREAK_SECONDS + hash(i, 2) * 3.0f);
            float angle = (seed + hash(i + (int) cycle * 7, 3) * 0.5f) * Mth.TWO_PI;
            float start = reach * (0.30f + 0.5f * phase * phase);
            float length = reach * (0.06f + 0.22f * phase) * (0.6f + hash(i, 4));
            float fade = Mth.sin(phase * Mth.PI);
            int alpha = Math.round(255 * 0.55f * strength * fade);
            if (alpha <= 2) {
                continue;
            }
            pose.pushPose();
            pose.translate(cx, cy, 0.0f);
            pose.mulPose(com.mojang.math.Axis.ZP.rotation(angle));
            int thickness = hash(i, 5) > 0.7f ? 2 : 1;
            g.fill(Math.round(start), -thickness, Math.round(start + length), 0, (alpha << 24) | WIND_RGB);
            pose.popPose();
        }
        RenderSystem.disableBlend();
    }

    // Un número fijo entre 0 y 1 para cada (índice, uso): el azar de las líneas, sin guardar nada
    private static float hash(int i, int use) {
        int h = i * 374761393 + use * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }
}
