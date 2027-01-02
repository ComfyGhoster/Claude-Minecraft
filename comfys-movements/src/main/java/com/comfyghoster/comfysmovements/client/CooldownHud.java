package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// Los círculos de cooldown, al estilo de la stamina de Paragliders, pegados a la mira:
// - a la IZQUIERDA, el del dash (Q), también el del agua
// - a la DERECHA, el de esquivar (E) y la voltereta de aterrizaje
// Cada uno es un arco gris que se rellena de abajo arriba mientras carga. Al quedar listo brilla un momento y desaparece.
// Se dibujan PIXELADOS, como el resto de la interfaz de Minecraft: cada píxel del arco es un cuadradito de la cuadrícula de
// la interfaz (con la escala de interfaz crecen igual que los corazones o la barra de objetos)
public final class CooldownHud {
    // Medio arco (grados): cada lado ocupa 100° del círculo alrededor de la mira
    private static final float HALF_SPAN = 50.0f;
    // Grosor del arco (píxeles de interfaz)
    private static final float THICKNESS = 2.0f;
    // La mira de Minecraft mide 15x15 píxeles
    private static final int CROSSHAIR_SIZE = 15;

    private CooldownHud() {
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (!Config.SHOW_COOLDOWN_HUD.get() || mc.options.hideGui || mc.player == null || mc.player.isSpectator()) {
            return;
        }
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
        long now = MovementController.now();
        // Lado izquierdo: el ángulo 180° es la izquierda; en pantalla la Y crece hacia abajo, así que el extremo de abajo
        // es 180 - 50 = 130° y el de arriba 230°
        // (en el agua el dash tiene su propia recarga, pero el indicador es el mismo)
        Cooldown dash = mc.player.isInWater() && SwimController.localCanSwim() ? SwimController.cooldown() : MovementController.dashCooldown();
        side(graphics, dash, now, partialTick, 180.0f + HALF_SPAN, 180.0f - HALF_SPAN);
        // Lado derecho: el ángulo 0° es la derecha; el extremo de abajo es 50° y el de arriba -50°
        side(graphics, MovementController.dodgeCooldown(), now, partialTick, -HALF_SPAN, HALF_SPAN);
    }

    // Un arco que se rellena desde "bottom" hacia "top" (ángulos en grados)
    private static void side(GuiGraphics graphics, Cooldown cooldown, long now, float partialTick, float top, float bottom) {
        float visibility = cooldown.visibility(now, partialTick);
        if (visibility <= 0.0f) {
            return;
        }
        // El centro exacto de la mira (Minecraft la dibuja empezando en (ancho - 15) / 2)
        float centerX = (graphics.guiWidth() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2.0f;
        float centerY = (graphics.guiHeight() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2.0f;
        float radius = Config.HUD_RADIUS.get().floatValue();
        float opacity = Config.HUD_OPACITY.get().floatValue() * visibility;
        float progress = cooldown.progress(now, partialTick);
        float flash = cooldown.readyFlash(now, partialTick);
        // Fondo (gris oscuro, translúcido) y la parte cargada (gris claro; blanca al quedar listo)
        int background = gray(60, opacity * 0.5f);
        int fillValue = (int) Mth.lerp(flash, 190.0f, 245.0f);
        int filled = gray(fillValue, opacity);

        float middle = (top + bottom) / 2.0f;
        float span = top - bottom;
        int reach = Mth.ceil(radius + THICKNESS);
        // Se recorre cada píxel del cuadrado alrededor de la mira y se pinta si cae dentro del anillo y del arco de este lado
        for (int y = Mth.floor(centerY - reach); y <= Mth.ceil(centerY + reach); y++) {
            for (int x = Mth.floor(centerX - reach); x <= Mth.ceil(centerX + reach); x++) {
                float dx = x + 0.5f - centerX;
                float dy = y + 0.5f - centerY;
                float distance = Mth.sqrt(dx * dx + dy * dy);
                if (Math.abs(distance - radius) > THICKNESS / 2.0f) {
                    continue;
                }
                // Ángulo del píxel respecto al centro del arco (de -180 a 180), y de ahí cuánto recorrido del arco es (0 a 1)
                float angle = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(dy, dx)) - middle);
                if (Math.abs(angle) > Math.abs(span) / 2.0f) {
                    continue;
                }
                float along = (angle + span / 2.0f) / span;
                graphics.fill(x, y, x + 1, y + 1, along <= progress ? filled : background);
            }
        }
    }

    // Un gris (0 = negro, 255 = blanco) con esa opacidad, en el formato de color de Minecraft (ARGB)
    private static int gray(int value, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        return (a << 24) | (value << 16) | (value << 8) | value;
    }
}
