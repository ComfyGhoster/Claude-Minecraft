package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// La barra de cooldown del dash del agua: una barra pequeña y fina justo ENCIMA de la barra de aire de Comfy's HUD. Mide lo mismo
// que ella (120 píxeles de ancho, centrada, 3 de alto: el canal de la barra de aire empieza a guiHeight / 2 + 62 y su marco, un
// píxel antes) y se dibuja 7 píxeles más arriba, sin tocarla. Marco oscuro y relleno cian, que se llena mientras carga y brilla al
// quedar listo. Se ve mientras se nada (llena si está lista) y mientras corre el cooldown (con un fundido al terminar)
public final class SwimCooldownBar {
    private static final int WIDTH = 120;
    private static final int HEIGHT = 3;
    // Donde empieza el canal de la barra de aire (desde el centro de la pantalla) y lo que queda por encima la nuestra
    private static final int AIR_BAR_OFFSET = 62;
    private static final int GAP_ABOVE_AIR = 7;
    // Cuánto tarda en aparecer y en irse al entrar y salir del agua (por segundo de reloj de pantalla)
    private static final float FADE_IN_PER_SECOND = 8.0f;
    // (el desvanecido al salir o llegar a la superficie es rápido: unos 0,15 s)
    private static final float FADE_OUT_PER_SECOND = 7.0f;

    private static final int FRAME_RGB = 0x0B1218;
    private static final int CHANNEL_RGB = 0x1E2C36;
    private static final int FILL_RGB = 0x2CCDEB;
    private static final int FILL_HIGHLIGHT_RGB = 0x8FF0FF;
    private static final int READY_RGB = 0xE8FDFF;

    private static float shown;
    private static long lastMillis = Util.getMillis();

    private SwimCooldownBar() {
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        long millis = Util.getMillis();
        float dt = Math.min(0.1f, (millis - lastMillis) / 1000.0f);
        lastMillis = millis;
        if (!Config.SWIM_COOLDOWN_BAR.get() || !Config.SWIM_DASH.get() || mc.options.hideGui || mc.player == null
                || mc.player.isSpectator()) {
            shown = 0.0f;
            return;
        }
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
        long now = MovementController.now();
        Cooldown cooldown = SwimController.cooldown();
        // Mientras nada se ve entera; fuera del agua solo mientras corre el cooldown (y el fundido de después)
        // Solo se ve SUMERGIDO (con la cabeza bajo el agua): en la superficie, flotando o recién salido del agua se esconde con un fundido
        // rápido, también mientras corre el cooldown
        boolean swimming = SwimController.localCanSwim() && mc.player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER);
        shown = swimming ? Math.min(1.0f, shown + FADE_IN_PER_SECOND * dt) : Math.max(0.0f, shown - FADE_OUT_PER_SECOND * dt);
        float alpha = shown;
        if (alpha <= 0.0f) {
            return;
        }
        float progress = cooldown.progress(now, partialTick);
        float flash = cooldown.readyFlash(now, partialTick);

        int x = (graphics.guiWidth() - WIDTH) / 2;
        int y = graphics.guiHeight() / 2 + AIR_BAR_OFFSET - GAP_ABOVE_AIR;
        // Marco (un píxel por cada lado) y canal vacío
        graphics.fill(x - 1, y - 1, x + WIDTH + 1, y + HEIGHT + 1, argb(FRAME_RGB, 0.85f * alpha));
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, argb(CHANNEL_RGB, 0.9f * alpha));
        int filled = Math.round(WIDTH * progress);
        if (filled > 0) {
            // Al quedar listo, el relleno brilla (casi blanco) y vuelve al cian; la fila de arriba es más clara (da volumen)
            int fill = mix(FILL_RGB, READY_RGB, flash);
            int highlight = mix(FILL_HIGHLIGHT_RGB, READY_RGB, flash);
            graphics.fill(x, y, x + filled, y + HEIGHT, argb(fill, alpha));
            graphics.fill(x, y, x + filled, y + 1, argb(highlight, alpha));
        }
    }

    // Un color (0xRRGGBB) con esa opacidad, en el formato de color de Minecraft (ARGB)
    private static int argb(int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    // Mezcla dos colores (0 = el primero, 1 = el segundo)
    private static int mix(int from, int to, float amount) {
        int r = Mth.lerpInt(amount, (from >> 16) & 0xFF, (to >> 16) & 0xFF);
        int g = Mth.lerpInt(amount, (from >> 8) & 0xFF, (to >> 8) & 0xFF);
        int b = Mth.lerpInt(amount, from & 0xFF, to & 0xFF);
        return (r << 16) | (g << 8) | b;
    }
}
