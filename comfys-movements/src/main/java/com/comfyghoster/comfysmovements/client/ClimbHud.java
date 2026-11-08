package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// Lo que se ve mientras está agarrado a la pared, debajo de la mira y en grises como los círculos de cooldown:
// - el agarre: una línea con una marca en cada extremo. Al gastarse, las dos marcas se acercan al centro; si se juntan,
//   se cae. En el último cuarto parpadean para avisar
// - el minijuego (tras pulsar espacio): una barra con la zona buena más clara y un cursor que la recorre de izquierda a derecha
public final class ClimbHud {
    // Distancias desde el centro de la pantalla (píxeles de interfaz)
    private static final int GRIP_OFFSET_Y = 22;
    private static final int GRIP_HALF_LENGTH = 40;
    private static final int BAR_OFFSET_Y = 32;
    private static final int BAR_HALF_LENGTH = 50;
    private static final int BAR_HEIGHT = 4;
    private static final float WARNING_GRIP = 0.25f;

    private ClimbHud() {
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (!ClimbController.isClimbing() || mc.options.hideGui || mc.player == null) {
            return;
        }
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
        float opacity = Config.HUD_OPACITY.get().floatValue();
        int centerX = graphics.guiWidth() / 2;
        int centerY = graphics.guiHeight() / 2;

        // Agarre
        float grip = Mth.clamp(ClimbController.grip(partialTick), 0.0f, 1.0f);
        int y = centerY + GRIP_OFFSET_Y;
        int reach = Math.round(GRIP_HALF_LENGTH * grip);
        graphics.fill(centerX - GRIP_HALF_LENGTH, y, centerX + GRIP_HALF_LENGTH, y + 1, gray(60, opacity * 0.5f));
        graphics.fill(centerX - reach, y, centerX + reach, y + 1, gray(150, opacity * 0.8f));
        float markerAlpha = opacity;
        if (grip < WARNING_GRIP) {
            // Parpadeo: va y viene unas tres veces por segundo
            float time = MovementController.now() + partialTick;
            markerAlpha *= 0.45f + 0.55f * (0.5f + 0.5f * Mth.sin(time * 0.9f));
        }
        graphics.fill(centerX - reach - 1, y - 3, centerX - reach + 1, y + 4, gray(235, markerAlpha));
        graphics.fill(centerX + reach - 1, y - 3, centerX + reach + 1, y + 4, gray(235, markerAlpha));

        // Minijuego
        if (ClimbController.isBarActive()) {
            int barY = centerY + BAR_OFFSET_Y;
            int left = centerX - BAR_HALF_LENGTH;
            int width = BAR_HALF_LENGTH * 2;
            graphics.fill(left, barY, left + width, barY + BAR_HEIGHT, gray(40, opacity * 0.55f));
            int zoneLeft = left + Math.round(width * ClimbController.zoneStart());
            int zoneRight = left + Math.round(width * (ClimbController.zoneStart() + ClimbController.zoneWidth()));
            graphics.fill(zoneLeft, barY, Math.max(zoneLeft + 1, zoneRight), barY + BAR_HEIGHT, gray(200, opacity * 0.8f));
            float progress = Mth.clamp(ClimbController.barProgress(MovementController.now(), partialTick), 0.0f, 1.0f);
            int cursor = left + Math.round(width * progress);
            graphics.fill(cursor - 1, barY - 2, cursor + 1, barY + BAR_HEIGHT + 2, gray(255, opacity));
        }
    }

    // Un gris (0 = negro, 255 = blanco) con esa opacidad, en el formato de color de Minecraft (ARGB)
    private static int gray(int value, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        return (a << 24) | (value << 16) | (value << 8) | value;
    }
}
