package com.comfyghoster.comfysmovements.client;

import net.minecraft.util.Mth;

// El cooldown de una habilidad (dash, esquive) contado con el reloj propio de MovementController, y lo que necesita su
// círculo del HUD para dibujarse
public final class Cooldown {
    // Tras quedar listo, el círculo brilla un momento y luego se desvanece (ticks)
    private static final int READY_FLASH_TICKS = 4;
    private static final int READY_FADE_TICKS = 10;

    private long startedAt = Long.MIN_VALUE / 2;
    private long readyAt = Long.MIN_VALUE / 2;

    public void start(long now, int durationTicks) {
        startedAt = now;
        readyAt = now + durationTicks;
    }

    public boolean isReady(long now) {
        return now >= readyAt;
    }

    // 0 = recién usado, 1 = listo
    public float progress(long now, float partialTick) {
        long total = readyAt - startedAt;
        if (total <= 0) {
            return 1.0f;
        }
        return Mth.clamp((float) ((now + partialTick - startedAt) / total), 0.0f, 1.0f);
    }

    // Opacidad del círculo: se ve mientras carga, brilla al quedar listo y luego desaparece
    public float visibility(long now, float partialTick) {
        double sinceReady = now + partialTick - readyAt;
        if (sinceReady < READY_FLASH_TICKS) {
            return 1.0f;
        }
        return Mth.clamp(1.0f - (float) ((sinceReady - READY_FLASH_TICKS) / READY_FADE_TICKS), 0.0f, 1.0f);
    }

    // Brillo extra justo al quedar listo (1 = recién listo, 0 = normal)
    public float readyFlash(long now, float partialTick) {
        double sinceReady = now + partialTick - readyAt;
        if (sinceReady < 0) {
            return 0.0f;
        }
        return Mth.clamp(1.0f - (float) (sinceReady / (READY_FLASH_TICKS + READY_FADE_TICKS)), 0.0f, 1.0f);
    }
}
