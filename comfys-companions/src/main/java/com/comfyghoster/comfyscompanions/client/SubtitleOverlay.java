package com.comfyghoster.comfyscompanions.client;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfyscompanions.ComfysCompanions;
import com.comfyghoster.comfyscompanions.Config;
import com.comfyghoster.comfyscompanions.Voice;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

// El subtítulo de la frase que gritas: texto blanco centrado, sin fondo, sin cursiva y con la fuente por defecto de
// Minecraft (la misma que usa Comfy's Thoughts). Entra y sale con un fundido y se queda lo que dura el audio.
// No lleva viñeta, zoom ni baja el volumen: en medio del peligro necesitas oír lo que pasa
public final class SubtitleOverlay {
    private static final float FADE_IN_SECONDS = 0.12f;
    private static final float FADE_OUT_SECONDS = 0.45f;
    // Lo que se queda el texto después de que acabe el audio
    private static final float LINGER_SECONDS = 0.25f;
    private static final float DEFAULT_SECONDS = 2.0f;

    private static Component text = Component.empty();
    private static boolean active;
    private static long startNanos;
    private static float audioSeconds;
    // Duración de cada audio (durations.json, que mide el script convertir-audios.ps1)
    private static Map<String, Float> durations;

    private SubtitleOverlay() {
    }

    // Lo que se queda en pantalla un aviso sin voz (en segundos)
    public static final float NOTICE_SECONDS = 2.2f;

    public static void show(Voice voice, int variant) {
        showNotice(Component.translatable(voice.subtitleKey(variant)), durationOf(voice.durationKey(variant)));
    }

    // Muestra un texto con el mismo estilo durante "seconds" segundos (sin audio)
    public static void showNotice(Component message, float seconds) {
        text = message;
        audioSeconds = seconds;
        startNanos = System.nanoTime();
        active = true;
    }

    // Cuánto tiempo (en segundos) debe quedar "ocupada" la voz del jugador: lo que dura el audio más el subtítulo que se apaga
    public static float busySeconds(Voice voice, int variant) {
        return durationOf(voice.durationKey(variant)) + LINGER_SECONDS + FADE_OUT_SECONDS;
    }

    private static float durationOf(String key) {
        if (durations == null) {
            durations = new HashMap<>();
            ResourceLocation file = ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "durations.json");
            try (Reader reader = new InputStreamReader(Minecraft.getInstance().getResourceManager().open(file), StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                json.entrySet().forEach(entry -> durations.put(entry.getKey(), entry.getValue().getAsFloat()));
            } catch (Exception e) {
                // Sin el archivo se usa una duración estándar
            }
        }
        return durations.getOrDefault(key, DEFAULT_SECONDS);
    }

    // Se dibuja encima del HUD, un poco más arriba que el subtítulo de Comfy's Thoughts para no taparse si coinciden
    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!active || !Config.SHOW_SUBTITLES.get()) {
            return;
        }
        float elapsed = (System.nanoTime() - startNanos) / 1_000_000_000f;
        float holdUntil = audioSeconds + LINGER_SECONDS;
        float alpha;
        if (elapsed < FADE_IN_SECONDS) {
            alpha = elapsed / FADE_IN_SECONDS;
        } else if (elapsed <= holdUntil) {
            alpha = 1.0f;
        } else if (elapsed < holdUntil + FADE_OUT_SECONDS) {
            alpha = 1.0f - (elapsed - holdUntil) / FADE_OUT_SECONDS;
        } else {
            active = false;
            return;
        }
        int alphaByte = (int) (alpha * 255.0f);
        // Con muy poca opacidad el texto de Minecraft se dibujaría opaco, así que no lo dibujamos
        if (alphaByte < 8) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> lines = font.split(text, Math.min(graphics.guiWidth() - 60, 360));
        if (lines.isEmpty()) {
            return;
        }
        int lineHeight = font.lineHeight + 3;
        int height = lines.size() * lineHeight;
        int centerX = graphics.guiWidth() / 2 + Config.SUBTITLE_OFFSET_X.get();
        int top = graphics.guiHeight() - 130 - height + Config.SUBTITLE_OFFSET_Y.get();
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            graphics.drawString(font, line, centerX - font.width(line) / 2, top + i * lineHeight, (alphaByte << 24) | 0xFFFFFF, true);
        }
    }

    public static void reset() {
        active = false;
    }
}
