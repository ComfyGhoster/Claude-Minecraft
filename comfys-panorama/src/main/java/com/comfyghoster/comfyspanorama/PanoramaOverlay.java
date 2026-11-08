package com.comfyghoster.comfyspanorama;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

// Dibuja las franjas negras. Es una capa que va ENCIMA del mundo pero DEBAJO del HUD (ver ClientEvents.registerLayers),
// así la vida, la barra de objetos y el chat se siguen viendo sobre las franjas
public final class PanoramaOverlay {
    private PanoramaOverlay() {
    }

    public static void renderBars(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!Config.BARS_ENABLED.get()) {
            return;
        }
        float progress = PanoramaState.progress();
        int alpha = Math.round(Config.BAR_OPACITY_PERCENT.get() / 100.0f * 255.0f);
        if (progress <= 0.0f || alpha <= 0) {
            return;
        }
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        // Alto final de cada franja y cuánto ha "entrado" ya: la de arriba baja desde fuera de la pantalla y la de abajo sube
        int barHeight = Math.round(height * Config.BAR_HEIGHT_PERCENT.get() / 100.0f);
        int visible = Math.round(barHeight * progress);
        if (visible <= 0) {
            return;
        }
        int color = alpha << 24; // negro puro (RGB = 0) con la opacidad elegida
        graphics.fill(0, 0, width, visible, color);
        graphics.fill(0, height - visible, width, height, color);
    }
}
