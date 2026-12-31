package com.comfyghoster.comfysthoughts;

import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

// Lo que se dibuja en pantalla mientras habla el personaje
public final class ThoughtOverlay {
    // Imagen cuadrada (la genera herramientas/generar-vineta.ps1): totalmente transparente en el centro y con un
    // degradado a negro puro solo en los bordes y esquinas. Se estira a toda la pantalla
    private static final ResourceLocation VIGNETTE =
            ResourceLocation.fromNamespaceAndPath(ComfysThoughts.MODID, "textures/gui/vignette.png");
    private static final int VIGNETTE_SIZE = 512;
    // Distancia del subtítulo al borde de abajo de la pantalla (por encima de la barra de vida y de la barra de objetos)
    private static final int SUBTITLE_BOTTOM_MARGIN = 68;
    // Separación mínima entre el subtítulo y la barra de agarre de Comfy's Movements, y cuánto se ha subido ahora (suavizado)
    private static final int BAR_GAP = 6;
    private static float lift;
    private static java.lang.reflect.Method barHeight;
    private static boolean barLookedUp;

    // Lo que ocupa la barra de agarre de Comfy's Movements desde abajo (0 si no está o no se ve). Por reflexión: no depende de Movements
    private static int movementsBarHeight() {
        if (!barLookedUp) {
            barLookedUp = true;
            try {
                barHeight = Class.forName("com.comfyghoster.comfysmovements.MovementsApi").getMethod("hudBarHeight");
            } catch (ReflectiveOperationException | LinkageError e) {
                barHeight = null;
            }
        }
        if (barHeight == null) {
            return 0;
        }
        try {
            return (Integer) barHeight.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    // Lo que ocupa el HUD de Comfy's HUD en el centro de abajo (el mapa del Atlas, en tercera persona). También por reflexión
    private static java.lang.reflect.Method packHeight;
    private static boolean packLookedUp;

    private static int packHudHeight() {
        if (!packLookedUp) {
            packLookedUp = true;
            try {
                packHeight = Class.forName("com.comfyghoster.comfyshud.client.HudLayout").getMethod("bottomCenterHeight");
            } catch (ReflectiveOperationException | LinkageError e) {
                packHeight = null;
            }
        }
        if (packHeight == null) {
            return 0;
        }
        try {
            return (Integer) packHeight.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    private ThoughtOverlay() {
    }

    public static void renderVignette(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!Config.VIGNETTE_ENABLED.get()) {
            return;
        }
        float alpha = ThoughtFx.vignetteValue() * Config.VIGNETTE_INTENSITY.get().floatValue();
        if (alpha < 0.004f) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(1.0f, 1.0f, 1.0f, alpha);
        graphics.blit(VIGNETTE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0.0f, 0.0f,
                VIGNETTE_SIZE, VIGNETTE_SIZE, VIGNETTE_SIZE, VIGNETTE_SIZE);
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    // El subtítulo del pensamiento: texto blanco centrado, sin fondo, con la fuente por defecto de Minecraft
    // (con la sombra habitual del texto del juego, que ayuda a leerlo sin necesidad de fondo)
    public static void renderText(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!Config.SHOW_SUBTITLES.get()) {
            return;
        }
        int alpha = (int) (ThoughtFx.textValue() * 255.0f);
        // Con muy poca opacidad el texto de Minecraft se dibujaría opaco, así que no lo dibujamos
        if (alpha < 8) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> lines = font.split(ThoughtFx.text(), Math.min(graphics.guiWidth() - 60, 360));
        if (lines.isEmpty()) {
            return;
        }
        int lineHeight = font.lineHeight + 3;
        int height = lines.size() * lineHeight;
        int centerX = graphics.guiWidth() / 2 + Config.SUBTITLE_OFFSET_X.get();
        // El borde de abajo del subtítulo queda a SUBTITLE_BOTTOM_MARGIN píxeles del borde de la pantalla (antes 100: muy alto)
        int top = graphics.guiHeight() - SUBTITLE_BOTTOM_MARGIN - height + Config.SUBTITLE_OFFSET_Y.get();
        // Si Comfy's Movements enseña su barra de agarre o Comfy's HUD el mapa del Atlas abajo, el subtítulo sube lo justo para no taparla (suave)
        int bottom = top + height;
        int barTop = graphics.guiHeight() - Math.max(movementsBarHeight(), packHudHeight());
        float wanted = Math.max(0, bottom + BAR_GAP - barTop);
        lift += (wanted - lift) * 0.2f;
        top -= Math.round(lift);

        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            graphics.drawString(font, line, centerX - font.width(line) / 2, top + i * lineHeight, (alpha << 24) | 0xFFFFFF, true);
        }
    }
}
