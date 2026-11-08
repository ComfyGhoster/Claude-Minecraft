package com.comfyghoster.comfyscompanions.client;

import java.util.List;

import com.comfyghoster.comfyscompanions.AshaLine;
import com.comfyghoster.comfyscompanions.Config;
import com.comfyghoster.comfyscompanions.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

// El subtítulo de lo que dice Asha. Mismo estilo que el del jugador (texto blanco, sin fondo, sin cursiva, fuente por defecto
// de Minecraft) pero arriba y centrado, algo separado del borde para no taparse con el contador de FPS ni con la viñeta
// de Comfy's Panorama, con letra un poco más pequeña y menos opaca para distinguirlo de lo que dices tú.
// Tamaño, opacidad y posición se cambian en los ajustes del mod. Es una capa de GUI normal: el mod Raised también
// puede moverla.
public final class AshaSubtitleOverlay {
    private static final float FADE_IN_SECONDS = 0.18f;
    private static final float FADE_OUT_SECONDS = 0.55f;

    private static Component text = Component.empty();
    private static boolean active;
    private static long startNanos;
    private static float seconds;

    private AshaSubtitleOverlay() {
    }

    public static void show(AshaLine line, int variant) {
        text = Component.translatable(line.subtitleKey(variant));
        String plain = text.getString();
        // Con audio, el subtítulo dura lo que dura el audio; sin él, se calcula por lo larga que es la frase
        float audio = ModSounds.duration(line.durationKey(variant));
        seconds = audio > 0.0f ? audio + 0.25f : Math.max(2.2f, Math.min(6.0f, 1.4f + plain.length() * 0.065f));
        startNanos = System.nanoTime();
        active = true;
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!active || !Config.ASHA_SHOW_SUBTITLES.get()) {
            return;
        }
        float elapsed = (System.nanoTime() - startNanos) / 1_000_000_000f;
        float alpha;
        if (elapsed < FADE_IN_SECONDS) {
            alpha = elapsed / FADE_IN_SECONDS;
        } else if (elapsed <= seconds) {
            alpha = 1.0f;
        } else if (elapsed < seconds + FADE_OUT_SECONDS) {
            alpha = 1.0f - (elapsed - seconds) / FADE_OUT_SECONDS;
        } else {
            active = false;
            return;
        }
        alpha *= Config.ASHA_SUBTITLE_OPACITY_PERCENT.get() / 100.0f;
        int alphaByte = (int) (alpha * 255.0f);
        // Con muy poca opacidad el texto de Minecraft se dibujaría opaco, así que no lo dibujamos
        if (alphaByte < 8) {
            return;
        }
        float scale = Config.ASHA_SUBTITLE_SCALE_PERCENT.get() / 100.0f;
        Font font = Minecraft.getInstance().font;
        // El ancho máximo se calcula antes de escalar, para que la frase se parta igual con cualquier tamaño
        int maxWidth = (int) (Math.min(graphics.guiWidth() - 60, 360) / scale);
        List<FormattedCharSequence> lines = font.split(text, maxWidth);
        if (lines.isEmpty()) {
            return;
        }
        int lineHeight = font.lineHeight + 3;
        // Arriba y centrado, a un 11 % de la altura de la pantalla (nunca pegado al borde)
        int originX = graphics.guiWidth() / 2 + Config.ASHA_SUBTITLE_OFFSET_X.get();
        int originY = Math.max(36, (int) (graphics.guiHeight() * 0.11f)) + Config.ASHA_SUBTITLE_OFFSET_Y.get();

        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(originX, originY, 0.0f);
        pose.scale(scale, scale, 1.0f);
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            graphics.drawString(font, line, -font.width(line) / 2, i * lineHeight, (alphaByte << 24) | 0xFFFFFF, true);
        }
        pose.popPose();
    }

    public static void reset() {
        active = false;
    }
}
